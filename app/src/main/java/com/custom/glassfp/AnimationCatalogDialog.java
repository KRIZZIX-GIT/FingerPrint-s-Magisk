package com.custom.glassfp;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-height catalog with lazily built, recycled cards (GridView). Every visible card owns a
 * lightweight LiquidDropView that draws its animation through the normal hardware-accelerated
 * onDraw path (a frozen frame at progress 0.45, or a slow ~15 fps loop while the grid is idle).
 * The selected card plays its loop at full speed. Only the ~12-15 cards on screen exist.
 */
public final class AnimationCatalogDialog {
    public interface OnSelect {
        void onSelect(int mode);
    }

    private static final String TAG = "GlassFP-Catalog";
    private static final int ACCENT = 0xFFB8D4FF;
    static final float FROZEN_PROGRESS = 0.45f;
    private static final long SLOW_FRAME_MS = 85L;   // ~12 fps for non-selected cards (budget-GPU friendly)
    private static final long LIVE_FRAME_MS = 33L;   // ~30 fps selected card
    private static final long LOOP_MS = 1800L;

    private final Activity activity;
    private final boolean ru;
    private final Bitmap wallpaper;
    private final boolean ownsWallpaper;
    private final OnSelect listener;
    private final Dialog dialog;
    private final List<TextView> filters = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private GridView grid;
    private boolean scrolling = false;
    private boolean ticking = false;
    private long lastSlowTick = 0L;
    private long lastLiveTick = 0L;
    private long openStartMs = 0L;
    private boolean firstFrameLogged = false;
    private int selected;
    private AnimationCatalog.Category category = null;
    private List<AnimationCatalog.Entry> shown = new ArrayList<>();
    private final int emojiTrail;
    private final String emojiSet;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            if (!ticking) return;
            tick();
            if (ticking) Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public AnimationCatalogDialog(Activity activity, boolean russian, int selected, Bitmap wallpaper, OnSelect listener) {
        this.activity = activity;
        this.ru = russian;
        this.selected = AnimationCatalog.findById(selected).id;
        Bitmap scaled = downscaleWallpaper(wallpaper);
        this.wallpaper = scaled != null ? scaled : wallpaper;
        this.ownsWallpaper = (scaled != null && scaled != wallpaper);
        this.listener = listener;
        SharedPreferences prefs = PrefsHelper.getPrefs(activity);
        this.emojiTrail = prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN);
        this.emojiSet = prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET);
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
        titles.addView(label(ru ? "Каталог анимаций" : "Animation Catalog", 20, Color.WHITE, true));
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
                grid.setSelection(0);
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

        grid = new GridView(activity);
        grid.setNumColumns(3);
        grid.setVerticalScrollBarEnabled(false);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(0);
        grid.setVerticalSpacing(0);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setCacheColorHint(Color.TRANSPARENT);
        grid.setClipToPadding(false);
        grid.setAdapter(adapter);
        grid.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int scrollState) {
                scrolling = scrollState != AbsListView.OnScrollListener.SCROLL_STATE_IDLE;
            }
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {}
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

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

        dialog.setOnShowListener(d -> {
            ticking = true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        });
        dialog.setOnDismissListener(d -> {
            ticking = false;
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            if (ownsWallpaper && wallpaper != null && !wallpaper.isRecycled()) {
                try { wallpaper.recycle(); } catch (Throwable ignored) {}
            }
        });
    }

    private static Bitmap downscaleWallpaper(Bitmap src) {
        if (src == null || src.isRecycled()) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        int maxSide = 192;
        if (w <= maxSide && h <= maxSide) return src;
        try {
            float scale = Math.min((float) maxSide / w, (float) maxSide / h);
            int nw = Math.max(16, Math.round(w * scale));
            int nh = Math.max(16, Math.round(h * scale));
            return Bitmap.createScaledBitmap(src, nw, nh, true);
        } catch (Throwable t) {
            Log.w(TAG, "downscaleWallpaper failed: " + t);
            return null;
        }
    }

    private void tick() {
        if (grid == null) return;
        try {
        long now = SystemClock.uptimeMillis();
        boolean slow = !scrolling && now - lastSlowTick >= SLOW_FRAME_MS;
        boolean live = now - lastLiveTick >= LIVE_FRAME_MS;
        if (!slow && !live) return;
        if (slow) lastSlowTick = now;
        if (live) lastLiveTick = now;
        float phase = (now % LOOP_MS) / (float) LOOP_MS;
        float progress = Math.min(0.995f, 0.02f + phase / 0.88f * 0.96f);
        for (int i = 0; i < grid.getChildCount(); i++) {
            Object tag = grid.getChildAt(i).getTag();
            if (!(tag instanceof Holder)) continue;
            Holder h = (Holder) tag;
            if (h.id == selected) {
                if (live) h.thumb.setThumbnailProgress(progress);
            } else if (slow) {
                // Offset phases so neighbouring cards are not all at the same frame.
                float p = (phase + (h.id % 7) * 0.13f) % 1f;
                h.thumb.setThumbnailProgress(Math.min(0.995f, 0.02f + p / 0.88f * 0.96f));
            }
        }
        if (!firstFrameLogged) {
            firstFrameLogged = true;
            Log.i(TAG, "animation catalog first animated frame after " + (now - openStartMs) + " ms");
        }
        } catch (Throwable t) {
            Log.w(TAG, "catalog tick error: " + t);
        }
    }

    public void show() {
        openStartMs = SystemClock.uptimeMillis();
        firstFrameLogged = false;
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            w.setLayout(dm.widthPixels - dp(16), Math.round(dm.heightPixels * 0.90f));
        }
        int index = indexOf(selected);
        if (index >= 0) {
            final int pos = index;
            grid.post(() -> grid.setSelection(pos));
        }
        grid.post(() -> Log.i(TAG, "animation catalog shown in " + (SystemClock.uptimeMillis() - openStartMs) + " ms"));
    }

    public void dismiss() {
        if (dialog.isShowing()) dialog.dismiss();
    }

    private int indexOf(int id) {
        for (int i = 0; i < shown.size(); i++) if (shown.get(i).id == id) return i;
        return -1;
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
        shown = new ArrayList<>(AnimationCatalog.filter(category));
        adapter.notifyDataSetChanged();
    }

    private void select(int id) {
        selected = id;
        SharedPreferences prefs = PrefsHelper.getPrefs(activity);
        prefs.edit().putInt("anim_mode", id).apply();
        PrefsHelper.mirrorCriticalToDeviceProtected(activity);
        adapter.notifyDataSetChanged();
        if (listener != null) listener.onSelect(id);
    }

    private static final class Holder {
        int id = -1;
        FrameLayout preview;
        LiquidDropView thumb;
        GradientDrawable border;
        TextView name;
        TextView badge;
    }

    private View createCard() {
        Holder h = new Holder();
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(4), 0, dp(4), dp(10));

        FrameLayout preview = new FrameLayout(activity) {
            @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, widthMeasureSpec);
            }
        };
        GradientDrawable dark = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF1A2233, 0xFF08090C});
        dark.setCornerRadius(dp(16));
        preview.setBackground(dark);
        preview.setClipToOutline(true);
        preview.setPadding(dp(2), dp(2), dp(2), dp(2));

        LiquidDropView thumb = new LiquidDropView(activity);
        thumb.setThumbnailMode(true);
        thumb.setEmojiTrail(emojiTrail);
        thumb.setEmojiBurstSet(emojiSet);
        thumb.setThumbnailProgress(FROZEN_PROGRESS);
        if (wallpaper != null && !wallpaper.isRecycled()) thumb.setThumbnailWallpaper(wallpaper);
        thumb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        thumb.setClickable(false);
        preview.addView(thumb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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

        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(dp(16));
        preview.setForeground(border);

        box.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView name = label("", 11.5f, 0xFFE6E8EE, false);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setMaxLines(2);
        name.setMinLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(dp(1), dp(5), dp(1), 0);
        box.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.setClickable(true);
        box.setFocusable(true);

        h.preview = preview;
        h.thumb = thumb;
        h.border = border;
        h.name = name;
        h.badge = badge;
        box.setTag(h);
        return box;
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return shown.get(position).id; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            View box = convertView != null ? convertView : createCard();
            Holder h = (Holder) box.getTag();
            AnimationCatalog.Entry entry = shown.get(position);
            if (h.id != entry.id) {
                h.id = entry.id;
                h.thumb.setAnimMode(entry.id);
                h.thumb.setThumbnailProgress(FROZEN_PROGRESS);
            }
            h.name.setText(entry.title(ru));
            h.badge.setVisibility(entry.fullscreen ? View.VISIBLE : View.GONE);
            boolean on = entry.id == selected;
            h.border.setStroke(on ? dp(2.5f) : dp(1), on ? Color.WHITE : 0xFF2B2E36);
            box.setContentDescription(entry.title(ru) + ", " + entry.category.title(ru));
            box.setSelected(on);
            final int id = entry.id;
            box.setOnClickListener(v -> select(id));
            return box;
        }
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
