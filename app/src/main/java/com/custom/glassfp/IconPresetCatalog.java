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

/** Built-in 100% opaque circular fingerprint icons (each fully covers the stock lockscreen icon). */
public final class IconPresetCatalog {
    public static final class Entry {
        public final int id;
        public final String ru;
        public final String en;
        public final boolean rom;
        /** 0 = ROM styles, 1 = cyber / neon, 2 = minimal. */
        public final int category;

        Entry(int id, String ru, String en, int category) {
            this.id = id;
            this.ru = ru;
            this.en = en;
            this.category = category;
            this.rom = category == CAT_ROM;
        }

        public String title(boolean russian) { return russian ? ru : en; }
    }

    public static final int CAT_ROM = 0;
    public static final int CAT_GAMING = 1;
    public static final int CAT_ART = 2;
    public static final int COUNT = 16;

    private static final List<Entry> ENTRIES;
    static {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry(0, "Pixel Обсидиан", "Pixel Obsidian", CAT_ROM));
        l.add(new Entry(1, "One UI Полночь", "One UI Midnight", CAT_ROM));
        l.add(new Entry(2, "HyperOS Оникс", "HyperOS Onyx", CAT_ROM));
        l.add(new Entry(3, "OnePlus McLaren", "OnePlus McLaren", CAT_ROM));
        l.add(new Entry(4, "Nothing Точки (чёрный)", "Nothing Dot Black", CAT_ROM));
        l.add(new Entry(5, "Nothing Точки (белый)", "Nothing Dot White", CAT_ROM));
        l.add(new Entry(6, "ColorOS Изумруд", "ColorOS Emerald", CAT_ROM));
        l.add(new Entry(7, "OriginOS Жемчуг", "OriginOS Pearl", CAT_ROM));
        l.add(new Entry(8, "HarmonyOS Лазурь", "HarmonyOS Azure", CAT_ROM));
        l.add(new Entry(9, "Xiaomi Ultra Золото", "Xiaomi Ultra Gold", CAT_ROM));
        l.add(new Entry(10, "ROG Тактический", "ROG Tactical", CAT_GAMING));
        l.add(new Entry(11, "RedMagic Ядро", "RedMagic Core", CAT_GAMING));
        l.add(new Entry(12, "Кибер Неон", "Cyber Neon", CAT_GAMING));
        l.add(new Entry(13, "Touch ID Багровый", "Touch ID Crimson", CAT_ART));
        l.add(new Entry(14, "Сакура Ночь", "Sakura Night", CAT_ART));
        l.add(new Entry(15, "Стелс Карбон", "Stealth Carbon", CAT_ART));
        ENTRIES = Collections.unmodifiableList(l);
    }

    private IconPresetCatalog() {}

    public static List<Entry> all() { return ENTRIES; }

    /** Out-of-range IDs (e.g. presets saved by older versions with 28 icons) fall back to 0. */
    public static int normalizeId(int id) {
        return id >= 0 && id < ENTRIES.size() ? id : 0;
    }

    public static Entry findById(int id) {
        return ENTRIES.get(normalizeId(id));
    }

    /** Every icon paints an opaque background disc of this radius (in icon-radius units) first. */
    public static final float DISC_RADIUS = 0.99f;

    public static final class Renderer {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path ridges = new Path();
        private final Path alternate = new Path();
        private final Path hud = new Path();
        private final RectF oval = new RectF();
        private final Path hex = new Path();
        private final Path petal = new Path();
        private final float[] ringDots;
        private final int ringDotCount;
        private final float[] dots;
        private final int dotCount;
        private final Shader pixelFill;
        private final Shader pearl;
        private final Shader glass;
        private final Shader azure;
        private final Shader soft;
        private float alpha = 1f;

        private final Path disc = new Path();
        private final Path hudInner = new Path();
        private Shader pearlOpaque;

        public Renderer() {
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int k = 0; k < 6; k++) {
                double a = Math.PI / 6.0 + k * Math.PI / 3.0;
                float hx = (float) Math.cos(a) * 0.94f;
                float hy = (float) Math.sin(a) * 0.94f;
                if (k == 0) hex.moveTo(hx, hy); else hex.lineTo(hx, hy);
            }
            hex.close();
            petal.moveTo(0f, -0.70f);
            petal.cubicTo(0.20f, -0.86f, 0.20f, -1.02f, 0f, -1.00f);
            petal.cubicTo(-0.20f, -1.02f, -0.20f, -0.86f, 0f, -0.70f);
            petal.close();
            float[] rd = new float[48 * 2];
            for (int j = 0; j < 48; j++) {
                double a = j * Math.PI * 2.0 / 48.0;
                rd[j * 2] = (float) Math.cos(a) * 0.90f;
                rd[j * 2 + 1] = (float) Math.sin(a) * 0.90f;
            }
            ringDots = rd;
            ringDotCount = rd.length;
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
                    disc.addCircle(0f, 0f, DISC_RADIUS, Path.Direction.CW);
            for (int k = 0; k < 4; k++) {
                float sx = (k == 0 || k == 3) ? -1f : 1f;
                float sy = k < 2 ? -1f : 1f;
                hudInner.moveTo(sx * 0.80f, sy * 0.60f);
                hudInner.lineTo(sx * 0.80f, sy * 0.80f);
                hudInner.lineTo(sx * 0.60f, sy * 0.80f);
            }
            pearlOpaque = new SweepGradient(0f, 0f, new int[]{0xFFF8E8FF, 0xFFBDEFFF, 0xFFE4FFE9, 0xFFFFF1D6, 0xFFF8E8FF}, null);
}

        /** Opaque base colors, index == icon id. All 0xFF...... */
        static final int[] BASE = {
            0xFF111318, 0xFF0B1324, 0xFF0A0D12, 0xFF12100E, 0xFF000000, 0xFFF2F2F2, 0xFF071A17, 0xFF14182B,
            0xFF08162B, 0xFF0E0D0B, 0xFF120C14, 0xFF09141C, 0xFF12091F, 0xFF0A0A0C, 0xFF1C0E18, 0xFF16181D
        };

        public void draw(Canvas c, int id, float cx, float cy, float radius, float opacity) {
            if (radius <= 0f || opacity <= 0f) return;
            alpha = Math.max(0f, Math.min(1f, opacity));
            int icon = normalizeId(id);
            int save = c.save();
            c.translate(cx, cy);
            c.scale(radius, radius);
            // 1) Solid 100% opaque disc first: hides the stock fingerprint underneath completely.
            fill(BASE[icon], 1f);
            c.drawCircle(0f, 0f, DISC_RADIUS, paint);
            // 2) Clip decorations to the disc so nothing spills outside.
            c.clipPath(disc);
            switch (icon) {
                case 0: // Pixel Obsidian
                    ring(c, 0.93f, 0xFF3A3D4A, 0.022f, 1f);
                    finger(c, 0xFFE6E1FF, 0xFFF4F1FF, 0.052f, 0.92f);
                    break;
                case 1: // One UI Midnight
                    ring(c, 0.92f, 0xFF1E3A66, 0.020f, 1f);
                    finger(c, 0xFF9FD4FF, 0xFFD8EEFF, 0.060f, 0.92f);
                    break;
                case 2: // HyperOS Onyx
                    ring(c, 0.93f, 0xFF00C8FF, 0.026f, 1f);
                    finger(c, 0xFF6FE3FF, 0xFFFFFFFF, 0.052f, 0.90f);
                    break;
                case 3: // OnePlus McLaren
                    ring(c, 0.91f, 0xFFFF8000, 0.050f, 1f);
                    stroke(0xFF47C7FC, 0.034f, 1f);
                    oval.set(-0.91f, -0.91f, 0.91f, 0.91f);
                    c.drawArc(oval, 118f, 34f, false, paint);
                    finger(c, 0xFFFFFFFF, 0xFFFFB266, 0.050f, 0.76f);
                    break;
                case 4: // Nothing Dot Black
                    stroke(0xFFFFFFFF, 0.066f, 1f);
                    c.drawPoints(dots, 0, dotCount, paint);
                    fill(0xFFE53935, 1f);
                    c.drawCircle(0.66f, 0.66f, 0.070f, paint);
                    break;
                case 5: // Nothing Dot White
                    ring(c, 0.93f, 0xFFD0D0D0, 0.020f, 1f);
                    stroke(0xFF0A0A0A, 0.066f, 1f);
                    c.drawPoints(dots, 0, dotCount, paint);
                    fill(0xFFE53935, 1f);
                    c.drawCircle(0.66f, 0.66f, 0.070f, paint);
                    break;
                case 6: // ColorOS Emerald
                    ring(c, 0.90f, 0xFF1FBF8F, 0.10f, 0.30f);
                    ring(c, 0.90f, 0xFF3FE0AC, 0.036f, 1f);
                    finger(c, 0xFFFFFFFF, 0xFFC8F8E6, 0.048f, 0.78f);
                    break;
                case 7: // OriginOS Pearl
                    paint.setShader(pearlOpaque);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(0.070f);
                    paint.setAlpha(Math.round(255 * alpha));
                    c.drawCircle(0f, 0f, 0.89f, paint);
                    paint.setShader(null);
                    finger(c, 0xFFE8E8F4, 0xFFC9D2E6, 0.044f, 0.76f);
                    break;
                case 8: // HarmonyOS Azure
                    ring(c, 0.89f, 0xFF168CFF, 0.12f, 0.30f);
                    ring(c, 0.89f, 0xFF3DA9FF, 0.042f, 1f);
                    finger(c, 0xFFB6E1FF, 0xFF7FC8FF, 0.046f, 0.76f);
                    break;
                case 9: // Xiaomi Ultra Gold
                    ring(c, 0.91f, 0xFFE0B15A, 0.040f, 1f);
                    ring(c, 0.85f, 0xFFFFE7BE, 0.012f, 0.85f);
                    finger(c, 0xFFFFF3DC, 0xFFFFE2B0, 0.046f, 0.72f);
                    break;
                case 10: // ROG Tactical
                    stroke(0xFFFF2D6F, 0.050f, 1f);
                    c.drawPath(hud, paint);
                    stroke(0xFFB44CFF, 0.022f, 1f);
                    c.drawPath(hudInner, paint);
                    finger(c, 0xFFFF5C8F, 0xFFFFD6E4, 0.044f, 0.70f);
                    break;
                case 11: // RedMagic Core
                    stroke(0xFF00E5FF, 0.060f, 1f);
                    for (int k = 0; k < 6; k++) {
                        oval.set(-0.88f, -0.88f, 0.88f, 0.88f);
                        c.drawArc(oval, k * 60f + 8f, 44f, false, paint);
                    }
                    ring(c, 0.76f, 0xFFFF2A4D, 0.018f, 1f);
                    finger(c, 0xFFE6FDFF, 0xFF7DF3FF, 0.046f, 0.66f);
                    break;
                case 12: // Cyber Neon
                    ring(c, 0.92f, 0xFF00F0FF, 0.030f, 1f);
                    ring(c, 0.86f, 0xFFFF3CAC, 0.014f, 1f);
                    finger(c, 0xFF00E5FF, 0xFFFF5CC8, 0.050f, 0.74f);
                    break;
                case 13: // Touch ID Crimson
                    ring(c, 0.93f, 0xFFC9CDD6, 0.022f, 1f);
                    finger(c, 0xFFFF3B5C, 0xFFFF7A90, 0.056f, 0.86f);
                    break;
                case 14: // Sakura Night
                    ring(c, 0.91f, 0xFFFF9CC8, 0.030f, 1f);
                    for (int k = 0; k < 5; k++) {
                        int layer = c.save();
                        c.rotate(k * 72f);
                        fill(0xFFFFB7D5, 1f);
                        c.scale(0.16f, 0.16f);
                        c.translate(0f, -5.25f);
                        c.drawPath(petal, paint);
                        c.restoreToCount(layer);
                    }
                    finger(c, 0xFFFFD6E8, 0xFFFFC2DC, 0.046f, 0.70f);
                    break;
                case 15: // Stealth Carbon
                default:
                    ring(c, 0.90f, 0xFFB8BEC9, 0.018f, 0.9f);
                    finger(c, 0xFFD5DAE2, 0xFFAEB5C1, 0.046f, 0.84f);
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
            int layer = c.save();
            c.scale(scale, scale);
            stroke(a, width / scale, opacity);
            c.drawPath(ridges, paint);
            stroke(b, width / scale, opacity);
            c.drawPath(alternate, paint);
            c.restoreToCount(layer);
        }
    }
}
