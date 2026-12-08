package com.santap.app.ui.map;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.santap.app.R;
import com.santap.app.data.MapApiService;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.AiInteractiveFeedback;
import com.santap.app.ui.common.MoodVisualPalette;
import com.santap.app.ui.common.PlaceMenuAdvisor;
import com.santap.app.ui.common.PlacePhotoResolver;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.common.SharePlaceHelper;
import com.santap.app.ui.detail.PlaceDetailActivity;

import org.json.JSONObject;
import org.osmdroid.events.MapEventsReceiver;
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

public class MapCompassFragment extends Fragment
        implements SensorEventListener, SantapRepository.WeatherContextListener {

    private MapView mapView;
    private SantapRepository repository;
    private FusedLocationProviderClient fusedLocationClient;
    private final ExecutorService networkExecutor = Executors.newFixedThreadPool(2);

    private View filterBar;
    private TextInputLayout tilMapSearch;
    private TextInputEditText etMapSearch;
    private MaterialButton btnMapSearch;
    private TextView tvMapThemeLabel;
    private TextView tvMapRadiusLabel;
    private TextView tvMapPriceLabel;
    private ChipGroup cgMapMoodTheme;
    private Chip chipMapMoodWarm;
    private Chip chipMapMoodCalm;
    private Chip chipMapMoodFresh;
    private ChipGroup cgRadius;
    private ChipGroup cgPrice;
    private TextView tvMapLegendTitle;
    private TextView tvCompassU;
    private TextView tvCompassS;
    private TextView tvCompassB;
    private TextView tvCompassT;
    private MaterialButton btnRotateLeft;
    private MaterialButton btnRotateRight;
    private MaterialCardView cardMapCompass;
    private MaterialCardView cardZoomControls;
    private MaterialButton btnZoomIn;
    private MaterialButton btnZoomOut;
    private MaterialButton btnCampusPreset;
    private MaterialButton btnLoadNearbyPois;
    private FloatingActionButton fabRecenter;
    private MaterialCardView cardRouteInfo;
    private TextView tvRouteTitle;
    private TextView tvRouteMetrics;
    private TextView tvMapStatusTip;
    private MaterialCardView cardMapLegend;
    private MaterialCardView cardMapPeek;
    private ImageView ivPeekPhoto;
    private MaterialCardView cardPeekPhotoScore;
    private TextView tvPeekPhotoScore;
    private TextView tvPeekBadge;
    private TextView tvPeekMetric;
    private TextView tvPeekPlaceName;
    private TextView tvPeekPlaceMeta;
    private TextView tvPeekWalkEta;
    private TextView tvPeekMotorEta;
    private TextView tvPeekWeatherTip;
    private MaterialButton btnPeekRoute;
    private MaterialButton btnPeekShare;
    private MaterialButton btnPeekDetail;
    private Place selectedPeekPlace;
    private double activeRouteDistanceMeters = -1d;
    private double activeRouteDurationSec = -1d;
    private MoodVisualPalette.ThemeMode activeMapMood = MoodVisualPalette.ThemeMode.WARM;
    private boolean isSyncingMoodChips = false;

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

    private final ActivityResultLauncher<String> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    fetchFusedLocation(true);
                } else if (repository != null && !repository.hasRealGpsFix() && !repository.isManualLocationOverride()) {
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

        filterBar = view.findViewById(R.id.filterBar);
        tilMapSearch = view.findViewById(R.id.tilMapSearch);
        etMapSearch = view.findViewById(R.id.etMapSearch);
        btnMapSearch = view.findViewById(R.id.btnMapSearch);
        tvMapThemeLabel = view.findViewById(R.id.tvMapThemeLabel);
        tvMapRadiusLabel = view.findViewById(R.id.tvMapRadiusLabel);
        tvMapPriceLabel = view.findViewById(R.id.tvMapPriceLabel);
        cgMapMoodTheme = view.findViewById(R.id.cgMapMoodTheme);
        chipMapMoodWarm = view.findViewById(R.id.chipMapMoodWarm);
        chipMapMoodCalm = view.findViewById(R.id.chipMapMoodCalm);
        chipMapMoodFresh = view.findViewById(R.id.chipMapMoodFresh);
        cardRouteInfo = view.findViewById(R.id.cardRouteInfo);
        tvRouteTitle = view.findViewById(R.id.tvRouteTitle);
        tvRouteMetrics = view.findViewById(R.id.tvRouteMetrics);
        tvMapStatusTip = view.findViewById(R.id.tvMapStatusTip);
        ImageButton btnCloseRoute = view.findViewById(R.id.btnCloseRoute);
        cardMapLegend = view.findViewById(R.id.cardMapLegend);
        tvMapLegendTitle = view.findViewById(R.id.tvMapLegendTitle);
        cardMapPeek = view.findViewById(R.id.cardMapPeek);
        ivPeekPhoto = view.findViewById(R.id.ivPeekPhoto);
        cardPeekPhotoScore = view.findViewById(R.id.cardPeekPhotoScore);
        tvPeekPhotoScore = view.findViewById(R.id.tvPeekPhotoScore);
        tvPeekBadge = view.findViewById(R.id.tvPeekBadge);
        tvPeekMetric = view.findViewById(R.id.tvPeekMetric);
        tvPeekPlaceName = view.findViewById(R.id.tvPeekPlaceName);
        tvPeekPlaceMeta = view.findViewById(R.id.tvPeekPlaceMeta);
        tvPeekWalkEta = view.findViewById(R.id.tvPeekWalkEta);
        tvPeekMotorEta = view.findViewById(R.id.tvPeekMotorEta);
        tvPeekWeatherTip = view.findViewById(R.id.tvPeekWeatherTip);
        btnPeekRoute = view.findViewById(R.id.btnPeekRoute);
        btnPeekShare = view.findViewById(R.id.btnPeekShare);
        btnPeekDetail = view.findViewById(R.id.btnPeekDetail);
        ImageButton btnClosePeek = view.findViewById(R.id.btnClosePeek);

        if (btnClosePeek != null) {
            btnClosePeek.setOnClickListener(v -> {
                if (activeRouteTarget != null && selectedPeekPlace != null
                        && activeRouteTarget.getId() == selectedPeekPlace.getId()) {
                    clearActiveRoute();
                } else {
                    hidePlacePeekCard();
                }
            });
        }
        if (btnPeekRoute != null) {
            btnPeekRoute.setOnClickListener(v -> {
                if (selectedPeekPlace == null) return;
                SantapMotion.animateSelectionPop(btnPeekRoute);
                if (activeRouteTarget != null && activeRouteTarget.getId() == selectedPeekPlace.getId()
                        && activeRouteLine != null) {
                    clearActiveRoute();
                } else {
                    drawOsrmRouteTo(selectedPeekPlace);
                }
            });
        }
        if (btnPeekShare != null) {
            btnPeekShare.setOnClickListener(v -> {
                if (selectedPeekPlace == null || !isAdded()) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                SantapMotion.animateSelectionPop(btnPeekShare);
                SharePlaceHelper.sharePlace(requireContext(), selectedPeekPlace,
                        repository.getActiveMood(), repository.isCurrentRaining());
            });
        }
        if (btnPeekDetail != null) {
            btnPeekDetail.setOnClickListener(v -> {
                if (selectedPeekPlace == null || !isAdded()) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
                intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, selectedPeekPlace.getId());
                intent.putExtra(PlaceDetailActivity.EXTRA_SHOW_AI_FEEDBACK, true);
                startActivity(intent);
            });
        }

        mapView = view.findViewById(R.id.mapView);
        setupMapTileSource();
        mapView.setMultiTouchControls(true);
        rotationGestureOverlay = new RotationGestureOverlay(mapView);
        rotationGestureOverlay.setEnabled(true);
        mapView.setOnTouchListener((v, event) -> {
            if (event.getPointerCount() >= 2) {
                // Disable sensor lock while user rotates with 2-finger gesture
                if (isCompassAutoRotate) {
                    isCompassAutoRotate = false;
                    if (tvMapCompassMode != null) tvMapCompassMode.setText("Manual");
                }
            }
            long now = SystemClock.uptimeMillis();
            if (event.getActionMasked() == MotionEvent.ACTION_UP || (now - lastTouchCompassSyncMs) >= 60L) {
                lastTouchCompassSyncMs = now;
                syncCompassWithMapOrientation();
            }
            return false;
        });
        mapView.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT);
        mapView.getController().setZoom(16.0);
        mapView.getController().setCenter(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));

        cgRadius = view.findViewById(R.id.cgRadius);
        cgPrice = view.findViewById(R.id.cgPrice);
        fabRecenter = view.findViewById(R.id.fabRecenter);
        btnCampusPreset = view.findViewById(R.id.btnCampusPreset);
        btnLoadNearbyPois = view.findViewById(R.id.btnLoadNearbyPois);
        cardZoomControls = view.findViewById(R.id.cardZoomControls);
        btnZoomIn = view.findViewById(R.id.btnZoomIn);
        btnZoomOut = view.findViewById(R.id.btnZoomOut);

        btnZoomIn.setOnClickListener(v -> zoomInMap());
        btnZoomOut.setOnClickListener(v -> zoomOutMap());

        cardMapCompass = view.findViewById(R.id.cardMapCompass);
        tvCompassU = view.findViewById(R.id.tvCompassU);
        tvCompassS = view.findViewById(R.id.tvCompassS);
        tvCompassB = view.findViewById(R.id.tvCompassB);
        tvCompassT = view.findViewById(R.id.tvCompassT);
        compassDialContainer = view.findViewById(R.id.compassDialContainer);
        tvMapCompassHeading = view.findViewById(R.id.tvMapCompassHeading);
        tvMapCompassMode = view.findViewById(R.id.tvMapCompassMode);
        btnRotateLeft = view.findViewById(R.id.btnRotateLeft);
        btnRotateRight = view.findViewById(R.id.btnRotateRight);

        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }
        hasCompassHardware = (accelSensor != null && magnetSensor != null);
        tvMapCompassMode.setText(hasCompassHardware ? "Auto" : "Manual");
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
                tvMapCompassMode.setText("Auto");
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

        if (cgMapMoodTheme != null) {
            cgMapMoodTheme.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (isSyncingMoodChips || checkedIds.isEmpty()) {
                    return;
                }
                int id = checkedIds.get(0);
                MoodVisualPalette.ThemeMode chosenMode;
                String mappedMood;
                if (id == R.id.chipMapMoodCalm) {
                    chosenMode = MoodVisualPalette.ThemeMode.CALM;
                    mappedMood = "Stres";
                } else if (id == R.id.chipMapMoodFresh) {
                    chosenMode = MoodVisualPalette.ThemeMode.FRESH;
                    mappedMood = "Senang";
                } else {
                    chosenMode = MoodVisualPalette.ThemeMode.WARM;
                    mappedMood = "Lelah";
                }
                if (repository != null) {
                    repository.setActiveMood(mappedMood);
                }
                applyMapMoodTheme(chosenMode, true);
            });
        }

        activeMapMood = MoodVisualPalette.resolveThemeMode(repository.getActiveMood());
        applyMapMoodTheme(activeMapMood, false);
        renderMarkers();
        syncCompassWithMapOrientation();
        if (!repository.isManualLocationOverride()) {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) {
                if (!repository.hasRealGpsFix()) {
                    fetchFusedLocation(true);
                }
            } else if (!repository.hasRealGpsFix()) {
                fetchIpLocationFallback();
            }
        }
    }

    /**
     * Uses OpenStreetMap MAPNIK (100% free, zero API key) with Mood-Adaptive ColorMatrixColorFilter
     * (Warm Parchment Terracotta / Calm Twilight Indigo-Mint / Fresh Botanical Sage).
     */
    private void setupMapTileSource() {
        mapView.setTileSource(TileSourceFactory.MAPNIK);
        applyMapTileColorMatrix();
    }

    private boolean isNightModeActive() {
        if (!isAdded() || getContext() == null) {
            return false;
        }
        int nightModeFlags = requireContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyMapTileColorMatrix() {
        if (mapView == null || mapView.getOverlayManager() == null
                || mapView.getOverlayManager().getTilesOverlay() == null) {
            return;
        }
        TilesOverlay tilesOverlay = mapView.getOverlayManager().getTilesOverlay();
        tilesOverlay.setColorFilter(MoodVisualPalette.createMapTileColorFilter(activeMapMood, isNightModeActive()));
        tilesOverlay.setLoadingBackgroundColor(activeMapMood == MoodVisualPalette.ThemeMode.CALM
                ? 0xFF151F2E
                : (isNightModeActive() ? 0xFF181614 : 0xFFF4EDE3));
        mapView.invalidate();
    }

    private void applyMapMoodTheme(MoodVisualPalette.ThemeMode mode, boolean announceToast) {
        activeMapMood = mode;
        boolean isNight = isNightModeActive();
        MoodVisualPalette.PaletteSpec spec = MoodVisualPalette.forMode(mode, isNight);

        isSyncingMoodChips = true;
        if (chipMapMoodWarm != null && chipMapMoodCalm != null && chipMapMoodFresh != null) {
            int targetChipId = mode == MoodVisualPalette.ThemeMode.CALM
                    ? R.id.chipMapMoodCalm
                    : (mode == MoodVisualPalette.ThemeMode.FRESH ? R.id.chipMapMoodFresh : R.id.chipMapMoodWarm);
            if (cgMapMoodTheme != null && cgMapMoodTheme.getCheckedChipId() != targetChipId) {
                cgMapMoodTheme.check(targetChipId);
            }
            styleMoodChip(chipMapMoodWarm, mode == MoodVisualPalette.ThemeMode.WARM,
                    MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.WARM, isNight), spec);
            styleMoodChip(chipMapMoodCalm, mode == MoodVisualPalette.ThemeMode.CALM,
                    MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.CALM, isNight), spec);
            styleMoodChip(chipMapMoodFresh, mode == MoodVisualPalette.ThemeMode.FRESH,
                    MoodVisualPalette.forMode(MoodVisualPalette.ThemeMode.FRESH, isNight), spec);
        }
        isSyncingMoodChips = false;

        applyMapTileColorMatrix();

        // Style Top Bar & Floating Chrome to Harmonize with Mood Map
        if (filterBar != null) {
            filterBar.setBackgroundColor(spec.mapChromeSurface);
        }
        if (tilMapSearch != null) {
            tilMapSearch.setBoxBackgroundColor(spec.mapChromeCard);
            tilMapSearch.setBoxStrokeColor(spec.routeLineColor);
            tilMapSearch.setDefaultHintTextColor(ColorStateList.valueOf(spec.mapChromeTextMuted));
        }
        if (etMapSearch != null) {
            etMapSearch.setTextColor(spec.mapChromeTextPrimary);
        }
        if (btnMapSearch != null) {
            btnMapSearch.setBackgroundTintList(ColorStateList.valueOf(spec.routeLineColor));
            btnMapSearch.setIconTint(ColorStateList.valueOf(spec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE));
        }
        if (tvMapThemeLabel != null) {
            tvMapThemeLabel.setTextColor(spec.mapChromeTextMuted);
        }
        if (tvMapRadiusLabel != null) {
            tvMapRadiusLabel.setTextColor(spec.mapChromeTextMuted);
        }
        if (tvMapPriceLabel != null) {
            tvMapPriceLabel.setTextColor(spec.mapChromeTextMuted);
        }
        if (tvMapStatusTip != null) {
            tvMapStatusTip.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
        }
        if (cardMapCompass != null) {
            cardMapCompass.setCardBackgroundColor(spec.mapChromeCard);
            cardMapCompass.setStrokeColor(spec.mapChromeBorder);
        }
        int compassAccent = spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor;
        if (tvCompassU != null) tvCompassU.setTextColor(compassAccent);
        if (tvCompassS != null) tvCompassS.setTextColor(spec.mapChromeTextPrimary);
        if (tvCompassB != null) tvCompassB.setTextColor(spec.mapChromeTextPrimary);
        if (tvCompassT != null) tvCompassT.setTextColor(spec.mapChromeTextPrimary);
        if (btnRotateLeft != null) btnRotateLeft.setTextColor(compassAccent);
        if (btnRotateRight != null) btnRotateRight.setTextColor(compassAccent);
        if (tvMapCompassHeading != null) {
            tvMapCompassHeading.setTextColor(spec.mapChromeTextPrimary);
        }
        if (tvMapCompassMode != null) {
            tvMapCompassMode.setTextColor(compassAccent);
            tvMapCompassMode.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
        }
        if (cardZoomControls != null) {
            cardZoomControls.setCardBackgroundColor(spec.mapChromeCard);
            cardZoomControls.setStrokeColor(spec.mapChromeBorder);
        }
        if (btnZoomIn != null) {
            btnZoomIn.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
        }
        if (btnZoomOut != null) {
            btnZoomOut.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
        }
        if (cardMapLegend != null) {
            cardMapLegend.setCardBackgroundColor(spec.mapChromeCard);
            cardMapLegend.setStrokeColor(spec.mapChromeBorder);
        }
        if (tvMapLegendTitle != null) {
            tvMapLegendTitle.setTextColor(spec.mapChromeTextPrimary);
        }
        styleFilterChipGroup(cgRadius, spec);
        styleFilterChipGroup(cgPrice, spec);
        if (fabRecenter != null) {
            fabRecenter.setBackgroundTintList(ColorStateList.valueOf(spec.routeLineColor));
            fabRecenter.setImageTintList(ColorStateList.valueOf(spec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE));
        }
        if (btnCampusPreset != null) {
            btnCampusPreset.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
            btnCampusPreset.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
        }
        if (btnLoadNearbyPois != null) {
            btnLoadNearbyPois.setBackgroundTintList(ColorStateList.valueOf(spec.mapChromeCard));
            btnLoadNearbyPois.setTextColor(spec.mapChromeTextPrimary);
            btnLoadNearbyPois.setStrokeColor(ColorStateList.valueOf(spec.mapChromeBorder));
        }
        if (activeRouteLine != null) {
            activeRouteLine.getOutlinePaint().setColor(spec.routeLineColor);
        }
        applyPeekCardMoodChrome(spec);
        updateMapLocationTip();
        renderMarkers();

        if (announceToast && isAdded() && getContext() != null) {
            Toast.makeText(getContext(), "Tema Peta: " + spec.displayLabel, Toast.LENGTH_SHORT).show();
        }
    }

    private void styleMoodChip(
            Chip chip,
            boolean selected,
            MoodVisualPalette.PaletteSpec chipOwnSpec,
            MoodVisualPalette.PaletteSpec activeBarSpec
    ) {
        int activeFill = chipOwnSpec.mode == MoodVisualPalette.ThemeMode.CALM
                ? 0xFF2DD4BF
                : chipOwnSpec.accentColor;
        int activeText = chipOwnSpec.mode == MoodVisualPalette.ThemeMode.CALM
                ? 0xFF0C1E21
                : Color.WHITE;
        if (selected) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(activeFill));
            chip.setChipStrokeColor(ColorStateList.valueOf(activeFill));
            chip.setTextColor(activeText);
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(activeBarSpec.mapChromeCard));
            chip.setChipStrokeColor(ColorStateList.valueOf(activeBarSpec.mapChromeBorder));
            chip.setTextColor(activeBarSpec.mapChromeTextPrimary);
        }
    }

    private void styleFilterChipGroup(@Nullable ChipGroup group, MoodVisualPalette.PaletteSpec spec) {
        if (group == null) {
            return;
        }
        int checkedFill = MoodVisualPalette.resolveMapRouteBadgeBg(spec);
        int checkedText = spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor;
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        ColorStateList bgList = new ColorStateList(states, new int[]{checkedFill, spec.mapChromeCard});
        ColorStateList strokeList = new ColorStateList(states, new int[]{spec.routeLineColor, spec.mapChromeBorder});
        ColorStateList textList = new ColorStateList(states, new int[]{checkedText, spec.mapChromeTextPrimary});
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Chip) {
                Chip c = (Chip) child;
                c.setChipBackgroundColor(bgList);
                c.setChipStrokeColor(strokeList);
                c.setTextColor(textList);
            }
        }
    }

    private void applyPeekCardMoodChrome(MoodVisualPalette.PaletteSpec spec) {
        if (cardMapPeek == null) {
            return;
        }
        cardMapPeek.setCardBackgroundColor(spec.mapChromeCard);
        cardMapPeek.setStrokeColor(spec.routeLineColor);
        if (selectedPeekPlace != null && tvPeekPhotoScore != null && cardPeekPhotoScore != null) {
            int badgeBg = spec.isDarkMapChrome
                    ? spec.routeLineColor
                    : ContextCompat.getColor(requireContext(), selectedPeekPlace.getAiScore() >= 75
                    ? R.color.score_high : (selectedPeekPlace.getAiScore() >= 50 ? R.color.score_medium : R.color.score_low));
            cardPeekPhotoScore.setCardBackgroundColor(badgeBg);
            tvPeekPhotoScore.setTextColor(spec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE);
        }
        if (tvPeekBadge != null && selectedPeekPlace != null) {
            boolean isRoutingHere = activeRouteTarget != null
                    && activeRouteTarget.getId() == selectedPeekPlace.getId()
                    && activeRouteLine != null;
            if (isRoutingHere) {
                tvPeekBadge.setText(spec.mode == MoodVisualPalette.ThemeMode.CALM
                        ? "● RUTE TENANG AKTIF"
                        : "● RUTE AKTIF");
            } else {
                tvPeekBadge.setText("✦ COCOK " + selectedPeekPlace.getAiScore() + "%");
            }
        }
        if (tvPeekPlaceName != null) {
            tvPeekPlaceName.setTextColor(spec.mapChromeTextPrimary);
        }
        if (tvPeekPlaceMeta != null) {
            tvPeekPlaceMeta.setTextColor(spec.mapChromeTextMuted);
        }
        if (tvPeekBadge != null) {
            tvPeekBadge.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
            tvPeekBadge.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
        }
        if (tvPeekMetric != null) {
            tvPeekMetric.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor
                    : ContextCompat.getColor(requireContext(), R.color.score_high));
        }
        if (btnPeekRoute != null) {
            btnPeekRoute.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
            btnPeekRoute.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor : spec.accentColor);
        }
        if (tvPeekWalkEta != null) {
            tvPeekWalkEta.setBackgroundTintList(ColorStateList.valueOf(
                    spec.isDarkMapChrome ? 0xFF1E293B : ContextCompat.getColor(requireContext(), R.color.santap_surface_variant)));
            tvPeekWalkEta.setTextColor(spec.mapChromeTextPrimary);
        }
        if (tvPeekMotorEta != null) {
            tvPeekMotorEta.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
            tvPeekMotorEta.setTextColor(spec.isDarkMapChrome ? spec.routeLineColor
                    : ContextCompat.getColor(requireContext(), R.color.score_high));
        }
        if (tvPeekWeatherTip != null) {
            tvPeekWeatherTip.setTextColor(spec.isDarkMapChrome ? 0xFFFDBA74
                    : ContextCompat.getColor(requireContext(), R.color.santap_primary));
        }
        if (btnPeekShare != null) {
            int shareAccent = spec.isDarkMapChrome ? spec.routeLineColor
                    : ContextCompat.getColor(requireContext(), R.color.score_high);
            btnPeekShare.setBackgroundTintList(ColorStateList.valueOf(MoodVisualPalette.resolveMapRouteBadgeBg(spec)));
            btnPeekShare.setIconTint(ColorStateList.valueOf(shareAccent));
            btnPeekShare.setStrokeColor(ColorStateList.valueOf(shareAccent));
        }
        if (btnPeekDetail != null) {
            btnPeekDetail.setBackgroundTintList(ColorStateList.valueOf(spec.routeLineColor));
            btnPeekDetail.setTextColor(spec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE);
        }
    }

    private void recenterToMyLocation() {
        if (repository != null) {
            repository.setManualLocationOverride(false);
        }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fetchFusedLocation(true);
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    private void fetchFusedLocation(boolean recenterCamera) {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            if (!repository.hasRealGpsFix() && !repository.isManualLocationOverride()) {
                fetchIpLocationFallback();
            }
            return;
        }
        CurrentLocationRequest currentReq = new CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(15_000L)
                .setDurationMillis(8_000L)
                .build();
        fusedLocationClient.getCurrentLocation(currentReq, null)
                .addOnSuccessListener(location -> {
                    if (!isAdded()) return;
                    if (location != null && !isEmulatorUsDefault(location.getLatitude(), location.getLongitude())) {
                        float acc = location.hasAccuracy() ? location.getAccuracy() : -1f;
                        long timeMs = location.getTime() > 0L ? location.getTime() : System.currentTimeMillis();
                        if (recenterCamera) {
                            repository.updateLocation(location.getLatitude(), location.getLongitude(), acc, timeMs, "Fused GPS");
                            repository.refreshWeatherAsync(requireContext(), true);
                            centerMapOnLocation(location.getLatitude(), location.getLongitude(), "Fused GPS", true);
                        } else if (repository.updateGpsFixIfBetter(location.getLatitude(), location.getLongitude(), acc, timeMs, "Fused GPS")) {
                            repository.refreshWeatherAsync(requireContext(), true);
                            renderMarkers();
                        }
                        if (!hasLoadedInitialOverpass) {
                            hasLoadedInitialOverpass = true;
                            loadNearbyOverpassPois(location.getLatitude(), location.getLongitude(), false);
                        }
                    } else {
                        fetchLastKnownOrStayFixed(recenterCamera);
                    }
                })
                .addOnFailureListener(e -> fetchLastKnownOrStayFixed(recenterCamera));
    }

    private void fetchLastKnownOrStayFixed(boolean recenterCamera) {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            if (!repository.hasRealGpsFix() && !repository.isManualLocationOverride()) {
                fetchIpLocationFallback();
            }
            return;
        }
        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            if (!isAdded()) return;
            if (location != null && !isEmulatorUsDefault(location.getLatitude(), location.getLongitude())) {
                float acc = location.hasAccuracy() ? location.getAccuracy() : -1f;
                long timeMs = location.getTime() > 0L ? location.getTime() : System.currentTimeMillis();
                boolean accepted = repository.updateGpsFixIfBetter(
                        location.getLatitude(), location.getLongitude(), acc, timeMs, "Fused GPS");
                if (recenterCamera) {
                    centerMapOnLocation(repository.getCurrentLat(), repository.getCurrentLon(),
                            repository.getCurrentLocationSource(), true);
                } else if (accepted) {
                    renderMarkers();
                }
                if (!hasLoadedInitialOverpass) {
                    hasLoadedInitialOverpass = true;
                    loadNearbyOverpassPois(repository.getCurrentLat(), repository.getCurrentLon(), false);
                }
            } else if (recenterCamera && mapView != null) {
                centerMapOnLocation(repository.getCurrentLat(), repository.getCurrentLon(),
                        repository.getCurrentLocationSource(), true);
            }
        }).addOnFailureListener(e -> {
            if (recenterCamera && isAdded() && mapView != null) {
                centerMapOnLocation(repository.getCurrentLat(), repository.getCurrentLon(),
                        repository.getCurrentLocationSource(), true);
            }
        });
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
                                if (repository.hasRealGpsFix() || repository.isManualLocationOverride()) {
                                    return;
                                }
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
                    if (repository.hasRealGpsFix() || repository.isManualLocationOverride()) {
                        return;
                    }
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
            Toast.makeText(getContext(), "Mencari tempat kuliner di sekitarmu...", Toast.LENGTH_SHORT).show();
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
                                ? "Ketemu " + added + " tempat kuliner baru di sekitarmu!"
                                : "Semua tempat sekitar sudah tampil di peta.";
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
                    Toast.makeText(getContext(), "Gagal memuat rute jalan (cek koneksi internet).", Toast.LENGTH_SHORT).show();
                    return;
                }
                MoodVisualPalette.PaletteSpec mapSpec = MoodVisualPalette.forMode(activeMapMood, isNightModeActive());
                activeRouteLine = new Polyline();
                activeRouteLine.setPoints(route.points);
                activeRouteLine.getOutlinePaint().setColor(mapSpec.routeLineColor);
                activeRouteLine.getOutlinePaint().setStrokeWidth(11f);

                String distText = route.distanceMeters < 1000
                        ? Math.round(route.distanceMeters) + " m"
                        : String.format(Locale.getDefault(), "%.1f km", route.distanceMeters / 1000.0);
                int mins = Math.max(1, (int) Math.round(route.durationSeconds / 60.0));
                activeRouteDistanceMeters = route.distanceMeters;
                activeRouteDurationSec = route.durationSeconds;

                if (cardRouteInfo != null) {
                    cardRouteInfo.setVisibility(View.GONE);
                }
                if (tvRouteTitle != null) {
                    tvRouteTitle.setText("Rute ke " + destination.getName());
                }
                if (tvRouteMetrics != null) {
                    tvRouteMetrics.setText(distText + " • ±" + mins + " menit");
                }
                showPlacePeekCard(destination, true, distText + " • ±" + mins + " mnt");

                renderMarkers();
                mapView.getController().setZoom(15.5);
                mapView.getController().animateTo(new GeoPoint(destination.getLatitude(), destination.getLongitude()));
            });
        });
    }

    private void showPlacePeekCard(Place place, boolean isRouteActive, @Nullable String routeMetricOverride) {
        if (place == null || cardMapPeek == null || !isAdded()) {
            return;
        }
        selectedPeekPlace = place;
        MoodVisualPalette.PaletteSpec spec = MoodVisualPalette.forMode(activeMapMood, isNightModeActive());
        if (ivPeekPhoto != null) {
            ivPeekPhoto.setImageResource(PlacePhotoResolver.resolvePhotoRes(place));
        }
        if (tvPeekPhotoScore != null && cardPeekPhotoScore != null) {
            tvPeekPhotoScore.setText(place.getAiScore() + "%");
            int badgeBg = spec.isDarkMapChrome
                    ? spec.routeLineColor
                    : ContextCompat.getColor(requireContext(), place.getAiScore() >= 75
                    ? R.color.score_high : (place.getAiScore() >= 50 ? R.color.score_medium : R.color.score_low));
            cardPeekPhotoScore.setCardBackgroundColor(badgeBg);
            tvPeekPhotoScore.setTextColor(spec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE);
        }
        if (tvPeekBadge != null) {
            if (isRouteActive) {
                tvPeekBadge.setText(spec.mode == MoodVisualPalette.ThemeMode.CALM
                        ? "● RUTE TENANG AKTIF"
                        : "● RUTE AKTIF");
            } else {
                tvPeekBadge.setText("✦ COCOK " + place.getAiScore() + "%");
            }
        }
        if (tvPeekMetric != null) {
            tvPeekMetric.setText(routeMetricOverride != null
                    ? routeMetricOverride
                    : place.getFormattedDistance() + " • " + place.getPriceTierLabel());
        }
        if (tvPeekPlaceName != null) {
            tvPeekPlaceName.setText(place.getName());
        }
        if (tvPeekPlaceMeta != null) {
            String indoorInfo = place.isHasAc() ? "Indoor ber-AC" : (place.isIndoor() ? "Indoor" : "Outdoor");
            tvPeekPlaceMeta.setText(place.getCategory() + " • " + indoorInfo + " • Skor " + place.getAiScore() + "%");
        }
        if (btnPeekRoute != null) {
            btnPeekRoute.setText(isRouteActive ? "Hapus Rute" : "Rute");
        }
        updatePeekDualEtaAndWeather(place, isRouteActive);
        applyPeekCardMoodChrome(spec);
        if (cardMapLegend != null) {
            cardMapLegend.setVisibility(View.GONE);
        }
        boolean wasHidden = cardMapPeek.getVisibility() != View.VISIBLE;
        cardMapPeek.setVisibility(View.VISIBLE);
        if (wasHidden) {
            SantapMotion.animateHeroEntrance(cardMapPeek, 0L);
        }
    }

    private void updatePeekDualEtaAndWeather(Place place, boolean isRouteActive) {
        double distMeters = (isRouteActive && activeRouteDistanceMeters > 0d)
                ? activeRouteDistanceMeters
                : place.getDistanceMeters();
        double motorSec = (isRouteActive && activeRouteDurationSec > 0d)
                ? activeRouteDurationSec
                : -1d;
        int walkMins = PlaceMenuAdvisor.estimateWalkMinutes(distMeters);
        int motorMins = PlaceMenuAdvisor.estimateMotorMinutes(distMeters, motorSec);
        if (tvPeekWalkEta != null) {
            tvPeekWalkEta.setText(String.format(Locale.getDefault(), "🚶 %d mnt jalan", walkMins));
        }
        if (tvPeekMotorEta != null) {
            tvPeekMotorEta.setText(String.format(Locale.getDefault(), "🏍️ %d mnt motor", motorMins));
        }
        if (tvPeekWeatherTip != null && repository != null) {
            String tip = PlaceMenuAdvisor.buildWeatherTravelTip(
                    repository.isCurrentRaining(), repository.getCurrentTempC());
            String prefix = repository.isCurrentRaining() ? "🌧️ "
                    : (repository.getCurrentTempC() >= 32f ? "☀️ " : "🌤️ ");
            tvPeekWeatherTip.setText(prefix + tip);
        }
    }

    private void hidePlacePeekCard() {
        selectedPeekPlace = null;
        activeRouteDistanceMeters = -1d;
        activeRouteDurationSec = -1d;
        if (cardMapPeek != null) {
            cardMapPeek.setVisibility(View.GONE);
        }
        if (cardMapLegend != null) {
            cardMapLegend.setVisibility(View.VISIBLE);
        }
    }

    private void clearActiveRoute() {
        activeRouteLine = null;
        activeRouteTarget = null;
        activeRouteDistanceMeters = -1d;
        activeRouteDurationSec = -1d;
        if (cardRouteInfo != null) {
            cardRouteInfo.setVisibility(View.GONE);
        }
        hidePlacePeekCard();
        renderMarkers();
    }

    private void applyNewUserLocation(double lat, double lon, String sourceLabel) {
        applyNewUserLocation(lat, lon, -1f, sourceLabel);
    }

    private void applyNewUserLocation(double lat, double lon, float accuracyMeters, String sourceLabel) {
        if (!isAdded() || getContext() == null || mapView == null) return;
        repository.updateLocation(lat, lon, accuracyMeters, sourceLabel);
        repository.refreshWeatherAsync(getContext(), true);
        centerMapOnLocation(lat, lon, sourceLabel, true);
    }

    private void centerMapOnLocation(double lat, double lon, String sourceLabel, boolean showToast) {
        if (!isAdded() || getContext() == null || mapView == null) return;
        GeoPoint point = new GeoPoint(lat, lon);
        mapView.getController().setZoom(16.0);
        mapView.getController().animateTo(point);
        renderMarkers();
        if (showToast) {
            Toast.makeText(getContext(),
                    String.format(Locale.US, "%s: %.4f, %.4f", sourceLabel, lat, lon),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void updateMapLocationTip() {
        if (tvMapStatusTip == null || repository == null) {
            return;
        }
        MoodVisualPalette.PaletteSpec spec = MoodVisualPalette.forMode(activeMapMood, isNightModeActive());
        tvMapStatusTip.setText("✦ " + spec.displayLabel + " • Ketuk pin untuk lihat info & rute");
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

        MoodVisualPalette.PaletteSpec mapSpec = MoodVisualPalette.forMode(activeMapMood, isNightModeActive());
        int pinBorderColor = mapSpec.isDarkMapChrome ? 0xFF0F172A : Color.WHITE;

        Marker userMarker = new Marker(mapView);
        userMarker.setPosition(new GeoPoint(repository.getCurrentLat(), repository.getCurrentLon()));
        userMarker.setTitle("Posisi Saya");
        userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        userMarker.setIcon(createColoredPin(mapSpec.routeLineColor, pinBorderColor));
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
            int pinTextColor = Color.WHITE;
            if (isUserPinned || isRouteTarget) {
                pinColor = mapSpec.routeLineColor;
                pinTextColor = mapSpec.isDarkMapChrome ? 0xFF0C1E21 : Color.WHITE;
            } else if (mapSpec.mode == MoodVisualPalette.ThemeMode.CALM) {
                if (place.getAiScore() >= 75) {
                    pinColor = 0xFF2DD4BF;
                    pinTextColor = 0xFF0C1E21;
                } else if (place.getAiScore() >= 50) {
                    pinColor = 0xFF38BDF8;
                    pinTextColor = 0xFF0C1A28;
                } else {
                    pinColor = 0xFF64748B;
                    pinTextColor = 0xFFEDF5F4;
                }
            } else if (place.getAiScore() >= 75) {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_high);
            } else if (place.getAiScore() >= 50) {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_medium);
            } else {
                pinColor = ContextCompat.getColor(requireContext(), R.color.score_low);
            }
            String pillLabel = isRouteTarget
                    ? shortCategory(place.getCategory()) + " " + place.getAiScore() + "%"
                    : place.getAiScore() + "%";
            marker.setIcon(createScorePillPin(pillLabel, pinColor, pinTextColor, pinBorderColor));
            marker.setOnMarkerClickListener((m, mv) -> {
                if (mapView != null) {
                    mapView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
                boolean routingHere = activeRouteTarget != null && activeRouteTarget.getId() == place.getId()
                        && activeRouteLine != null;
                showPlacePeekCard(place, routingHere, null);
                if (cardMapPeek != null && isAdded()) {
                    MoodVisualPalette.PaletteSpec curSpec = MoodVisualPalette.forMode(activeMapMood, isNightModeActive());
                    Snackbar sb = Snackbar.make(
                            cardMapPeek,
                            AiInteractiveFeedback.buildMapPinInsight(place, repository.getActiveMood()),
                            Snackbar.LENGTH_SHORT
                    );
                    sb.setAnchorView(cardMapPeek);
                    sb.setBackgroundTint(curSpec.accentDeepColor);
                    sb.setTextColor(Color.WHITE);
                    sb.setTextMaxLines(2);
                    sb.show();
                }
                if (mapView != null) {
                    mapView.getController().animateTo(new GeoPoint(place.getLatitude(), place.getLongitude()));
                }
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

    private GradientDrawable createColoredPin(int color, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        drawable.setStroke(5, strokeColor);
        drawable.setSize(40, 40);
        return drawable;
    }

    private String shortCategory(@Nullable String category) {
        if (category == null || category.trim().isEmpty()) {
            return "Kuliner";
        }
        String trimmed = category.trim();
        int sp = trimmed.indexOf(' ');
        return sp > 0 ? trimmed.substring(0, sp) : trimmed;
    }

    private Drawable createScorePillPin(String label, int bgColor, int textColor, int borderColor) {
        float density = requireContext().getResources().getDisplayMetrics().density;
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(10.5f * density);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        float textWidth = textPaint.measureText(label);
        int padH = Math.round(8f * density);
        int pillH = Math.round(22f * density);
        int dotR = Math.round(3.5f * density);
        int gap = Math.round(3f * density);
        int strokeW = Math.max(2, Math.round(1.6f * density));

        int width = Math.max(Math.round(38f * density), Math.round(textWidth) + padH * 2 + strokeW * 2);
        int height = pillH + gap + dotR * 2 + strokeW * 2;

        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(bgColor);

        Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(strokeW);
        strokePaint.setColor(borderColor);

        float halfS = strokeW / 2f;
        RectF pillRect = new RectF(halfS, halfS, width - halfS, pillH - halfS);
        float radius = pillH / 2f;
        canvas.drawRoundRect(pillRect, radius, radius, fillPaint);
        canvas.drawRoundRect(pillRect, radius, radius, strokePaint);

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textX = (width - textWidth) / 2f;
        float textY = (pillH - fm.ascent - fm.descent) / 2f;
        canvas.drawText(label, textX, textY, textPaint);

        float dotCx = width / 2f;
        float dotCy = pillH + gap + dotR;
        canvas.drawCircle(dotCx, dotCy, dotR, fillPaint);
        canvas.drawCircle(dotCx, dotCy, dotR, strokePaint);

        return new BitmapDrawable(requireContext().getResources(), bmp);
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
        mapView.getController().zoomIn();
        return true;
    }

    public boolean zoomOutMap() {
        if (mapView == null) return false;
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
    public void onWeatherContextUpdated() {
        // Perbarui posisi pin user & teks koordinat tanpa mengganggu scroll/pan kamera user
        if (isAdded() && mapView != null) {
            renderMarkers();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (repository != null) {
            repository.addWeatherListener(this);
            MoodVisualPalette.ThemeMode syncedMode = MoodVisualPalette.resolveThemeMode(repository.getActiveMood());
            if (syncedMode != activeMapMood) {
                applyMapMoodTheme(syncedMode, false);
            } else {
                applyMapTileColorMatrix();
            }
        }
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
        if (repository != null) {
            repository.removeWeatherListener(this);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (mapView != null) {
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
