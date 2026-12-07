package com.santap.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.SessionManager;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.main.MainActivity;

public class SplashActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable navigateRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SantapRepository repository = SantapRepository.getInstance();
        repository.ensureWeatherCacheLoaded(this);
        repository.restoreThemePreference(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        TextView tvSplashGpsPill = findViewById(R.id.tvSplashGpsPill);
        TextView tvSplashWeatherPill = findViewById(R.id.tvSplashWeatherPill);
        TextView tvSplashAiPill = findViewById(R.id.tvSplashAiPill);
        if (tvSplashGpsPill != null) {
            tvSplashGpsPill.setText("●  Lokasi: " + repository.getCurrentLocationSource());
        }
        if (tvSplashWeatherPill != null) {
            tvSplashWeatherPill.setText("●  Open-Meteo: " + repository.getCurrentWeatherSummary());
        }
        if (tvSplashAiPill != null) {
            tvSplashAiPill.setText("●  Hybrid AI On-Device Siap (< 40 ms)");
        }

        SantapMotion.animateHeroEntrance(findViewById(R.id.centerBrand), 40L);
        SantapMotion.animateHeroEntrance(findViewById(R.id.cardSplashReadiness), 140L);

        SessionManager sessionManager = new SessionManager(this);
        navigateRunnable = () -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            Intent intent = sessionManager.isLoggedIn()
                    ? new Intent(SplashActivity.this, MainActivity.class)
                    : new Intent(SplashActivity.this, LoginActivity.class);
            startActivity(intent);
            finish();
        };
        handler.postDelayed(navigateRunnable, 900);
    }

    @Override
    protected void onDestroy() {
        if (navigateRunnable != null) {
            handler.removeCallbacks(navigateRunnable);
        }
        super.onDestroy();
    }
}
