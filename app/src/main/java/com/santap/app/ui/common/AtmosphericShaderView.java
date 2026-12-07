package com.santap.app.ui.common;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

/**
 * Latar gradien atmosferik adaptif cuaca & waktu berbasis logika Paper MeshGradient.
 * Menggunakan AGSL RuntimeShader pada Android 13+ (API 33+) dan otomatis fallback ke
 * LinearGradient halus pada Android 7-12 (minSdk 24). Menghormati reduced motion serta
 * menghentikan animator otomatis saat View keluar layar (lifecycle hygiene).
 */
public class AtmosphericShaderView extends View {

    private static final String MESH_GRADIENT_AGSL =
            "uniform float2 u_resolution;\n" +
            "uniform float u_time;\n" +
            "uniform float u_distortion;\n" +
            "uniform float u_swirl;\n" +
            "uniform float u_grainOverlay;\n" +
            "uniform float4 u_color0;\n" +
            "uniform float4 u_color1;\n" +
            "uniform float4 u_color2;\n" +
            "uniform float4 u_color3;\n" +
            "\n" +
            "float2 rotate2d(float2 uv, float th) {\n" +
            "    float c = cos(th);\n" +
            "    float s = sin(th);\n" +
            "    return float2x2(c, s, -s, c) * uv;\n" +
            "}\n" +
            "\n" +
            "float hash21(float2 p) {\n" +
            "    p = fract(p * float2(0.3183099, 0.3678794)) + 0.1;\n" +
            "    p += dot(p, p + 19.19);\n" +
            "    return fract(p.x * p.y);\n" +
            "}\n" +
            "\n" +
            "float valueNoise(float2 st) {\n" +
            "    float2 i = floor(st);\n" +
            "    float2 f = fract(st);\n" +
            "    float a = hash21(i);\n" +
            "    float b = hash21(i + float2(1.0, 0.0));\n" +
            "    float c = hash21(i + float2(0.0, 1.0));\n" +
            "    float d = hash21(i + float2(1.0, 1.0));\n" +
            "    float2 u = f * f * (3.0 - 2.0 * f);\n" +
            "    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);\n" +
            "}\n" +
            "\n" +
            "float2 spotPosition(int i, float t) {\n" +
            "    float fi = float(i);\n" +
            "    float a = fi * 0.37;\n" +
            "    float b = 0.6 + fract(fi / 3.0) * 0.9;\n" +
            "    float c = 0.8 + fract((fi + 1.0) / 4.0);\n" +
            "    return 0.5 + 0.5 * float2(sin(t * b + a), cos(t * c + a * 1.5));\n" +
            "}\n" +
            "\n" +
            "half4 main(float2 fragCoord) {\n" +
            "    float2 uv = fragCoord / max(u_resolution, float2(1.0));\n" +
            "    float t = 0.35 * (u_time + 41.5);\n" +
            "    float radius = smoothstep(0.0, 1.0, length(uv - 0.5));\n" +
            "    float center = 1.0 - radius;\n" +
            "    for (float i = 1.0; i <= 2.0; i += 1.0) {\n" +
            "        uv.x += u_distortion * center / i * sin(t + i * 0.4 * smoothstep(0.0, 1.0, uv.y))\n" +
            "              * cos(0.2 * t + i * 2.4 * smoothstep(0.0, 1.0, uv.y));\n" +
            "        uv.y += u_distortion * center / i * cos(t + i * 2.0 * smoothstep(0.0, 1.0, uv.x));\n" +
            "    }\n" +
            "    float2 uvRot = rotate2d(uv - 0.5, -3.0 * u_swirl * radius) + 0.5;\n" +
            "    float4 palette[4];\n" +
            "    palette[0] = u_color0;\n" +
            "    palette[1] = u_color1;\n" +
            "    palette[2] = u_color2;\n" +
            "    palette[3] = u_color3;\n" +
            "    float3 col = float3(0.0);\n" +
            "    float totalW = 0.0;\n" +
            "    for (int i = 0; i < 4; i++) {\n" +
            "        float dist = pow(length(uvRot - spotPosition(i, t)), 3.2);\n" +
            "        float w = 1.0 / (dist + 0.002);\n" +
            "        col += palette[i].rgb * w;\n" +
            "        totalW += w;\n" +
            "    }\n" +
            "    col /= max(0.0001, totalW);\n" +
            "    if (u_grainOverlay > 0.0) {\n" +
            "        float g = valueNoise(fragCoord * 0.55);\n" +
            "        col = mix(col, float3(step(0.5, g)), clamp(0.14 * u_grainOverlay, 0.0, 0.16));\n" +
            "    }\n" +
            "    col += (1.0 / 256.0) * (hash21(fragCoord) - 0.5);\n" +
            "    return half4(clamp(col, 0.0, 1.0), 1.0);\n" +
            "}\n";

    // Palet kontras tinggi (>= 5:1 untuk teks putih di atasnya)
    private static final int[] PALETTE_WARM_DAY = new int[]{
            0xFF8F2D06, 0xFFC84300, 0xFFE06824, 0xFFA63604
    };
    private static final int[] PALETTE_RAINY = new int[]{
            0xFF1F3642, 0xFF2B4C5B, 0xFF3E616E, 0xFF7C3B1F
    };
    private static final int[] PALETTE_NIGHT = new int[]{
            0xFF1D1821, 0xFF2E232F, 0xFF5D2D19, 0xFF8E350D
    };
    private static final int[] PALETTE_CALM_STRES = new int[]{
            0xFF102E38, 0xFF1A5E63, 0xFF247A78, 0xFF18364A
    };
    private static final int[] PALETTE_FRESH_SENANG = new int[]{
            0xFF11472A, 0xFF15763B, 0xFF289252, 0xFF1A5C38
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int[] currentPalette = PALETTE_WARM_DAY;
    private float currentTime = 0f;
    private ValueAnimator timeAnimator;

    @Nullable
    private Object agslRenderer; // AgslRenderer pada API 33+, null pada API < 33

    public AtmosphericShaderView(@NonNull Context context) {
        super(context);
        init();
    }

    public AtmosphericShaderView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AtmosphericShaderView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                agslRenderer = new AgslRenderer(MESH_GRADIENT_AGSL);
            } catch (Throwable ignored) {
                agslRenderer = null;
            }
        }
        applyPaletteToShader();
    }

    public void setAtmosphere(boolean isRaining, boolean isDay) {
        setMoodAtmosphere(null, isRaining, isDay);
    }

    public void setMoodAtmosphere(@Nullable String mood, boolean isRaining, boolean isDay) {
        MoodVisualPalette.ThemeMode mode = MoodVisualPalette.resolveThemeMode(mood);
        int[] target;
        if (mode == MoodVisualPalette.ThemeMode.CALM) {
            target = PALETTE_CALM_STRES;
        } else if (mode == MoodVisualPalette.ThemeMode.FRESH) {
            target = PALETTE_FRESH_SENANG;
        } else if (isRaining) {
            target = PALETTE_RAINY;
        } else if (!isDay) {
            target = PALETTE_NIGHT;
        } else {
            target = PALETTE_WARM_DAY;
        }
        if (target == currentPalette) {
            return;
        }
        currentPalette = target;
        applyPaletteToShader();
        invalidate();
    }

    private void applyPaletteToShader() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslRenderer instanceof AgslRenderer) {
            AgslRenderer renderer = (AgslRenderer) agslRenderer;
            renderer.setPalette(currentPalette);
            paint.setShader(renderer.shader);
        } else if (getWidth() > 0 && getHeight() > 0) {
            paint.setShader(new LinearGradient(
                    0f, 0f, getWidth(), getHeight(),
                    new int[]{currentPalette[0], currentPalette[1], currentPalette[2]},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            ));
        } else {
            paint.setShader(null);
            paint.setColor(currentPalette[1]);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslRenderer instanceof AgslRenderer) {
            ((AgslRenderer) agslRenderer).setResolution(w, h);
        }
        applyPaletteToShader();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslRenderer instanceof AgslRenderer) {
            ((AgslRenderer) agslRenderer).setTime(currentTime);
        }
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), paint);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimationIfAllowed();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            startAnimationIfAllowed();
        } else {
            stopAnimation();
        }
    }

    private void startAnimationIfAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || agslRenderer == null) {
            return;
        }
        if (isReducedMotion()) {
            stopAnimation();
            currentTime = 0f;
            invalidate();
            return;
        }
        if (timeAnimator != null && timeAnimator.isRunning()) {
            return;
        }
        timeAnimator = ValueAnimator.ofFloat(0f, 62.83185f);
        timeAnimator.setDuration(48000L);
        timeAnimator.setRepeatCount(ValueAnimator.INFINITE);
        timeAnimator.setInterpolator(new LinearInterpolator());
        timeAnimator.addUpdateListener(anim -> {
            currentTime = (float) anim.getAnimatedValue();
            invalidate();
        });
        timeAnimator.start();
    }

    private void stopAnimation() {
        if (timeAnimator != null) {
            timeAnimator.cancel();
            timeAnimator = null;
        }
    }

    private boolean isReducedMotion() {
        try {
            float scale = Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
            return scale <= 0f;
        } catch (Exception ignored) {
            return false;
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private static final class AgslRenderer {
        final RuntimeShader shader;

        AgslRenderer(String agslSource) {
            this.shader = new RuntimeShader(agslSource);
            this.shader.setFloatUniform("u_distortion", 0.52f);
            this.shader.setFloatUniform("u_swirl", 0.20f);
            this.shader.setFloatUniform("u_grainOverlay", 0.08f);
            this.shader.setFloatUniform("u_resolution", 1080f, 320f);
            this.shader.setFloatUniform("u_time", 0f);
        }

        void setResolution(float w, float h) {
            shader.setFloatUniform("u_resolution", w, h);
        }

        void setTime(float t) {
            shader.setFloatUniform("u_time", t);
        }

        void setPalette(int[] colors) {
            for (int i = 0; i < 4 && i < colors.length; i++) {
                int c = colors[i];
                shader.setFloatUniform(
                        "u_color" + i,
                        Color.red(c) / 255f,
                        Color.green(c) / 255f,
                        Color.blue(c) / 255f,
                        1.0f
                );
            }
        }
    }
}
