package com.custom.glassfp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Built-in vector fingerprint icons. */
public final class IconPresetCatalog {
    public static final class Entry {
        public final int id;
        public final String ru;
        public final String en;
        public final boolean rom;

        Entry(int id, String ru, String en, boolean rom) {
            this.id = id;
            this.ru = ru;
            this.en = en;
            this.rom = rom;
        }

        public String title(boolean russian) { return russian ? ru : en; }
    }

    private static final List<Entry> ENTRIES;
    static {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry(0, "Pixel / Material You", "Pixel / Material You", true));
        l.add(new Entry(1, "Samsung One UI", "Samsung One UI", true));
        l.add(new Entry(2, "Xiaomi HyperOS / MIUI", "Xiaomi HyperOS / MIUI", true));
        l.add(new Entry(3, "OnePlus / OxygenOS", "OnePlus / OxygenOS", true));
        l.add(new Entry(4, "Nothing OS", "Nothing OS", true));
        l.add(new Entry(5, "ColorOS / Realme", "ColorOS / Realme", true));
        l.add(new Entry(6, "Vivo OriginOS", "Vivo OriginOS", true));
        l.add(new Entry(7, "Huawei HarmonyOS", "Huawei HarmonyOS", true));
        l.add(new Entry(8, "Кибер HUD", "Cyber HUD", false));
        l.add(new Entry(9, "Неоновое свечение", "Neon Glow", false));
        l.add(new Entry(10, "Жидкое стекло", "Liquid Glass Ring", false));
        l.add(new Entry(11, "Минимальная цель", "Minimal Target", false));
        l.add(new Entry(12, "Точка с ореолом", "Halo Dot", false));
        l.add(new Entry(13, "Скрытный тёмный", "Stealth Dark", false));
        ENTRIES = Collections.unmodifiableList(l);
    }

    private IconPresetCatalog() {}

    public static List<Entry> all() { return ENTRIES; }

    public static Entry findById(int id) {
        for (Entry e : ENTRIES) if (e.id == id) return e;
        return ENTRIES.get(0);
    }

    /** Cached vector geometry; drawing does not allocate objects. */
    public static final class Renderer {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path ridges = new Path();
        private final Path alternate = new Path();
        private final Path hud = new Path();
        private final RectF oval = new RectF();
        private final float[] dots;
        private final int dotCount;
        private final Shader pixelFill;
        private final Shader pearl;
        private final Shader glass;
        private final Shader azure;
        private final Shader soft;
        private float alpha = 1f;

        public Renderer() {
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            // Fingerprint ridges as broken, vertically elongated loops.
            for (int i = 0; i < 6; i++) {
                float rx = 0.10f + i * 0.115f;
                float ry = 0.14f + i * 0.125f;
                oval.set(-rx, -ry - 0.03f, rx, ry - 0.03f);
                Path target = (i % 2 == 0) ? ridges : alternate;
                if (i == 0) {
                    target.moveTo(0f, 0.30f);
                    target.cubicTo(-0.02f, 0.12f, -0.10f, 0.08f, -0.10f, -0.03f);
                    target.cubicTo(-0.10f, -0.22f, 0.10f, -0.22f, 0.10f, -0.03f);
                    target.cubicTo(0.10f, 0.10f, 0.07f, 0.20f, 0.04f, 0.30f);
                } else {
                    float start = 150f + (i % 3) * 12f;
                    float gap1 = 28f + i * 3f;
                    target.arcTo(oval, start, 150f - gap1 * 0.3f, true);
                    target.arcTo(oval, start + 180f, 125f - (i % 2) * 20f, true);
                }
            }
            // Corner brackets and crosshair ticks.
            for (int k = 0; k < 4; k++) {
                float sx = (k == 0 || k == 3) ? -1f : 1f;
                float sy = k < 2 ? -1f : 1f;
                hud.moveTo(sx * 0.88f, sy * 0.52f);
                hud.lineTo(sx * 0.88f, sy * 0.88f);
                hud.lineTo(sx * 0.52f, sy * 0.88f);
            }
            hud.moveTo(0f, -0.98f); hud.lineTo(0f, -0.84f);
            hud.moveTo(0f, 0.84f); hud.lineTo(0f, 0.98f);
            hud.moveTo(-0.98f, 0f); hud.lineTo(-0.84f, 0f);
            hud.moveTo(0.84f, 0f); hud.lineTo(0.98f, 0f);

            float[] tmp = new float[800];
            int n = 0;
            for (int i = 0; i < 6; i++) {
                float rx = 0.10f + i * 0.125f;
                float ry = 0.14f + i * 0.13f;
                int count = 8 + i * 6;
                for (int j = 0; j < count; j++) {
                    float a = (float) (Math.PI * (0.72 + 1.56 * j / (count - 1.0)));
                    if ((j + i * 2) % 9 == 4) continue;
                    if (n + 2 <= tmp.length) {
                        tmp[n++] = (float) Math.cos(a) * rx;
                        tmp[n++] = (float) Math.sin(a) * ry - 0.03f;
                    }
                }
            }
            dots = new float[n];
            System.arraycopy(tmp, 0, dots, 0, n);
            dotCount = n;

            pixelFill = new RadialGradient(0f, 0f, 1f, 0xFF304A70, 0xFF1C2B44, Shader.TileMode.CLAMP);
            pearl = new SweepGradient(0f, 0f, new int[]{0xFFF8E8FF, 0xFFBDEFFF, 0xFFE4FFE9, 0xFFFFF1D6, 0xFFF8E8FF}, null);
            glass = new LinearGradient(-0.8f, -0.9f, 0.8f, 0.9f,
                new int[]{0x66FFFFFF, 0x14FFFFFF, 0x08FFFFFF, 0x40FFFFFF}, null, Shader.TileMode.CLAMP);
            azure = new RadialGradient(0f, 0f, 1f, new int[]{0x003D9BFF, 0x303D9BFF, 0x003D9BFF},
                new float[]{0f, 0.78f, 1f}, Shader.TileMode.CLAMP);
            soft = new RadialGradient(0f, 0f, 1f, new int[]{0xAA35D6A0, 0x4435D6A0, 0x0035D6A0},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        }

        public void draw(Canvas c, int id, float cx, float cy, float radius, float opacity) {
            if (radius <= 0f || opacity <= 0f) return;
            alpha = Math.max(0f, Math.min(1f, opacity));
            int save = c.save();
            c.translate(cx, cy);
            c.scale(radius, radius);
            switch (findById(id).id) {
                case 0:
                    shaderCircle(c, pixelFill, 0.98f);
                    finger(c, 0xFFD6E6FF, 0xFFD6E6FF, 0.058f, 1f);
                    break;
                case 1:
                    finger(c, 0xFFF4F7FF, 0xFFDDE5F5, 0.075f, 0.12f);
                    finger(c, 0xFFF4F7FF, 0xFFE6ECF8, 0.027f, 1f);
                    break;
                case 2:
                    finger(c, 0xFF00CFFF, 0xFF00A8FF, 0.14f, 0.20f);
                    finger(c, 0xFF35DCFF, 0xFFFFFFFF, 0.045f, 1f);
                    break;
                case 3:
                    ring(c, 0.91f, 0xFFEB0028, 0.045f, 1f);
                    finger(c, 0xFFF5F5F5, 0xFFFF3B4E, 0.043f, 0.86f);
                    break;
                case 4:
                    stroke(0xFFFFFFFF, 0.064f, 1f);
                    c.drawPoints(dots, 0, dotCount, paint);
                    fill(0xFFE53935, 1f);
                    c.drawCircle(0.72f, 0.72f, 0.065f, paint);
                    break;
                case 5:
                    shaderCircle(c, soft, 1f);
                    ring(c, 0.86f, 0xFF6CF0C2, 0.035f, 0.75f);
                    finger(c, 0xFFEFFFF8, 0xFFB5F5DF, 0.040f, 0.78f);
                    break;
                case 6:
                    paint.setShader(pearl);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(0.085f);
                    paint.setAlpha(Math.round(255 * alpha));
                    c.drawCircle(0f, 0f, 0.88f, paint);
                    paint.setShader(null);
                    finger(c, 0xFFF3ECFF, 0xFFD8F4FF, 0.025f, 0.76f);
                    break;
                case 7:
                    shaderCircle(c, azure, 1f);
                    ring(c, 0.88f, 0xFF168CFF, 0.13f, 0.25f);
                    ring(c, 0.88f, 0xFF3DA9FF, 0.045f, 1f);
                    finger(c, 0xFF8ED0FF, 0xFF4FB0FF, 0.038f, 0.78f);
                    break;
                case 8:
                    stroke(0xFF00F0FF, 0.045f, 1f);
                    c.drawPath(hud, paint);
                    finger(c, 0xFF00F0FF, 0xFF00F0FF, 0.12f, 0.72f, 0.18f);
                    finger(c, 0xFF55F6FF, 0xFFFF3CAC, 0.034f, 0.72f);
                    stroke(0xFFFF3CAC, 0.018f, 0.85f);
                    c.drawLine(-0.72f, 0.05f, 0.72f, 0.05f, paint);
                    break;
                case 9:
                    finger(c, 0xFF00E5FF, 0xFFFF00CC, 0.16f, 1f, 0.18f);
                    finger(c, 0xFF00E5FF, 0xFFFF00CC, 0.095f, 1f, 0.35f);
                    finger(c, 0xFF8FF8FF, 0xFFFF8FE8, 0.042f, 1f);
                    break;
                case 10:
                    shaderCircle(c, glass, 0.86f);
                    ring(c, 0.86f, 0xFFFFFFFF, 0.035f, 0.75f);
                    stroke(0xFFFFFFFF, 0.055f, 0.95f);
                    oval.set(-0.70f, -0.70f, 0.70f, 0.70f);
                    c.drawArc(oval, 205f, 65f, false, paint);
                    stroke(0xFFFFFFFF, 0.025f, 0.55f);
                    c.drawArc(oval, 30f, 40f, false, paint);
                    break;
                case 11:
                    ring(c, 0.62f, 0xFFFFFFFF, 0.040f, 1f);
                    stroke(0xFFFFFFFF, 0.040f, 1f);
                    c.drawLine(0f, -0.92f, 0f, -0.40f, paint);
                    c.drawLine(0f, 0.40f, 0f, 0.92f, paint);
                    c.drawLine(-0.92f, 0f, -0.40f, 0f, paint);
                    c.drawLine(0.40f, 0f, 0.92f, 0f, paint);
                    fill(0xFFFFFFFF, 1f);
                    c.drawCircle(0f, 0f, 0.07f, paint);
                    break;
                case 12:
                    fill(0xFFB8D4FF, 0.10f);
                    c.drawCircle(0f, 0f, 0.88f, paint);
                    fill(0xFFB8D4FF, 0.16f);
                    c.drawCircle(0f, 0f, 0.58f, paint);
                    ring(c, 0.72f, 0xFFDCE8FF, 0.025f, 0.65f);
                    fill(0xFFFFFFFF, 1f);
                    c.drawCircle(0f, 0f, 0.20f, paint);
                    break;
                case 13:
                default:
                    fill(0xFF08090C, 0.88f);
                    c.drawCircle(0f, 0f, 0.96f, paint);
                    ring(c, 0.94f, 0xFF3A3F48, 0.025f, 0.8f);
                    finger(c, 0xFF555B66, 0xFF454A54, 0.035f, 0.85f);
                    break;
            }
            c.restoreToCount(save);
        }

        private void stroke(int color, float width, float opacity) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setColor(color);
            paint.setAlpha(Math.round(Color.alpha(color) * alpha * opacity));
        }

        private void fill(int color, float opacity) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha(Math.round(Color.alpha(color) * alpha * opacity));
        }

        private void ring(Canvas c, float r, int color, float width, float opacity) {
            stroke(color, width, opacity);
            c.drawCircle(0f, 0f, r, paint);
        }

        private void shaderCircle(Canvas c, Shader shader, float r) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setAlpha(Math.round(255 * alpha));
            paint.setShader(shader);
            c.drawCircle(0f, 0f, r, paint);
            paint.setShader(null);
        }

        private void finger(Canvas c, int a, int b, float width, float scale) {
            finger(c, a, b, width, scale, 1f);
        }

        private void finger(Canvas c, int a, int b, float width, float scale, float opacity) {
            int save = c.save();
            c.scale(scale, scale);
            stroke(a, width / scale, opacity);
            c.drawPath(ridges, paint);
            stroke(b, width / scale, opacity);
            c.drawPath(alternate, paint);
            c.restoreToCount(save);
        }
    }
}
