package com.custom.glassfp;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared building blocks for the compact home screen and its top-anchored popup sheets. */
public final class HomeUi {
    public static final int GLASS_TOP = 0xE61C2230;
    public static final int GLASS_BOTTOM = 0xE6121620;
    public static final int TILE = 0xFF232B3B;
    public static final int TILE_STROKE = 0x2EFFFFFF;
    public static final int TEXT = 0xFFF2F5FA;
    public static final int SUB = 0xFFB4BCCB;
    public static final int ACCENT = 0xFFB8D4FF;
    public static final int ON_ACCENT = 0xFF0B1B33;

    private HomeUi() {}

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable shape(Context c, int color, float radiusDp, int stroke, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) d.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        return d;
    }

    public static RippleDrawable ripple(Context c, int color, float radiusDp, int stroke, float strokeDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape(c, color, radiusDp, stroke, strokeDp), null);
    }

    public static GradientDrawable glass(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{GLASS_TOP, GLASS_BOTTOM});
        d.setCornerRadius(dp(c, radiusDp));
        d.setStroke(Math.max(1, dp(c, 1)), 0x38FFFFFF);
        return d;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Uniform 42dp x 42dp rounded-square header button. */
    public static TextView squareButton(Context c, String label, float sp, String description) {
        TextView b = text(c, label, sp, TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setBackground(ripple(c, TILE, 12, TILE_STROKE, 1));
        b.setContentDescription(description);
        b.setClickable(true);
        b.setFocusable(true);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)));
        return b;
    }

    /** Full-width hero row: icon bubble, title, subtitle, chevron. */
    public static LinearLayout heroRow(Context c, String icon, String title, TextView[] subtitleOut) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 12), dp(c, 10), dp(c, 14), dp(c, 10));
        row.setBackground(ripple(c, 0xFF202A3E, 20, 0x40B8D4FF, 1));
        row.setClickable(true);
        row.setFocusable(true);

        TextView bubble = text(c, icon, 20, TEXT, false);
        bubble.setGravity(Gravity.CENTER);
        bubble.setIncludeFontPadding(false);
        bubble.setBackground(shape(c, 0xFF2E3D5C, 14, 0, 0));
        row.addView(bubble, new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 15, TEXT, true);
        t.setSingleLine(true);
        texts.addView(t);
        TextView sub = text(c, "", 12, SUB, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(c, 1), 0, 0);
        texts.addView(sub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(c, 12);
        row.addView(texts, tlp);

        TextView chevron = text(c, "›", 24, ACCENT, false);
        chevron.setGravity(Gravity.CENTER);
        chevron.setIncludeFontPadding(false);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(c, 18), -2));
        subtitleOut[0] = sub;
        row.setMinimumHeight(dp(c, 62));
        return row;
    }

    /** Uniform rounded-square action tile with icon and short label. */
    public static LinearLayout tile(Context c, String icon, String label) {
        LinearLayout tile = new LinearLayout(c);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
        tile.setBackground(ripple(c, TILE, 18, TILE_STROKE, 1));
        tile.setClickable(true);
        tile.setFocusable(true);
        TextView ic = text(c, icon, 22, TEXT, false);
        ic.setGravity(Gravity.CENTER);
        ic.setIncludeFontPadding(false);
        tile.addView(ic, new LinearLayout.LayoutParams(-1, dp(c, 30)));
        TextView lb = text(c, label, 11.5f, TEXT, true);
        lb.setGravity(Gravity.CENTER);
        lb.setMaxLines(2);
        lb.setPadding(0, dp(c, 3), 0, 0);
        tile.addView(lb, new LinearLayout.LayoutParams(-1, -2));
        tile.setMinimumHeight(dp(c, 76));
        tile.setContentDescription(label);
        return tile;
    }

    public static TextView pillButton(Context c, String label, boolean primary) {
        TextView b = text(c, label, 14, primary ? ON_ACCENT : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ripple(c, primary ? ACCENT : TILE, 22, primary ? ACCENT : TILE_STROKE, 1));
        b.setClickable(true);
        b.setFocusable(true);
        b.setMinHeight(dp(c, 46));
        return b;
    }

    public static TextView stepButton(Context c, String label) {
        TextView b = text(c, label, 17, TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setBackground(ripple(c, TILE, 12, TILE_STROKE, 1));
        b.setClickable(true);
        return b;
    }

    /** A popup sheet anchored at the top of the screen with a light dim so the live preview stays visible. */
    public static final class Sheet {
        public final Dialog dialog;
        public final LinearLayout content;
        private final Activity activity;

        public Sheet(Activity activity, String title, String closeLabel) {
            this.activity = activity;
            dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout root = new LinearLayout(activity);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 14));
            root.setBackground(glass(activity, 26));

            LinearLayout header = new LinearLayout(activity);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = text(activity, title, 17, TEXT, true);
            header.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView close = squareButton(activity, "✕", 16, closeLabel);
            close.setOnClickListener(v -> dialog.dismiss());
            header.addView(close);
            root.addView(header, new LinearLayout.LayoutParams(-1, -2));

            content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            ScrollView scroll = new ScrollView(activity);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
            root.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
            dialog.setContentView(root);
        }

        public Sheet add(View v) {
            content.addView(v, new LinearLayout.LayoutParams(-1, -2));
            return this;
        }

        public Sheet add(View v, int topMarginDp) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(activity, topMarginDp);
            content.addView(v, lp);
            return this;
        }

        public void show(float dim) {
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setDimAmount(dim);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                lp.y = statusBar(activity) + dp(activity, 8);
                w.setAttributes(lp);
            }
            dialog.show();
            if (w != null) {
                int width = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 20);
                w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            }
        }

        private static int statusBar(Activity a) {
            int id = a.getResources().getIdentifier("status_bar_height", "dimen", "android");
            return id > 0 ? a.getResources().getDimensionPixelSize(id) : dp(a, 24);
        }
    }

    public static TextView sectionLabel(Context c, String s) {
        TextView t = text(c, s, 12.5f, SUB, true);
        t.setPadding(dp(c, 2), 0, 0, dp(c, 4));
        return t;
    }

    /** Horizontal row helper. */
    public static LinearLayout hrow(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static FrameLayout.LayoutParams frame(int gravity) {
        return new FrameLayout.LayoutParams(-1, -2, gravity);
    }
}
