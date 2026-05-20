/**
 * 主界面，承载底部导航栏（首页、虚拟机、容器）三个 Fragment
 *
 * @author wei
 */
package com.xsoft.virtualmonitor;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import android.os.Bundle;
import android.view.MenuItem;

import com.xsoft.virtualmonitor.fragments.ContainersFragment;
import com.xsoft.virtualmonitor.fragments.HomeFragment;
import com.xsoft.virtualmonitor.fragments.VMSFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

import com.xsoft.pve.PveClient;

public class HomeActivity extends AppCompatActivity {

    public PveClient client;
    public String selectedNode = ""; // 当前选中的节点名

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        final PveClient objReceived = ((ObjectWrapperForBinder) getIntent().getExtras().getBinder("object_value")).getData();
        client = new PveClient(objReceived);

        // 异步获取节点列表，默认选第一个在线节点
        new Thread(() -> {
            java.util.List<String> names = client.getNodeNames();
            if (!names.isEmpty() && selectedNode.isEmpty()) {
                selectedNode = names.get(0);
            }
        }).start();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        bottomNav.setOnNavigationItemSelectedListener(navListener);
        getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container, new HomeFragment()).commit();
    }

    private final BottomNavigationView.OnNavigationItemSelectedListener navListener =
            new BottomNavigationView.OnNavigationItemSelectedListener() {
                @Override
                public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                    Fragment selectedFragment = null;

                    switch (item.getItemId()) {
                        case R.id.nav_home:
                            selectedFragment = new HomeFragment();
                            break;
                        case R.id.nav_vms:
                            selectedFragment = new VMSFragment();
                            break;
                        case R.id.nav_containers:
                            selectedFragment = new ContainersFragment();
                            break;
                    }
                    getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container, selectedFragment).commit();
                    return true;
                }
            };
}
