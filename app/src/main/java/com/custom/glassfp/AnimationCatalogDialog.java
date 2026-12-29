package com.custom.glassfp;

import android.animation.ValueAnimator;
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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-height catalog with lazily built, recycled cards (GridView). Cards show cached static
 * thumbnails rendered off the main thread; only the selected card hosts a live LiquidDropView.
 */
public final class AnimationCatalogDialog {
    public interface OnSelect {
        void onSelect(int mode);
    }

    private static final String TAG = "GlassFP-Catalog";
    private static final int ACCENT = 0xFFB8D4FF;

    private final Activity activity;
    private final boolean ru;
    private final Bitmap wallpaper;
    private final OnSelect listener;
    private final Dialog dialog;
    private final List<TextView> filters = new ArrayList<>();
    private final AnimationThumbnailRenderer thumbs;
    private final Adapter adapter = new Adapter();
    private GridView grid;
    private ValueAnimator ticker;
    private LiquidDropView liveView;
    private int liveId = -1;
    private long lastTick = 0L;
    private long openStartMs = 0L;
    private int selected;
    private AnimationCatalog.Category category = null;
    private List<AnimationCatalog.Entry> shown = new ArrayList<>();

    public AnimationCatalogDialog(Activity activity, boolean russian, int selected, Bitmap wallpaper, OnSelect listener) {
        this.activity = activity;
        this.ru = russian;
        this.selected = AnimationCatalog.findById(selected).id;
        this.wallpaper = wallpaper;
        this.listener = listener;
        this.thumbs = new AnimationThumbnailRenderer(activity);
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
            @Override public void onScrollStateChanged(AbsListView view, int scrollState) {}
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                attachLiveToSelected();
            }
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

        ticker = ValueAnimator.ofFloat(0f, 1f);
        ticker.setDuration(1800L);
        ticker.setRepeatCount(ValueAnimator.INFINITE);
        ticker.setInterpolator(new LinearInterpolator());
        ticker.addUpdateListener(a -> {
            long now = SystemClock.uptimeMillis();
            if (now - lastTick < 33L) return;
            lastTick = now;
            if (liveView == null || liveView.getParent() == null) return;
            float f = (Float) a.getAnimatedValue();
            float progress = Math.min(0.995f, 0.02f + f / 0.88f * 0.96f);
            liveView.setThumbnailProgress(progress);
        });
        dialog.setOnShowListener(d -> {
            ticker.start();
            requestThumbnails();
        });
        dialog.setOnDismissListener(d -> {
            ticker.cancel();
            detachLive();
            thumbs.close();
        });
    }

    public void show() {
        openStartMs = SystemClock.uptimeMillis();
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            w.setLayout(dm.widthPixels - dp(16), Math.round(dm.heightPixels * 0.90f));
        }
        int index = indexOf(selected);
        if (index >= 0) {
            final int pos = index;
            grid.post(() -> {
                grid.setSelection(pos);
                grid.post(() -> {
                    attachLiveToSelected();
                    Log.i(TAG, "animation catalog first frame after " + (SystemClock.uptimeMillis() - openStartMs) + " ms");
                });
            });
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

    private int thumbSize() {
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int card = (dm.widthPixels - dp(16) - dp(24)) / 3 - dp(8);
        return Math.max(96, Math.min(256, card));
    }

    private void requestThumbnails() {
        int px = thumbSize();
        // Selected first, then the rest in catalog order.
        List<Integer> order = new ArrayList<>();
        order.add(selected);
        for (AnimationCatalog.Entry e : AnimationCatalog.all()) if (e.id != selected) order.add(e.id);
        int[] ids = new int[order.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = order.get(i);
        thumbs.request(ids, px, wallpaper, (id, bmp) -> {
            if (!dialog.isShowing()) return;
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                Object tag = child.getTag();
                if (tag instanceof Holder && ((Holder) tag).id == id) ((Holder) tag).image.setImageBitmap(bmp);
            }
        });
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
        detachLive();
        shown = new ArrayList<>(AnimationCatalog.filter(category));
        adapter.notifyDataSetChanged();
        grid.post(this::attachLiveToSelected);
    }

    private void select(int id) {
        selected = id;
        SharedPreferences prefs = PrefsHelper.getPrefs(activity);
        prefs.edit().putInt("anim_mode", id).apply();
        PrefsHelper.mirrorCriticalToDeviceProtected(activity);
        detachLive();
        adapter.notifyDataSetChanged();
        grid.post(this::attachLiveToSelected);
        if (listener != null) listener.onSelect(id);
    }

    private void detachLive() {
        if (liveView != null && liveView.getParent() instanceof ViewGroup) {
            ((ViewGroup) liveView.getParent()).removeView(liveView);
        }
    }

    /** Moves the single live preview view into the selected card if it is currently on screen. */
    private void attachLiveToSelected() {
        if (grid == null) return;
        Holder target = null;
        for (int i = 0; i < grid.getChildCount(); i++) {
            Object tag = grid.getChildAt(i).getTag();
            if (tag instanceof Holder && ((Holder) tag).id == selected) {
                target = (Holder) tag;
                break;
            }
        }
        if (target == null) {
            detachLive();
            return;
        }
        if (liveView == null) {
            liveView = new LiquidDropView(activity);
            liveView.setThumbnailMode(true);
            if (wallpaper != null && !wallpaper.isRecycled()) liveView.setThumbnailWallpaper(wallpaper);
            liveView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        if (liveId != selected) {
            liveView.setAnimMode(selected);
            liveId = selected;
        }
        if (liveView.getParent() != target.preview) {
            detachLive();
            target.preview.addView(liveView, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    private static final class Holder {
        int id = -1;
        FrameLayout preview;
        ImageView image;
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

        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
        h.image = image;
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
            if (h.id == selected && liveView != null && liveView.getParent() == h.preview && entry.id != selected) {
                detachLive();
            }
            h.id = entry.id;
            h.name.setText(entry.title(ru));
            h.badge.setVisibility(entry.fullscreen ? View.VISIBLE : View.GONE);
            Bitmap bmp = AnimationThumbnailRenderer.cached(entry.id, thumbSize(), wallpaper);
            h.image.setImageBitmap(bmp);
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
