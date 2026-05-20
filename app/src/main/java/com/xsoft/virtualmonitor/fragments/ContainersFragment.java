/**
 * LXC 容器列表 Fragment，展示所有容器并支持点击查看详情
 *
 * @author wei
 */
package com.xsoft.virtualmonitor.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.xsoft.virtualmonitor.ContainerDetailsActivity;
import com.xsoft.virtualmonitor.HomeActivity;
import com.xsoft.virtualmonitor.ObjectWrapperForBinder;
import com.xsoft.virtualmonitor.R;
import com.xsoft.virtualmonitor.adapters.ContainerAdapter;
import com.xsoft.virtualmonitor.models.Container;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import com.xsoft.pve.PveClient;

public class ContainersFragment extends Fragment implements SwipeRefreshLayout.OnRefreshListener {

    private ContainerAdapter adapter;
    private List<Container> containers = new ArrayList<>();
    private SwipeRefreshLayout swipeRefreshCTs;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private static final int REFRESH_INTERVAL = 5000;
    private boolean autoRefreshEnabled = false;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (autoRefreshEnabled && isAdded()) {
                fetchAndDisplay();
                refreshHandler.postDelayed(this, REFRESH_INTERVAL);
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_containers, container, false);
    }

    private String getNode() {
        HomeActivity ha = (HomeActivity) getActivity();
        return (ha != null && !ha.selectedNode.isEmpty()) ? ha.selectedNode : "pve";
    }

    private List<Container> fetchContainerList() {
        List<Container> result = new ArrayList<>();
        HomeActivity ha = (HomeActivity) getActivity();
        if (ha == null) return result;
        PveClient client = new PveClient(ha.client);

        try {
            JSONArray ct_list = client.getNodes().get(getNode()).getLxc().vmlist().getResponse().getJSONArray("data");
            for (int i = 0; i < ct_list.length(); i++) {
                try {
                    JSONObject obj = ct_list.getJSONObject(i);
                    String name = obj.optString("name", "CT " + obj.optString("vmid", ""));
                    String ID = obj.getString("vmid");
                    String status = obj.getString("status");
                    int cpus = obj.optInt("cpus", 0);
                    double cpuLoad = obj.optDouble("cpu", 0) * 100;
                    int uptime = obj.optInt("uptime", 0);
                    long maxMem = obj.optLong("maxmem", 0);
                    long currentMem = obj.optLong("mem", 0);
                    long maxDisk = obj.optLong("maxdisk", 0);
                    long netin = obj.optLong("netin", 0);
                    long netout = obj.optLong("netout", 0);
                    long diskread = obj.optLong("diskread", 0);
                    long diskwrite = obj.optLong("diskwrite", 0);
                    long maxSwap = obj.optLong("maxswap", 0);
                    long swap = obj.optLong("swap", 0);

                    result.add(new Container(ID, name, status, uptime, cpus,
                            maxMem, maxDisk, R.drawable.ic_baseline_view_module_24, currentMem, cpuLoad,
                            netin, netout, diskread, diskwrite, maxSwap, swap));
                } catch (JSONException e) {
                    e.printStackTrace();
                }
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        // Sort by vmid (numeric)
        result.sort((a, b) -> {
            try { return Integer.parseInt(a.ID) - Integer.parseInt(b.ID); }
            catch (NumberFormatException e) { return a.ID.compareTo(b.ID); }
        });

        return result;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        swipeRefreshCTs = view.findViewById(R.id.swipeRefreshCTs);
        swipeRefreshCTs.setOnRefreshListener(this);
        swipeRefreshCTs.setColorSchemeResources(R.color.primary);

        fetchAndDisplay();
        startAutoRefresh();
    }

    @Override
    public void onRefresh() {
        fetchAndDisplay();
    }

    private void startAutoRefresh() {
        autoRefreshEnabled = true;
        refreshHandler.postDelayed(autoRefreshRunnable, REFRESH_INTERVAL);
    }

    private void stopAutoRefresh() {
        autoRefreshEnabled = false;
        refreshHandler.removeCallbacks(autoRefreshRunnable);
    }

    private void fetchAndDisplay() {
        new Thread(() -> {
            List<Container> updated = fetchContainerList();
            if (getActivity() != null && !getActivity().isFinishing()) {
                getActivity().runOnUiThread(() -> {
                    containers = updated;
                    if (adapter != null) {
                        adapter.updateData(containers);
                    } else {
                        setupListView();
                    }
                    swipeRefreshCTs.setRefreshing(false);
                });
            }
        }).start();
    }

    private void setupListView() {
        if (getActivity() == null) return;
        adapter = new ContainerAdapter(getActivity(), containers);
        ListView lv = getView().findViewById(R.id.ContainersListView);
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((parent, v, position, id) -> {
            Intent intent = new Intent(getActivity().getApplicationContext(), ContainerDetailsActivity.class);
            intent.putExtra("vmid", containers.get(position).ID);
            intent.putExtra("node", getNode());
            final Bundle bundle = new Bundle();
            bundle.putBinder("object_value", new ObjectWrapperForBinder(((HomeActivity) getActivity()).client));
            intent.putExtras(bundle);
            startActivity(intent);
        });
    }

    @Override
    public void onStop() {
        stopAutoRefresh();
        super.onStop();
    }

    @Override
    public void onStart() {
        super.onStart();
        fetchAndDisplay();
        startAutoRefresh();
    }
}
