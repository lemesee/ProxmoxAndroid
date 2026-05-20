/**
 * 首页 Fragment，轮询显示 Proxmox 节点状态（CPU、内存、运行时间等）
 *
 * @author wei
 */
package com.xsoft.virtualmonitor.fragments;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.xsoft.virtualmonitor.HomeActivity;
import com.xsoft.virtualmonitor.R;

import org.json.JSONObject;

public class HomeFragment extends Fragment implements SwipeRefreshLayout.OnRefreshListener {

    private ProgressBar pbCPU, pbMem, pbDisk;
    private TextView tvCPUPercent, tvMemPercent, tvUptime, tvCPUModel, tvMemInfo, tvKernel, tvPveVersion;
    private TextView tvDiskInfo, tvDiskPercent;
    private Spinner spinnerNode;
    private ImageButton btnRefresh;
    private SwipeRefreshLayout swipeRefreshHome;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private static final int REFRESH_INTERVAL = 5000; // 5 seconds
    private boolean autoRefreshEnabled = false;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (autoRefreshEnabled && isAdded()) {
                loadNodeStatus();
                refreshHandler.postDelayed(this, REFRESH_INTERVAL);
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        pbCPU = view.findViewById(R.id.pbCPU);
        pbMem = view.findViewById(R.id.pbMem);
        pbDisk = view.findViewById(R.id.pbDisk);
        tvCPUPercent = view.findViewById(R.id.tvCPUPercent);
        tvMemPercent = view.findViewById(R.id.tvMemPercent);
        tvUptime = view.findViewById(R.id.tvUptime);
        tvCPUModel = view.findViewById(R.id.tvCPUModel);
        tvMemInfo = view.findViewById(R.id.tvMemInfo);
        tvKernel = view.findViewById(R.id.tvKernel);
        tvPveVersion = view.findViewById(R.id.tvPveVersion);
        tvDiskInfo = view.findViewById(R.id.tvDiskInfo);
        tvDiskPercent = view.findViewById(R.id.tvDiskPercent);
        spinnerNode = view.findViewById(R.id.spinnerNode);
        btnRefresh = view.findViewById(R.id.btnRefresh);
        swipeRefreshHome = view.findViewById(R.id.swipeRefreshHome);

        btnRefresh.setOnClickListener(v -> loadNodeStatus());
        swipeRefreshHome.setOnRefreshListener(this);
        swipeRefreshHome.setColorSchemeResources(R.color.primary);

        loadNodeList();
        loadNodeStatus();
        startAutoRefresh();
    }

    @Override
    public void onRefresh() {
        loadNodeStatus();
    }

    private void startAutoRefresh() {
        autoRefreshEnabled = true;
        refreshHandler.postDelayed(autoRefreshRunnable, REFRESH_INTERVAL);
    }

    private void stopAutoRefresh() {
        autoRefreshEnabled = false;
        refreshHandler.removeCallbacks(autoRefreshRunnable);
    }

    private void loadNodeList() {
        HomeActivity ha = (HomeActivity) getActivity();
        if (ha == null) return;
        new Thread(() -> {
            java.util.List<String> names = ha.client.getNodeNames();
            if (names.isEmpty()) return;
            if (ha.selectedNode.isEmpty()) {
                ha.selectedNode = names.get(0);
            }
            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                        R.layout.spinner_item_white, names);
                adapter.setDropDownViewResource(R.layout.spinner_dropdown_item_white);
                spinnerNode.setAdapter(adapter);
                int pos = names.indexOf(ha.selectedNode);
                if (pos >= 0) spinnerNode.setSelection(pos);

                spinnerNode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                        ha.selectedNode = names.get(position);
                        loadNodeStatus();
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {}
                });
            });
        }).start();
    }

    private void loadNodeStatus() {
        HomeActivity ha = (HomeActivity) getActivity();
        if (ha == null || ha.client == null) return;
        String node = ha.selectedNode;
        if (node.isEmpty()) return;

        swipeRefreshHome.setRefreshing(true);
        new Thread(() -> {
            try {
                JSONObject statusResp = ha.client.getNodes().get(node).getStatus().getRest().getResponse();
                if (statusResp == null) return;
                JSONObject data = statusResp.getJSONObject("data");

                double cpuPercent = data.optDouble("cpu", 0) * 100.0;

                JSONObject memory = data.getJSONObject("memory");
                long memUsed = memory.optLong("used", 0);
                long memTotal = memory.optLong("total", 0);
                double memPercent = memTotal > 0 ? (memUsed * 100.0) / memTotal : 0;

                JSONObject rootfs = data.getJSONObject("rootfs");
                long diskUsed = rootfs.optLong("used", 0);
                long diskTotal = rootfs.optLong("total", 0);
                double diskPercent = diskTotal > 0 ? (diskUsed * 100.0) / diskTotal : 0;

                int uptime = data.optInt("uptime", 0);

                JSONObject cpuInfo = data.optJSONObject("cpuinfo");
                String cpuModel = "";
                String cpuDetail = "";
                if (cpuInfo != null) {
                    cpuModel = cpuInfo.optString("model", "");
                    int cores = cpuInfo.optInt("cores", 0);
                    int cpus = cpuInfo.optInt("cpus", 0);
                    int sockets = cpuInfo.optInt("sockets", 0);
                    cpuDetail = sockets + "路" + cores + "核/" + cpus + "线程";
                }

                JSONObject kernel = data.optJSONObject("current-kernel");
                String kernelStr = "";
                if (kernel != null) {
                    kernelStr = kernel.optString("sysname", "") + " " + kernel.optString("release", "");
                }

                String pveVersion = "";
                try {
                    JSONObject versionResp = ha.client.getVersion().version().getResponse();
                    if (versionResp != null) {
                        JSONObject vData = versionResp.getJSONObject("data");
                        pveVersion = vData.optString("version", "");
                    }
                } catch (Exception ignored) {}

                final double finalCpuPercent = cpuPercent;
                final double finalMemPercent = memPercent;
                final double finalDiskPercent = diskPercent;
                final String finalCpuModel = cpuModel;
                final String finalCpuDetail = cpuDetail;
                final long finalMemUsed = memUsed;
                final long finalMemTotal = memTotal;
                final long finalDiskUsed = diskUsed;
                final long finalDiskTotal = diskTotal;
                final int finalUptime = uptime;
                final String finalKernel = kernelStr;
                final String finalPveVersion = pveVersion;

                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    pbCPU.setProgress((int) finalCpuPercent);
                    tvCPUPercent.setText(String.format("%.2f%%", finalCpuPercent));
                    tvCPUModel.setText(finalCpuModel + " · " + finalCpuDetail);

                    pbMem.setProgress((int) finalMemPercent);
                    tvMemPercent.setText(String.format("%.2f%%", finalMemPercent));
                    double memUsedGB = finalMemUsed / (1024.0 * 1024.0 * 1024.0);
                    double memTotalGB = finalMemTotal / (1024.0 * 1024.0 * 1024.0);
                    tvMemInfo.setText(String.format("%.1f GB / %.1f GB", memUsedGB, memTotalGB));

                    pbDisk.setProgress((int) finalDiskPercent);
                    tvDiskPercent.setText(String.format("%.2f%%", finalDiskPercent));
                    double diskUsedGB = finalDiskUsed / (1024.0 * 1024.0 * 1024.0);
                    double diskTotalGB = finalDiskTotal / (1024.0 * 1024.0 * 1024.0);
                    tvDiskInfo.setText(String.format("%.1f GB / %.1f GB", diskUsedGB, diskTotalGB));

                    tvUptime.setText(formatUptime(finalUptime));
                    tvKernel.setText(finalKernel);
                    tvPveVersion.setText(finalPveVersion);

                    swipeRefreshHome.setRefreshing(false);
                });
            } catch (Exception e) {
                e.printStackTrace();
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> swipeRefreshHome.setRefreshing(false));
                }
            }
        }).start();
    }

    @Override
    public void onStop() {
        stopAutoRefresh();
        super.onStop();
    }

    @Override
    public void onStart() {
        super.onStart();
        startAutoRefresh();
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
