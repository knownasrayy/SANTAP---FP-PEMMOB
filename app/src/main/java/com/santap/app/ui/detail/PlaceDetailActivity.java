package com.santap.app.ui.detail;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.AiInteractiveFeedback;
import com.santap.app.ui.common.MoodVisualPalette;
import com.santap.app.ui.common.PlaceMenuAdvisor;
import com.santap.app.ui.common.PlacePhotoResolver;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.common.SharePlaceHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PlaceDetailActivity extends AppCompatActivity implements SensorEventListener {

    public static final String EXTRA_PLACE_ID = "extra_place_id";
    public static final String EXTRA_SHOW_AI_FEEDBACK = "extra_show_ai_feedback";

    private Place place;
    private SantapRepository repository;

    private TextView tvCompassAngle;
    private TextView tvCompassStatus;
    private ImageView ivCompassNeedle;
    private MaterialButton btnToggleFavorite;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private Sensor magnetometer;
    private boolean hasCompassHardware = false;

    private static final float COMPASS_LPF_ALPHA = 0.15f;
    private static final long COMPASS_TEXT_THROTTLE_MS = 80L;

    // Zero allocation arrays for 5 Prinsip Emas Sensor
    private final float[] accelReading = new float[3];
    private final float[] magnetReading = new float[3];
    private final float[] rotationMatrix = new float[9];
    private final float[] orientationAngles = new float[3];
    private boolean hasAccel = false;
    private boolean hasMagnet = false;
    private float targetBearing = 0f;
    private float smoothedAzimuth = 0f;
    private boolean hasSmoothedAzimuth = false;
    private long lastCompassTextMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_place_detail);

        repository = SantapRepository.getInstance();
        repository.ensureAssetsSeedLoaded(this);
        int placeId = getIntent().getIntExtra(EXTRA_PLACE_ID, -1);
        place = repository.getPlaceById(placeId);
        if (place == null) {
            Toast.makeText(this, "Data tempat makan tidak ditemukan", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        ImageView ivDetailHeroPhoto = findViewById(R.id.ivDetailHeroPhoto);
        ImageButton btnBack = findViewById(R.id.btnBackDetail);
        Chip chipCategory = findViewById(R.id.chipCategory);
        TextView tvPlaceName = findViewById(R.id.tvPlaceName);
        TextView tvPlaceAddress = findViewById(R.id.tvPlaceAddress);
        TextView tvPlaceSpecs = findViewById(R.id.tvPlaceSpecs);
        MaterialCardView cardDetailScorePill = findViewById(R.id.cardDetailScorePill);
        TextView tvDetailScorePill = findViewById(R.id.tvDetailScorePill);
        TextView tvDetailScore = findViewById(R.id.tvDetailScore);
        TextView tvDetailReason = findViewById(R.id.tvDetailReason);
        LinearProgressIndicator progressFactorMood = findViewById(R.id.progressFactorMood);
        TextView tvFactorMoodVal = findViewById(R.id.tvFactorMoodVal);
        LinearProgressIndicator progressFactorWeather = findViewById(R.id.progressFactorWeather);
        TextView tvFactorWeatherVal = findViewById(R.id.tvFactorWeatherVal);
        LinearProgressIndicator progressFactorDistance = findViewById(R.id.progressFactorDistance);
        TextView tvFactorDistanceVal = findViewById(R.id.tvFactorDistanceVal);
        tvCompassAngle = findViewById(R.id.tvCompassAngle);
        tvCompassStatus = findViewById(R.id.tvCompassStatus);
        ivCompassNeedle = findViewById(R.id.ivCompassNeedle);
        ChipGroup cgVibeTags = findViewById(R.id.cgDetailVibeTags);
        MaterialCardView cardDetailAiNotif = findViewById(R.id.cardDetailAiNotif);
        ImageView ivDetailAiNotifIcon = findViewById(R.id.ivDetailAiNotifIcon);
        TextView tvDetailAiNotifTitle = findViewById(R.id.tvDetailAiNotifTitle);
        TextView tvDetailAiGreeting = findViewById(R.id.tvDetailAiGreeting);
        MaterialButton btnAiFeedbackLike = findViewById(R.id.btnAiFeedbackLike);
        MaterialButton btnAiFeedbackNext = findViewById(R.id.btnAiFeedbackNext);
        View stickyDetailBottomBar = findViewById(R.id.stickyDetailBottomBar);
        btnToggleFavorite = findViewById(R.id.btnToggleFavorite);
        MaterialButton btnShareTop = findViewById(R.id.btnShareTop);
        MaterialButton btnShareBottom = findViewById(R.id.btnShareBottom);
        MaterialButton btnRouteInMap = findViewById(R.id.btnRouteInMap);
        MaterialButton btnNavigate = findViewById(R.id.btnNavigate);
        MaterialCardView cardMenuSuggestion = findViewById(R.id.cardMenuSuggestion);
        TextView tvMenuSuggestionTitle = findViewById(R.id.tvMenuSuggestionTitle);
        TextView tvMenuSignatureDish = findViewById(R.id.tvMenuSignatureDish);
        TextView tvMenuOrderingTip = findViewById(R.id.tvMenuOrderingTip);
        TextView tvMenuAddon1 = findViewById(R.id.tvMenuAddon1);
        TextView tvMenuAddon2 = findViewById(R.id.tvMenuAddon2);

        btnBack.setOnClickListener(v -> finish());

        if (place != null) {
            boolean isNight = (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            String activeMood = repository.getActiveMood();
            MoodVisualPalette.PaletteSpec moodPalette = MoodVisualPalette.forMood(activeMood, isNight);

            if (ivDetailHeroPhoto != null) {
                ivDetailHeroPhoto.setImageResource(PlacePhotoResolver.resolveDetailHeroRes(place));
            }
            if (cardDetailAiNotif != null) {
                cardDetailAiNotif.setStrokeColor(moodPalette.accentColor);
                if (ivDetailAiNotifIcon != null) {
                    ivDetailAiNotifIcon.setImageTintList(ColorStateList.valueOf(moodPalette.accentColor));
                }
                if (tvDetailAiNotifTitle != null) {
                    tvDetailAiNotifTitle.setTextColor(moodPalette.accentColor);
                    tvDetailAiNotifTitle.setText("SANTAP AI • MODE " + activeMood.toUpperCase(Locale.ROOT));
                }
                if (tvDetailAiGreeting != null) {
                    tvDetailAiGreeting.setText(AiInteractiveFeedback.buildDetailGreeting(
                            place, activeMood, repository.isCurrentRaining()));
                }
                SantapMotion.animateHeroEntrance(cardDetailAiNotif, 80L);
            }
            if (btnAiFeedbackLike != null) {
                boolean alreadyLiked = place.getVibeTags().contains("Cocok AI");
                styleAiLikeButton(btnAiFeedbackLike, alreadyLiked, moodPalette);
                btnAiFeedbackLike.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    SantapMotion.animateSelectionPop(btnAiFeedbackLike);
                    List<String> updatedTags = new ArrayList<>(place.getVibeTags());
                    if (!updatedTags.contains("Cocok AI")) {
                    updatedTags.add("Cocok AI");
                        repository.updatePlaceVibeTags(place, updatedTags);
                        Chip newChip = new Chip(this);
                        newChip.setText("Cocok AI");
                        newChip.setClickable(false);
                        cgVibeTags.addView(newChip);
                    }
                    repository.recordPositiveTasteSignal(place);
                    styleAiLikeButton(btnAiFeedbackLike, true, moodPalette);
                    String learnedTaste = repository.getPersonalTasteSummary();
                    if (tvDetailAiGreeting != null) {
                        String tasteNote = learnedTaste != null && !learnedTaste.isEmpty()
                                ? " Profil seleramu (" + learnedTaste + ") diperbarui agar rekomendasi berikutnya makin pas."
                                : "";
                        tvDetailAiGreeting.setText("Terima kasih! Seleramu sudah dicatat AI untuk mood "
                                + activeMood + "." + tasteNote);
                    }
                    showAiSnackbar(stickyDetailBottomBar, AiInteractiveFeedback.buildPositiveFeedbackAck(place), moodPalette);
                });
            }
            if (cardMenuSuggestion != null) {
                PlaceMenuAdvisor.MenuSuggestion menuSuggestion = PlaceMenuAdvisor.suggestFor(
                        place, repository.isCurrentRaining(), repository.getCurrentTempC());
                cardMenuSuggestion.setStrokeColor(moodPalette.accentColor);
                if (tvMenuSuggestionTitle != null) {
                    tvMenuSuggestionTitle.setTextColor(moodPalette.accentColor);
                }
                if (tvMenuSignatureDish != null) {
                    tvMenuSignatureDish.setText(menuSuggestion.signatureDish);
                }
                if (tvMenuOrderingTip != null) {
                    tvMenuOrderingTip.setText(menuSuggestion.orderingTip);
                }
                if (tvMenuAddon1 != null) {
                    tvMenuAddon1.setText(menuSuggestion.addon1);
                    tvMenuAddon1.setTextColor(moodPalette.accentColor);
                    tvMenuAddon1.setBackgroundTintList(ColorStateList.valueOf(moodPalette.accentSoftColor));
                }
                if (tvMenuAddon2 != null) {
                    tvMenuAddon2.setText(menuSuggestion.addon2);
                    tvMenuAddon2.setTextColor(moodPalette.accentColor);
                    tvMenuAddon2.setBackgroundTintList(ColorStateList.valueOf(moodPalette.accentSoftColor));
                }
            }
            View.OnClickListener shareClick = v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                SantapMotion.animateSelectionPop(v);
                SharePlaceHelper.sharePlace(this, place, activeMood, repository.isCurrentRaining());
            };
            if (btnShareTop != null) {
                btnShareTop.setOnClickListener(shareClick);
            }
            if (btnShareBottom != null) {
                btnShareBottom.setOnClickListener(shareClick);
            }
            if (btnAiFeedbackNext != null) {
                btnAiFeedbackNext.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    SantapMotion.animateSelectionPop(btnAiFeedbackNext);
                    Place nextCandidate = findNextAlternativePlace(place);
                    if (nextCandidate == null) {
                        showAiSnackbar(stickyDetailBottomBar,
                                AiInteractiveFeedback.buildNextAlternativeNotice(null, activeMood), moodPalette);
                        return;
                    }
                    Toast.makeText(this,
                            AiInteractiveFeedback.buildNextAlternativeNotice(nextCandidate, activeMood),
                            Toast.LENGTH_SHORT).show();
                    Intent nextIntent = new Intent(this, PlaceDetailActivity.class);
                    nextIntent.putExtra(EXTRA_PLACE_ID, nextCandidate.getId());
                    nextIntent.putExtra(EXTRA_SHOW_AI_FEEDBACK, true);
                    startActivity(nextIntent);
                    finish();
                });
            }
            if (getIntent().getBooleanExtra(EXTRA_SHOW_AI_FEEDBACK, false) && stickyDetailBottomBar != null) {
                stickyDetailBottomBar.post(() -> showAiSnackbar(
                        stickyDetailBottomBar,
                        AiInteractiveFeedback.buildCardTapNotification(place, activeMood, repository.isCurrentRaining()),
                        moodPalette
                ));
            }
            chipCategory.setText(place.getCategory());
            tvPlaceName.setText(place.getName());
            tvPlaceAddress.setText(place.getAddress());
            tvPlaceSpecs.setText(place.getFormattedDistance() + " • " + place.getPriceLabel());

            int totalScore = place.getAiScore();
            String scoreTier = totalScore >= 75 ? "Sangat Cocok" : (totalScore >= 50 ? "Cukup Cocok" : "Alternatif");
            int scoreColorRes = totalScore >= 75 ? R.color.score_high
                    : (totalScore >= 50 ? R.color.score_medium : R.color.score_low);
            if (cardDetailScorePill != null) {
                cardDetailScorePill.setCardBackgroundColor(ContextCompat.getColor(this, scoreColorRes));
            }
            if (tvDetailScorePill != null) {
                tvDetailScorePill.setText("✦ " + totalScore + "% " + scoreTier);
            }
            tvDetailScore.setText("✦  MENGAPA AI MEMILIH TEMPAT INI (" + totalScore + "%)");
            tvDetailReason.setText(place.getAiReason());

            int moodPct = place.getAiMoodScore();
            int weatherPct = place.getAiWeatherScore();
            int distPct = place.getAiDistanceScore();
            boolean animateBars = !SantapMotion.isReducedMotion(this);
            if (progressFactorMood != null && tvFactorMoodVal != null) {
                progressFactorMood.setProgressCompat(moodPct, animateBars);
                tvFactorMoodVal.setText(moodPct + "%");
            }
            if (progressFactorWeather != null && tvFactorWeatherVal != null) {
                progressFactorWeather.setProgressCompat(weatherPct, animateBars);
                tvFactorWeatherVal.setText(weatherPct + "%");
            }
            if (progressFactorDistance != null && tvFactorDistanceVal != null) {
                progressFactorDistance.setProgressCompat(distPct, animateBars);
                tvFactorDistanceVal.setText(distPct + "%");
            }

            for (String tag : place.getVibeTags()) {
                Chip chip = new Chip(this);
                chip.setText(tag);
                chip.setClickable(false);
                cgVibeTags.addView(chip);
            }

            Location userLoc = new Location("user");
            userLoc.setLatitude(repository.getCurrentLat());
            userLoc.setLongitude(repository.getCurrentLon());
            Location placeLoc = new Location("place");
            placeLoc.setLatitude(place.getLatitude());
            placeLoc.setLongitude(place.getLongitude());
            targetBearing = (userLoc.bearingTo(placeLoc) + 360f) % 360f;

            updateFavoriteButtonText();
            btnToggleFavorite.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(btnToggleFavorite);
                repository.setPlaceFavorite(place, !place.isFavorite());
                updateFavoriteButtonText();
                Toast.makeText(this, place.isFavorite()
                        ? "Disimpan ke Favorit" : "Dihapus dari Favorit", Toast.LENGTH_SHORT).show();
            });

            btnRouteInMap.setOnClickListener(v -> {
                repository.setPendingRoutePlace(place);
                finish();
            });

            btnNavigate.setOnClickListener(v -> {
                Uri geoUri = Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                        place.getLatitude(), place.getLongitude(),
                        place.getLatitude(), place.getLongitude(), Uri.encode(place.getName())));
                Intent mapIntent = new Intent(Intent.ACTION_VIEW, geoUri);
                try {
                    startActivity(mapIntent);
                } catch (Exception e) {
                    Uri webUri = Uri.parse(String.format(Locale.US,
                            "https://www.google.com/maps/dir/?api=1&destination=%f,%f",
                            place.getLatitude(), place.getLongitude()));
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, webUri));
                    } catch (Exception ex) {
                        Toast.makeText(this, "Tidak dapat membuka aplikasi peta atau browser", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }
        hasCompassHardware = (accelerometer != null && magnetometer != null);
        if (!hasCompassHardware) {
            tvCompassAngle.setText("Kompas arah belum tersedia di HP ini");
            tvCompassStatus.setText("● Belum Tersedia di HP Ini");
            tvCompassStatus.setTextColor(ContextCompat.getColor(this, R.color.santap_danger));
        }
    }

    private void styleAiLikeButton(
            MaterialButton button,
            boolean liked,
            MoodVisualPalette.PaletteSpec palette
    ) {
        if (liked) {
            button.setText("✓ Selera Dipelajari AI");
            button.setBackgroundTintList(ColorStateList.valueOf(palette.accentColor));
            button.setTextColor(Color.WHITE);
        } else {
            button.setText("👍 Cocok Banget");
            button.setBackgroundTintList(ColorStateList.valueOf(palette.accentSoftColor));
            button.setTextColor(palette.accentColor);
        }
    }

    private Place findNextAlternativePlace(Place current) {
        List<Place> candidates = repository.getCulinaryPlacesSnapshot();
        if (candidates == null || candidates.size() <= 1) {
            return null;
        }
        int currentIndex = -1;
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i).getId() == current.getId()) {
                currentIndex = i;
                break;
            }
        }
        int nextIndex = (currentIndex >= 0 && currentIndex + 1 < candidates.size()) ? currentIndex + 1 : 0;
        Place candidate = candidates.get(nextIndex);
        return candidate.getId() != current.getId() ? candidate : null;
    }

    private void showAiSnackbar(View anchorView, String message, MoodVisualPalette.PaletteSpec palette) {
        if (anchorView == null || isFinishing()) {
            return;
        }
        Snackbar sb = Snackbar.make(anchorView, message, Snackbar.LENGTH_LONG);
        sb.setAnchorView(anchorView);
        sb.setBackgroundTint(palette.accentDeepColor);
        sb.setTextColor(Color.WHITE);
        sb.setTextMaxLines(3);
        sb.show();
    }

    private void updateFavoriteButtonText() {
        boolean isFav = place != null && place.isFavorite();
        btnToggleFavorite.setText(isFav ? "Tersimpan" : "Simpan");
        int primary = ContextCompat.getColor(this, R.color.santap_primary);
        int primarySoft = ContextCompat.getColor(this, R.color.santap_primary_soft);
        int surface = ContextCompat.getColor(this, R.color.santap_surface);
        int muted = ContextCompat.getColor(this, R.color.santap_text_muted);
        int border = ContextCompat.getColor(this, R.color.santap_border);
        btnToggleFavorite.setBackgroundTintList(ColorStateList.valueOf(isFav ? primarySoft : surface));
        btnToggleFavorite.setStrokeColor(ColorStateList.valueOf(isFav ? primary : border));
        btnToggleFavorite.setTextColor(isFav ? primary : muted);
        btnToggleFavorite.setIconTint(ColorStateList.valueOf(isFav ? primary : muted));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sensorManager != null && hasCompassHardware) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, accelReading, 0, accelReading.length);
            hasAccel = true;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, magnetReading, 0, magnetReading.length);
            hasMagnet = true;
        }

        if (hasAccel && hasMagnet) {
            boolean ok = SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading);
            if (ok) {
                SensorManager.getOrientation(rotationMatrix, orientationAngles);
                float rawAzimuthDeg = ((float) Math.toDegrees(orientationAngles[0]) + 360f) % 360f;
                if (!hasSmoothedAzimuth) {
                    smoothedAzimuth = rawAzimuthDeg;
                    hasSmoothedAzimuth = true;
                } else {
                    float diff = ((rawAzimuthDeg - smoothedAzimuth + 540f) % 360f) - 180f;
                    smoothedAzimuth = (smoothedAzimuth + COMPASS_LPF_ALPHA * diff + 360f) % 360f;
                }
                float needleRotation = (targetBearing - smoothedAzimuth + 360f) % 360f;
                ivCompassNeedle.setRotation(needleRotation);
                long now = SystemClock.uptimeMillis();
                if (now - lastCompassTextMs >= COMPASS_TEXT_THROTTLE_MS) {
                    lastCompassTextMs = now;
                    tvCompassAngle.setText(String.format(Locale.getDefault(),
                            "Arah HP: %.0f° • Arah Tujuan: %.0f°", smoothedAzimuth, targetBearing));
                }
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            if (accuracy == SensorManager.SENSOR_STATUS_ACCURACY_HIGH) {
                tvCompassStatus.setText("● Akurasi Tinggi");
                tvCompassStatus.setTextColor(ContextCompat.getColor(this, R.color.score_high));
            } else {
                tvCompassStatus.setText("● Kompas Siap Digunakan");
                tvCompassStatus.setTextColor(ContextCompat.getColor(this, R.color.score_medium));
            }
        }
    }
}
