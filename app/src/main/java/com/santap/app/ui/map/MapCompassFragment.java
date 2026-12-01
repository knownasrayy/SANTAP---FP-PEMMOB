package com.santap.app.ui.map;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.Place;
import com.santap.app.ui.detail.PlaceDetailActivity;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MapCompassFragment extends Fragment implements LocationListener {

    private MapView mapView;
    private SantapRepository repository;
    private LocationManager locationManager;
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();

    private double maxRadiusMeters = 3000.0;
    private int selectedPriceTier = 0; // 0 = Semua

    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    startLocationUpdates();
                } else {
                    Toast.makeText(requireContext(), "Izin GPS ditolak, memakai lokasi Kampus Surabaya.", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Configuration.getInstance().setUserAgentValue(requireContext().getPackageName());
        return inflater.inflate(R.layout.fragment_map_compass, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = SantapRepository.getInstance();
        locationManager = (LocationManager) requireContext().getSystemService(Context.LOCATION_SERVICE);

        mapView = view.findViewById(R.id.mapView);
        mapView.setTileSource(TileSourceFactory.MAPNIK);
        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(15.5);
        mapView.getController().setCenter(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));

        ChipGroup cgRadius = view.findViewById(R.id.cgRadius);
        ChipGroup cgPrice = view.findViewById(R.id.cgPrice);
        FloatingActionButton fabRecenter = view.findViewById(R.id.fabRecenter);
        MaterialButton btnCampusPreset = view.findViewById(R.id.btnCampusPreset);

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
            repository.updateLocation(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON);
            mapView.getController().animateTo(new GeoPoint(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON));
            renderMarkers();
            Toast.makeText(requireContext(), "Mode Kampus ITS Surabaya aktif", Toast.LENGTH_SHORT).show();
        });

        renderMarkers();
        recenterToMyLocation();
    }

    private void recenterToMyLocation() {
        checkAndStartLocation();
        Location bestLoc = getBestLastKnownLocation();
        if (bestLoc != null && !isEmulatorUsDefault(bestLoc.getLatitude(), bestLoc.getLongitude())) {
            applyNewUserLocation(bestLoc.getLatitude(), bestLoc.getLongitude(), "Lokasi GPS");
        } else {
            // Emulator GPS defaults to Mountain View (USA) or GPS unavailable: resolve real laptop/network location
            fetchIpLocationFallback();
        }
    }

    private Location getBestLastKnownLocation() {
        if (locationManager == null) return null;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try {
            Location gps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location net = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (gps != null && !isEmulatorUsDefault(gps.getLatitude(), gps.getLongitude())) return gps;
            if (net != null && !isEmulatorUsDefault(net.getLatitude(), net.getLongitude())) return net;
            return gps != null ? gps : net;
        } catch (SecurityException e) {
            return null;
        }
    }

    private boolean isEmulatorUsDefault(double lat, double lon) {
        // Android Emulator default GPS is Mountain View, California (~37.42, -122.08)
        return lat > 15.0 && lon < -50.0;
    }

    private void fetchIpLocationFallback() {
        networkExecutor.execute(() -> {
            try {
                URL url = new URL("http://ip-api.com/json/?fields=status,lat,lon,city");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(sb.toString());
                if ("success".equals(json.optString("status"))) {
                    double lat = json.getDouble("lat");
                    double lon = json.getDouble("lon");
                    String city = json.optString("city", "Lokasi Saat Ini");
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                                applyNewUserLocation(lat, lon, "Lokasi Jaringan (" + city + ")"));
                    }
                    return;
                }
            } catch (Exception ignored) {
            }
            if (isAdded()) {
                requireActivity().runOnUiThread(() ->
                        applyNewUserLocation(SantapRepository.DEFAULT_LAT, SantapRepository.DEFAULT_LON, "Surabaya"));
            }
        });
    }

    private void applyNewUserLocation(double lat, double lon, String sourceLabel) {
        if (!isAdded() || mapView == null) return;
        repository.updateLocation(lat, lon);
        GeoPoint point = new GeoPoint(lat, lon);
        mapView.getController().setZoom(16.0);
        mapView.getController().animateTo(point);
        renderMarkers();
        Toast.makeText(requireContext(),
                String.format(Locale.US, "%s: %.4f, %.4f", sourceLabel, lat, lon),
                Toast.LENGTH_SHORT).show();
    }

    private void renderMarkers() {
        if (mapView == null) return;
        mapView.getOverlays().clear();

        // Tap anywhere on the map (e.g., Masjid, warung, gedung) to pin & save to Favorit
        MapEventsOverlay tapOverlay = new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                showAddPinDialog(p);
                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                showAddPinDialog(p);
                return true;
            }
        });
        mapView.getOverlays().add(tapOverlay);

        // Marker Posisi Pengguna
        Marker userMarker = new Marker(mapView);
        userMarker.setPosition(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));
        userMarker.setTitle("Posisi Anda");
        userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        userMarker.setIcon(createColoredPin(ContextCompat.getColor(requireContext(), R.color.santap_primary)));
        mapView.getOverlays().add(userMarker);

        for (Place place : repository.getPlaces()) {
            boolean isUserPinned = place.getId() >= 100;
            if (!isUserPinned && place.getDistanceMeters() > maxRadiusMeters) continue;
            if (!isUserPinned && selectedPriceTier != 0 && place.getPriceTier() != selectedPriceTier) continue;

            Marker marker = new Marker(mapView);
            marker.setPosition(new GeoPoint(place.getLatitude(), place.getLongitude()));
            marker.setTitle(place.getName() + " (" + place.getAiScore() + "%)");
            marker.setSnippet(place.getCategory() + " • " + place.getFormattedDistance());
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

            int pinColor;
            if (isUserPinned) {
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
    }

    private void showAddPinDialog(GeoPoint point) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_map_pin, null);
        TextView tvPinCoords = dialogView.findViewById(R.id.tvPinCoords);
        TextInputEditText etPinName = dialogView.findViewById(R.id.etPinName);
        TextInputEditText etPinAddress = dialogView.findViewById(R.id.etPinAddress);
        ChipGroup cgPinCategory = dialogView.findViewById(R.id.cgPinCategory);
        MaterialCheckBox cbSaveToFavorite = dialogView.findViewById(R.id.cbSaveToFavorite);
        MaterialButton btnSetAsMyLocation = dialogView.findViewById(R.id.btnSetAsMyLocation);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelPin);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSavePin);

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
            repository.addCustomPlace(name, category, point.getLatitude(), point.getLongitude(), address, saveFav);
            renderMarkers();
            dialog.dismiss();

            Toast.makeText(requireContext(),
                    saveFav ? "\"" + name + "\" ditandai & masuk ke Tab Favorit!" : "\"" + name + "\" ditandai di peta.",
                    Toast.LENGTH_SHORT).show();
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

    private void checkAndStartLocation() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    private void startLocationUpdates() {
        if (locationManager == null) return;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 4000L, 10f, this);
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4000L, 10f, this);
            }
        } catch (SecurityException ignored) {
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mapView != null) mapView.onPause();
        if (locationManager != null) {
            locationManager.removeUpdates(this);
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        if (isEmulatorUsDefault(location.getLatitude(), location.getLongitude())) {
            return;
        }
        repository.updateLocation(location.getLatitude(), location.getLongitude());
        if (mapView != null) {
            mapView.getController().animateTo(new GeoPoint(location.getLatitude(), location.getLongitude()));
        }
        renderMarkers();
    }
}
