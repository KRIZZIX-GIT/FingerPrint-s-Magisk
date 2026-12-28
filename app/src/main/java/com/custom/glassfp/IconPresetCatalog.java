package com.custom.glassfp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Built-in 100% opaque circular icons (each fully covers the stock lockscreen icon).
 * 0-7 ROM-style fingerprint prints, 8-13 cyber / gaming emblems, 14-19 art & symbols.
 */
public final class IconPresetCatalog {
    public static final class Entry {
        public final int id;
        public final String ru;
        public final String en;
        public final boolean rom;
        /** 0 = ROM styles, 1 = cyber & gaming, 2 = art & symbols. */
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
    public static final int COUNT = 20;

    private static final List<Entry> ENTRIES;
    static {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry(0, "Pixel Обсидиан", "Pixel Obsidian", CAT_ROM));
        l.add(new Entry(1, "One UI Полночь", "One UI Midnight", CAT_ROM));
        l.add(new Entry(2, "HyperOS Оникс", "HyperOS Onyx", CAT_ROM));
        l.add(new Entry(3, "OnePlus McLaren", "OnePlus McLaren", CAT_ROM));
        l.add(new Entry(4, "Nothing Точки (чёрный)", "Nothing Dot Black", CAT_ROM));
        l.add(new Entry(5, "Nothing Точки (белый)", "Nothing Dot White", CAT_ROM));
        l.add(new Entry(6, "Leica Ultra Золото", "Leica Ultra Gold", CAT_ROM));
        l.add(new Entry(7, "Touch ID Багровый", "Touch ID Crimson", CAT_ROM));
        l.add(new Entry(8, "Дуговой реактор", "Arc Reactor", CAT_GAMING));
        l.add(new Entry(9, "Багровая радужка", "Crimson Iris", CAT_GAMING));
        l.add(new Entry(10, "Тактический HUD", "Tactical HUD", CAT_GAMING));
        l.add(new Entry(11, "Вольт-молния", "Volt Bolt", CAT_GAMING));
        l.add(new Entry(12, "Гекс-матрица", "Hex Matrix", CAT_GAMING));
        l.add(new Entry(13, "Неоновый визор", "Neon Visor", CAT_GAMING));
        l.add(new Entry(14, "Полуночная луна", "Midnight Moon", CAT_ART));
        l.add(new Entry(15, "Алмазная призма", "Diamond Prism", CAT_ART));
        l.add(new Entry(16, "Цветок сакуры", "Sakura Blossom", CAT_ART));
        l.add(new Entry(17, "Атомная орбита", "Atomic Orbit", CAT_ART));
        l.add(new Entry(18, "Инь-ян", "Yin-Yang", CAT_ART));
        l.add(new Entry(19, "Полярная звезда", "Polaris Star", CAT_ART));
        ENTRIES = Collections.unmodifiableList(l);
    }

    private IconPresetCatalog() {}

    public static List<Entry> all() { return ENTRIES; }

    /** Out-of-range IDs (e.g. presets saved by older versions with more icons) fall back to 0. */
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
        private final Path disc = new Path();
        private final Path tmp = new Path();
        private final Path tmp2 = new Path();
        private final RectF oval = new RectF();
        private final float[] dots;
        private final int dotCount;
        private float alpha = 1f;

        public Renderer() {
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            disc.addCircle(0f, 0f, DISC_RADIUS, Path.Direction.CW);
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
            float[] buf = new float[800];
            int n = 0;
            for (int i = 0; i < 6; i++) {
                float rx = 0.10f + i * 0.125f;
                float ry = 0.14f + i * 0.13f;
                int count = 8 + i * 6;
                for (int j = 0; j < count; j++) {
                    float a = (float) (Math.PI * (0.72 + 1.56 * j / (count - 1.0)));
                    if ((j + i * 2) % 9 == 4) continue;
                    if (n + 2 <= buf.length) {
                        buf[n++] = (float) Math.cos(a) * rx;
                        buf[n++] = (float) Math.sin(a) * ry - 0.03f;
                    }
                }
            }
            dots = new float[n];
            System.arraycopy(buf, 0, dots, 0, n);
            dotCount = n;
        }

        /** Opaque base colors, index == icon id. All 0xFF...... */
        static final int[] BASE = {
            0xFF111318, 0xFF0B1324, 0xFF0A0D12, 0xFF12100E, 0xFF000000, 0xFFF2F2F2, 0xFF0E0D0B, 0xFF0A0A0C,
            0xFF1B2129, 0xFF120608, 0xFF1A2226, 0xFF081433, 0xFF0B0C0E, 0xFF150B24, 0xFF14143A, 0xFF0A1A45,
            0xFF2A0F2A, 0xFF05060C, 0xFF101014, 0xFF0C0D14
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
                    gradientDisc(c, 0xFF1B1E26, 0xFF0C0D11);
                    ring(c, 0.93f, 0xFF3A3D4A, 0.022f, 1f);
                    finger(c, 0xFFD0BCFF, 0xFFEADDFF, 0.056f, 0.92f);
                    break;
                case 1: // One UI Midnight
                    gradientDisc(c, 0xFF12203C, 0xFF070C18);
                    ring(c, 0.92f, 0xFF1E3A66, 0.020f, 1f);
                    finger(c, 0xFF9FD4FF, 0xFFD8EEFF, 0.062f, 0.92f);
                    break;
                case 2: // HyperOS Onyx
                    glow(c, 0xFF00C8FF, 0.9f, 0.45f);
                    ring(c, 0.93f, 0xFF00C8FF, 0.026f, 1f);
                    finger(c, 0xFF6FE3FF, 0xFFFFFFFF, 0.054f, 0.90f);
                    break;
                case 3: // OnePlus McLaren
                    carbon(c, 0xFF1E1A16);
                    ring(c, 0.91f, 0xFFFF8000, 0.055f, 1f);
                    stroke(0xFF47C7FC, 0.034f, 1f);
                    oval.set(-0.91f, -0.91f, 0.91f, 0.91f);
                    c.drawArc(oval, 118f, 34f, false, paint);
                    finger(c, 0xFFFFFFFF, 0xFFFFB266, 0.052f, 0.74f);
                    break;
                case 4: // Nothing Dot Black
                    stroke(0xFFFFFFFF, 0.070f, 1f);
                    c.drawPoints(dots, 0, dotCount, paint);
                    fill(0xFFE53935, 1f);
                    c.drawCircle(0.66f, 0.66f, 0.075f, paint);
                    break;
                case 5: // Nothing Dot White
                    ring(c, 0.93f, 0xFFD0D0D0, 0.020f, 1f);
                    stroke(0xFF0A0A0A, 0.070f, 1f);
                    c.drawPoints(dots, 0, dotCount, paint);
                    fill(0xFFE53935, 1f);
                    c.drawCircle(0.66f, 0.66f, 0.075f, paint);
                    break;
                case 6: // Leica Ultra Gold
                    ring(c, 0.92f, 0xFFE0B15A, 0.045f, 1f);
                    ring(c, 0.85f, 0xFFFFE7BE, 0.012f, 0.9f);
                    finger(c, 0xFFFFF6E6, 0xFFFFE2B0, 0.050f, 0.74f);
                    fill(0xFFD6001C, 1f);
                    c.drawCircle(-0.60f, -0.60f, 0.17f, paint);
                    stroke(0xFFFFFFFF, 0.018f, 0.9f);
                    c.drawCircle(-0.60f, -0.60f, 0.17f, paint);
                    break;
                case 7: // Touch ID Crimson
                    ring(c, 0.94f, 0xFFC9CED8, 0.035f, 1f);
                    ring(c, 0.89f, 0xFF5A5F6A, 0.012f, 1f);
                    for (int i = 0; i < 5; i++) {
                        float rr = 0.16f + i * 0.15f;
                        stroke(i % 2 == 0 ? 0xFFFF2A4A : 0xFFD0102E, 0.060f, 1f);
                        oval.set(-rr, -rr * 1.15f - 0.02f, rr, rr * 1.15f - 0.02f);
                        c.drawArc(oval, 200f + i * 9f, 140f, false, paint);
                        c.drawArc(oval, 20f + i * 7f, 140f, false, paint);
                    }
                    fill(0xFFFF3B5C, 1f);
                    c.drawCircle(0f, -0.02f, 0.06f, paint);
                    break;
                case 8: // Arc Reactor
                    gradientDisc(c, 0xFF3A434E, 0xFF14181E);
                    ring(c, 0.93f, 0xFF6B7684, 0.035f, 1f);
                    ring(c, 0.86f, 0xFF0B0E12, 0.05f, 1f);
                    glow(c, 0xFF00D8FF, 0.8f, 0.55f);
                    ring(c, 0.74f, 0xFF00E5FF, 0.05f, 1f);
                    // Segmented coil ring.
                    for (int k = 0; k < 10; k++) {
                        float a = (float) (k * Math.PI / 5.0);
                        float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                        stroke(0xFF9CF6FF, 0.075f, 1f);
                        c.drawLine(ca * 0.50f, sa * 0.50f, ca * 0.68f, sa * 0.68f, paint);
                        stroke(0xFF1A2A33, 0.02f, 1f);
                        float a2 = a + (float) (Math.PI / 10.0);
                        c.drawLine((float) Math.cos(a2) * 0.48f, (float) Math.sin(a2) * 0.48f,
                            (float) Math.cos(a2) * 0.70f, (float) Math.sin(a2) * 0.70f, paint);
                    }
                    ring(c, 0.44f, 0xFFB8FBFF, 0.035f, 1f);
                    // Triangle core.
                    tmp.reset();
                    for (int k = 0; k < 3; k++) {
                        double a = -Math.PI / 2 + k * Math.PI * 2 / 3;
                        float x = (float) Math.cos(a) * 0.34f, y = (float) Math.sin(a) * 0.34f;
                        if (k == 0) tmp.moveTo(x, y); else tmp.lineTo(x, y);
                    }
                    tmp.close();
                    fill(0xFFE8FFFF, 1f);
                    c.drawPath(tmp, paint);
                    stroke(0xFF00C8FF, 0.03f, 1f);
                    c.drawPath(tmp, paint);
                    fill(0xFFFFFFFF, 1f);
                    c.drawCircle(0f, 0f, 0.10f, paint);
                    break;
                case 9: // Crimson Iris
                    gradientDisc(c, 0xFF3A0A10, 0xFF0A0304);
                    ring(c, 0.92f, 0xFF5A0E16, 0.03f, 1f);
                    fill(0xFFC8102E, 1f);
                    c.drawCircle(0f, 0f, 0.74f, paint);
                    ring(c, 0.74f, 0xFF2A0308, 0.035f, 1f);
                    ring(c, 0.56f, 0xFF6E0614, 0.018f, 1f);
                    // Three bold curved blades (tomoe) around the pupil.
                    for (int k = 0; k < 3; k++) {
                        int s = c.save();
                        c.rotate(k * 120f);
                        tmp.reset();
                        tmp.moveTo(0.10f, -0.50f);
                        tmp.cubicTo(0.40f, -0.52f, 0.56f, -0.30f, 0.46f, -0.06f);
                        tmp.cubicTo(0.40f, -0.22f, 0.26f, -0.30f, 0.12f, -0.26f);
                        tmp.cubicTo(0.02f, -0.30f, 0.00f, -0.44f, 0.10f, -0.50f);
                        tmp.close();
                        fill(0xFF120204, 1f);
                        c.drawPath(tmp, paint);
                        fill(0xFF120204, 1f);
                        c.drawCircle(0.12f, -0.50f, 0.10f, paint);
                        c.restoreToCount(s);
                    }
                    fill(0xFF0A0102, 1f);
                    c.drawCircle(0f, 0f, 0.17f, paint);
                    ring(c, 0.17f, 0xFFFF4D6A, 0.02f, 1f);
                    fill(0xFFFF6B81, 0.8f);
                    c.drawCircle(-0.05f, -0.05f, 0.045f, paint);
                    break;
                case 10: // Tactical HUD
                    for (int i = -4; i <= 4; i++) {
                        stroke(0xFF243036, 0.012f, 1f);
                        c.drawLine(i * 0.22f, -1f, i * 0.22f, 1f, paint);
                        c.drawLine(-1f, i * 0.22f, 1f, i * 0.22f, paint);
                    }
                    // Corner brackets.
                    for (int k = 0; k < 4; k++) {
                        float sx = (k == 0 || k == 3) ? -1f : 1f;
                        float sy = k < 2 ? -1f : 1f;
                        stroke(0xFF35F0C8, 0.055f, 1f);
                        c.drawLine(sx * 0.82f, sy * 0.50f, sx * 0.82f, sy * 0.82f, paint);
                        c.drawLine(sx * 0.82f, sy * 0.82f, sx * 0.50f, sy * 0.82f, paint);
                    }
                    ring(c, 0.62f, 0xFF35F0C8, 0.03f, 1f);
                    ring(c, 0.40f, 0xFF1FA88C, 0.016f, 1f);
                    // Rangefinder ticks.
                    for (int k = 0; k < 24; k++) {
                        double a = k * Math.PI / 12.0;
                        float r0 = (k % 6 == 0) ? 0.66f : 0.70f;
                        stroke(0xFF7CFFE2, 0.022f, 1f);
                        c.drawLine((float) Math.cos(a) * r0, (float) Math.sin(a) * r0,
                            (float) Math.cos(a) * 0.76f, (float) Math.sin(a) * 0.76f, paint);
                    }
                    stroke(0xFF9CFFE8, 0.035f, 1f);
                    c.drawLine(-0.56f, 0f, -0.14f, 0f, paint);
                    c.drawLine(0.14f, 0f, 0.56f, 0f, paint);
                    c.drawLine(0f, -0.56f, 0f, -0.14f, paint);
                    c.drawLine(0f, 0.14f, 0f, 0.56f, paint);
                    fill(0xFFFF3B3B, 1f);
                    c.drawCircle(0f, 0f, 0.055f, paint);
                    break;
                case 11: // Volt Bolt
                    gradientDisc(c, 0xFF10245A, 0xFF050B22);
                    glow(c, 0xFFFFE14A, 0.75f, 0.45f);
                    ring(c, 0.90f, 0xFFFFE14A, 0.035f, 1f);
                    ring(c, 0.80f, 0xFF4CC9FF, 0.022f, 1f);
                    tmp.reset();
                    tmp.moveTo(0.12f, -0.66f);
                    tmp.lineTo(-0.40f, 0.08f);
                    tmp.lineTo(-0.06f, 0.08f);
                    tmp.lineTo(-0.16f, 0.66f);
                    tmp.lineTo(0.40f, -0.12f);
                    tmp.lineTo(0.05f, -0.12f);
                    tmp.close();
                    stroke(0xFFFFF6B0, 0.10f, 0.45f);
                    c.drawPath(tmp, paint);
                    fill(0xFFFFE63A, 1f);
                    c.drawPath(tmp, paint);
                    stroke(0xFFFFFFFF, 0.025f, 1f);
                    c.drawPath(tmp, paint);
                    break;
                case 12: // Hex Matrix
                    carbon(c, 0xFF17191D);
                    glow(c, 0xFF00FFC8, 0.7f, 0.5f);
                    for (int row = -3; row <= 3; row++) {
                        for (int col = -3; col <= 3; col++) {
                            float hx = col * 0.30f + (row % 2 != 0 ? 0.15f : 0f);
                            float hy = row * 0.26f;
                            if (Math.hypot(hx, hy) > 1.05f) continue;
                            boolean core = row == 0 && col == 0;
                            hexagon(tmp, hx, hy, 0.135f);
                            if (core) {
                                fill(0xFF00FFC8, 1f);
                                c.drawPath(tmp, paint);
                            }
                            stroke(core ? 0xFFE6FFFA : 0xFF1FBF9A, core ? 0.03f : 0.022f, core ? 1f : 0.85f);
                            c.drawPath(tmp, paint);
                        }
                    }
                    ring(c, 0.93f, 0xFF00E5B8, 0.03f, 1f);
                    break;
                case 13: // Neon Visor
                    gradientDisc(c, 0xFF2A1545, 0xFF0C0616);
                    glow(c, 0xFFFF2BD6, 0.8f, 0.35f);
                    // Helmet silhouette.
                    tmp.reset();
                    tmp.moveTo(-0.58f, 0.20f);
                    tmp.cubicTo(-0.62f, -0.55f, -0.36f, -0.78f, 0f, -0.78f);
                    tmp.cubicTo(0.36f, -0.78f, 0.62f, -0.55f, 0.58f, 0.20f);
                    tmp.lineTo(0.46f, 0.62f);
                    tmp.lineTo(0.20f, 0.74f);
                    tmp.lineTo(-0.20f, 0.74f);
                    tmp.lineTo(-0.46f, 0.62f);
                    tmp.close();
                    fill(0xFF1C1F2B, 1f);
                    c.drawPath(tmp, paint);
                    stroke(0xFF8A5CFF, 0.03f, 1f);
                    c.drawPath(tmp, paint);
                    // Crest.
                    fill(0xFFFF2BD6, 1f);
                    c.drawRect(-0.05f, -0.78f, 0.05f, -0.30f, paint);
                    // Visor.
                    tmp2.reset();
                    tmp2.moveTo(-0.50f, -0.18f);
                    tmp2.lineTo(0.50f, -0.18f);
                    tmp2.lineTo(0.40f, 0.20f);
                    tmp2.lineTo(0f, 0.30f);
                    tmp2.lineTo(-0.40f, 0.20f);
                    tmp2.close();
                    fill(0xFF05060A, 1f);
                    c.drawPath(tmp2, paint);
                    stroke(0xFF00E5FF, 0.025f, 1f);
                    c.drawPath(tmp2, paint);
                    // Glowing eyes.
                    for (int s = -1; s <= 1; s += 2) {
                        tmp.reset();
                        tmp.moveTo(s * 0.10f, -0.02f);
                        tmp.lineTo(s * 0.40f, -0.10f);
                        tmp.lineTo(s * 0.34f, 0.06f);
                        tmp.lineTo(s * 0.12f, 0.08f);
                        tmp.close();
                        stroke(0xFFFF2BD6, 0.07f, 0.45f);
                        c.drawPath(tmp, paint);
                        fill(0xFFFF6BE8, 1f);
                        c.drawPath(tmp, paint);
                    }
                    // Mouth grille.
                    stroke(0xFF8A5CFF, 0.025f, 1f);
                    for (int k = -2; k <= 2; k++) c.drawLine(k * 0.08f, 0.44f, k * 0.08f, 0.62f, paint);
                    break;
                case 14: // Midnight Moon
                    gradientDisc(c, 0xFF23235C, 0xFF0A0A24);
                    // Stars.
                    star(c, -0.45f, -0.50f, 0.13f, 0.05f, 4, 0xFFFFF1B8);
                    star(c, 0.55f, -0.35f, 0.10f, 0.04f, 4, 0xFFFFFFFF);
                    star(c, 0.40f, 0.55f, 0.12f, 0.045f, 4, 0xFFFFF1B8);
                    star(c, -0.55f, 0.40f, 0.08f, 0.03f, 4, 0xFFFFFFFF);
                    fill(0xFFFFFFFF, 0.9f);
                    c.drawCircle(0.10f, -0.70f, 0.022f, paint);
                    c.drawCircle(-0.15f, 0.68f, 0.02f, paint);
                    c.drawCircle(0.70f, 0.10f, 0.02f, paint);
                    // Crescent = big disc minus offset disc.
                    tmp.reset();
                    tmp.addCircle(-0.02f, 0.02f, 0.52f, Path.Direction.CW);
                    tmp2.reset();
                    tmp2.addCircle(0.20f, -0.14f, 0.44f, Path.Direction.CW);
                    tmp.op(tmp2, Path.Op.DIFFERENCE);
                    paint.setShader(new LinearGradient(-0.5f, -0.5f, 0.4f, 0.5f, 0xFFFFF4C8, 0xFFC9D3E8, Shader.TileMode.CLAMP));
                    paint.setStyle(Paint.Style.FILL);
                    paint.setAlpha(Math.round(255 * alpha));
                    c.drawPath(tmp, paint);
                    paint.setShader(null);
                    break;
                case 15: // Diamond Prism
                    gradientDisc(c, 0xFF12306E, 0xFF06102C);
                    glow(c, 0xFF6FE3FF, 0.8f, 0.35f);
                    tmp.reset();
                    tmp.moveTo(-0.62f, -0.22f);
                    tmp.lineTo(-0.36f, -0.52f);
                    tmp.lineTo(0.36f, -0.52f);
                    tmp.lineTo(0.62f, -0.22f);
                    tmp.lineTo(0f, 0.66f);
                    tmp.close();
                    fill(0xFF7FE7FF, 1f);
                    c.drawPath(tmp, paint);
                    // Facets.
                    facet(c, new float[]{-0.62f, -0.22f, -0.36f, -0.52f, -0.24f, -0.22f}, 0xFFBFF4FF);
                    facet(c, new float[]{-0.36f, -0.52f, 0.36f, -0.52f, 0.24f, -0.22f, -0.24f, -0.22f}, 0xFFFFFFFF);
                    facet(c, new float[]{0.36f, -0.52f, 0.62f, -0.22f, 0.24f, -0.22f}, 0xFFC9B8FF);
                    facet(c, new float[]{-0.62f, -0.22f, -0.24f, -0.22f, 0f, 0.66f}, 0xFF4FC3F7);
                    facet(c, new float[]{-0.24f, -0.22f, 0.24f, -0.22f, 0f, 0.66f}, 0xFF9BE8FF);
                    facet(c, new float[]{0.24f, -0.22f, 0.62f, -0.22f, 0f, 0.66f}, 0xFF8E7CFF);
                    stroke(0xFFFFFFFF, 0.018f, 0.9f);
                    c.drawPath(tmp, paint);
                    star(c, 0.50f, -0.60f, 0.12f, 0.04f, 4, 0xFFFFFFFF);
                    star(c, -0.55f, 0.45f, 0.09f, 0.03f, 4, 0xFFE0F7FF);
                    break;
                case 16: // Sakura Blossom
                    gradientDisc(c, 0xFF45184A, 0xFF1E0A20);
                    for (int k = 0; k < 5; k++) {
                        int s = c.save();
                        c.rotate(k * 72f);
                        tmp.reset();
                        tmp.moveTo(0f, -0.08f);
                        tmp.cubicTo(-0.30f, -0.22f, -0.36f, -0.58f, -0.14f, -0.74f);
                        tmp.lineTo(0f, -0.62f);
                        tmp.lineTo(0.14f, -0.74f);
                        tmp.cubicTo(0.36f, -0.58f, 0.30f, -0.22f, 0f, -0.08f);
                        tmp.close();
                        paint.setShader(new LinearGradient(0f, -0.1f, 0f, -0.75f, 0xFFFF7FB0, 0xFFFFD6E6, Shader.TileMode.CLAMP));
                        paint.setStyle(Paint.Style.FILL);
                        paint.setAlpha(Math.round(255 * alpha));
                        c.drawPath(tmp, paint);
                        paint.setShader(null);
                        stroke(0xFFFFF0F6, 0.018f, 0.9f);
                        c.drawPath(tmp, paint);
                        c.restoreToCount(s);
                    }
                    fill(0xFFFFD54A, 1f);
                    c.drawCircle(0f, 0f, 0.15f, paint);
                    fill(0xFFFFF3B0, 1f);
                    for (int k = 0; k < 8; k++) {
                        double a = k * Math.PI / 4.0;
                        c.drawCircle((float) Math.cos(a) * 0.20f, (float) Math.sin(a) * 0.20f, 0.035f, paint);
                    }
                    break;
                case 17: // Atomic Orbit
                    glow(c, 0xFF3D7BFF, 0.9f, 0.35f);
                    int[] orbitColors = {0xFF35E8FF, 0xFFB388FF, 0xFF6CFFB0};
                    for (int k = 0; k < 3; k++) {
                        int s = c.save();
                        c.rotate(k * 60f);
                        stroke(orbitColors[k], 0.035f, 1f);
                        oval.set(-0.78f, -0.30f, 0.78f, 0.30f);
                        c.drawOval(oval, paint);
                        // Electron.
                        double a = Math.toRadians(40 + k * 110);
                        float ex = (float) Math.cos(a) * 0.78f, ey = (float) Math.sin(a) * 0.30f;
                        fill(0xFFFFFFFF, 1f);
                        c.drawCircle(ex, ey, 0.065f, paint);
                        c.restoreToCount(s);
                    }
                    glow(c, 0xFFFFD166, 0.3f, 0.8f);
                    fill(0xFFFFC94A, 1f);
                    c.drawCircle(0f, 0f, 0.15f, paint);
                    fill(0xFFFFF4CC, 1f);
                    c.drawCircle(-0.04f, -0.04f, 0.06f, paint);
                    break;
                case 18: // Yin-Yang
                    fill(0xFFF4F4F6, 1f);
                    c.drawCircle(0f, 0f, 0.86f, paint);
                    fill(0xFF0C0C10, 1f);
                    oval.set(-0.86f, -0.86f, 0.86f, 0.86f);
                    c.drawArc(oval, 90f, 180f, true, paint);
                    c.drawCircle(0f, -0.43f, 0.43f, paint);
                    fill(0xFFF4F4F6, 1f);
                    c.drawCircle(0f, 0.43f, 0.43f, paint);
                    fill(0xFFF4F4F6, 1f);
                    c.drawCircle(0f, -0.43f, 0.14f, paint);
                    fill(0xFF0C0C10, 1f);
                    c.drawCircle(0f, 0.43f, 0.14f, paint);
                    ring(c, 0.86f, 0xFF8A8F9A, 0.02f, 1f);
                    paint.setShader(new LinearGradient(-1f, -1f, 1f, 1f,
                        new int[]{0xFFFFFFFF, 0xFF9AA0AA, 0xFFE6E9EE, 0xFF7C828C, 0xFFFFFFFF}, null, Shader.TileMode.CLAMP));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(0.08f);
                    paint.setAlpha(Math.round(255 * alpha));
                    c.drawCircle(0f, 0f, 0.93f, paint);
                    paint.setShader(null);
                    break;
                case 19: // Polaris Star
                default:
                    gradientDisc(c, 0xFF171A2A, 0xFF07080E);
                    ring(c, 0.92f, 0xFF3A3F55, 0.02f, 1f);
                    // Minor diagonal points (silver).
                    star(c, 0f, 0f, 0.56f, 0.10f, 4, 0xFFC9CEDA, 45f);
                    // Major cardinal points (gold), drawn as 4 rhombi for a compass-rose look.
                    for (int k = 0; k < 4; k++) {
                        int s = c.save();
                        c.rotate(k * 90f);
                        tmp.reset();
                        tmp.moveTo(0f, -0.82f);
                        tmp.lineTo(0.13f, 0f);
                        tmp.lineTo(0f, 0f);
                        tmp.close();
                        fill(0xFFFFE08A, 1f);
                        c.drawPath(tmp, paint);
                        tmp.reset();
                        tmp.moveTo(0f, -0.82f);
                        tmp.lineTo(-0.13f, 0f);
                        tmp.lineTo(0f, 0f);
                        tmp.close();
                        fill(0xFFC8962E, 1f);
                        c.drawPath(tmp, paint);
                        c.restoreToCount(s);
                    }
                    fill(0xFFFFFFFF, 1f);
                    c.drawCircle(0f, 0f, 0.07f, paint);
                    break;
            }
            c.restoreToCount(save);
        }

        private void gradientDisc(Canvas c, int inner, int outer) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(0f, -0.2f, 1.1f, inner | 0xFF000000, outer | 0xFF000000, Shader.TileMode.CLAMP));
            paint.setAlpha(Math.round(255 * alpha));
            c.drawCircle(0f, 0f, DISC_RADIUS, paint);
            paint.setShader(null);
        }

        private void glow(Canvas c, int color, float r, float strength) {
            int a = Math.round(255 * strength);
            Shader g = new RadialGradient(0f, 0f, r, (color & 0x00FFFFFF) | (a << 24), color & 0x00FFFFFF, Shader.TileMode.CLAMP);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(g);
            paint.setAlpha(Math.round(255 * alpha));
            c.drawCircle(0f, 0f, r, paint);
            paint.setShader(null);
        }

        private void carbon(Canvas c, int line) {
            stroke(line, 0.03f, 1f);
            for (float d = -2f; d <= 2f; d += 0.12f) {
                c.drawLine(d - 1f, -1f, d + 1f, 1f, paint);
                c.drawLine(d + 1f, -1f, d - 1f, 1f, paint);
            }
        }

        private void hexagon(Path p, float cx, float cy, float r) {
            p.reset();
            for (int k = 0; k < 6; k++) {
                double a = Math.PI / 6.0 + k * Math.PI / 3.0;
                float x = cx + (float) Math.cos(a) * r;
                float y = cy + (float) Math.sin(a) * r;
                if (k == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            p.close();
        }

        private void facet(Canvas c, float[] pts, int color) {
            tmp2.reset();
            tmp2.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) tmp2.lineTo(pts[i], pts[i + 1]);
            tmp2.close();
            fill(color, 1f);
            c.drawPath(tmp2, paint);
        }

        private void star(Canvas c, float cx, float cy, float outer, float inner, int points, int color) {
            star(c, cx, cy, outer, inner, points, color, 0f);
        }

        private void star(Canvas c, float cx, float cy, float outer, float inner, int points, int color, float rotDeg) {
            tmp2.reset();
            for (int k = 0; k < points * 2; k++) {
                double a = Math.toRadians(rotDeg - 90) + k * Math.PI / points;
                float rr = (k % 2 == 0) ? outer : inner;
                float x = cx + (float) Math.cos(a) * rr;
                float y = cy + (float) Math.sin(a) * rr;
                if (k == 0) tmp2.moveTo(x, y); else tmp2.lineTo(x, y);
            }
            tmp2.close();
            fill(color, 1f);
            c.drawPath(tmp2, paint);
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

        private void finger(Canvas c, int a, int b, float width, float scale) {
            int layer = c.save();
            c.scale(scale, scale);
            stroke(a, width / scale, 1f);
            c.drawPath(ridges, paint);
            stroke(b, width / scale, 1f);
            c.drawPath(alternate, paint);
            c.restoreToCount(layer);
        }
    }
}
