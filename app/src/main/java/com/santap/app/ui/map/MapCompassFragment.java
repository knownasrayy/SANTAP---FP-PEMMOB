package com.santap.app.ui.map;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.data.MapApiService;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.Place;
import com.santap.app.ui.detail.PlaceDetailActivity;

import org.json.JSONObject;
import org.osmdroid.api.IGeoPoint;
import org.osmdroid.events.DelayedMapListener;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.TilesOverlay;
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MapCompassFragment extends Fragment implements SensorEventListener {

    private MapView mapView;
    private SantapRepository repository;
    private FusedLocationProviderClient fusedLocationClient;
    private final ExecutorService networkExecutor = Executors.newFixedThreadPool(2);

    private TextInputEditText etMapSearch;
    private MaterialCardView cardRouteInfo;
    private TextView tvRouteTitle;
    private TextView tvRouteMetrics;
    private TextView tvMapStatusTip;

    private View compassDialContainer;
    private TextView tvMapCompassHeading;
    private TextView tvMapCompassMode;
    private boolean isCompassAutoRotate = true;
    private boolean hasCompassHardware = false;
    private RotationGestureOverlay rotationGestureOverlay;
    private float lastDragTouchAngle = 0f;
    private boolean isDraggingDial = false;

    private SensorManager sensorManager;
    private Sensor accelSensor;
    private Sensor magnetSensor;
    private final float[] accelReading = new float[3];
    private final float[] magnetReading = new float[3];
    private final float[] rotationMatrix = new float[9];
    private final float[] orientationAngles = new float[3];
    private boolean hasAccel = false;
    private boolean hasMagnet = false;
    private float smoothedAzimuth = 0f;
    private float lastAppliedSensorAzimuth = Float.NaN;
    private boolean hasSmoothedAzimuth = false;
    private long lastCompassUiMs = 0L;
    private long lastTouchCompassSyncMs = 0L;

    private Polyline activeRouteLine;
    private Place activeRouteTarget;
    private boolean hasLoadedInitialOverpass = false;

    private double maxRadiusMeters = 3000.0;
    private int selectedPriceTier = 0; // 0 = Semua
    private boolean isFingerDownOnMap = false;
    private boolean didTouchDragMap = false;
    private float panDownX = 0f;
    private float panDownY = 0f;
    private long suppressPanSyncUntilMs = 0L;
    private double lastPanWeatherLat = Double.NaN;
    private double lastPanWeatherLon = Double.NaN;
    private final Runnable panSyncRunnable = this::syncLocationFromMapCenter;

    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    fetchFusedLocation();
                } else {
                    fetchIpLocationFallback();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context appCtx = requireContext().getApplicationContext();
        org.osmdroid.config.Configuration.getInstance().load(
                appCtx,
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(appCtx));
        org.osmdroid.config.Configuration.getInstance().setUserAgentValue(appCtx.getPackageName());
        return inflater.inflate(R.layout.fragment_map_compass, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = SantapRepository.getInstance();
        repository.ensureAssetsSeedLoaded(requireContext());
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireContext());

        etMapSearch = view.findViewById(R.id.etMapSearch);
        MaterialButton btnMapSearch = view.findViewById(R.id.btnMapSearch);
        cardRouteInfo = view.findViewById(R.id.cardRouteInfo);
        tvRouteTitle = view.findViewById(R.id.tvRouteTitle);
        tvRouteMetrics = view.findViewById(R.id.tvRouteMetrics);
        tvMapStatusTip = view.findViewById(R.id.tvMapStatusTip);
        ImageButton btnCloseRoute = view.findViewById(R.id.btnCloseRoute);

        mapView = view.findViewById(R.id.mapView);
        setupMapTileSource();
        mapView.setMultiTouchControls(true);
        rotationGestureOverlay = new RotationGestureOverlay(mapView);
        rotationGestureOverlay.setEnabled(true);
        mapView.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                isFingerDownOnMap = true;
                didTouchDragMap = false;
                panDownX = event.getX();
                panDownY = event.getY();
                mapView.removeCallbacks(panSyncRunnable);
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (event.getPointerCount() == 1
                        && Math.hypot(event.getX() - panDownX, event.getY() - panDownY) > 12f) {
                    didTouchDragMap = true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isFingerDownOnMap = false;
                if (didTouchDragMap && SystemClock.uptimeMillis() >= suppressPanSyncUntilMs) {
                    mapView.removeCallbacks(panSyncRunnable);
                    mapView.postDelayed(panSyncRunnable, 220L);
                }
            }
            if (event.getPointerCount() >= 2) {
                // Disable sensor lock while user rotates with 2-finger gesture
                if (isCompassAutoRotate) {
                    isCompassAutoRotate = false;
                    if (tvMapCompassMode != null) tvMapCompassMode.setText("Manual");
                }
            }
            long now = SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_UP || (now - lastTouchCompassSyncMs) >= 60L) {
                lastTouchCompassSyncMs = now;
                syncCompassWithMapOrientation();
            }
            return false;
        });
        mapView.addMapListener(new DelayedMapListener(new MapListener() {
            @Override
            public boolean onScroll(ScrollEvent event) {
                if (mapView != null && didTouchDragMap && !isFingerDownOnMap
                        && SystemClock.uptimeMillis() >= suppressPanSyncUntilMs) {
                    mapView.removeCallbacks(panSyncRunnable);
                    mapView.postDelayed(panSyncRunnable, 150L);
                }
                return false;
            }

            @Override
            public boolean onZoom(ZoomEvent event) {
                return false;
            }
        }, 200));
        mapView.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT);
        suppressPanSync(900L);
        mapView.getController().setZoom(15.5);
        mapView.getController().setCenter(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));

        ChipGroup cgRadius = view.findViewById(R.id.cgRadius);
        ChipGroup cgPrice = view.findViewById(R.id.cgPrice);
        FloatingActionButton fabRecenter = view.findViewById(R.id.fabRecenter);
        MaterialButton btnCampusPreset = view.findViewById(R.id.btnCampusPreset);
        MaterialButton btnLoadNearbyPois = view.findViewById(R.id.btnLoadNearbyPois);
        MaterialButton btnZoomIn = view.findViewById(R.id.btnZoomIn);
        MaterialButton btnZoomOut = view.findViewById(R.id.btnZoomOut);

        btnZoomIn.setOnClickListener(v -> zoomInMap());
        btnZoomOut.setOnClickListener(v -> zoomOutMap());

        MaterialCardView cardMapCompass = view.findViewById(R.id.cardMapCompass);
        compassDialContainer = view.findViewById(R.id.compassDialContainer);
        tvMapCompassHeading = view.findViewById(R.id.tvMapCompassHeading);
        tvMapCompassMode = view.findViewById(R.id.tvMapCompassMode);
        MaterialButton btnRotateLeft = view.findViewById(R.id.btnRotateLeft);
        MaterialButton btnRotateRight = view.findViewById(R.id.btnRotateRight);

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }
        hasCompassHardware = (accelSensor != null && magnetSensor != null);
        tvMapCompassMode.setText(hasCompassHardware ? "Sensor: ON" : "Manual");
        if (!hasCompassHardware) {
            isCompassAutoRotate = false;
        }

        // Putar kompas/peta 360° dengan menggeser lingkaran kompas menggunakan mouse/jari
        compassDialContainer.setOnTouchListener((v, ev) -> {
            float cx = v.getWidth() / 2f;
            float cy = v.getHeight() / 2f;
            float angle = (float) Math.toDegrees(Math.atan2(ev.getY() - cy, ev.getX() - cx));
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastDragTouchAngle = angle;
                    isDraggingDial = false;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float delta = angle - lastDragTouchAngle;
                    if (delta > 180f) delta -= 360f;
                    if (delta < -180f) delta += 360f;
                    if (Math.abs(delta) > 1.0f) {
                        isDraggingDial = true;
                        isCompassAutoRotate = false;
                        tvMapCompassMode.setText("Manual");
                        rotateMapByDegrees(delta);
                        lastDragTouchAngle = angle;
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!isDraggingDial) {
                        // Ketuk singkat lingkaran kompas -> Reset Utara (0°)
                        setExactMapHeading(0f);
                    }
                    return true;
            }
            return false;
        });

        btnRotateLeft.setOnClickListener(v -> {
            isCompassAutoRotate = false;
            tvMapCompassMode.setText("Manual");
            rotateMapByDegrees(15f);
        });

        btnRotateRight.setOnClickListener(v -> {
            isCompassAutoRotate = false;
            tvMapCompassMode.setText("Manual");
            rotateMapByDegrees(-15f);
        });

        tvMapCompassMode.setOnClickListener(v -> {
            if (!hasCompassHardware) {
                setExactMapHeading(0f);
                return;
            }
            isCompassAutoRotate = !isCompassAutoRotate;
            lastAppliedSensorAzimuth = Float.NaN;
            if (isCompassAutoRotate) {
                tvMapCompassMode.setText("Sensor: ON");
                if (mapView != null) {
                    mapView.setMapOrientation(-smoothedAzimuth);
                    syncCompassWithMapOrientation();
                }
            } else {
                tvMapCompassMode.setText("Manual");
            }
        });

        btnMapSearch.setOnClickListener(v -> performSearch());
        etMapSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch();
                return true;
            }
            return false;
        });

        btnCloseRoute.setOnClickListener(v -> clearActiveRoute());

        cgRadius.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip500m)) maxRadiusMeters = 500.0;
            else if (checkedIds.contains(R.id.chip1km)) maxRadiusMeters = 1000.0;
            else maxRadiusMeters = 3000.0;
            renderMarkers();
        });

        cgPrice.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipPrice1)) selectedPriceTier = 1;
            else if (checkedIds.contains(R.id.chipPrice2)) selectedPriceTier = 2;
            else if (checkedIds.contains(R.id.chipPrice3)) selectedPriceTier = 3;
            else selectedPriceTier = 0;
            renderMarkers();
        });

        fabRecenter.setOnClickListener(v -> recenterToMyLocation());

        btnCampusPreset.setOnClickListener(v -> {
            applyNewUserLocation(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, "Mode Kampus ITS");
            loadNearbyOverpassPois(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, false);
        });

        btnLoadNearbyPois.setOnClickListener(v -> {
            GeoPoint center = (GeoPoint) mapView.getMapCenter();
            loadNearbyOverpassPois(center.getLatitude(), center.getLongitude(), true);
        });

        renderMarkers();
        syncCompassWithMapOrientation();
        if (!repository.isManualLocationOverride()) {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) {
                fetchFusedLocation();
            } else {
                fetchIpLocationFallback();
            }
        }
    }

    /**
     * Uses OpenStreetMap MAPNIK (100% free, zero API key) + built-in dark invert filter in Night Mode.
     */
    private void setupMapTileSource() {
        mapView.setTileSource(TileSourceFactory.MAPNIK);
        int nightModeFlags = requireContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        if (nightModeFlags == Configuration.UI_MODE_NIGHT_YES) {
            mapView.getOverlayManager().getTilesOverlay().setColorFilter(TilesOverlay.INVERT_COLORS);
        } else {
            mapView.getOverlayManager().getTilesOverlay().setColorFilter(null);
        }
    }

    private void recenterToMyLocation() {
        if (repository != null) {
            repository.setManualLocationOverride(false);
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fetchFusedLocation();
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    private void fetchFusedLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            fetchIpLocationFallback();
            return;
        }
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(location -> {
                    if (!isAdded()) return;
                    if (location != null && !isEmulatorUsDefault(location.getLatitude(), location.getLongitude())) {
                        float acc = location.hasAccuracy() ? location.getAccuracy() : -1f;
                        applyNewUserLocation(location.getLatitude(), location.getLongitude(), acc, "Fused GPS");
                        if (!hasLoadedInitialOverpass) {
                            hasLoadedInitialOverpass = true;
                            loadNearbyOverpassPois(location.getLatitude(), location.getLongitude(), false);
                        }
                    } else {
                        fetchLastKnownOrIpFallback();
                    }
                })
                .addOnFailureListener(e -> fetchLastKnownOrIpFallback());
    }

    private void fetchLastKnownOrIpFallback() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            fetchIpLocationFallback();
            return;
        }
        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            if (!isAdded()) return;
            if (location != null && !isEmulatorUsDefault(location.getLatitude(), location.getLongitude())) {
                float acc = location.hasAccuracy() ? location.getAccuracy() : -1f;
                applyNewUserLocation(location.getLatitude(), location.getLongitude(), acc, "Fused GPS");
                if (!hasLoadedInitialOverpass) {
                    hasLoadedInitialOverpass = true;
                    loadNearbyOverpassPois(location.getLatitude(), location.getLongitude(), false);
                }
            } else {
                fetchIpLocationFallback();
            }
        }).addOnFailureListener(e -> fetchIpLocationFallback());
    }

    private boolean isEmulatorUsDefault(double lat, double lon) {
        return lat > 15.0 && lon < -50.0;
    }

    private void fetchIpLocationFallback() {
        if (networkExecutor.isShutdown()) return;
        networkExecutor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://ipwho.is/");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "SANTAP-Android-App/1.0");
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                    }
                    JSONObject json = new JSONObject(sb.toString());
                    if (json.optBoolean("success", false)) {
                        double lat = json.getDouble("latitude");
                        double lon = json.getDouble("longitude");
                        String city = json.optString("city", "Lokasi Saat Ini");
                        Activity act = getActivity();
                        if (act != null) {
                            act.runOnUiThread(() -> {
                                if (!isAdded() || getContext() == null || mapView == null) return;
                                applyNewUserLocation(lat, lon, "Lokasi Jaringan (" + city + ")");
                                if (!hasLoadedInitialOverpass) {
                                    hasLoadedInitialOverpass = true;
                                    loadNearbyOverpassPois(lat, lon, false);
                                }
                            });
                        }
                        return;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
            Activity act = getActivity();
            if (act != null) {
                act.runOnUiThread(() -> {
                    if (!isAdded() || getContext() == null || mapView == null) return;
                    applyNewUserLocation(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, "Surabaya");
                    if (!hasLoadedInitialOverpass) {
                        hasLoadedInitialOverpass = true;
                        loadNearbyOverpassPois(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, false);
                    }
                });
            }
        });
    }

    private void loadNearbyOverpassPois(double lat, double lon, boolean showToast) {
        if (networkExecutor.isShutdown()) return;
        if (showToast && isAdded() && getContext() != null) {
            Toast.makeText(getContext(), "Memuat kuliner & tempat nyata dari Overpass API...", Toast.LENGTH_SHORT).show();
        }
        networkExecutor.execute(() -> {
            List<Place> fetched = MapApiService.fetchNearbyOverpassPois(lat, lon, 1500, 1000);
            int added = repository.mergeOverpassPlaces(fetched);
            Activity act = getActivity();
            if (act != null) {
                act.runOnUiThread(() -> {
                    if (!isAdded() || getContext() == null || mapView == null) return;
                    renderMarkers();
                    if (showToast) {
                        String msg = added > 0
                                ? "Berhasil memuat " + added + " tempat baru dari OpenStreetMap!"
                                : "Semua tempat sekitar sudah termuat di peta.";
                        Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void performSearch() {
        if (networkExecutor.isShutdown() || !isAdded() || getContext() == null) return;
        String query = etMapSearch.getText() != null ? etMapSearch.getText().toString().trim() : "";
        if (TextUtils.isEmpty(query)) {
            Toast.makeText(getContext(), "Ketik nama tempat yang ingin dicari", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(getContext(), "Mencari \"" + query + "\"...", Toast.LENGTH_SHORT).show();
        networkExecutor.execute(() -> {
            List<MapApiService.SearchResult> results = MapApiService.searchPlacesPhoton(
                    query, repository.getCurrentLat(), repository.getCurrentLon());
            Activity act = getActivity();
            if (act == null) return;
            act.runOnUiThread(() -> {
                if (!isAdded() || getContext() == null || mapView == null || act.isFinishing()) return;
                if (results.isEmpty()) {
                    Toast.makeText(getContext(), "Lokasi tidak ditemukan. Coba kata kunci lain.", Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] labels = new String[results.size()];
                for (int i = 0; i < results.size(); i++) {
                    labels[i] = results.get(i).name + "\n" + results.get(i).subtitle;
                }
                new AlertDialog.Builder(getContext())
                        .setTitle("Hasil Pencarian: " + query)
                        .setItems(labels, (dialog, which) -> {
                            if (!isAdded() || mapView == null) return;
                            MapApiService.SearchResult chosen = results.get(which);
                            GeoPoint target = new GeoPoint(chosen.lat, chosen.lon);
                            suppressPanSync(900L);
                            mapView.getController().setZoom(16.5);
                            mapView.getController().animateTo(target);
                            showAddPinDialog(target, chosen.name, chosen.subtitle);
                        })
                        .setNegativeButton("Tutup", null)
                        .show();
            });
        });
    }

    private void drawOsrmRouteTo(Place destination) {
        if (destination == null || !isAdded() || getContext() == null || networkExecutor.isShutdown()) return;
        activeRouteTarget = destination;
        Toast.makeText(getContext(), "Menghitung rute jalan ke " + destination.getName() + "...", Toast.LENGTH_SHORT).show();

        networkExecutor.execute(() -> {
            MapApiService.RouteResult route = MapApiService.fetchOsrmRoute(
                    repository.getCurrentLat(), repository.getCurrentLon(),
                    destination.getLatitude(), destination.getLongitude());
            Activity act = getActivity();
            if (act == null) return;
            act.runOnUiThread(() -> {
                if (!isAdded() || getContext() == null || mapView == null) return;
                if (route == null || route.points.isEmpty()) {
                    Toast.makeText(getContext(), "Gagal memuat rute OSRM (cek koneksi internet).", Toast.LENGTH_SHORT).show();
                    return;
                }
                activeRouteLine = new Polyline();
                activeRouteLine.setPoints(route.points);
                activeRouteLine.getOutlinePaint().setColor(ContextCompat.getColor(getContext(), R.color.santap_primary));
                activeRouteLine.getOutlinePaint().setStrokeWidth(11f);

                String distText = route.distanceMeters < 1000
                        ? Math.round(route.distanceMeters) + " m"
                        : String.format(Locale.getDefault(), "%.1f km", route.distanceMeters / 1000.0);
                int mins = Math.max(1, (int) Math.round(route.durationSeconds / 60.0));

                cardRouteInfo.setVisibility(View.VISIBLE);
                tvRouteTitle.setText("Rute ke " + destination.getName());
                tvRouteMetrics.setText(distText + " • ±" + mins + " menit (OSRM Road Routing)");

                renderMarkers();
                suppressPanSync(900L);
                mapView.getController().setZoom(15.5);
                mapView.getController().animateTo(new GeoPoint(destination.getLatitude(), destination.getLongitude()));
            });
        });
    }

    private void clearActiveRoute() {
        activeRouteLine = null;
        activeRouteTarget = null;
        if (cardRouteInfo != null) {
            cardRouteInfo.setVisibility(View.GONE);
        }
        renderMarkers();
    }

    private void applyNewUserLocation(double lat, double lon, String sourceLabel) {
        applyNewUserLocation(lat, lon, -1f, sourceLabel);
    }

    private void applyNewUserLocation(double lat, double lon, float accuracyMeters, String sourceLabel) {
        if (!isAdded() || getContext() == null || mapView == null) return;
        repository.updateLocation(lat, lon, accuracyMeters, sourceLabel);
        repository.refreshWeatherAsync(getContext(), true);
        GeoPoint point = new GeoPoint(lat, lon);
        suppressPanSync(900L);
        mapView.getController().setZoom(16.0);
        mapView.getController().animateTo(point);
        renderMarkers();
        Toast.makeText(getContext(),
                String.format(Locale.US, "%s: %.4f, %.4f", sourceLabel, lat, lon),
                Toast.LENGTH_SHORT).show();
    }

    private void suppressPanSync(long durationMs) {
        didTouchDragMap = false;
        suppressPanSyncUntilMs = SystemClock.uptimeMillis() + durationMs;
        if (mapView != null) {
            mapView.removeCallbacks(panSyncRunnable);
        }
    }

    private void syncLocationFromMapCenter() {
        if (!isAdded() || getContext() == null || mapView == null || repository == null) {
            return;
        }
        if (!didTouchDragMap || isFingerDownOnMap || SystemClock.uptimeMillis() < suppressPanSyncUntilMs) {
            return;
        }
        didTouchDragMap = false;
        IGeoPoint center = mapView.getMapCenter();
        if (center == null) {
            return;
        }
        double newLat = center.getLatitude();
        double newLon = center.getLongitude();
        double movedMeters = SantapRepository.haversineMeters(
                repository.getCurrentLat(), repository.getCurrentLon(), newLat, newLon);
        if (movedMeters < 20.0) {
            return;
        }
        repository.updateLocation(newLat, newLon, -1f, "Geser Peta");
        if (Double.isNaN(lastPanWeatherLat)
                || SantapRepository.haversineMeters(lastPanWeatherLat, lastPanWeatherLon, newLat, newLon) >= 300.0) {
            lastPanWeatherLat = newLat;
            lastPanWeatherLon = newLon;
            repository.refreshWeatherAsync(getContext(), true);
        }
        renderMarkers();
    }

    private void updateMapLocationTip() {
        if (tvMapStatusTip == null || repository == null) {
            return;
        }
        String src = repository.getCurrentLocationSource();
        tvMapStatusTip.setText(String.format(Locale.US,
                "📍 %.4f, %.4f (%s) • Geser peta update GPS, tahan untuk pin.",
                repository.getCurrentLat(), repository.getCurrentLon(), src));
    }

    private void renderMarkers() {
        if (mapView == null || !isAdded() || getContext() == null) return;
        mapView.getOverlays().clear();

        if (rotationGestureOverlay == null) {
            rotationGestureOverlay = new RotationGestureOverlay(mapView);
            rotationGestureOverlay.setEnabled(true);
        }
        mapView.getOverlays().add(rotationGestureOverlay);

        MapEventsOverlay tapOverlay = new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                // Jangan ganggu aksi geser/ketuk peta; tekan lama untuk menandai pin (BUG-SANTAP-011)
                return false;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                showAddPinDialog(p, "", "");
                return true;
            }
        });
        mapView.getOverlays().add(tapOverlay);

        if (activeRouteLine != null) {
            mapView.getOverlays().add(activeRouteLine);
        }

        Marker userMarker = new Marker(mapView);
        userMarker.setPosition(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));
        userMarker.setTitle("Posisi Saya");
        userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        userMarker.setIcon(createColoredPin(ContextCompat.getColor(getContext(), R.color.santap_primary)));
        mapView.getOverlays().add(userMarker);

        for (Place place : repository.getPlacesSnapshot()) {
            boolean isUserPinned = place.getId() >= 100 && place.getId() < 1000;
            boolean isRouteTarget = activeRouteTarget != null && activeRouteTarget.getId() == place.getId();
            if (!isUserPinned && !isRouteTarget && place.getDistanceMeters() > maxRadiusMeters) continue;
            if (!isUserPinned && !isRouteTarget && selectedPriceTier != 0 && place.getPriceTier() != selectedPriceTier) continue;

            Marker marker = new Marker(mapView);
            marker.setPosition(new GeoPoint(place.getLatitude(), place.getLongitude()));
            marker.setTitle(place.getName() + " (" + place.getAiScore() + "%)");
            marker.setSnippet(place.getCategory() + " • " + place.getFormattedDistance());
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

            int pinColor;
            if (isUserPinned || isRouteTarget) {
                pinColor = ContextCompat.getColor(requireContext(), R.color.santap_primary);
            } else if (place.getAiScore() >= 75) {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_high);
            } else if (place.getAiScore() >= 50) {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_medium);
            } else {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_low);
            }
            marker.setIcon(createColoredPin(pinColor));
            marker.setOnMarkerClickListener((m, mv) -> {
                Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
                intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, place.getId());
                startActivity(intent);
                return true;
            });
            mapView.getOverlays().add(marker);
        }
        mapView.invalidate();
        updateMapLocationTip();
    }

    private void showAddPinDialog(GeoPoint point, String prefillName, String prefillAddress) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_map_pin, null);
        TextView tvPinCoords = dialogView.findViewById(R.id.tvPinCoords);
        TextInputEditText etPinName = dialogView.findViewById(R.id.etPinName);
        TextInputEditText etPinAddress = dialogView.findViewById(R.id.etPinAddress);
        ChipGroup cgPinCategory = dialogView.findViewById(R.id.cgPinCategory);
        MaterialCheckBox cbSaveToFavorite = dialogView.findViewById(R.id.cbSaveToFavorite);
        MaterialButton btnSetAsMyLocation = dialogView.findViewById(R.id.btnSetAsMyLocation);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelPin);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSavePin);

        if (!TextUtils.isEmpty(prefillName)) etPinName.setText(prefillName);
        if (!TextUtils.isEmpty(prefillAddress)) etPinAddress.setText(prefillAddress);

        tvPinCoords.setText(String.format(Locale.US, "Koordinat: %.5f, %.5f",
                point.getLatitude(), point.getLongitude()));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        btnSetAsMyLocation.setOnClickListener(v -> {
            dialog.dismiss();
            applyNewUserLocation(point.getLatitude(), point.getLongitude(), "Lokasi Saya (Manual)");
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String name = etPinName.getText() != null ? etPinName.getText().toString().trim() : "";
            if (TextUtils.isEmpty(name)) {
                Toast.makeText(requireContext(), "Nama tempat wajib diisi", Toast.LENGTH_SHORT).show();
                return;
            }
            String address = etPinAddress.getText() != null ? etPinAddress.getText().toString().trim() : "";
            String category = "Tempat Umum";
            int checkedId = cgPinCategory.getCheckedChipId();
            if (checkedId != View.NO_ID) {
                Chip checkedChip = dialogView.findViewById(checkedId);
                if (checkedChip != null) category = checkedChip.getText().toString();
            }

            boolean saveFav = cbSaveToFavorite.isChecked();
            Place saved = repository.addCustomPlace(name, category, point.getLatitude(), point.getLongitude(), address, saveFav);
            renderMarkers();
            dialog.dismiss();

            Toast.makeText(requireContext(),
                    saveFav ? "\"" + name + "\" ditandai & masuk ke Tab Favorit!" : "\"" + name + "\" ditandai di peta.",
                    Toast.LENGTH_SHORT).show();
            drawOsrmRouteTo(saved);
        });

        dialog.show();
    }

    private GradientDrawable createColoredPin(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        drawable.setStroke(4, Color.WHITE);
        drawable.setSize(36, 36);
        return drawable;
    }

    public boolean rotateMapByDegrees(float deltaMapOrientation) {
        if (mapView == null) return false;
        isCompassAutoRotate = false;
        if (tvMapCompassMode != null) tvMapCompassMode.setText("Manual");
        float next = (mapView.getMapOrientation() + deltaMapOrientation) % 360f;
        mapView.setMapOrientation(next);
        syncCompassWithMapOrientation();
        mapView.invalidate();
        return true;
    }

    private void setExactMapHeading(float headingDeg) {
        if (mapView == null) return;
        isCompassAutoRotate = false;
        if (tvMapCompassMode != null) tvMapCompassMode.setText("Utara 0°");
        mapView.setMapOrientation(-headingDeg);
        syncCompassWithMapOrientation();
        mapView.invalidate();
        updateMapLocationTip();
    }

    private void syncCompassWithMapOrientation() {
        if (mapView == null) return;
        float mapOrient = mapView.getMapOrientation();
        float heading = ((-mapOrient) % 360f + 360f) % 360f;
        if (compassDialContainer != null) {
            compassDialContainer.setRotation(mapOrient);
        }
        if (tvMapCompassHeading != null) {
            tvMapCompassHeading.setText(String.format(Locale.getDefault(),
                    "%.0f° • %s", heading, get8PointDirection(heading)));
        }
    }

    public boolean zoomInMap() {
        if (mapView == null) return false;
        suppressPanSync(450L);
        mapView.getController().zoomIn();
        return true;
    }

    public boolean zoomOutMap() {
        if (mapView == null) return false;
        suppressPanSync(450L);
        mapView.getController().zoomOut();
        return true;
    }

    public boolean isSearchFocused() {
        return etMapSearch != null && etMapSearch.hasFocus();
    }

    public boolean handleMouseWheelZoom(float vScroll) {
        if (vScroll > 0) {
            return zoomInMap();
        } else if (vScroll < 0) {
            return zoomOutMap();
        }
        return false;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
        if (sensorManager != null && hasCompassHardware) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI);
        }

        Place pendingRoute = repository.getPendingRoutePlace();
        if (pendingRoute != null) {
            repository.setPendingRoutePlace(null);
            drawOsrmRouteTo(pendingRoute);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (mapView != null) {
            mapView.removeCallbacks(panSyncRunnable);
            mapView.onPause();
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, accelReading, 0, 3);
            hasAccel = true;
        } else if (type == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, magnetReading, 0, 3);
            hasMagnet = true;
        }

        if (!hasAccel || !hasMagnet) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastCompassUiMs < 60L) return;

        if (SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading)) {
            lastCompassUiMs = now;
            SensorManager.getOrientation(rotationMatrix, orientationAngles);
            float rawAzimuth = ((float) Math.toDegrees(orientationAngles[0]) + 360f) % 360f;
            if (!hasSmoothedAzimuth) {
                smoothedAzimuth = rawAzimuth;
                hasSmoothedAzimuth = true;
            } else {
                float delta = ((rawAzimuth - smoothedAzimuth + 540f) % 360f) - 180f;
                smoothedAzimuth = (smoothedAzimuth + 0.18f * delta + 360f) % 360f;
            }

            if (isCompassAutoRotate && mapView != null) {
                // Hanya putar peta jika sensor benar-benar berubah (> 1.0°), agar di emulator tidak mengunci rotasi manual
                if (Float.isNaN(lastAppliedSensorAzimuth)
                        || Math.abs(((smoothedAzimuth - lastAppliedSensorAzimuth + 540f) % 360f) - 180f) > 1.0f) {
                    lastAppliedSensorAzimuth = smoothedAzimuth;
                    mapView.setMapOrientation(-smoothedAzimuth);
                    syncCompassWithMapOrientation();
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op
    }

    private String get8PointDirection(float deg) {
        if (deg >= 337.5f || deg < 22.5f) return "Utara";
        if (deg < 67.5f) return "Timur Laut";
        if (deg < 112.5f) return "Timur";
        if (deg < 157.5f) return "Tenggara";
        if (deg < 202.5f) return "Selatan";
        if (deg < 247.5f) return "Barat Daya";
        if (deg < 292.5f) return "Barat";
        return "Barat Laut";
    }

    @Override
    public void onDestroyView() {
        rotationGestureOverlay = null;
        if (mapView != null) {
            mapView.removeCallbacks(panSyncRunnable);
            mapView.onDetach();
            mapView = null;
        }
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        networkExecutor.shutdownNow();
        super.onDestroy();
    }
}
