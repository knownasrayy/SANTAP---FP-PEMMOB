package com.santap.app.ui.main;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.ui.favorite.FavoriteHistoryFragment;
import com.santap.app.ui.map.MapCompassFragment;
import com.santap.app.ui.mood.MoodAnalysisFragment;
import com.santap.app.ui.profile.ProfileSettingsFragment;
import com.santap.app.ui.sensor.SensorDashboardFragment;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        SantapRepository.getInstance().ensureAssetsSeedLoaded(this);

        bottomNavigation = findViewById(R.id.bottomNavigation);
        bottomNavigation.setOnItemSelectedListener(item -> {
            Fragment selected;
            int id = item.getItemId();
            if (id == R.id.nav_ai) {
                selected = new MoodAnalysisFragment();
            } else if (id == R.id.nav_map) {
                selected = new MapCompassFragment();
            } else if (id == R.id.nav_sensor) {
                selected = new SensorDashboardFragment();
            } else if (id == R.id.nav_favorite) {
                selected = new FavoriteHistoryFragment();
            } else {
                selected = new ProfileSettingsFragment();
            }
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, selected)
                    .commit();
            return true;
        });

        if (savedInstanceState == null) {
            bottomNavigation.setSelectedItemId(R.id.nav_ai);
        }
    }

    public void switchToTab(int menuItemId) {
        if (bottomNavigation != null) {
            bottomNavigation.setSelectedItemId(menuItemId);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (SantapRepository.getInstance().getPendingRoutePlace() != null && bottomNavigation != null) {
            if (bottomNavigation.getSelectedItemId() != R.id.nav_map) {
                bottomNavigation.setSelectedItemId(R.id.nav_map);
            }
        }
    }
}
