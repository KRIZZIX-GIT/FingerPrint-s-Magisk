package com.custom.glassfp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int REQ_PICK_WALLPAPER = 101;

    private static volatile String cachedTouchscreen = null;
    private static volatile String cachedModuleVersion = null;
    private static volatile boolean statusCacheLoading = false;

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final UiClickGuard dialogGuard = new UiClickGuard();
    private android.app.Dialog activeDialog;

    private boolean isAnyDialogShowing() {
        return activeDialog != null && activeDialog.isShowing();
    }

    private boolean beginDialogOpen(boolean bypassDebounce) {
        if (isFinishing() || isDestroyed()) return false;
        if (isAnyDialogShowing()) return false;
        return bypassDebounce || dialogGuard.allow(android.os.SystemClock.uptimeMillis());
    }

    private void trackDialog(android.app.Dialog dlg, Runnable onDismissExtra) {
        activeDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (activeDialog == dlg) activeDialog = null;
            if (onDismissExtra != null) onDismissExtra.run();
        });
    }
    private SharedPreferences prefs;
    private int posX, posY, effectSize, animMode, speedPct;
    private ImageView bgView;
    private LiquidDropView preview;
    private RingView ring;
    private TextView sizeText, xText, yText, speedText, statusBadge;
    private SeekBar sizeSlider;
    private final List<TextView> chips = new ArrayList<>();

    private int colSurface, colCard, colPrimary, colOnPrimary, colSecondary, colOnSecondary, colText, colSub;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleManager.applyLocale(base));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        colSurface = sysColor("system_neutral1_900", 0xFF111318);
        colCard = sysColor("system_neutral1_800", 0xFF1E2023);
        colPrimary = sysColor("system_accent1_200", 0xFFA8C7FA);
        colOnPrimary = sysColor("system_accent1_900", 0xFF062E6F);
        colSecondary = sysColor("system_accent2_700", 0xFF33445C);
        colOnSecondary = sysColor("system_accent2_100", 0xFFD3E3FD);
        colText = sysColor("system_neutral1_100", 0xFFE2E2E9);
        colSub = sysColor("system_neutral2_300", 0xFFC4C6D0);

        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        WindowManager.LayoutParams wp = getWindow().getAttributes();
        wp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(wp);

        prefs = getSharedPreferences(PrefsHelper.PREFS_NAME, MODE_PRIVATE);
        int[] sz = WallpaperExtractor.screenSize(this);
        posX = prefs.getInt("pos_x", sz[0] / 2);
        posY = prefs.getInt("pos_y", Math.round(sz[1] * 0.73f));
        effectSize = clamp(PrefsHelper.effectSize(prefs), 100, 600);
        animMode = AnimationCatalog.findById(prefs.getInt("anim_mode", LiquidDropView.MODE_EMOJI)).id;
        speedPct = Math.round(PrefsHelper.animSpeed(prefs) * 100);
        // Remove settings that only belonged to the standalone app.
        prefs.edit().remove("root_mode_enabled").remove("rom_override").apply();
        if (!prefs.contains("icon_type")) {
            prefs.edit().putInt("icon_type", LiquidDropView.ICON_NONE).apply();
        }

        buildUi();
        savePrefs();
        loadWallpaper(false);
        warmStatusCacheAsync(null);

        if (!prefs.getBoolean("setup_completed", false)) ui.post(this::showWelcome);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(colSurface);

        bgView = new ImageView(this);
        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bgView, new FrameLayout.LayoutParams(-1, -1));

        preview = new LiquidDropView(this);
        preview.setPreviewMode(true);
        preview.setAnimMode(animMode);
        preview.setEmojiTrail(prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN));
        preview.setEmojiBurstSet(prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET));
        PrefsHelper.applyTiming(this, preview);
        preview.loadIconFromPrefs(prefs);
        preview.setGeometry(posX, posY, prefs.getInt("icon_size", 260), effectSize);
        preview.prewarm();
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        ring = new RingView(this);
        root.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        // Единая компактная стеклянная карточка сверху; низ экрана свободен для живого превью
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(14), dp(12), dp(14), dp(14));
        top.setBackground(HomeUi.glass(this, 28));
        top.setClickable(true);

        LinearLayout header = HomeUi.hrow(this);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView appTitle = text("Fingerprint's", 20, colText, true);
        appTitle.setSingleLine(true);
        titles.addView(appTitle);
        statusBadge = text("", 11.5f, colSub, true);
        statusBadge.setSingleLine(true);
        statusBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-2, -2);
        sbLp.topMargin = dp(3);
        titles.addView(statusBadge, sbLp);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

        previewControls = new PreviewControls(this, isRu(), root, preview, bgView);
        previewControls.setScannerGuide(ring);
        TextView eye = HomeUi.squareButton(this, "👁", 19, tr("Полноэкранный предпросмотр", "Fullscreen preview"));
        eye.setOnClickListener(v -> previewControls.enter());
        header.addView(eye);
        TextView lang = HomeUi.squareButton(this, isRu() ? "RU" : "EN", 13, tr("Язык", "Language"));
        lang.setOnClickListener(v -> {
            if (!beginDialogOpen(false)) return;
            LanguagePickerHelper.showLanguageDialog(this, this::recreate);
        });
        LinearLayout.LayoutParams langLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        langLp.leftMargin = dp(8);
        header.addView(lang, langLp);
        TextView gear = HomeUi.squareButton(this, "⚙", 19, tr("Настройки", "Settings"));
        gear.setOnClickListener(v -> showSettings());
        LinearLayout.LayoutParams gearLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        gearLp.leftMargin = dp(8);
        header.addView(gear, gearLp);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.bottomMargin = dp(12);
        top.addView(header, hlp);

        TextView[] animSub = new TextView[1];
        catalogButton = null;
        LinearLayout animRow = HomeUi.heroRow(this, "✦",
            tr("Каталог анимаций", "Animation Catalog") + " (" + AnimationCatalog.all().size() + ")", animSub);
        animRow.setOnClickListener(v -> openAnimationCatalog());
        catalogSubtitle = animSub[0];
        top.addView(animRow, new LinearLayout.LayoutParams(-1, -2));

        TextView[] iconSub = new TextView[1];
        LinearLayout iconRow = HomeUi.heroRow(this, "◉", tr("Иконка отпечатка", "Fingerprint Icon"), iconSub);
        iconRow.setOnClickListener(v -> showIconPickerDialog());
        iconSubtitle = iconSub[0];
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(-1, -2);
        irLp.topMargin = dp(8);
        top.addView(iconRow, irLp);

        // Contextual 3rd hero row: only visible while the "Emoji" animation is selected.
        TextView[] emojiSub = new TextView[1];
        emojiSettingsRow = HomeUi.heroRow(this, "✨", tr("Настройка анимации", "Animation settings"), emojiSub);
        emojiSettingsSubtitle = emojiSub[0];
        emojiSettingsRow.setOnClickListener(v -> showEmojiBurstDialog());
        emojiSettingsRow.setVisibility(animMode == LiquidDropView.MODE_EMOJI ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams emojiRowLp = new LinearLayout.LayoutParams(-1, -2);
        emojiRowLp.topMargin = dp(8);
        top.addView(emojiSettingsRow, emojiRowLp);

        LinearLayout tiles = HomeUi.hrow(this);
        LinearLayout tilePos = HomeUi.tile(this, "⌖", tr("Позиция\nи размер", "Position\n& size"));
        tilePos.setOnClickListener(v -> showPositionSheet());
        LinearLayout tileSpeed = HomeUi.tile(this, "⚡", tr("Скорость\nи хвост", "Speed\n& tail"));
        tileSpeed.setOnClickListener(v -> showSpeedSheet());
        LinearLayout tileTools = HomeUi.tile(this, "🛠", tr("Инструменты", "Tools"));
        tileTools.setOnClickListener(v -> showToolsSheet());
        LinearLayout[] arr = {tilePos, tileSpeed, tileTools};
        for (int i = 0; i < arr.length; i++) {
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i > 0) tlp.leftMargin = dp(8);
            tiles.addView(arr[i], tlp);
        }
        LinearLayout.LayoutParams tilesLp = new LinearLayout.LayoutParams(-1, -2);
        tilesLp.topMargin = dp(8);
        top.addView(tiles, tilesLp);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        topLp.leftMargin = dp(12);
        topLp.rightMargin = dp(12);
        topLp.topMargin = dp(12);
        root.addView(top, topLp);

        TextView testCta = HomeUi.pillButton(this, tr("▶  Тест анимации", "▶  Test animation"), true);
        testCta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        testCta.setOnClickListener(v -> {
            PrefsHelper.applyTiming(this, preview);
            preview.triggerDrop(null);
        });
        FrameLayout.LayoutParams ctaLp = new FrameLayout.LayoutParams(-1, dp(54), Gravity.BOTTOM);
        ctaLp.leftMargin = dp(16);
        ctaLp.rightMargin = dp(16);
        ctaLp.bottomMargin = dp(14);
        root.addView(testCta, ctaLp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets in = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            FrameLayout.LayoutParams t = (FrameLayout.LayoutParams) top.getLayoutParams();
            t.topMargin = in.top + dp(8);
            top.setLayoutParams(t);
            FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) testCta.getLayoutParams();
            b.bottomMargin = in.bottom + dp(14);
            testCta.setLayoutParams(b);
            return insets;
        });

        setContentView(root);
        updateGeometry();
        updateSpeedText();
        refreshHomeSummaries();
    }

    private class RingView extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sensorGuide = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float offX, offY;
        private boolean dragging;

        RingView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(2));
            stroke.setColor(0xCCFFFFFF);
            fill.setColor(0x22FFFFFF);
            sensorGuide.setStyle(Paint.Style.STROKE);
            sensorGuide.setStrokeWidth(Math.max(1f, dp(1)));
            sensorGuide.setColor(0xAAFFFFFF);
        }

        @Override protected void onDraw(Canvas canvas) {
            float r = effectSize * 0.48f;
            canvas.drawCircle(posX, posY, r, fill);
            canvas.drawCircle(posX, posY, r, stroke);
            float sensor = PrefsHelper.computeScannerHitRadiusPx(getResources().getDisplayMetrics().density);
            canvas.drawCircle(posX, posY, sensor, sensorGuide);
            float cross = dp(4);
            canvas.drawLine(posX - cross, posY, posX + cross, posY, sensorGuide);
            canvas.drawLine(posX, posY - cross, posX, posY + cross, sensorGuide);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int[] sz = WallpaperExtractor.screenSize(MainActivity.this);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (Math.hypot(e.getX() - posX, e.getY() - posY) <= Math.max(effectSize * 0.55f, dp(36))) {
                        dragging = true;
                        offX = e.getX() - posX;
                        offY = e.getY() - posY;
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) {
                        posX = clamp(Math.round(e.getX() - offX), 0, sz[0]);
                        posY = clamp(Math.round(e.getY() - offY), 0, sz[1]);
                        updateGeometry();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        savePrefs();
                    }
                    return true;
            }
            return true;
        }
    }

    static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    static int centerX(int screenWidth) {
        return Math.max(0, screenWidth / 2);
    }

    private void move(int dx, int dy) {
        int[] sz = WallpaperExtractor.screenSize(this);
        posX = clamp(posX + dx, 0, sz[0]);
        posY = clamp(posY + dy, 0, sz[1]);
        updateGeometry();
    }

    private void setSize(int v) {
        effectSize = clamp(v, 100, 600);
        if (sizeSlider != null) sizeSlider.setProgress(effectSize - 100);
        updateGeometry();
    }

    private void updateGeometry() {
        int iconSize = prefs.getInt("icon_size", 260);
        preview.setGeometry(posX, posY, iconSize, effectSize);
        if (iconSizeRow != null) {
            iconSizeRow.setVisibility(prefs.getInt("icon_type", 0) == LiquidDropView.ICON_NONE ? View.GONE : View.VISIBLE);
            iconSizeLabel.setText(tr("Размер значка: ", "Icon size: ") + iconSize + " px");
        }
        ring.invalidate();
        if (sizeText != null) sizeText.setText(effectSize + " px");
        if (xText != null) xText.setText("X: " + posX);
        if (yText != null) yText.setText("Y: " + posY);
        refreshHomeSummaries();
    }

    private void updateSpeedText() {
        if (speedText != null) speedText.setText(tr("Тип сканера", "Scanner type"));
    }

    private void updateScannerLabel(Button b) {
        boolean optical = prefs.getInt("scanner_type", TouchDetectorOverlayService.SCANNER_OPTICAL)
            == TouchDetectorOverlayService.SCANNER_OPTICAL;
        b.setText(optical ? tr("Сканер: оптика", "Scanner: optical") : tr("Сканер: ультразвук", "Scanner: ultrasonic"));
    }

    private static final int REQ_PICK_ICON = 102;
    private PreviewControls previewControls;
    private LinearLayout iconSizeRow;
    private TextView iconSizeLabel;

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (previewControls != null && previewControls.exit()) return;
        super.onBackPressed();
    }

    private void applyIconChange(SharedPreferences.Editor editor) {
        editor.putLong("icon_updated_ms", System.currentTimeMillis()).apply();
        PrefsHelper.mirror(this);
        preview.loadIconFromPrefs(prefs);
        updateGeometry();
        refreshHomeSummaries();
    }

    private void showIconPickerDialog() {
        if (!beginDialogOpen(false)) return;
        final File existing = new File(getFilesDir(), "custom_fp_icon.gif");
        IconCatalogDialog.showMenu(this, isRu(), existing.exists() && existing.length() > 0,
            new IconCatalogDialog.Actions() {
                @Override public void onPreset(int id) {
                    applyIconChange(prefs.edit().putInt("icon_type", LiquidDropView.ICON_PRESET)
                        .putInt("icon_preset_id", id));
                }
                @Override public void onImage() {
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("image/*");
                    pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(Intent.createChooser(pick,
                        tr("Выбери GIF или картинку", "Pick a GIF or image")), REQ_PICK_ICON);
                }
                @Override public void onCrop() { openIconCropper(existing); }
                @Override public void onSymbol() {
                    android.widget.EditText input = new android.widget.EditText(MainActivity.this);
                    input.setText(prefs.getString("custom_symbol", "👻"));
                    input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
                    input.setGravity(Gravity.CENTER);
                    input.setSelection(input.getText().length());
                    new AlertDialog.Builder(MainActivity.this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(tr("Свой эмодзи / символ", "Custom emoji / symbol"))
                        .setView(input)
                        .setPositiveButton(tr("Применить", "Apply"), (d, w) -> {
                            String value = input.getText().toString().trim();
                            if (!value.isEmpty()) {
                                applyIconChange(prefs.edit().putString("custom_symbol", value)
                                    .putInt("icon_type", LiquidDropView.ICON_SYMBOL));
                            }
                        })
                        .setNegativeButton(tr("Отмена", "Cancel"), null)
                        .show();
                }
                @Override public void onNone() {
                    applyIconChange(prefs.edit().putInt("icon_type", LiquidDropView.ICON_NONE));
                }
            });
    }

    private void openIconCropper(File file) {
        IconCropDialog.show(this, file,
            prefs.getFloat("icon_crop_scale", 1f),
            prefs.getFloat("icon_crop_dx", 0f),
            prefs.getFloat("icon_crop_dy", 0f),
            isRu(), (scale, dx, dy) -> applyIconChange(prefs.edit()
                .putInt("icon_type", LiquidDropView.ICON_GIF)
                .putFloat("icon_crop_scale", scale)
                .putFloat("icon_crop_dx", dx)
                .putFloat("icon_crop_dy", dy)));
    }

    private void saveIconImage(Uri uri) {
        if (bg.isShutdown()) return;
        toast(tr("Загрузка значка...", "Loading icon..."));
        bg.execute(() -> {
            File tmp = new File(getFilesDir(), "custom_fp_icon.tmp");
            File out = new File(getFilesDir(), "custom_fp_icon.gif");
            try {
                try (InputStream in = getContentResolver().openInputStream(uri);
                     java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) {
                    if (in == null) throw new java.io.IOException("No input stream");
                    byte[] buffer = new byte[16384];
                    int n;
                    long total = 0;
                    while ((n = in.read(buffer)) != -1) {
                        total += n;
                        if (total > 30L * 1024L * 1024L) throw new java.io.IOException("File is too large");
                        fos.write(buffer, 0, n);
                    }
                }
                // Validate before replacing the previously saved icon.
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(tmp),
                    (decoder, info, source) -> decoder.setTargetSize(1, 1));
                java.nio.file.Files.move(tmp.toPath(), out.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                // Keep a copy available to the lock screen before the first unlock after reboot.
                File de = new File(createDeviceProtectedStorageContext().getFilesDir(), "custom_fp_icon.gif");
                java.nio.file.Files.copy(out.toPath(), de.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    applyIconChange(prefs.edit().putInt("icon_type", LiquidDropView.ICON_GIF)
                        .putFloat("icon_crop_scale", 1f)
                        .putFloat("icon_crop_dx", 0f)
                        .putFloat("icon_crop_dy", 0f));
                    openIconCropper(out);
                });
            } catch (Throwable t) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                ui.post(() -> toast(tr("Не удалось открыть изображение", "Could not open image")));
            }
        });
    }

    private TextView catalogButton;
    private AnimationCatalogDialog animationCatalogDialog;

    private void openAnimationCatalog() {
        if (!beginDialogOpen(false)) return;
        if (animationCatalogDialog != null) animationCatalogDialog.dismiss();
        Bitmap wallpaper = null;
        if (bgView.getDrawable() instanceof android.graphics.drawable.BitmapDrawable) {
            wallpaper = ((android.graphics.drawable.BitmapDrawable) bgView.getDrawable()).getBitmap();
        }
        animationCatalogDialog = new AnimationCatalogDialog(this, isRu(), animMode, wallpaper, mode -> {
            animMode = mode;
            preview.setAnimMode(mode);
            updateChips();
            savePrefs();
            preview.triggerDrop(null);
        });
        animationCatalogDialog.show();
    }

    private void updateChips() {
        refreshHomeSummaries();
        if (catalogButton == null) return;
        for (int i = 0; i < chips.size(); i++) {
            boolean sel = i == animMode;
            chips.get(i).setBackground(rounded(sel ? colPrimary : colSecondary, dp(17)));
            chips.get(i).setTextColor(sel ? colOnPrimary : colOnSecondary);
        }
    }

    private void savePrefs() {
        prefs.edit()
            .putInt("pos_x", posX).putInt("pos_y", posY)
            .putInt("size", effectSize).putInt("effect_size", effectSize)
            .putInt("anim_mode", animMode)
            .apply();
        PrefsHelper.mirror(this);
    }

    private interface Step { void apply(int delta); }

    private Button stepButton(String label, Step step) {
        Button b = button(label, colSecondary, colOnSecondary);
        final boolean[] holding = {false};
        final int[] ticks = {0};
        final Runnable repeat = new Runnable() {
            @Override public void run() {
                if (!holding[0]) return;
                ticks[0]++;
                step.apply(ticks[0] > 30 ? 6 : ticks[0] > 12 ? 3 : 1);
                ui.postDelayed(this, 45L);
            }
        };
        b.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    holding[0] = true;
                    ticks[0] = 0;
                    step.apply(1);
                    ui.removeCallbacks(repeat);
                    ui.postDelayed(repeat, 350L);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (holding[0]) {
                        holding[0] = false;
                        ui.removeCallbacks(repeat);
                        savePrefs();
                    }
                    return true;
            }
            return false;
        });
        return b;
    }


    // ==================== Compact home summaries & popup sheets ====================

    private TextView catalogSubtitle;
    private LinearLayout emojiSettingsRow;
    private TextView emojiSettingsSubtitle;
    private TextView iconSubtitle;
    private HomeUi.Sheet positionSheet;
    private Runnable positionRefresh;

    private String iconStateText() {
        int type = prefs.getInt("icon_type", LiquidDropView.ICON_NONE);
        if (type == LiquidDropView.ICON_PRESET) {
            IconPresetCatalog.Entry e = IconPresetCatalog.findById(prefs.getInt("icon_preset_id", 0));
            return e.title(isRu()) + "  ·  " + tr("Каталог", "Catalog");
        }
        if (type == LiquidDropView.ICON_GIF) return tr("Своя картинка / GIF", "Custom image / GIF");
        if (type == LiquidDropView.ICON_SYMBOL) {
            String sym = prefs.getString("custom_symbol", "");
            return tr("Эмодзи / символ ", "Emoji / symbol ") + (sym == null ? "" : sym);
        }
        return tr("Выкл · стоковый вид", "Off · stock look");
    }

    private void refreshHomeSummaries() {
        if (catalogSubtitle != null) {
            AnimationCatalog.Entry e = AnimationCatalog.findById(animMode);
            catalogSubtitle.setText(e.title(isRu()) + "   ·   " + e.category.title(isRu()));
        }
        if (iconSubtitle != null) iconSubtitle.setText(iconStateText());
        if (emojiSettingsRow != null) {
            emojiSettingsRow.setVisibility(animMode == LiquidDropView.MODE_EMOJI ? View.VISIBLE : View.GONE);
            if (emojiSettingsSubtitle != null) emojiSettingsSubtitle.setText(emojiSettingsSummary());
        }
        if (positionRefresh != null && positionSheet != null && positionSheet.dialog.isShowing()) {
            positionRefresh.run();
        }
    }

    private SeekBar sheetSlider(int max, int progress) {
        return slider(max, progress);
    }

    private void showPositionSheet() {
        if (!beginDialogOpen(false)) return;
        final HomeUi.Sheet sheet = new HomeUi.Sheet(this, tr("⌖  Позиция и размер", "⌖  Position & size"), tr("Закрыть", "Close"));
        positionSheet = sheet;

        LinearLayout iconHeader = HomeUi.hrow(this);
        iconHeader.addView(text(tr("Размер значка / GIF", "Icon / GIF size"), 13, colText, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView iconVal = text("", 13, colPrimary, true);
        iconHeader.addView(iconVal);
        sheet.add(iconHeader, 4);
        LinearLayout iconRow = HomeUi.hrow(this);
        TextView iconMinus = HomeUi.stepButton(this, "−");
        TextView iconPlus = HomeUi.stepButton(this, "+");
        SeekBar iconSlider = sheetSlider(520, clamp(prefs.getInt("icon_size", 260), 80, 600) - 80);
        iconRow.addView(iconMinus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        iconRow.addView(iconSlider, new LinearLayout.LayoutParams(0, dp(40), 1f));
        iconRow.addView(iconPlus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        sheet.add(iconRow, 2);

        sheet.add(sectionLabelTop(tr("Положение · можно перетащить значок пальцем", "Position · you can also drag the icon")), 10);
        LinearLayout xy = HomeUi.hrow(this);
        TextView xMinus = HomeUi.stepButton(this, "−");
        TextView xVal = text("", 13, colPrimary, true);
        xVal.setGravity(Gravity.CENTER);
        TextView xPlus = HomeUi.stepButton(this, "+");
        TextView center = HomeUi.stepButton(this, "⌖");
        center.setContentDescription(tr("Центр X", "Center X"));
        TextView yMinus = HomeUi.stepButton(this, "−");
        TextView yVal = text("", 13, colPrimary, true);
        yVal.setGravity(Gravity.CENTER);
        TextView yPlus = HomeUi.stepButton(this, "+");
        int st = dp(38);
        xy.addView(xMinus, new LinearLayout.LayoutParams(st, st));
        xy.addView(xVal, new LinearLayout.LayoutParams(0, -2, 1f));
        xy.addView(xPlus, new LinearLayout.LayoutParams(st, st));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(42), st);
        cLp.leftMargin = dp(6);
        cLp.rightMargin = dp(6);
        xy.addView(center, cLp);
        xy.addView(yMinus, new LinearLayout.LayoutParams(st, st));
        xy.addView(yVal, new LinearLayout.LayoutParams(0, -2, 1f));
        xy.addView(yPlus, new LinearLayout.LayoutParams(st, st));
        sheet.add(xy);

        LinearLayout effHeader = HomeUi.hrow(this);
        effHeader.addView(text(tr("Размер эффекта", "Effect size"), 13, colText, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView effVal = text("", 13, colPrimary, true);
        effHeader.addView(effVal);
        sheet.add(effHeader, 10);
        LinearLayout effRow = HomeUi.hrow(this);
        TextView effMinus = HomeUi.stepButton(this, "−");
        TextView effPlus = HomeUi.stepButton(this, "+");
        SeekBar effSlider = sheetSlider(500, effectSize - 100);
        effRow.addView(effMinus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        effRow.addView(effSlider, new LinearLayout.LayoutParams(0, dp(40), 1f));
        effRow.addView(effPlus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        sheet.add(effRow, 2);

        final boolean[] syncing = {false};
        Runnable refresh = () -> {
            syncing[0] = true;
            int iconSize = clamp(prefs.getInt("icon_size", 260), 80, 600);
            iconVal.setText(iconSize + " px");
            effVal.setText(effectSize + " px");
            xVal.setText("X: " + posX);
            yVal.setText("Y: " + posY);
            iconSlider.setProgress(iconSize - 80);
            effSlider.setProgress(clamp(effectSize - 100, 0, 500));
            syncing[0] = false;
        };
        positionRefresh = refresh;

        iconSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser || syncing[0]) return;
                prefs.edit().putInt("icon_size", 80 + p).apply();
                iconVal.setText((80 + p) + " px");
                updateGeometry();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { PrefsHelper.mirror(MainActivity.this); }
        });
        effSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser || syncing[0]) return;
                setSize(100 + p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });
        Step iconStep = d -> {
            int v = clamp(prefs.getInt("icon_size", 260) + d, 80, 600);
            prefs.edit().putInt("icon_size", v).apply();
            updateGeometry();
            refresh.run();
        };
        holdRepeat(iconMinus, d -> iconStep.apply(-d));
        holdRepeat(iconPlus, iconStep);
        holdRepeat(effMinus, d -> { setSize(effectSize - d); refresh.run(); });
        holdRepeat(effPlus, d -> { setSize(effectSize + d); refresh.run(); });
        holdRepeat(xMinus, d -> { move(-d, 0); refresh.run(); });
        holdRepeat(xPlus, d -> { move(d, 0); refresh.run(); });
        holdRepeat(yMinus, d -> { move(0, -d); refresh.run(); });
        holdRepeat(yPlus, d -> { move(0, d); refresh.run(); });
        center.setContentDescription(tr("Отцентровать по сканеру", "Re-center to scanner"));
        center.setOnClickListener(v -> recenterToScanner());

        TextView recenter = HomeUi.pillButton(this, tr("⌖  Отцентровать по сканеру", "⌖  Re-center to scanner"), false);
        recenter.setOnClickListener(v -> recenterToScanner());
        sheet.add(recenter, 10);

        sheet.add(footerButtons(sheet), 12);
        trackDialog(sheet.dialog, () -> {
            savePrefs();
            positionRefresh = null;
            positionSheet = null;
        });
        refresh.run();
        sheet.show(0.0f);
    }

    private volatile boolean recentering;

    /** Fresh hardware UDFPS detection (framework config, then root dumpsys), falling back to the profile default. */
    private void recenterToScanner() {
        if (recentering) return;
        recentering = true;
        toast(tr("Определяю положение сканера…", "Detecting scanner position…"));
        final int[] sz = WallpaperExtractor.screenSize(this);
        bg.execute(() -> {
            UdfpsLocator.Location loc;
            try {
                loc = UdfpsLocator.locate(getApplicationContext(), sz[0], sz[1]);
            } catch (Throwable t) {
                loc = UdfpsLocator.defaultLocation(sz[0], sz[1]);
            }
            final UdfpsLocator.Location found = loc;
            runOnUiThread(() -> {
                recentering = false;
                if (isFinishing() || isDestroyed()) return;
                posX = clamp(found.x, 0, sz[0]);
                posY = clamp(found.y, 0, sz[1]);
                updateGeometry();
                if (positionRefresh != null) positionRefresh.run();
                savePrefs();
                sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
                String src = found.detected()
                    ? tr("по сканеру", "scanner")
                    : tr("по умолчанию", "default");
                toast(tr("Отцентровано", "Re-centered") + ": X=" + posX + ", Y=" + posY + " (" + src + ")");
            });
        });
    }

    private TextView sectionLabelTop(String s) {
        return HomeUi.sectionLabel(this, s);
    }

    private void holdRepeat(View btn, Step step) {
        final boolean[] holding = {false};
        final int[] ticks = {0};
        final Runnable repeat = new Runnable() {
            @Override public void run() {
                if (!holding[0]) return;
                ticks[0]++;
                step.apply(ticks[0] > 30 ? 6 : ticks[0] > 12 ? 3 : 1);
                ui.postDelayed(this, 45L);
            }
        };
        btn.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    holding[0] = true;
                    ticks[0] = 0;
                    step.apply(1);
                    ui.removeCallbacks(repeat);
                    ui.postDelayed(repeat, 350L);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (holding[0]) {
                        holding[0] = false;
                        ui.removeCallbacks(repeat);
                        savePrefs();
                    }
                    return true;
            }
            return false;
        });
    }

    private LinearLayout footerButtons(HomeUi.Sheet sheet) {
        LinearLayout footer = HomeUi.hrow(this);
        TextView test = HomeUi.pillButton(this, tr("▶ Тест", "▶ Test"), false);
        test.setOnClickListener(v -> {
            PrefsHelper.applyTiming(this, preview);
            preview.triggerDrop(null);
        });
        TextView done = HomeUi.pillButton(this, tr("Готово", "Done"), true);
        done.setOnClickListener(v -> sheet.dialog.dismiss());
        LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        f1.rightMargin = dp(8);
        footer.addView(test, f1);
        footer.addView(done, new LinearLayout.LayoutParams(0, dp(46), 1.4f));
        return footer;
    }

    private void showSpeedSheet() {
        if (!beginDialogOpen(false)) return;
        final HomeUi.Sheet sheet = new HomeUi.Sheet(this, tr("⚡  Скорость и хвост", "⚡  Speed & tail"), tr("Закрыть", "Close"));
        trackDialog(sheet.dialog, null);
        View timing = PreviewControls.createTimingSection(this, isRu(), preview);
        if (timing instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) timing;
            if (g.getChildCount() > 0) g.getChildAt(0).performClick();
        }
        sheet.add(timing, 4);
        sheet.add(footerButtons(sheet), 12);
        sheet.show(0.12f);
    }

    private TextView sheetAction(String label, Runnable action, HomeUi.Sheet sheet) {
        TextView b = HomeUi.pillButton(this, label, false);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setOnClickListener(v -> {
            if (activeDialog == sheet.dialog) activeDialog = null;
            sheet.dialog.dismiss();
            action.run();
        });
        return b;
    }

    private void showToolsSheet() {
        if (!beginDialogOpen(false)) return;
        final HomeUi.Sheet sheet = new HomeUi.Sheet(this, tr("🛠  Инструменты", "🛠  Tools"), tr("Закрыть", "Close"));
        sheet.add(HomeUi.sectionLabel(this, tr("Тип сканера", "Scanner type")), 4);
        LinearLayout scannerRow = HomeUi.hrow(this);
        TextView ult = HomeUi.pillButton(this, "", false);
        TextView opt = HomeUi.pillButton(this, "", false);
        Runnable paintScanner = () -> {
            boolean optical = prefs.getInt("scanner_type", TouchDetectorOverlayService.SCANNER_OPTICAL)
                == TouchDetectorOverlayService.SCANNER_OPTICAL;
            ult.setText(!optical ? tr("✓ Ультразвук", "✓ Ultrasonic") : tr("Ультразвук", "Ultrasonic"));
            opt.setText(optical ? tr("✓ Оптика", "✓ Optical") : tr("Оптика", "Optical"));
            ult.setBackground(HomeUi.ripple(this, !optical ? HomeUi.ACCENT : HomeUi.TILE, 22, HomeUi.TILE_STROKE, 1));
            opt.setBackground(HomeUi.ripple(this, optical ? HomeUi.ACCENT : HomeUi.TILE, 22, HomeUi.TILE_STROKE, 1));
            ult.setTextColor(!optical ? HomeUi.ON_ACCENT : HomeUi.TEXT);
            opt.setTextColor(optical ? HomeUi.ON_ACCENT : HomeUi.TEXT);
        };
        ult.setOnClickListener(v -> {
            prefs.edit().putInt("scanner_type", TouchDetectorOverlayService.SCANNER_ULTRASONIC).apply();
            PrefsHelper.mirror(this);
            paintScanner.run();
        });
        opt.setOnClickListener(v -> {
            prefs.edit().putInt("scanner_type", TouchDetectorOverlayService.SCANNER_OPTICAL).apply();
            PrefsHelper.mirror(this);
            paintScanner.run();
        });
        paintScanner.run();
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        s1.rightMargin = dp(8);
        scannerRow.addView(ult, s1);
        scannerRow.addView(opt, new LinearLayout.LayoutParams(0, dp(46), 1f));
        sheet.add(scannerRow);

        sheet.add(HomeUi.sectionLabel(this, tr("Триггер анимации", "Animation trigger")), 10);
        LinearLayout trigRow = HomeUi.hrow(this);
        TextView udfps = HomeUi.pillButton(this, "", false);
        TextView hybrid = HomeUi.pillButton(this, "", false);
        Runnable paintTrig = () -> {
            boolean hy = PrefsHelper.triggerMode(prefs) == PrefsHelper.TRIGGER_HYBRID;
            udfps.setText(!hy ? tr("✓ UDFPS", "✓ UDFPS") : "UDFPS");
            hybrid.setText(hy ? tr("✓ Гибрид", "✓ Hybrid") : tr("Гибрид", "Hybrid"));
            udfps.setBackground(HomeUi.ripple(this, !hy ? HomeUi.ACCENT : HomeUi.TILE, 22, HomeUi.TILE_STROKE, 1));
            hybrid.setBackground(HomeUi.ripple(this, hy ? HomeUi.ACCENT : HomeUi.TILE, 22, HomeUi.TILE_STROKE, 1));
            udfps.setTextColor(!hy ? HomeUi.ON_ACCENT : HomeUi.TEXT);
            hybrid.setTextColor(hy ? HomeUi.ON_ACCENT : HomeUi.TEXT);
        };
        udfps.setOnClickListener(v -> {
            prefs.edit().putInt(PrefsHelper.PREF_TRIGGER_MODE, PrefsHelper.TRIGGER_UDFPS_ONLY).apply();
            PrefsHelper.mirror(this);
            sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
            paintTrig.run();
        });
        hybrid.setOnClickListener(v -> {
            prefs.edit().putInt(PrefsHelper.PREF_TRIGGER_MODE, PrefsHelper.TRIGGER_HYBRID).apply();
            PrefsHelper.mirror(this);
            sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
            paintTrig.run();
        });
        paintTrig.run();
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        t1.rightMargin = dp(8);
        trigRow.addView(udfps, t1);
        trigRow.addView(hybrid, new LinearLayout.LayoutParams(0, dp(46), 1f));
        sheet.add(trigRow);

        sheet.add(sheetAction(tr("⌖  Отцентровать по сканеру", "⌖  Re-center to scanner"), this::recenterToScanner, sheet), 10);
        sheet.add(sheetAction(tr("🖼  Обои", "🖼  Wallpaper"), this::showWallpaperMenu, sheet), 8);
        sheet.add(sheetAction(tr("📖  Инструкция", "📖  Guide"), this::showInstructionDialog, sheet), 8);
        TextView done = HomeUi.pillButton(this, tr("Готово", "Done"), false);
        done.setOnClickListener(v -> sheet.dialog.dismiss());
        sheet.add(done, 12);
        trackDialog(sheet.dialog, this::refreshHomeSummaries);
        sheet.show(0.15f);
    }

    private String emojiTrailName(int trail) {
        if (trail == LiquidDropView.EMOJI_TRAIL_VORTEX) return tr("Вихрь", "Vortex");
        if (trail == LiquidDropView.EMOJI_TRAIL_RISE) return tr("Вверх", "Rise");
        return tr("Веер", "Fan");
    }

    private String emojiSettingsSummary() {
        String set = prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET);
        if (set == null || set.trim().isEmpty()) set = LiquidDropView.DEFAULT_EMOJI_SET;
        int trail = prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN);
        return set.trim() + "  ·  " + emojiTrailName(trail) + "  ›";
    }

    private void applyEmojiBurst(String set, int trail) {
        if (set == null || set.trim().isEmpty()) set = LiquidDropView.DEFAULT_EMOJI_SET;
        prefs.edit()
            .putString("emoji_burst_set", set.trim())
            .putInt("emoji_trail", trail)
            .apply();
        PrefsHelper.mirror(this);
        preview.setEmojiTrail(trail);
        preview.setEmojiBurstSet(set.trim());
        refreshHomeSummaries();
        preview.triggerDrop(null);
    }

    /** Dark-glass editor for the "Emoji" animation: custom emoji set, quick presets and trajectory. */
    private void showEmojiBurstDialog() {
        if (!beginDialogOpen(false)) return;
        final HomeUi.Sheet sheet = new HomeUi.Sheet(this, tr("✨  Настройка анимации «Эмодзи»", "✨  \"Emoji\" animation settings"), tr("Закрыть", "Close"));
        final String currentSet = prefs.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET);
        final int[] tempTrail = new int[] { prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN) };

        sheet.add(HomeUi.sectionLabel(this, tr("Свои эмодзи (через пробел или подряд)", "Your emojis (space-separated or continuous)")), 6);
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(currentSet == null || currentSet.trim().isEmpty() ? LiquidDropView.DEFAULT_EMOJI_SET : currentSet);
        input.setHint(LiquidDropView.DEFAULT_EMOJI_SET);
        input.setHintTextColor(HomeUi.SUB);
        input.setTextColor(HomeUi.TEXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        input.setGravity(Gravity.CENTER);
        input.setSingleLine(true);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackground(HomeUi.shape(this, HomeUi.TILE, 16, HomeUi.TILE_STROKE, 1));
        input.setSelection(input.getText().length());
        sheet.add(input, 2);

        sheet.add(HomeUi.sectionLabel(this, tr("Готовые наборы", "Quick presets")), 12);
        String[] presets = new String[] { "👻 ✨ ✦ 💫 🫧", "🔥 ⚡ 💥 ✨", "🌸 🦋 ✨ 💗", "❄️ 💎 ✦ 🩵", "💀 👾 ⚡ 🟣" };
        LinearLayout presetRow = null;
        for (int i = 0; i < presets.length; i++) {
            if (i % 3 == 0) {
                presetRow = HomeUi.hrow(this);
                sheet.add(presetRow, i == 0 ? 2 : 6);
            }
            final String pr = presets[i];
            TextView pb = HomeUi.text(this, pr, 14, HomeUi.TEXT, false);
            pb.setGravity(Gravity.CENTER);
            pb.setSingleLine(true);
            pb.setBackground(HomeUi.ripple(this, HomeUi.TILE, 14, HomeUi.TILE_STROKE, 1));
            pb.setClickable(true);
            pb.setMinHeight(dp(42));
            pb.setOnClickListener(v -> {
                input.setText(pr);
                input.setSelection(input.getText().length());
            });
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            if (i % 3 != 0) pLp.leftMargin = dp(6);
            presetRow.addView(pb, pLp);
        }
        // Pad the last row so the two remaining chips keep the same width as the first row.
        if (presetRow != null && presets.length % 3 != 0) {
            for (int k = presets.length % 3; k < 3; k++) {
                LinearLayout.LayoutParams pad = new LinearLayout.LayoutParams(0, dp(42), 1f);
                pad.leftMargin = dp(6);
                presetRow.addView(new View(this), pad);
            }
        }

        sheet.add(HomeUi.sectionLabel(this, tr("Траектория частиц", "Particle trajectory")), 12);
        LinearLayout trailRow = HomeUi.hrow(this);
        String[] trailNames = new String[] { tr("Веер", "Fan"), tr("Вихрь", "Vortex"), tr("Вверх", "Rise") };
        final TextView[] trailBtns = new TextView[3];
        final Runnable paintTrail = () -> {
            for (int j = 0; j < 3; j++) {
                boolean sel = j == tempTrail[0];
                trailBtns[j].setBackground(HomeUi.ripple(this, sel ? HomeUi.ACCENT : HomeUi.TILE, 16, sel ? HomeUi.ACCENT : HomeUi.TILE_STROKE, 1));
                trailBtns[j].setTextColor(sel ? HomeUi.ON_ACCENT : HomeUi.TEXT);
            }
        };
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView tb = HomeUi.pillButton(this, trailNames[i], false);
            tb.setOnClickListener(v -> {
                tempTrail[0] = idx;
                paintTrail.run();
                preview.setEmojiTrail(idx);
                preview.triggerDrop(null);
            });
            trailBtns[i] = tb;
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i > 0) tLp.leftMargin = dp(6);
            trailRow.addView(tb, tLp);
        }
        paintTrail.run();
        sheet.add(trailRow, 2);

        LinearLayout actions = HomeUi.hrow(this);
        TextView reset = HomeUi.pillButton(this, tr("Сброс", "Reset"), false);
        TextView apply = HomeUi.pillButton(this, tr("Применить", "Apply"), true);
        reset.setOnClickListener(v -> {
            sheet.dialog.dismiss();
            applyEmojiBurst(LiquidDropView.DEFAULT_EMOJI_SET, LiquidDropView.EMOJI_TRAIL_FAN);
        });
        apply.setOnClickListener(v -> {
            sheet.dialog.dismiss();
            applyEmojiBurst(input.getText().toString(), tempTrail[0]);
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        a1.rightMargin = dp(8);
        actions.addView(reset, a1);
        actions.addView(apply, new LinearLayout.LayoutParams(0, dp(48), 2f));
        sheet.add(actions, 14);
        trackDialog(sheet.dialog, () -> {
            // Restore the saved trajectory if the sheet was closed without applying.
            preview.setEmojiTrail(prefs.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN));
            refreshHomeSummaries();
        });
        sheet.show(0.15f);
    }

    private void showInstructionDialog() {
        String[][] steps = isRu() ? new String[][] {
            {"1. Модуль включает всё сам", "После установки ZIP в Magisk и перезагрузки модуль автоматически включает службу спец. возможностей и нужные разрешения. Вручную ничего включать не нужно."},
            {"2. Анимация и умная иконка", "Выберите анимацию в «Каталоге анимаций», а значок — в «Иконка отпечатка». Умная иконка по умолчанию выключена; если выбрать значок, он прячется за 0 мс до засветки оптического сканера и возвращается при неудачной попытке."},
            {"3. Настройте скорость и позицию", "«Скорость и хвост» — общая скорость и завершение анимации. «Позиция и размер» — размер значка, положение X/Y и размер эффекта. Значок можно перетащить пальцем."},
            {"4. Проверьте", "Нажмите «▶ Тест анимации» или откройте полноэкранный предпросмотр 👁 и коснитесь экрана. Затем заблокируйте телефон и приложите палец к сканеру."}
        } : new String[][] {
            {"1. The module sets everything up", "After flashing the ZIP in Magisk and rebooting, the module automatically enables the accessibility service and required permissions. No manual setup is needed."},
            {"2. Animation & smart icon", "Pick an animation in 'Animation Catalog' and an icon in 'Fingerprint Icon'. The smart icon is off by default; once you choose an icon, it hides 0 ms before the optical scanner lights up and returns after a failed attempt."},
            {"3. Tune speed & position", "'Speed & tail' controls global speed and the animation ending. 'Position & size' controls icon size, X/Y position and effect size. You can also drag the icon."},
            {"4. Test", "Tap '▶ Test animation' or open the fullscreen preview 👁 and touch the screen. Then lock the phone and touch the fingerprint scanner."}
        };
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(8), dp(20), dp(4));
        for (String[] step : steps) {
            list.addView(text(step[0], 15, colPrimary, true));
            TextView d = text(step[1], 13, colSub, false);
            d.setPadding(0, dp(2), 0, dp(10));
            list.addView(d);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(tr("📖 Инструкция по настройке", "📖 Setup guide"))
            .setView(scroll)
            .setPositiveButton(tr("Всё понятно", "Got it"), null)
            .show();
    }

    // ---------- Wallpaper ----------

    private void showWallpaperMenu() {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(tr("Обои", "Wallpaper"))
            .setItems(new String[]{
                tr("Обновить обои экрана блокировки", "Refresh lockscreen wallpaper"),
                tr("Выбрать фото из галереи", "Choose photo from gallery")
            }, (d, which) -> {
                if (which == 0) refreshAutoWallpaper();
                else {
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("image/*");
                    pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(Intent.createChooser(pick, tr("Выберите фото", "Choose a photo")), REQ_PICK_WALLPAPER);
                }
            })
            .setNegativeButton(tr("Отмена", "Cancel"), null)
            .show();
    }

    private void refreshAutoWallpaper() {
        prefs.edit().putBoolean("has_custom_wallpaper", false).apply();
        loadWallpaper(true);
    }

    private void loadWallpaper(boolean notify) {
        if (bg.isShutdown()) return;
        bg.execute(() -> {
            Bitmap b = null;
            try {
                if (WallpaperExtractor.hasCustomWallpaper(this)) {
                    b = WallpaperExtractor.loadSaved(this);
                } else {
                    b = WallpaperExtractor.extractAndSave(this);
                    if (b == null) b = WallpaperExtractor.loadSaved(this);
                }
            } catch (Throwable ignored) {}
            final Bitmap ready = b;
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (ready != null) showWallpaper(ready);
                if (notify) {
                    sendCommand(TouchDetectorOverlayService.ACTION_REFRESH_WALLPAPER);
                    toast(ready != null ? tr("Обои обновлены", "Wallpaper refreshed")
                        : tr("Не удалось получить обои", "Could not read wallpaper"));
                }
            });
        });
    }

    private void showWallpaper(Bitmap b) {
        int[] sz = WallpaperExtractor.screenSize(this);
        bgView.setImageBitmap(b);
        preview.setBackground(b, sz[0], sz[1], 0f, 0f);
        preview.invalidate();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_ICON) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) saveIconImage(data.getData());
            return;
        }
        if (requestCode != REQ_PICK_WALLPAPER || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        bg.execute(() -> {
            try {
                final int[] sz = WallpaperExtractor.screenSize(this);
                Bitmap decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        decoder.setTargetSampleSize(WallpaperExtractor.sampleSize(w, h, sz[0], sz[1]));
                    });
                Bitmap cropped = WallpaperExtractor.centerCrop(decoded, sz[0], sz[1]);
                if (cropped != decoded) decoded.recycle();
                synchronized (WallpaperExtractor.class) {
                    WallpaperExtractor.save(this, cropped);
                    prefs.edit().putBoolean("has_custom_wallpaper", true).commit();
                }
                ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showWallpaper(cropped);
                    sendCommand(TouchDetectorOverlayService.ACTION_REFRESH_WALLPAPER);
                    toast(tr("Фото применено", "Photo applied"));
                });
            } catch (Throwable t) {
                ui.post(() -> toast(tr("Не удалось открыть изображение", "Could not open image")));
            }
        });
    }

    // ---------- Welcome & settings ----------

    private static final class Status {
        String touchscreen;
        String moduleVersion;
        boolean service;
        boolean monitoring;
        boolean udfps;
    }

    private Status snapshotCachedStatus() {
        Status s = new Status();
        if (cachedTouchscreen == null) {
            RootTouchMonitor.TouchDeviceInfo shared = RootTouchMonitor.getSharedCachedDevice();
            if (shared != null) cachedTouchscreen = shared.shortLabel();
        }
        s.touchscreen = cachedTouchscreen;
        s.moduleVersion = cachedModuleVersion;
        s.service = TouchDetectorOverlayService.isConnected();
        s.monitoring = TouchDetectorOverlayService.isMonitorRunning();
        s.udfps = TouchDetectorOverlayService.isUdfpsRunning();
        return s;
    }

    private Status collectStatus() {
        Status s = snapshotCachedStatus();
        if (cachedTouchscreen == null) {
            try {
                RootTouchMonitor.TouchDeviceInfo d = RootTouchMonitor.discoverTouchDevice();
                if (d != null) cachedTouchscreen = d.shortLabel();
            } catch (Throwable ignored) {}
        }
        if (cachedModuleVersion == null) {
            String out = runSu("grep -h '^version=' /data/adb/modules/fingerprints_root/module.prop 2>/dev/null");
            if (out != null && out.trim().startsWith("version=")) cachedModuleVersion = out.trim().substring(8);
        }
        s.touchscreen = cachedTouchscreen;
        s.moduleVersion = cachedModuleVersion;
        s.service = TouchDetectorOverlayService.isConnected();
        s.monitoring = TouchDetectorOverlayService.isMonitorRunning();
        s.udfps = TouchDetectorOverlayService.isUdfpsRunning();
        return s;
    }

    private void warmStatusCacheAsync(Runnable onReadyUi) {
        if (cachedTouchscreen != null && cachedModuleVersion != null) {
            if (onReadyUi != null) onReadyUi.run();
            return;
        }
        if (statusCacheLoading && onReadyUi == null) return;
        statusCacheLoading = true;
        bg.execute(() -> {
            try {
                collectStatus();
            } finally {
                statusCacheLoading = false;
            }
            if (onReadyUi != null) {
                ui.post(() -> {
                    if (!isFinishing() && !isDestroyed()) onReadyUi.run();
                });
            }
        });
    }

    private String triggerModeName() {
        return PrefsHelper.triggerMode(prefs) == PrefsHelper.TRIGGER_HYBRID
            ? tr("Сканер + узкая зона касания (гибрид)", "Scanner + narrow touch zone (hybrid)")
            : tr("Только сканер отпечатка (UDFPS)", "Fingerprint scanner only (UDFPS)");
    }

    private void showTriggerModeDialog() {
        if (!beginDialogOpen(true)) return;
        int current = PrefsHelper.triggerMode(prefs);
        String[] options = {
            tr("Только сканер отпечатка (UDFPS)", "Fingerprint scanner only (UDFPS)"),
            tr("Сканер + узкая зона касания (гибрид) (рекомендуется)", "Scanner + narrow touch zone (hybrid) (recommended)")
        };
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(tr("Триггер анимации", "Animation Trigger"))
            .setSingleChoiceItems(options, current, (d, which) -> {
                prefs.edit().putInt(PrefsHelper.PREF_TRIGGER_MODE, which).apply();
                PrefsHelper.mirror(this);
                sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
                if (activeDialog == d) activeDialog = null;
                d.dismiss();
                ui.post(() -> showSettings(true));
            })
            .setNegativeButton(tr("Отмена", "Cancel"), (d, w) -> {
                if (activeDialog == d) activeDialog = null;
                ui.post(() -> showSettings(true));
            })
            .create();
        trackDialog(dlg, null);
        dlg.show();
    }

    private String statusText(Status s) {
        StringBuilder sb = new StringBuilder();
        sb.append(tr("Триггер анимации: ", "Animation Trigger: ")).append(triggerModeName()).append('\n');
        sb.append(tr("Прошивка: ", "ROM: ")).append(DeviceCompatProfile.detect().summary()).append('\n');
        sb.append(tr("Тачскрин: ", "Touchscreen: "))
            .append(s.touchscreen != null ? s.touchscreen : tr("не найден", "not found")).append('\n');
        sb.append(tr("Модуль: ", "Module: "))
            .append(s.moduleVersion != null ? "FingerPrint-s " + s.moduleVersion : tr("не обнаружен", "not detected")).append('\n');
        sb.append(tr("Служба: ", "Service: "))
            .append(s.service ? tr("работает автоматически", "running automatically") : tr("не запущена", "not running"));
        if (s.service) {
            sb.append('\n').append(tr("События сканера: ", "Scanner events: "))
                .append(s.udfps ? tr("активно", "active") : tr("ожидает блокировки экрана", "waiting for lock screen"));
            if (PrefsHelper.triggerMode(prefs) == PrefsHelper.TRIGGER_HYBRID) {
                sb.append('\n').append(tr("Чтение касаний: ", "Touch monitor: "))
                    .append(s.monitoring ? tr("активно", "active") : tr("ожидает блокировки экрана", "waiting for lock screen"));
            }
        }
        return sb.toString();
    }

    private void showWelcome() {
        bg.execute(() -> {
            Status s = collectStatus();
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                String msg = tr(
                    "Добро пожаловать в FingerPrint-s Magisk Edition для Pixel / LineageOS / AOSP на Android 15–18.\n\n",
                    "Welcome to FingerPrint-s Magisk Edition for Pixel / LineageOS / AOSP on Android 15–18.\n\n")
                    + statusText(s) + "\n\n"
                    + (s.service
                        ? tr("Фоновая служба автоматически включена модулем Magisk.", "The background service is enabled automatically by the Magisk module.")
                        : tr("Фоновая служба запускается модулем Magisk. Если она не запущена, перезагрузите телефон или перезапустите её в настройках.",
                             "The background service is started by the Magisk module. If it is not running, reboot or restart it from settings."));
                new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("FingerPrint-s Magisk Edition")
                    .setMessage(msg)
                    .setCancelable(false)
                    .setPositiveButton(tr("К настройке анимации", "Configure Animation"), (d, w) -> {
                        prefs.edit().putBoolean("setup_completed", true).apply();
                        PrefsHelper.mirror(this);
                        preview.triggerDrop(null);
                    })
                    .show();
            });
        });
    }

    private void showSettings() {
        showSettings(false);
    }

    private void showSettings(boolean bypassDebounce) {
        if (!beginDialogOpen(bypassDebounce)) return;
        Status s = snapshotCachedStatus();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(8));
        box.addView(text(tr("Настройки", "Settings"), 18, colText, true));
        TextView info = text(statusText(s), 13, colSub, false);
        info.setPadding(0, dp(10), 0, dp(12));
        box.addView(info);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setView(scroll)
            .setNegativeButton(tr("Закрыть", "Close"), null)
            .create();

        addSetting(box, tr("Триггер анимации", "Animation Trigger"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            showTriggerModeDialog();
        });
        addSetting(box, tr("Обновить обои", "Refresh wallpaper"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            refreshAutoWallpaper();
        });
        addSetting(box, tr("Перезапустить чтение касаний и службу", "Restart touch monitor / re-arm service"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            restartService();
        });
        addSetting(box, tr("Язык", "Language"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            LanguagePickerHelper.showLanguageDialog(this, this::recreate);
        });
        addSetting(box, tr("Открыть приветствие снова", "Re-open welcome screen"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            showWelcome();
        });
        addSetting(box, tr("📖 Инструкция", "📖 Guide"), () -> {
            if (activeDialog == dlg) activeDialog = null;
            dlg.dismiss();
            showInstructionDialog();
        });
        box.addView(createCreditsFooter(), new LinearLayout.LayoutParams(-1, -2));
        trackDialog(dlg, null);
        dlg.show();

        // Populate touchscreen/module version in background on first open without blocking UI.
        if (cachedTouchscreen == null || cachedModuleVersion == null) {
            warmStatusCacheAsync(() -> {
                if (dlg.isShowing()) {
                    info.setText(statusText(snapshotCachedStatus()));
                }
            });
        }
    }

    /** Attribution moved out of the main header into Settings → About. */
    private LinearLayout createCreditsFooter() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(4), dp(8), dp(4), dp(4));
        View divider = new View(this);
        divider.setBackgroundColor(0x44FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        dlp.bottomMargin = dp(10);
        box.addView(divider, dlp);
        TextView about = text(tr("О приложении", "About"), 11, colSub, false);
        about.setGravity(Gravity.CENTER);
        box.addView(about);
        TextView fixed = text("by KRIZZIX & GROK • Magisk Edition", 11, colSub, false);
        fixed.setGravity(Gravity.CENTER);
        box.addView(fixed);
        String ver = "";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) {}
        TextView dev = text(DeviceCompatProfile.detect().displayName() + " • Android " + android.os.Build.VERSION.RELEASE
            + " • v" + ver, 11, colSub, false);
        dev.setGravity(Gravity.CENTER);
        dev.setPadding(0, dp(2), 0, 0);
        box.addView(dev);
        return box;
    }

    private void addSetting(LinearLayout box, String label, Runnable action) {
        Button b = button(label, colSecondary, colOnSecondary);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(42));
        lp.bottomMargin = dp(8);
        box.addView(b, lp);
    }

    private void restartService() {
        bg.execute(() -> {
            String result = runSu("sh /data/adb/modules/fingerprints_root/service.sh rearm");
            ui.post(() -> {
                sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
                toast(result != null ? tr("Чтение касаний и служба перезапущены", "Touch monitor and service restarted")
                    : tr("Не удалось выполнить команду root", "Root command failed"));
                ui.postDelayed(this::updateStatusBadge, 800L);
            });
        });
    }

    private void sendCommand(String action) {
        Intent i = new Intent(action);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    private static String runSu(String cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            return sb.toString();
        } catch (Throwable t) {
            if (p != null) p.destroyForcibly();
            return null;
        }
    }

    private void updateStatusBadge() {
        if (statusBadge == null) return;
        boolean active = TouchDetectorOverlayService.isConnected();
        statusBadge.setText(active ? tr("● Активна", "● Active") : tr("● Выкл", "● Off"));
        statusBadge.setTextColor(active ? 0xFFA6F7BD : 0xFFFFB4AB);
        statusBadge.setBackground(HomeUi.shape(this, active ? 0xFF1B3B28 : 0xFF411D1B, 10, 0, 0));
    }

    @Override protected void onResume() {
        super.onResume();
        updateStatusBadge();
    }

    @Override protected void onPause() {
        super.onPause();
        savePrefs();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (animationCatalogDialog != null) animationCatalogDialog.dismiss();
        bg.shutdown();
        ui.removeCallbacksAndMessages(null);
    }

    // ---------- UI helpers ----------

    private boolean isRu() {
        String saved = LocaleManager.getSavedLanguage(this);
        if (LocaleManager.LANG_RU.equals(saved)) return true;
        if (LocaleManager.LANG_EN.equals(saved)) return false;
        return "ru".equals(LocaleManager.resolveLocale(saved).getLanguage());
    }

    private String tr(String ru, String en) { return isRu() ? ru : en; }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private int sysColor(String name, int fallback) {
        int id = getResources().getIdentifier(name, "color", "android");
        try { return id != 0 ? getColor(id) : fallback; } catch (Throwable t) { return fallback; }
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable d = rounded((colCard & 0x00FFFFFF) | 0xEC000000, dp(26));
        d.setStroke(dp(1), 0x33FFFFFF);
        l.setBackground(d);
        l.setElevation(dp(8));
        l.setClickable(true);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private TextView text(String s, float sp, int color, boolean medium) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private Button button(String label, int bgColor, int fg) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTextColor(fg);
        b.setBackground(rounded(bgColor, dp(14)));
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        return b;
    }

    private SeekBar slider(int max, int progress) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(clamp(progress, 0, max));
        s.setProgressTintList(ColorStateList.valueOf(colPrimary));
        s.setThumbTintList(ColorStateList.valueOf(colPrimary));
        return s;
    }
}
