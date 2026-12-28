package com.custom.glassfp;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Full-height catalog with live, locally rendered animation previews. */
public final class AnimationCatalogDialog {
    public interface OnSelect {
        void onSelect(int mode);
    }

    private static final int ACCENT = 0xFFB8D4FF;

    private final Activity activity;
    private final boolean ru;
    private final Bitmap wallpaper;
    private final OnSelect listener;
    private final Dialog dialog;
    private final List<Card> cards = new ArrayList<>();
    private final List<TextView> filters = new ArrayList<>();
    private final Rect visibleRect = new Rect();
    private LinearLayout grid;
    private ScrollView scroll;
    private ValueAnimator ticker;
    private long lastTick = 0L;
    private int selected;
    private AnimationCatalog.Category category = null;

    private static final class Card {
        int id;
        FrameLayout preview;
        LiquidDropView view;
        GradientDrawable border;
    }

    public AnimationCatalogDialog(Activity activity, boolean russian, int selected, Bitmap wallpaper, OnSelect listener) {
        this.activity = activity;
        this.ru = russian;
        this.selected = AnimationCatalog.findById(selected).id;
        this.wallpaper = wallpaper;
        this.listener = listener;
        this.dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        build();
    }

    public static TextView createCatalogButton(Context context, boolean russian) {
        TextView b = new TextView(context);
        float d = context.getResources().getDisplayMetrics().density;
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTextColor(0xFFF2F5FA);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xFF263B5E, 0xFF34305C});
        bg.setCornerRadius(16 * d);
        bg.setStroke(Math.max(1, Math.round(d)), 0x66B8D4FF);
        b.setBackground(bg);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public static void updateCatalogButton(TextView b, boolean russian, int mode) {
        if (b == null) return;
        AnimationCatalog.Entry e = AnimationCatalog.findById(mode);
        String category = e.category.title(russian);
        b.setText((russian ? "Каталог анимаций" : "Animation Catalog") + "  (" + AnimationCatalog.all().size() + ")   ›"
            + "\n"
            + e.title(russian) + "   ·   " + category);
    }

    private void build() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(14), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF101216);
        bg.setCornerRadius(dp(24));
        root.setBackground(bg);

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, 0, dp(10));
        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = label(ru ? "Каталог анимаций" : "Animation Catalog", 20, Color.WHITE, true);
        titles.addView(title);
        titles.addView(label(ru ? "Нажмите на анимацию, чтобы выбрать её" : "Tap an animation to select it",
            12, 0xFFA8ADB8, false));
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = label("✕", 18, Color.WHITE, true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription(ru ? "Закрыть" : "Close");
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        root.addView(header);

        HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {
            ru ? "Все" : "All",
            ru ? "Полноэкранные" : "Fullscreen",
            ru ? "Прошивки" : "ROMs",
            ru ? "Кастомные" : "Custom"
        };
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView chip = label(names[i], 13, Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(15), 0, dp(15), 0);
            chip.setOnClickListener(v -> {
                category = index == 0 ? null : AnimationCatalog.Category.values()[index - 1];
                updateFilters();
                populate();
                scroll.scrollTo(0, 0);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.rightMargin = dp(8);
            filterRow.addView(chip, lp);
            filters.add(chip);
        }
        filterScroll.addView(filterRow);
        LinearLayout.LayoutParams fs = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fs.bottomMargin = dp(10);
        root.addView(filterScroll, fs);

        scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(grid, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        updateFilters();
        populate();
        dialog.setContentView(root);

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
            w.setDimAmount(0.65f);
        }

        ticker = ValueAnimator.ofFloat(0f, 1f);
        ticker.setDuration(1800L);
        ticker.setRepeatCount(ValueAnimator.INFINITE);
        ticker.setInterpolator(new LinearInterpolator());
        ticker.addUpdateListener(a -> {
            long now = SystemClock.uptimeMillis();
            if (now - lastTick < 33L) return;
            lastTick = now;
            float f = (Float) a.getAnimatedValue();
            // Leave a short pause between loops.
            float progress = Math.min(0.995f, 0.02f + f / 0.88f * 0.96f);
            for (int i = 0; i < cards.size(); i++) {
                Card c = cards.get(i);
                if (c.view.isShown() && c.view.getGlobalVisibleRect(visibleRect)) {
                    c.view.setThumbnailProgress(progress);
                }
            }
        });
        dialog.setOnShowListener(d -> ticker.start());
        dialog.setOnDismissListener(d -> {
            ticker.cancel();
            cards.clear();
            grid.removeAllViews();
        });
    }

    public void show() {
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            w.setLayout(dm.widthPixels - dp(16), Math.round(dm.heightPixels * 0.90f));
        }
        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            if (c.id == selected) {
                final View target = (View) c.preview.getParent();
                scroll.post(() -> {
                    Rect r = new Rect();
                    target.getDrawingRect(r);
                    scroll.offsetDescendantRectToMyCoords(target, r);
                    if (r.bottom > scroll.getHeight()) scroll.scrollTo(0, Math.max(0, r.top - dp(8)));
                });
                break;
            }
        }
    }

    public void dismiss() {
        if (dialog.isShowing()) dialog.dismiss();
    }

    private void updateFilters() {
        for (int i = 0; i < filters.size(); i++) {
            boolean on = (i == 0 && category == null)
                || (i > 0 && category == AnimationCatalog.Category.values()[i - 1]);
            TextView f = filters.get(i);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(dp(18));
            d.setColor(on ? ACCENT : 0xFF24272F);
            f.setBackground(d);
            f.setTextColor(on ? 0xFF101216 : 0xFFE1E4EA);
        }
    }

    private void populate() {
        grid.removeAllViews();
        cards.clear();
        List<AnimationCatalog.Entry> list = AnimationCatalog.filter(category);
        for (int start = 0; start < list.size(); start += 3) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 3; col++) {
                int index = start + col;
                View child = index < list.size() ? createCard(list.get(index)) : new View(activity);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.leftMargin = dp(4);
                lp.rightMargin = dp(4);
                lp.bottomMargin = dp(10);
                row.addView(child, lp);
            }
            grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private View createCard(AnimationCatalog.Entry entry) {
        final Card card = new Card();
        card.id = entry.id;

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout preview = new FrameLayout(activity) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, widthMeasureSpec);
            }
        };
        GradientDrawable dark = new GradientDrawable();
        dark.setColor(0xFF08090C);
        dark.setCornerRadius(dp(16));
        preview.setBackground(dark);
        preview.setClipToOutline(true);
        preview.setPadding(dp(2), dp(2), dp(2), dp(2));

        LiquidDropView view = new LiquidDropView(activity);
        view.setAnimMode(entry.id);
        view.setThumbnailMode(true);
        if (wallpaper != null && !wallpaper.isRecycled()) {
            view.setThumbnailWallpaper(wallpaper);
        }
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (entry.fullscreen) {
            TextView badge = label("FULL", 9, Color.WHITE, true);
            badge.setPadding(dp(5), dp(2), dp(5), dp(2));
            GradientDrawable bb = new GradientDrawable();
            bb.setColor(0xCC252A35);
            bb.setCornerRadius(dp(6));
            badge.setBackground(bb);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
            bl.topMargin = dp(6);
            bl.rightMargin = dp(6);
            preview.addView(badge, bl);
        }

        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(dp(16));
        preview.setForeground(border);

        card.preview = preview;
        card.view = view;
        card.border = border;
        styleCard(card);

        box.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView name = label(entry.title(ru), 11.5f, 0xFFE6E8EE, false);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setMaxLines(2);
        name.setMinLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(dp(1), dp(5), dp(1), 0);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        box.setContentDescription(entry.title(ru) + ", " + entry.category.title(ru));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> {
            selected = entry.id;
            SharedPreferences prefs = PrefsHelper.getPrefs(activity);
            prefs.edit().putInt("anim_mode", entry.id).apply();
            PrefsHelper.mirrorCriticalToDeviceProtected(activity);
            for (Card c : cards) styleCard(c);
            if (listener != null) listener.onSelect(entry.id);
        });
        cards.add(card);
        return box;
    }

    private void styleCard(Card c) {
        boolean on = c.id == selected;
        c.border.setStroke(on ? dp(2.5f) : dp(1), on ? Color.WHITE : 0xFF2B2E36);
        c.preview.setSelected(on);
    }

    private TextView label(String text, float sp, int color, boolean medium) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private int dp(float v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
