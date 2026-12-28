package com.custom.glassfp;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;

/** Shared timing controls, clean fullscreen preview, and layout polishing. */
public final class PreviewControls {
    private final Activity activity;
    private final boolean ru;
    private final FrameLayout root;
    private final LiquidDropView preview;
    private final View[] keep;
    private final List<View> hidden = new ArrayList<>();
    private final IdentityHashMap<View, Float> originalAlpha = new IdentityHashMap<>();
    private LinearLayout floating;
    private boolean eyeMode = false;
    private android.window.OnBackInvokedCallback backCallback;

    public PreviewControls(Activity activity, boolean ru, FrameLayout root, LiquidDropView preview, View background) {
        this.activity = activity;
        this.ru = ru;
        this.root = root;
        this.preview = preview;
        this.keep = new View[]{background, preview};
    }

    public boolean isEyeMode() { return eyeMode; }

    private View scannerGuide;

    /** Scanner guide circle kept visible in eye mode while no custom icon is configured. */
    public void setScannerGuide(View guide) { this.scannerGuide = guide; }

    private boolean keepScannerGuide() {
        if (scannerGuide == null) return false;
        return PrefsHelper.getPrefs(activity).getInt("icon_type", LiquidDropView.ICON_NONE) == LiquidDropView.ICON_NONE;
    }

    public TextView createEyeButton() {
        TextView b = IconCatalogDialog.text(activity, "👁", 19, Color.WHITE, false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(activity, 0xFF2A3140, 22, 0x44FFFFFF));
        b.setContentDescription(ru ? "Скрыть интерфейс" : "Hide interface");
        b.setOnClickListener(v -> enter());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    public void enter() {
        if (eyeMode) return;
        eyeMode = true;
        hidden.clear();
        originalAlpha.clear();
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child == keep[0] || child == keep[1] || child == floating) continue;
            if (child == scannerGuide && keepScannerGuide()) continue;
            if (child.getVisibility() != View.VISIBLE) continue;
            hidden.add(child);
            originalAlpha.put(child, child.getAlpha());
            child.animate().cancel();
            child.animate().alpha(0f).setDuration(160L).withEndAction(() -> {
                if (eyeMode) child.setVisibility(View.GONE);
            }).start();
        }

        floating = new LinearLayout(activity);
        floating.setOrientation(LinearLayout.HORIZONTAL);
        floating.setGravity(Gravity.CENTER);
        floating.setAlpha(0.50f);

        TextView eye = floatingButton("👁", ru ? "Показать интерфейс" : "Show interface");
        eye.setOnClickListener(v -> exit());
        TextView test = floatingButton("▶", ru ? "Тест анимации" : "Test animation");
        test.setOnClickListener(v -> {
            PrefsHelper.applyTiming(activity, preview);
            preview.triggerDrop(null);
        });
        floating.addView(eye, new LinearLayout.LayoutParams(dp(50), dp(50)));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(64), dp(50));
        tp.leftMargin = dp(10);
        floating.addView(test, tp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        lp.rightMargin = dp(18);
        lp.bottomMargin = dp(24);
        WindowInsets insets = root.getRootWindowInsets();
        if (insets != null) {
            android.graphics.Insets in = insets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            lp.bottomMargin = in.bottom + dp(16);
            lp.rightMargin = in.right + dp(18);
        }
        root.addView(floating, lp);
        floating.post(() -> {
            if (!eyeMode || floating == null) return;
            // Keep the buttons away from the scanner if the scanner is near the bottom-right.
            int[] loc = new int[2];
            floating.getLocationOnScreen(loc);
            SharedPreferences sp = PrefsHelper.getPrefs(activity);
            int x = sp.getInt("pos_x", root.getWidth() / 2);
            int y = sp.getInt("pos_y", Math.round(root.getHeight() * 0.73f));
            int margin = dp(70);
            if (x > loc[0] - margin && x < loc[0] + floating.getWidth() + margin
                && y > loc[1] - margin && y < loc[1] + floating.getHeight() + margin) {
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) floating.getLayoutParams();
                p.gravity = Gravity.BOTTOM | Gravity.START;
                p.leftMargin = p.rightMargin;
                floating.setLayoutParams(p);
            }
        });

        WindowInsetsController controller = activity.getWindow().getInsetsController();
        if (controller != null) {
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        }
        backCallback = this::exit;
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
    }

    public boolean exit() {
        if (!eyeMode) return false;
        eyeMode = false;
        for (View v : hidden) {
            v.animate().cancel();
            Float a = originalAlpha.get(v);
            v.setAlpha(a != null ? a : 1f);
            v.setVisibility(View.VISIBLE);
        }
        hidden.clear();
        originalAlpha.clear();
        if (floating != null) {
            root.removeView(floating);
            floating = null;
        }
        WindowInsetsController controller = activity.getWindow().getInsetsController();
        if (controller != null) controller.show(WindowInsets.Type.systemBars());
        if (backCallback != null) {
            activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
        return true;
    }

    private TextView floatingButton(String label, String description) {
        TextView b = IconCatalogDialog.text(activity, label, 20, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(activity, 0xCC151922, 25, 0xAAFFFFFF));
        b.setContentDescription(description);
        return b;
    }

    /** Collapsible timing card. */
    public static LinearLayout createTimingSection(Activity a, boolean ru, LiquidDropView preview) {
        LinearLayout section = new LinearLayout(a);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(a, 12), dp(a, 4), dp(a, 12), dp(a, 6));
        section.setBackground(IconCatalogDialog.bg(a, 0x332F3A50, 18, 0x26FFFFFF, 1));

        SharedPreferences prefs = PrefsHelper.getPrefs(a);
        TextView header = IconCatalogDialog.text(a, "", 14, 0xFFF2F5FA, true);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinHeight(dp(a, 44));
        section.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(View.GONE);
        section.addView(body, new LinearLayout.LayoutParams(-1, -2));

        TextView speedLabel = IconCatalogDialog.text(a, "", 13, 0xFFE6E8EE, false);
        body.addView(speedLabel);
        SeekBar speed = slider(a, 40);
        speed.setProgress(Math.round((PrefsHelper.animSpeed(prefs) - 0.5f) / 0.05f));
        body.addView(speed, new LinearLayout.LayoutParams(-1, dp(a, 40)));

        TextView tailTitle = IconCatalogDialog.text(a, ru ? "Завершение анимации" : "Animation ending", 13, 0xFFE6E8EE, false);
        tailTitle.setPadding(0, dp(a, 4), 0, dp(a, 6));
        body.addView(tailTitle);

        LinearLayout chips = new LinearLayout(a);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = ru ? new String[]{"Обычный", "Плавный фейд", "Ускорить хвост"}
            : new String[]{"Normal", "Smooth fade", "Speed up tail"};
        TextView[] chipViews = new TextView[3];

        LinearLayout delayBox = new LinearLayout(a);
        delayBox.setOrientation(LinearLayout.VERTICAL);
        delayBox.setPadding(0, dp(a, 8), 0, 0);
        TextView delayLabel = IconCatalogDialog.text(a, "", 13, 0xFFE6E8EE, false);
        delayBox.addView(delayLabel);
        SeekBar delay = slider(a, 17);
        delay.setProgress((PrefsHelper.tailDelay(prefs) - 300) / 100);
        delayBox.addView(delay, new LinearLayout.LayoutParams(-1, dp(a, 40)));

        TextView hint = IconCatalogDialog.text(a, "", 11.5f, 0xFFB4BCCB, false);
        delayBox.addView(hint);

        Runnable refresh = () -> {
            SharedPreferences sp = PrefsHelper.getPrefs(a);
            float spv = PrefsHelper.animSpeed(sp);
            int mode = PrefsHelper.tailMode(sp);
            String value = formatSpeed(spv);
            boolean open = body.getVisibility() == View.VISIBLE;
            header.setText((ru ? "Скорость и хвост" : "Speed & Tail") + "   ·   " + value
                + (mode == 0 ? "" : "   ·   " + names[mode]) + (open ? "   ▴" : "   ▾"));
            speedLabel.setText((ru ? "Общая скорость: " : "Global speed: ") + value);
            for (int i = 0; i < 3; i++) {
                TextView c = chipViews[i];
                if (c == null) continue;
                boolean on = i == mode;
                c.setBackground(ripple(a, on ? 0xFFB8D4FF : 0xFF2A303C, 14, on ? 0xFFB8D4FF : 0x33FFFFFF));
                c.setTextColor(on ? 0xFF101216 : 0xFFE6E8EE);
                c.setSelected(on);
            }
            delayBox.setVisibility(mode == AnimationTiming.TAIL_NORMAL ? View.GONE : View.VISIBLE);
            String sec = String.format(Locale.US, "%.1f", PrefsHelper.tailDelay(sp) / 1000f);
            delayLabel.setText((ru ? "Начать через: " : "Start after: ") + sec + (ru ? " с" : " s"));
            hint.setText(mode == AnimationTiming.TAIL_FADE_OUT
                ? (ru ? "Анимация плавно исчезнет за 0,28 с." : "The animation fades out over 0.28 s.")
                : (ru ? "Оставшаяся часть анимации ускорится в 2,8 раза." : "The rest of the animation plays 2.8 times faster."));
        };

        for (int i = 0; i < 3; i++) {
            final int mode = i;
            TextView c = IconCatalogDialog.text(a, names[i], 12, Color.WHITE, true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(a, 3), dp(a, 4), dp(a, 3), dp(a, 4));
            c.setMinHeight(dp(a, 44));
            c.setOnClickListener(v -> {
                PrefsHelper.getPrefs(a).edit().putInt("tail_mode", mode).apply();
                commit(a, preview);
                refresh.run();
                preview.triggerDrop(null);
            });
            chipViews[i] = c;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(a, 6);
            chips.addView(c, lp);
        }
        body.addView(chips, new LinearLayout.LayoutParams(-1, -2));
        body.addView(delayBox, new LinearLayout.LayoutParams(-1, -2));

        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                float value = AnimationTiming.clampSpeed(0.5f + p * 0.05f);
                PrefsHelper.getPrefs(a).edit().putFloat("anim_speed", value)
                    .putInt("anim_speed_pct", Math.round(value * 100)).apply();
                PrefsHelper.applyTiming(a, preview);
                refresh.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                commit(a, preview);
                preview.triggerDrop(null);
            }
        });
        delay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                PrefsHelper.getPrefs(a).edit().putInt("tail_delay_ms", 300 + p * 100).apply();
                PrefsHelper.applyTiming(a, preview);
                refresh.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                commit(a, preview);
                preview.triggerDrop(null);
            }
        });
        header.setOnClickListener(v -> {
            body.setVisibility(body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            refresh.run();
        });
        refresh.run();
        PrefsHelper.applyTiming(a, preview);
        return section;
    }

    private static void commit(Activity a, LiquidDropView preview) {
        PrefsHelper.mirrorCriticalToDeviceProtected(a);
        PrefsHelper.applyTiming(a, preview);
    }

    static String formatSpeed(float v) {
        int hundredths = Math.round(v * 100);
        return String.format(Locale.US, hundredths % 10 == 0 ? "%.1fx" : "%.2fx", v);
    }

    private static SeekBar slider(Activity a, int max) {
        SeekBar s = new SeekBar(a);
        s.setMax(max);
        s.setProgressTintList(ColorStateList.valueOf(0xFFB8D4FF));
        s.setThumbTintList(ColorStateList.valueOf(0xFFB8D4FF));
        s.setPadding(dp(a, 8), 0, dp(a, 8), 0);
        return s;
    }

    /** Wraps the two existing panels in bounded, smoothly scrolling dark glass cards. */
    public static void polishPanels(Activity a, FrameLayout root, LinearLayout top, LinearLayout bottom) {
        top.setBackground(glass(a));
        bottom.setBackground(glass(a));
        top.setElevation(0);
        bottom.setElevation(0);
        enlargeTargets(a, top);
        enlargeTargets(a, bottom);
        ScrollView topScroll = wrap(a, root, top);
        ScrollView bottomScroll = wrap(a, root, bottom);

        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int h = b - t;
            if (h <= 0) return;
            FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) topScroll.getLayoutParams();
            FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) bottomScroll.getLayoutParams();
            int available = h - tl.topMargin - bl.bottomMargin - dp(a, 12);
            if (available <= 0) return;
            int width = Math.max(1, r - l - tl.leftMargin - tl.rightMargin);
            int ws = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
            int hs = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            top.measure(ws, hs);
            bottom.measure(ws, hs);
            int topWanted = top.getMeasuredHeight();
            int bottomWanted = bottom.getMeasuredHeight();
            int bottomMax = Math.min(bottomWanted, Math.round(available * 0.46f));
            int topMax = Math.min(topWanted, available - bottomMax);
            if (topWanted + bottomWanted <= available) {
                topMax = topWanted;
                bottomMax = bottomWanted;
            }
            ((MaxScrollView) topScroll).setMaxHeight(Math.max(dp(a, 80), topMax));
            ((MaxScrollView) bottomScroll).setMaxHeight(Math.max(dp(a, 60), bottomMax));
        });
    }

    private static ScrollView wrap(Activity a, FrameLayout root, LinearLayout panel) {
        int index = root.indexOfChild(panel);
        ViewGroup.LayoutParams lp = panel.getLayoutParams();
        root.removeView(panel);
        MaxScrollView scroll = new MaxScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(false);
        scroll.setClipToOutline(true);
        scroll.setBackground(glass(a));
        scroll.setElevation(dp(a, 8));
        scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, index, lp);
        return scroll;
    }

    private static final class MaxScrollView extends ScrollView {
        private int maxHeight = Integer.MAX_VALUE;
        MaxScrollView(Context c) { super(c); }
        void setMaxHeight(int h) {
            if (maxHeight != h) {
                maxHeight = h;
                requestLayout();
            }
        }
        @Override protected void onMeasure(int w, int h) {
            int limit = maxHeight;
            if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED) {
                limit = Math.min(limit, MeasureSpec.getSize(h));
            }
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        }
    }

    private static GradientDrawable glass(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xF21C2230, 0xF2121620});
        d.setCornerRadius(dp(c, 26));
        d.setStroke(Math.max(1, dp(c, 1)), 0x38FFFFFF);
        return d;
    }

    private static void enlargeTargets(Context c, View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && (v instanceof Button || v instanceof SeekBar)) {
            int min = dp(c, v instanceof SeekBar ? 36 : 42);
            if (lp.height > 0 && lp.height < min) {
                lp.height = min;
                v.setLayoutParams(lp);
            } else if (lp.height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                v.setMinimumHeight(Math.max(v.getMinimumHeight(), min));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) enlargeTargets(c, g.getChildAt(i));
        }
    }

    private static RippleDrawable ripple(Context c, int color, float radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
            IconCatalogDialog.bg(c, color, radius, stroke, 1), null);
    }

    private int dp(float v) { return dp(activity, v); }
    private static int dp(Context c, float v) { return IconCatalogDialog.dp(c, v); }
}
