/**
 * LXC 容器列表适配器
 *
 * @author wei
 */
package com.xsoft.virtualmonitor.adapters;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.xsoft.virtualmonitor.R;
import com.xsoft.virtualmonitor.models.Container;

import java.util.List;

public class ContainerAdapter extends BaseAdapter {

    private final Context ctx;
    private List<Container> containers;

    public ContainerAdapter(Context ctx, List<Container> containers) { this.ctx = ctx; this.containers = containers; }

    public void updateData(List<Container> newList) {
        this.containers = newList;
        notifyDataSetChanged();
    }

    @Override public int getCount() { return containers.size(); }
    @Override public Object getItem(int pos) { return containers.get(pos); }
    @Override public long getItemId(int pos) { return 0; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.vm_item_layout, parent, false);
        Container ct = containers.get(position);
        boolean running = "running".equals(ct.status);

        View dot = v.findViewById(R.id.statusDot);
        ((GradientDrawable) dot.getBackground()).setColor(ctx.getColor(running ? R.color.status_running : R.color.status_stopped));

        TextView tvStatus = v.findViewById(R.id.status);
        tvStatus.setText(running ? "运行中" : "已停止");
        GradientDrawable statusBg = (GradientDrawable) tvStatus.getBackground();
        statusBg.setColor(ctx.getColor(running ? R.color.status_running : R.color.status_stopped));

        TextView tv1 = v.findViewById(R.id.vm_title_id);
        TextView tv2 = v.findViewById(R.id.vm_cpu_mem);
        TextView tv3 = v.findViewById(R.id.vm_disk_uptime);

        tv1.setText(ct.name + " (" + ct.ID + ")");
        if (running) {
            double memGB = ct.currentMem / (1024.0 * 1024.0 * 1024.0);
            double maxGB = ct.maxMem / (1024.0 * 1024.0 * 1024.0);
            tv2.setText("CPU:" + String.format("%.2f", ct.cpuLoad) + "% " + ct.cpus + "核 | 内存:" + String.format("%.1f", memGB) + "/" + String.format("%.1f", maxGB) + "GB");
            tv3.setText("磁盘:" + String.format("%.0f", ct.maxDisk / (1024.0 * 1024.0 * 1024.0)) + "GB | " + formatUptime(ct.uptime));
        } else {
            double maxGB = ct.maxMem / (1024.0 * 1024.0 * 1024.0);
            tv2.setText(ct.cpus + "核 | 内存:" + String.format("%.1f", maxGB) + "GB");
            tv3.setText("磁盘:" + String.format("%.0f", ct.maxDisk / (1024.0 * 1024.0 * 1024.0)) + "GB");
        }
        return v;
    }

    private String formatUptime(int seconds) {
        int days = seconds / 86400, hours = (seconds % 86400) / 3600, minutes = (seconds % 3600) / 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("天");
        if (hours > 0 || days > 0) sb.append(hours).append("小时");
        sb.append(minutes).append("分钟");
        return sb.toString();
    }
}
