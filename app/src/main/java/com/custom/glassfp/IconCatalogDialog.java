package com.custom.glassfp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.HandlerThread;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Entry menu and lazily built, recycled vector grid for fingerprint icons. */
public final class IconCatalogDialog {
    public interface Actions {
        void onPreset(int id);
        void onImage();
        void onCrop();
        void onSymbol();
        void onNone();
    }

    private static final LruCache<Long, Bitmap> ICON_CACHE = new LruCache<Long, Bitmap>(3 * 1024 * 1024) {
        @Override protected int sizeOf(Long key, Bitmap value) { return value.getByteCount(); }
    };

    private IconCatalogDialog() {}

    public static void showMenu(Activity a, boolean ru, boolean hasImage, Actions actions) {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> runs = new ArrayList<>();
        labels.add(ru ? "Каталог иконок (" + IconPresetCatalog.all().size() + ")" : "Icon catalog (" + IconPresetCatalog.all().size() + ")");
        runs.add(() -> showCatalog(a, ru, actions));
        labels.add(ru ? "Своя картинка / GIF (с обрезкой)" : "Custom image / GIF (with cropping)");
        runs.add(actions::onImage);
        if (hasImage) {
            labels.add(ru ? "Обрезать текущую картинку" : "Crop current image");
            runs.add(actions::onCrop);
        }
        labels.add(ru ? "Свой эмодзи / символ" : "Custom emoji / symbol");
        runs.add(actions::onSymbol);
        labels.add(ru ? "Без иконки (выкл)" : "No icon (off)");
        runs.add(actions::onNone);
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(ru ? "Значок отпечатка" : "Fingerprint Icon")
            .setItems(labels.toArray(new String[0]), (dialog, which) -> runs.get(which).run())
            .setNegativeButton(ru ? "Отмена" : "Cancel", null)
            .show();
    }

    private static long key(int id, int px) { return ((long) id << 32) | (px & 0xFFFFFFFFL); }

    static Bitmap cachedIcon(int id, int px) {
        Bitmap b = ICON_CACHE.get(key(id, px));
        return b != null && !b.isRecycled() ? b : null;
    }

    /** Draws one icon into a small bitmap (vector drawing is software-safe, so this runs off the main thread). */
    static Bitmap renderIcon(int id, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        new IconPresetCatalog.Renderer().draw(c, id, px * 0.5f, px * 0.5f, px * 0.36f, 1f);
        return b;
    }

    public static void showCatalog(final Activity a, final boolean ru, final Actions actions) {
        final Dialog dialog = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 10));
        root.setBackground(bg(a, 0xFF101216, 24, 0xFF303540, 1));

        LinearLayout header = new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(a, 4), 0, 0, dp(a, 12));
        TextView title = text(a, ru ? "Каталог иконок" : "Icon Catalog", 20, Color.WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = text(a, "✕", 18, Color.WHITE, true);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription(ru ? "Закрыть" : "Close");
        close.setOnClickListener(v -> dialog.dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(a, 44), dp(a, 44)));
        root.addView(header);

        android.content.SharedPreferences prefs = PrefsHelper.getPrefs(a);
        final int selected = prefs.getInt("icon_type", 0) == LiquidDropView.ICON_PRESET
            ? IconPresetCatalog.findById(prefs.getInt("icon_preset_id", 0)).id : -1;

        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        final int px = Math.max(96, Math.min(256, (dm.widthPixels - dp(a, 16) - dp(a, 24)) / 3 - dp(a, 8)));

        final int[] filter = new int[]{-1};
        HorizontalScrollView chipScroll = new HorizontalScrollView(a);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(a);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams chipScrollLp = new LinearLayout.LayoutParams(-1, -2);
        chipScrollLp.bottomMargin = dp(a, 6);
        root.addView(chipScroll, chipScrollLp);

        int[] counts = new int[3];
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) counts[e.category]++;
        String[] chipNames = {
            (ru ? "Все" : "All") + " (" + IconPresetCatalog.all().size() + ")",
            (ru ? "Прошивки" : "ROM Styles") + " (" + counts[IconPresetCatalog.CAT_ROM] + ")",
            (ru ? "Кибер и игры" : "Cyber & Gaming") + " (" + counts[IconPresetCatalog.CAT_GAMING] + ")",
            (ru ? "Арт и символы" : "Art & Symbols") + " (" + counts[IconPresetCatalog.CAT_ART] + ")"
        };
        final List<TextView> chipViews = new ArrayList<>();
        final GridView grid = new GridView(a);
        final List<IconPresetCatalog.Entry> shown = new ArrayList<>();
        final BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return shown.get(position).id; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout box;
                if (convertView instanceof LinearLayout) {
                    box = (LinearLayout) convertView;
                } else {
                    box = new LinearLayout(a);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setPadding(dp(a, 4), 0, dp(a, 4), dp(a, 10));
                    ImageView icon = new ImageView(a);
                    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    box.addView(icon, new LinearLayout.LayoutParams(-1, -2));
                    TextView name = text(a, "", 11.5f, 0xFFE6E8EE, false);
                    name.setGravity(Gravity.CENTER_HORIZONTAL);
                    name.setMinLines(2);
                    name.setMaxLines(2);
                    name.setEllipsize(TextUtils.TruncateAt.END);
                    name.setPadding(dp(a, 1), dp(a, 5), dp(a, 1), 0);
                    box.addView(name, new LinearLayout.LayoutParams(-1, -2));
                }
                final IconPresetCatalog.Entry e = shown.get(position);
                ImageView icon = (ImageView) box.getChildAt(0);
                TextView name = (TextView) box.getChildAt(1);
                boolean on = e.id == selected;
                icon.setBackground(bg(a, 0xFF08090C, 16, on ? Color.WHITE : 0xFF2B2E36, on ? 2.5f : 1f));
                Bitmap bmp = cachedIcon(e.id, px);
                if (bmp != null) icon.setImageBitmap(bmp);
                else {
                    icon.setImageDrawable(null);
                    icon.setImageBitmap(renderIcon(e.id, px)); // cheap vector fallback until the cache is warm
                }
                name.setText(e.title(ru));
                box.setContentDescription(e.title(ru));
                box.setTag(e.id);
                box.setSelected(on);
                box.setOnClickListener(v -> {
                    PrefsHelper.getPrefs(a).edit()
                        .putInt("icon_type", LiquidDropView.ICON_PRESET)
                        .putInt("icon_preset_id", e.id)
                        .putLong("icon_updated_ms", System.currentTimeMillis())
                        .apply();
                    PrefsHelper.mirrorCriticalToDeviceProtected(a);
                    actions.onPreset(e.id);
                    dialog.dismiss();
                });
                return box;
            }
        };
        final Runnable[] rebuild = new Runnable[1];
        for (int i = 0; i < chipNames.length; i++) {
            final int cat = i - 1;
            TextView chip = text(a, chipNames[i], 12.5f, Color.WHITE, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(a, 14), 0, dp(a, 14), 0);
            chip.setOnClickListener(v -> {
                filter[0] = cat;
                rebuild[0].run();
            });
            chipViews.add(chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(a, 38));
            lp.rightMargin = dp(a, 6);
            chipRow.addView(chip, lp);
        }
        rebuild[0] = () -> {
            for (int i = 0; i < chipViews.size(); i++) {
                boolean on = (i - 1) == filter[0];
                chipViews.get(i).setBackground(bg(a, on ? 0xFFB8D4FF : 0xFF22262F, 19, on ? 0xFFB8D4FF : 0xFF343945, 1));
                chipViews.get(i).setTextColor(on ? 0xFF101216 : 0xFFE6E8EE);
            }
            shown.clear();
            int[] order = {IconPresetCatalog.CAT_ROM, IconPresetCatalog.CAT_GAMING, IconPresetCatalog.CAT_ART};
            for (int g : order) {
                if (filter[0] >= 0 && filter[0] != g) continue;
                for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) if (e.category == g) shown.add(e);
            }
            adapter.notifyDataSetChanged();
            grid.setSelection(0);
        };

        grid.setNumColumns(3);
        grid.setVerticalScrollBarEnabled(false);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setCacheColorHint(Color.TRANSPARENT);
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        rebuild[0].run();

        // Warm the thumbnail cache in the background.
        final HandlerThread ht = new HandlerThread("GlassFP-IconThumbs");
        ht.start();
        final Handler main = new Handler(android.os.Looper.getMainLooper());
        new Handler(ht.getLooper()).post(() -> {
            for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) {
                if (cachedIcon(e.id, px) == null) {
                    try {
                        ICON_CACHE.put(key(e.id, px), renderIcon(e.id, px));
                    } catch (Throwable ignored) {}
                }
            }
            main.post(() -> { if (dialog.isShowing()) adapter.notifyDataSetChanged(); });
            ht.quitSafely();
        });
        dialog.setOnDismissListener(d -> ht.quitSafely());

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.65f);
        }
        dialog.show();
        if (w != null) {
            w.setLayout(dm.widthPixels - dp(a, 16), Math.round(dm.heightPixels * 0.86f));
        }
    }

    public static final class IconView extends View {
        private final IconPresetCatalog.Renderer renderer = new IconPresetCatalog.Renderer();
        private int id;

        public IconView(Context c, int id) {
            super(c);
            this.id = id;
        }

        public void setIcon(int id) {
            this.id = id;
            invalidate();
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            setMeasuredDimension(w, w);
        }

        @Override protected void onDraw(Canvas canvas) {
            float r = Math.min(getWidth(), getHeight()) * 0.36f;
            renderer.draw(canvas, id, getWidth() * 0.5f, getHeight() * 0.5f, r, 1f);
        }
    }

    static GradientDrawable bg(Context c, int color, float radius, int stroke, float strokeWidth) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        if (strokeWidth > 0) d.setStroke(Math.max(1, dp(c, strokeWidth)), stroke);
        return d;
    }

    static TextView text(Context c, String s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
