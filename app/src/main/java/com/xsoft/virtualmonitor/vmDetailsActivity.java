/**
 * QEMU 虚拟机详情页，展示 VM 状态、CPU、内存、磁盘等信息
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

import com.xsoft.virtualmonitor.models.VM;

import org.json.JSONObject;

import com.xsoft.pve.PveClient;
import com.xsoft.pve.Result;

public class vmDetailsActivity extends AppCompatActivity implements SwipeRefreshLayout.OnRefreshListener {

    private TextView tvVMName, tvVMID, tvVMStatus, tvVMUptime;
    private TextView tvVMCPULoad, tvVMMemInfo, tvVMDisk;
    private LinearLayout rowVMIP, rowVMIPContent;
    private TextView tvVMIP;
    private Button btnStart, btnShutdown, btnStop, btnReboot;
    private SwipeRefreshLayout swipeRefreshVM;

    private PveClient client;
    private String node;
    private String vmid;
    private VM vm;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private static final int REFRESH_INTERVAL = 5000;
    private boolean autoRefreshEnabled = false;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (autoRefreshEnabled && !isFinishing()) {
                fetchVMStatus();
                refreshHandler.postDelayed(this, REFRESH_INTERVAL);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vm_details);

        final PveClient objReceived = ((ObjectWrapperForBinder) getIntent().getExtras().getBinder("object_value")).getData();
        client = new PveClient(objReceived);
        node = getIntent().getStringExtra("node");
        if (node == null || node.isEmpty()) node = "pve";
        vmid = getIntent().getStringExtra("vmid");

        tvVMName = findViewById(R.id.tvVMName);
        tvVMID = findViewById(R.id.tvVMID);
        tvVMStatus = findViewById(R.id.tvVMStatus);
        tvVMUptime = findViewById(R.id.tvVMUptime);
        tvVMCPULoad = findViewById(R.id.tvVMCPULoad);
        tvVMMemInfo = findViewById(R.id.tvVMMemInfo);
        tvVMDisk = findViewById(R.id.tvVMDisk);
        tvVMIP = findViewById(R.id.tvVMIP);
        rowVMIP = findViewById(R.id.rowVMIP);
        rowVMIPContent = findViewById(R.id.rowVMIPContent);
        btnStart = findViewById(R.id.btnStart);
        btnShutdown = findViewById(R.id.btnShutdown);
        btnStop = findViewById(R.id.btnStop);
        btnReboot = findViewById(R.id.btnReboot);

        swipeRefreshVM = findViewById(R.id.swipeRefreshVM);
        swipeRefreshVM.setOnRefreshListener(this);
        swipeRefreshVM.setColorSchemeResources(R.color.primary);

        btnStart.setOnClickListener(v -> confirmAndExecute("确认启动虚拟机？", this::startVM));
        btnShutdown.setOnClickListener(v -> confirmAndExecute("确认关闭虚拟机？", this::shutdownVM));
        btnStop.setOnClickListener(v -> confirmAndExecute("确认强制停止虚拟机？", this::stopVM));
        btnReboot.setOnClickListener(v -> confirmAndExecute("确认重启虚拟机？", this::rebootVM));

        // Fetch fresh data from API
        fetchVMStatus();
    }

    @Override
    public void onRefresh() {
        fetchVMStatus();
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

    private void fetchVMStatus() {
        new Thread(() -> {
            try {
                JSONObject resp = client.getNodes().get(node).getQemu().get(Integer.parseInt(vmid)).getStatus().getCurrent().getRest().getResponse();
                if (resp == null) return;
                JSONObject data = resp.getJSONObject("data");

                VM fetched = new VM(
                        vmid,
                        data.optString("name", "VM " + vmid),
                        data.getString("status"),
                        data.optInt("uptime", 0),
                        data.optInt("cpus", 0),
                        data.optLong("maxmem", 0),
                        data.optLong("maxdisk", 0),
                        0,
                        data.optLong("mem", 0),
                        data.optDouble("cpu", 0) * 100.0,
                        0, 0, 0, 0
                );

                vm = fetched;
                runOnUiThread(() -> {
                    displayVM(vm);
                    updateButtonVisibility();
                    swipeRefreshVM.setRefreshing(false);
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> swipeRefreshVM.setRefreshing(false));
            }
        }).start();
    }

    private void displayVM(VM vm) {
        tvVMName.setText(vm.name);
        tvVMID.setText("ID：" + vm.ID);
        tvVMUptime.setText(formatUptime(vm.uptime));

        tvVMCPULoad.setText(String.format("%.2f%% · %d核", vm.cpuLoad, vm.cpus));

        double maxMemGB = vm.maxMem / (1024.0 * 1024.0 * 1024.0);
        double currentMemGB = vm.currentMem / (1024.0 * 1024.0 * 1024.0);
        if (vm.maxMem > 0) {
            double memPercent = (vm.currentMem * 100.0) / vm.maxMem;
            tvVMMemInfo.setText(String.format("%.1f GB / %.1f GB (%.2f%%)", currentMemGB, maxMemGB, memPercent));
        } else {
            tvVMMemInfo.setText(String.format("%.1f GB / %.1f GB", currentMemGB, maxMemGB));
        }

        tvVMDisk.setText(formatBytes(vm.maxDisk));

        boolean running = "running".equals(vm.status);
        tvVMStatus.setText(running ? "运行中" : "已停止");
        GradientDrawable bg = (GradientDrawable) tvVMStatus.getBackground();
        bg.setColor(running ? getColor(R.color.status_running) : getColor(R.color.status_stopped));
    }

    private void updateButtonVisibility() {
        if (vm == null) return;
        boolean running = "running".equals(vm.status);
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

    private void startVM() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getQemu().get(Integer.parseInt(vmid)).getStatus().getStart().vmStart();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "启动"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "启动失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void stopVM() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getQemu().get(Integer.parseInt(vmid)).getStatus().getStop().vmStop();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "停止"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "停止失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void shutdownVM() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getQemu().get(Integer.parseInt(vmid)).getStatus().getShutdown().createRest();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "关机"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "关机失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void rebootVM() {
        setButtonsEnabled(false);
        new Thread(() -> {
            try {
                Result result = client.getNodes().get(node).getQemu().get(Integer.parseInt(vmid)).getStatus().getReset().vmReset();
                runOnUiThread(() -> { setButtonsEnabled(true); handleResult(result, "重启"); });
            } catch (Exception e) {
                runOnUiThread(() -> { setButtonsEnabled(true); Toast.makeText(this, "重启失败：" + e.getMessage(), Toast.LENGTH_SHORT).show(); });
            }
        }).start();
    }

    private void handleResult(Result result, String action) {
        if (result.isSuccessStatusCode()) {
            Toast.makeText(this, action + "成功", Toast.LENGTH_SHORT).show();
            fetchVMStatus();
        } else {
            Toast.makeText(this, action + "失败 (" + result.getStatusCode() + ")", Toast.LENGTH_SHORT).show();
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

    private String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.2f KB", bytes / 1024.0);
        } else if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
        } else {
            return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
        }
    }
}
