package com.santap.app.ui.common;

import android.content.Context;
import android.provider.Settings;
import android.view.View;
import android.view.animation.PathInterpolator;

import androidx.annotation.Nullable;

/**
 * Helper mikro-interaksi terpusat berdasarkan preset motion-primitives-android
 * (ibelick/motion-primitives) untuk Android Views Java 11.
 * Selalu menggunakan properti GPU-friendly (alpha, translationY, scaleX/Y) dan
 * mematuhi Settings.Global.ANIMATOR_DURATION_SCALE (reduced motion).
 */
public final class SantapMotion {

    public static final long DURATION_FAST_MS = 200L;
    public static final long DURATION_LIST_ITEM_MS = 240L;
    public static final long DURATION_ENTRANCE_MS = 300L;
    public static final long STAGGER_ITEM_MS = 45L;
    public static final int MAX_STAGGER_INDEX = 5;

    private static final PathInterpolator EASE_OUT_EXPO =
            new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
    private static final PathInterpolator EASE_SPRING_SNAPPY =
            new PathInterpolator(0.20f, 0.90f, 0.30f, 1.08f);

    private SantapMotion() {
    }

    public static boolean isReducedMotion(@Nullable Context context) {
        if (context == null) {
            return true;
        }
        try {
            float scale = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
            return scale <= 0f;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Stagger halus masuknya item kartu daftar (animated-group preset, maks 5 item pertama).
     */
    public static void animateListItemEntrance(@Nullable View view, int position) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (isReducedMotion(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        float offsetPx = 18f * view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        long delay = Math.min(Math.max(position, 0), MAX_STAGGER_INDEX) * STAGGER_ITEM_MS;
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delay)
                .setDuration(DURATION_LIST_ITEM_MS)
                .setInterpolator(EASE_OUT_EXPO)
                .start();
    }

    /**
     * Mikro-interaksi pop lembut saat mood card / tombol utama dipilih (toolbar-dynamic feel).
     */
    public static void animateSelectionPop(@Nullable View view) {
        if (view == null || isReducedMotion(view.getContext())) {
            return;
        }
        view.animate().cancel();
        view.setScaleX(0.95f);
        view.setScaleY(0.95f);
        view.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(DURATION_FAST_MS)
                .setInterpolator(EASE_SPRING_SNAPPY)
                .start();
    }

    /**
     * Animasi masuk tenang untuk elemen hero/brand (Splash / Login).
     */
    public static void animateHeroEntrance(@Nullable View view, long delayMs) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (isReducedMotion(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        float offsetPx = 16f * view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(DURATION_ENTRANCE_MS)
                .setInterpolator(EASE_OUT_EXPO)
                .start();
    }
}
