package com.custom.glassfp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Entry menu and live vector grid for fingerprint icons. */
public final class IconCatalogDialog {
    public interface Actions {
        void onPreset(int id);
        void onImage();
        void onCrop();
        void onSymbol();
        void onNone();
    }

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

    public static void showCatalog(Activity a, boolean ru, Actions actions) {
        Dialog dialog = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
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

        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        android.content.SharedPreferences prefs = PrefsHelper.getPrefs(a);
        final int selected = prefs.getInt("icon_type", 0) == LiquidDropView.ICON_PRESET
            ? IconPresetCatalog.findById(prefs.getInt("icon_preset_id", 0)).id : -1;

        final int[] filter = new int[]{-1};
        HorizontalScrollView chipScroll = new HorizontalScrollView(a);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(a);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams chipScrollLp = new LinearLayout.LayoutParams(-1, -2);
        chipScrollLp.bottomMargin = dp(a, 6);
        root.addView(chipScroll, root.indexOfChild(scroll), chipScrollLp);

        int[] counts = new int[3];
        for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) counts[e.category]++;
        String[] chipNames = {
            (ru ? "Все" : "All") + " (" + IconPresetCatalog.all().size() + ")",
            (ru ? "Прошивки" : "ROM Styles") + " (" + counts[IconPresetCatalog.CAT_ROM] + ")",
            (ru ? "Игровые / Кибер" : "Gaming / Cyber") + " (" + counts[IconPresetCatalog.CAT_GAMING] + ")",
            (ru ? "Минимал и арт" : "Minimal & Art") + " (" + counts[IconPresetCatalog.CAT_ART] + ")"
        };
        final List<TextView> chipViews = new ArrayList<>();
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
            content.removeAllViews();
            for (int i = 0; i < chipViews.size(); i++) {
                boolean on = (i - 1) == filter[0];
                chipViews.get(i).setBackground(bg(a, on ? 0xFFB8D4FF : 0xFF22262F, 19, on ? 0xFFB8D4FF : 0xFF343945, 1));
                chipViews.get(i).setTextColor(on ? 0xFF101216 : 0xFFE6E8EE);
            }
            int[] order = {IconPresetCatalog.CAT_ROM, IconPresetCatalog.CAT_GAMING, IconPresetCatalog.CAT_ART};
            String[] sectionNames = {
                ru ? "Стили прошивок" : "ROM Styles",
                ru ? "Игровые / Кибер" : "Gaming / Cyber",
                ru ? "Минимал и арт" : "Minimal & Art"
            };
            for (int g = 0; g < order.length; g++) {
                if (filter[0] >= 0 && filter[0] != order[g]) continue;
                List<IconPresetCatalog.Entry> list = new ArrayList<>();
                for (IconPresetCatalog.Entry e : IconPresetCatalog.all()) {
                    if (e.category == order[g]) list.add(e);
                }
                if (list.isEmpty()) continue;
                if (filter[0] < 0) {
                    TextView section = text(a, sectionNames[g] + "  ·  " + list.size(), 14, 0xFFB8D4FF, true);
                    section.setPadding(dp(a, 4), dp(a, 8), 0, dp(a, 10));
                    content.addView(section);
                }
                for (int start = 0; start < list.size(); start += 3) {
                    LinearLayout row = new LinearLayout(a);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    for (int col = 0; col < 3; col++) {
                        View child;
                        if (start + col < list.size()) {
                            final IconPresetCatalog.Entry e = list.get(start + col);
                            LinearLayout box = new LinearLayout(a);
                            box.setOrientation(LinearLayout.VERTICAL);
                            IconView icon = new IconView(a, e.id);
                            boolean on = e.id == selected;
                            icon.setBackground(bg(a, 0xFF08090C, 16, on ? Color.WHITE : 0xFF2B2E36, on ? 2.5f : 1f));
                            box.addView(icon, new LinearLayout.LayoutParams(-1, -2));
                            TextView name = text(a, e.title(ru), 11.5f, 0xFFE6E8EE, false);
                            name.setGravity(Gravity.CENTER_HORIZONTAL);
                            name.setMinLines(2);
                            name.setMaxLines(2);
                            name.setEllipsize(TextUtils.TruncateAt.END);
                            name.setPadding(dp(a, 1), dp(a, 5), dp(a, 1), 0);
                            box.addView(name, new LinearLayout.LayoutParams(-1, -2));
                            box.setContentDescription(e.title(ru));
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
                            child = box;
                        } else {
                            child = new FrameLayout(a);
                        }
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                        lp.setMargins(dp(a, 4), 0, dp(a, 4), dp(a, 10));
                        row.addView(child, lp);
                    }
                    content.addView(row, new LinearLayout.LayoutParams(-1, -2));
                }
            }
            scroll.scrollTo(0, 0);
        };
        rebuild[0].run();

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.65f);
        }
        dialog.show();
        if (w != null) {
            android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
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
        t.setTextSize(sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
