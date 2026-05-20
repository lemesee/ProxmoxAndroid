/**
 * LXC 容器详情页，展示容器状态、CPU、内存、磁盘等信息
 *
 * @author wei
 */
package com.xsoft.virtualmonitor;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.xsoft.virtualmonitor.models.Container;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

import com.xsoft.pve.PveClient;
import com.xsoft.pve.Result;

public class ContainerDetailsActivity extends AppCompatActivity implements SwipeRefreshLayout.OnRefreshListener {

    private TextView tvCTName, tvCTID, tvCTStatus, tvCTUptime, tvCTDisk;
    private TextView tvCTCPULoad, tvCTMemInfo, tvCTSwap, tvCTIP;
    private LinearLayout rowCTIP;
    private Button btnStart, btnShutdown, btnStop, btnReboot;
    private SwipeRefreshLayout swipeRefreshCT;

    private PveClient client;
    private String node;
    private String vmid;
    private Container ct;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private static final int REFRESH_INTERVAL = 5000;
    private boolean autoRefreshEnabled = false;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (autoRefreshEnabled && !isFinishing()) {
                fetchCTStatus();
                refreshHandler.postDelayed(this, REFRESH_INTERVAL);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_container_details);

        final PveClient objReceived = ((ObjectWrapperForBinder) getIntent().getExtras().getBinder("object_value")).getData();
        client = new PveClient(objReceived);
        node = getIntent().getStringExtra("node");
        if (node == null || node.isEmpty()) node = "pve";
        vmid = getIntent().getStringExtra("vmid");

        tvCTName = findViewById(R.id.tvCTName);
        tvCTID = findViewById(R.id.tvCTID);
        tvCTStatus = findViewById(R.id.tvCTStatus);
        tvCTUptime = findViewById(R.id.tvCTUptime);
        tvCTCPULoad = findViewById(R.id.tvCTCPULoad);
        tvCTMemInfo = findViewById(R.id.tvCTMemInfo);
        tvCTDisk = findViewById(R.id.tvCTDisk);
        tvCTSwap = findViewById(R.id.tvCTSwap);
        tvCTIP = findViewById(R.id.tvCTIP);
        rowCTIP = findViewById(R.id.rowCTIP);
        btnStart = findViewById(R.id.btnCTStart);
        btnShutdown = findViewById(R.id.btnCTShutdown);
        btnStop = findViewById(R.id.btnCTStop);
        btnReboot = findViewById(R.id.btnCTReboot);

        swipeRefreshCT = findViewById(R.id.swipeRefreshCT);
        swipeRefreshCT.setOnRefreshListener(this);
        swipeRefreshCT.setColorSchemeResources(R.color.primary);

        btnStart.setOnClickListener(v -> confirmAndExecute("确认启动容器？", this::startCT));
        btnShutdown.setOnClickListener(v -> confirmAndExecute("确认关闭容器？", this::shutdownCT));
        btnStop.setOnClickListener(v -> confirmAndExecute("确认强制停止容器？", this::stopCT));
        btnReboot.setOnClickListener(v -> confirmAndExecute("确认重启容器？", this::rebootCT));

        // Fetch fresh data from API
        fetchCTStatus();
    }

    @Override
    public void onRefresh() {
        fetchCTStatus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        autoRefreshEnabled = true;
        refreshHandler.postDelayed(autoRefreshRunnable, REFRESH_INTERVAL);
    }

    @Override
    protected void onStop() {
        autoRefreshEnabled = false;
        refreshHandler.removeCallbacks(autoRefreshRunnable);
        super.onStop();
    }

    private void fetchCTStatus() {
        new Thread(() -> {
            try {
                // Fetch current status
                JSONObject resp = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getStatus().getCurrent().getRest().getResponse();
                if (resp == null) return;
                JSONObject data = resp.getJSONObject("data");

                Container fetched = new Container(
                        vmid,
                        data.optString("name", "CT " + vmid),
                        data.getString("status"),
                        data.optInt("uptime", 0),
                        data.optInt("cpus", 0),
                        data.optLong("maxmem", 0),
                        data.optLong("maxdisk", 0),
                        0,
                        data.optLong("mem", 0),
                        data.optDouble("cpu", 0) * 100.0,
                        0, 0, 0, 0,
                        data.optLong("maxswap", 0),
                        data.optLong("swap", 0)
                );

                // Fetch config for IP
                String ip = null;
                try {
                    JSONObject config = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getConfig().getRest().getResponse().getJSONObject("data");
                    ip = extractIPFromConfig(config);
                } catch (Exception ignored) {}

                ct = fetched;
                final String finalIp = ip;
                runOnUiThread(() -> {
                    displayContainer(ct);
                    updateButtonVisibility();
                    swipeRefreshCT.setRefreshing(false);

                    if (finalIp != null && !finalIp.isEmpty() && !"dhcp".equals(finalIp)) {
                        tvCTIP.setText(finalIp);
                        rowCTIP.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> swipeRefreshCT.setRefreshing(false));
            }
        }).start();
    }

    private void displayContainer(Container ct) {
        tvCTName.setText(ct.name);
        tvCTID.setText("ID：" + ct.ID);
        tvCTUptime.setText(formatUptime(ct.uptime));

        tvCTCPULoad.setText(String.format("%.2f%% · %d核", ct.cpuLoad, ct.cpus));

        double maxMemGB = ct.maxMem / (1024.0 * 1024.0 * 1024.0);
        double currentMemGB = ct.currentMem / (1024.0 * 1024.0 * 1024.0);
        if (ct.maxMem > 0) {
            double memPercent = (double) ct.currentMem / ct.maxMem * 100;
            tvCTMemInfo.setText(String.format("%.1f GB / %.1f GB (%.2f%%)", currentMemGB, maxMemGB, memPercent));
        } else {
            tvCTMemInfo.setText(String.format("%.1f GB / %.1f GB", currentMemGB, maxMemGB));
        }

        tvCTDisk.setText(formatBytes(ct.maxDisk));
        tvCTSwap.setText(formatBytes(ct.swap) + " / " + formatBytes(ct.maxSwap));

        boolean running = "running".equals(ct.status);
        tvCTStatus.setText(running ? "运行中" : "已停止");
        GradientDrawable bg = (GradientDrawable) tvCTStatus.getBackground();
        bg.setColor(running ? getColor(R.color.status_running) : getColor(R.color.status_stopped));
    }

    private String extractIPFromConfig(JSONObject config) {
        Iterator<String> keys = config.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (key.startsWith("net")) {
                try {
                    String value = config.getString(key);
                    String[] parts = value.split(",");
                    for (String part : parts) {
                        if (part.startsWith("ip=")) {
                            String ip = part.substring(3);
                            int slash = ip.indexOf('/');
                            if (slash > 0) {
                                ip = ip.substring(0, slash);
                            }
                            if (!"dhcp".equals(ip) && !ip.isEmpty()) {
                                return ip;
                            }
                        }
                    }
                } catch (JSONException e) {
                    // ignore
                }
            }
        }
        return null;
    }

    private void updateButtonVisibility() {
        if (ct == null) return;
        boolean running = "running".equals(ct.status);
        btnStart.setVisibility(running ? View.GONE : View.VISIBLE);
        btnShutdown.setVisibility(running ? View.VISIBLE : View.GONE);
        btnStop.setVisibility(running ? View.VISIBLE : View.GONE);
        btnReboot.setVisibility(running ? View.VISIBLE : View.GONE);
    }

    private void confirmAndExecute(String message, Runnable action) {
        new AlertDialog.Builder(this)
                .setTitle("确认操作")
                .setMessage(message)
                .setPositiveButton("确认", (d, w) -> action.run())
                .setNegativeButton("取消", null)
                .show();
    }

    private void setButtonsEnabled(boolean enabled) {
        btnStart.setEnabled(enabled);
        btnShutdown.setEnabled(enabled);
        btnStop.setEnabled(enabled);
        btnReboot.setEnabled(enabled);
    }

    private void startCT() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getStatus().getStart().vmStart();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "启动"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "启动失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void stopCT() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getStatus().getStop().createRest();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "停止"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "停止失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void shutdownCT() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getStatus().getShutdown().createRest();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "关机"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "关机失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void rebootCT() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getLxc().get(Integer.parseInt(vmid)).getStatus().getReboot().createRest();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "重启"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "重启失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void handleResult(Result result, String action) {
        if (result.isSuccessStatusCode()) {
            Toast.makeText(this, action + "成功", Toast.LENGTH_SHORT).show();
            fetchCTStatus();
        } else {
            Toast.makeText(this, action + "失败 (" + result.getStatusCode() + ")", Toast.LENGTH_SHORT).show();
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.2f KB", (double) bytes / 1024);
        } else if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.2f MB", (double) bytes / (1024 * 1024));
        } else {
            return String.format("%.2f GB", (double) bytes / (1024L * 1024 * 1024));
        }
    }

    private String formatUptime(int seconds) {
        if (seconds <= 0) return "未运行";
        int days = seconds / 86400;
        int hours = (seconds % 86400) / 3600;
        int minutes = (seconds % 3600) / 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("天");
        if (hours > 0 || days > 0) sb.append(hours).append("小时");
        sb.append(minutes).append("分钟");
        return sb.toString();
    }
}
