package com.santap.app.ui.main;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.ui.favorite.FavoriteHistoryFragment;
import com.santap.app.ui.map.MapCompassFragment;
import com.santap.app.ui.mood.MoodAnalysisFragment;
import com.santap.app.ui.profile.ProfileSettingsFragment;
import com.santap.app.ui.sensor.SensorDashboardFragment;

public class MainActivity extends AppCompatActivity {

    private static final long GPS_MIN_TIME_MS = 10_000L;
    private static final long GPS_FASTEST_TIME_MS = 5_000L;
    private static final float GPS_MIN_DISTANCE_M = 15f;
    private static final double WEATHER_REFRESH_DISTANCE_M = 500.0;

    private BottomNavigationView bottomNavigation;
    private SantapRepository repository;
    private LocationManager locationManager;
    private FusedLocationProviderClient fusedLocationClient;
    private SensorManager sensorManager;
    private Sensor lightSensor;
    private boolean isLocationListenerActive = false;
    private boolean isFusedCallbackActive = false;
    private double lastWeatherLat = Double.NaN;
    private double lastWeatherLon = Double.NaN;

    private final LocationCallback fusedLocationCallback = new LocationCallback() {
        @Override
        public void onLocationResult(@NonNull LocationResult locationResult) {
            Location best = locationResult.getLastLocation();
            if (best != null) {
                applyGpsLocation(best, "Fused GPS");
            }
        }
    };

    private final SensorEventListener backgroundLightListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event.sensor.getType() == Sensor.TYPE_LIGHT && repository != null) {
                repository.applyAmbientLightReading(MainActivity.this, event.values[0]);
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
            // No-op
        }
    };

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasLocationPermission()) {
                    startAutoInitLocationUpdates();
                } else if (repository != null) {
                    repository.updateGpsAvailability(false, "Izin GPS Ditolak");
                }
            });

    private final LocationListener backgroundLocationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            applyGpsLocation(location, "GPS Real-Time");
        }

        @Override
        public void onProviderEnabled(@NonNull String provider) {
            if (repository != null) {
                repository.updateGpsAvailability(true, "GPS Aktif");
            }
        }

        @Override
        public void onProviderDisabled(@NonNull String provider) {
            if (repository != null && !isAnyLocationProviderEnabled()) {
                repository.updateGpsAvailability(false, "GPS Nonaktif");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        repository = SantapRepository.getInstance();
        repository.ensureWeatherCacheLoaded(this);
        repository.restoreThemePreference(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        SantapRepository.getInstance().ensureAssetsSeedLoaded(this);

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        }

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
        // Jangan hancurkan state fragment (prompt AI / posisi peta) saat tab aktif diketuk ulang (BUG-SANTAP-019)
        bottomNavigation.setOnItemReselectedListener(item -> { });

        if (getSupportFragmentManager().findFragmentById(R.id.fragmentContainer) == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, new MoodAnalysisFragment())
                    .commit();
        }
        if (savedInstanceState == null) {
            if (!hasLocationPermission()) {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        }
    }

    public void switchToTab(int menuItemId) {
        if (bottomNavigation != null) {
            bottomNavigation.setSelectedItemId(menuItemId);
        }
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (current instanceof MapCompassFragment) {
            MapCompassFragment mapFrag = (MapCompassFragment) current;
            if (ev.getAction() == MotionEvent.ACTION_SCROLL) {
                float vScroll = ev.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (vScroll == 0f) {
                    vScroll = ev.getAxisValue(MotionEvent.AXIS_SCROLL);
                }
                if (vScroll != 0f && mapFrag.handleMouseWheelZoom(vScroll)) {
                    return true;
                }
            }
        }
        return super.dispatchGenericMotionEvent(ev);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_DOWN
                && (ev.getButtonState() & MotionEvent.BUTTON_TERTIARY) != 0) {
            Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
            if (current instanceof MapCompassFragment) {
                ((MapCompassFragment) current).zoomInMap();
                return true;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
            if (current instanceof MapCompassFragment) {
                MapCompassFragment mapFrag = (MapCompassFragment) current;
                int code = event.getKeyCode();
                if (code == KeyEvent.KEYCODE_NUMPAD_ADD
                        || code == KeyEvent.KEYCODE_ZOOM_IN
                        || code == KeyEvent.KEYCODE_PAGE_UP
                        || (!mapFrag.isSearchFocused() && (code == KeyEvent.KEYCODE_PLUS || code == KeyEvent.KEYCODE_EQUALS))) {
                    return mapFrag.zoomInMap();
                } else if (code == KeyEvent.KEYCODE_NUMPAD_SUBTRACT
                        || code == KeyEvent.KEYCODE_ZOOM_OUT
                        || code == KeyEvent.KEYCODE_PAGE_DOWN
                        || (!mapFrag.isSearchFocused() && code == KeyEvent.KEYCODE_MINUS)) {
                    return mapFrag.zoomOutMap();
                } else if (!mapFrag.isSearchFocused() && code == KeyEvent.KEYCODE_Q) {
                    return mapFrag.rotateMapByDegrees(15f);
                } else if (!mapFrag.isSearchFocused() && code == KeyEvent.KEYCODE_E) {
                    return mapFrag.rotateMapByDegrees(-15f);
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository == null) {
            repository = SantapRepository.getInstance();
        }
        repository.refreshWeatherAsync(this, false);
        startAutoInitLocationUpdates();
        if (sensorManager != null && lightSensor != null) {
            sensorManager.registerListener(backgroundLightListener, lightSensor, SensorManager.SENSOR_DELAY_UI);
        }

        if (repository.getPendingRoutePlace() != null && bottomNavigation != null) {
            if (bottomNavigation.getSelectedItemId() != R.id.nav_map) {
                bottomNavigation.setSelectedItemId(R.id.nav_map);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopAutoInitLocationUpdates();
        if (sensorManager != null) {
            sensorManager.unregisterListener(backgroundLightListener);
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isAnyLocationProviderEnabled() {
        if (locationManager == null) {
            return false;
        }
        boolean gps = false;
        boolean net = false;
        try {
            gps = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception ignored) {
        }
        try {
            net = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception ignored) {
        }
        return gps || net;
    }

    @SuppressLint("MissingPermission")
    private void startAutoInitLocationUpdates() {
        if (!hasLocationPermission() || locationManager == null) {
            if (repository != null) {
                repository.updateGpsAvailability(false, "Izin GPS Ditolak");
            }
            return;
        }
        boolean gpsEnabled = false;
        boolean networkEnabled = false;
        try {
            gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception ignored) {
        }
        try {
            networkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception ignored) {
        }

        if (!gpsEnabled && !networkEnabled) {
            repository.updateGpsAvailability(false, "GPS Nonaktif");
            return;
        }

        if (!repository.isManualLocationOverride()) {
            if (fusedLocationClient != null) {
                CurrentLocationRequest currentReq = new CurrentLocationRequest.Builder()
                        .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                        .setMaxUpdateAgeMillis(15_000L)
                        .setDurationMillis(8_000L)
                        .build();
                fusedLocationClient.getCurrentLocation(currentReq, null)
                        .addOnSuccessListener(location -> {
                            if (location != null) {
                                applyGpsLocation(location, "Fused GPS");
                            }
                        });
                fusedLocationClient.getLastLocation()
                        .addOnSuccessListener(location -> {
                            if (location != null) {
                                applyGpsLocation(location, "Lokasi Terakhir");
                            }
                        });
            }
            Location lastKnown = getBestLastKnownLocation(gpsEnabled, networkEnabled);
            if (lastKnown != null) {
                applyGpsLocation(lastKnown, "Lokasi Terakhir");
            }
        }

        final boolean finalGpsEnabled = gpsEnabled;
        final boolean finalNetworkEnabled = networkEnabled;
        if (fusedLocationClient != null && !isFusedCallbackActive) {
            LocationRequest fusedReq = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, GPS_MIN_TIME_MS)
                    .setMinUpdateIntervalMillis(GPS_FASTEST_TIME_MS)
                    .setMinUpdateDistanceMeters(GPS_MIN_DISTANCE_M)
                    .setWaitForAccurateLocation(true)
                    .build();
            fusedLocationClient.requestLocationUpdates(fusedReq, fusedLocationCallback, Looper.getMainLooper())
                    .addOnSuccessListener(unused -> isFusedCallbackActive = true)
                    .addOnFailureListener(e -> startLegacyLocationUpdates(finalGpsEnabled, finalNetworkEnabled));
        } else if (fusedLocationClient == null) {
            startLegacyLocationUpdates(finalGpsEnabled, finalNetworkEnabled);
        }
    }

    @SuppressLint("MissingPermission")
    private void startLegacyLocationUpdates(boolean gpsEnabled, boolean networkEnabled) {
        if (!isLocationListenerActive) {
            if (gpsEnabled) {
                try {
                    locationManager.requestLocationUpdates(
                            LocationManager.GPS_PROVIDER, GPS_MIN_TIME_MS, GPS_MIN_DISTANCE_M,
                            backgroundLocationListener);
                    isLocationListenerActive = true;
                } catch (Exception ignored) {
                }
            }
            if (networkEnabled) {
                try {
                    locationManager.requestLocationUpdates(
                            LocationManager.NETWORK_PROVIDER, GPS_MIN_TIME_MS, GPS_MIN_DISTANCE_M,
                            backgroundLocationListener);
                    isLocationListenerActive = true;
                } catch (Exception ignored) {
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private Location getBestLastKnownLocation(boolean gpsEnabled, boolean networkEnabled) {
        Location gpsLoc = null;
        Location netLoc = null;
        try {
            if (gpsEnabled) {
                gpsLoc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            }
            if (networkEnabled) {
                netLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
        } catch (SecurityException ignored) {
        }
        if (gpsLoc != null && netLoc != null) {
            return gpsLoc.getTime() >= netLoc.getTime() ? gpsLoc : netLoc;
        }
        return gpsLoc != null ? gpsLoc : netLoc;
    }

    private void stopAutoInitLocationUpdates() {
        if (fusedLocationClient != null && isFusedCallbackActive) {
            fusedLocationClient.removeLocationUpdates(fusedLocationCallback);
            isFusedCallbackActive = false;
        }
        if (locationManager != null && isLocationListenerActive) {
            locationManager.removeUpdates(backgroundLocationListener);
            isLocationListenerActive = false;
        }
    }

    private void applyGpsLocation(Location location, String sourceLabel) {
        if (location == null || repository == null || repository.isManualLocationOverride()) {
            return;
        }
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        float accuracy = location.hasAccuracy() ? location.getAccuracy() : -1f;
        long fixTimeMs = location.getTime() > 0L ? location.getTime() : System.currentTimeMillis();
        boolean updated = repository.updateGpsFixIfBetter(lat, lon, accuracy, fixTimeMs, sourceLabel);
        if (!updated) {
            return;
        }

        boolean movedFar = Double.isNaN(lastWeatherLat)
                || SantapRepository.haversineMeters(lastWeatherLat, lastWeatherLon, lat, lon) >= WEATHER_REFRESH_DISTANCE_M;
        if (movedFar) {
            lastWeatherLat = lat;
            lastWeatherLon = lon;
            repository.refreshWeatherAsync(this, true);
        }
    }
}
