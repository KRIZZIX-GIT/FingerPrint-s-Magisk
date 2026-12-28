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
    private static final String TG_URL = "https://t.me/petrovskiytechh";

    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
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
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        ring = new RingView(this);
        root.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = card();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Fingerprint's", 18, colText, true));
        TextView author = text(tr("Автор и отзывы: @petrovskiytechh", "Author & feedback: @petrovskiytechh"), 11, colPrimary, true);
        author.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TG_URL))); }
            catch (Throwable t) { toast("Telegram: @petrovskiytechh"); }
        });
        titles.addView(author);
        titles.addView(text("fixed by KRIZZIX & GROK • Magisk Edition", 10, colSub, true));
        statusBadge = text("", 10, colSub, false);
        titles.addView(statusBadge);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));

        Button gear = button("⚙", colSecondary, colOnSecondary);
        gear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        gear.setContentDescription(tr("Настройки", "Settings"));
        gear.setOnClickListener(v -> showSettings());
        previewControls = new PreviewControls(this, isRu(), root, preview, bgView);
        header.addView(previewControls.createEyeButton());
        header.addView(gear, new LinearLayout.LayoutParams(dp(44), dp(44)));
        top.addView(header);

        catalogButton = AnimationCatalogDialog.createCatalogButton(this, isRu());
        AnimationCatalogDialog.updateCatalogButton(catalogButton, isRu(), animMode);
        catalogButton.setOnClickListener(v -> openAnimationCatalog());
        LinearLayout.LayoutParams catalogLp = new LinearLayout.LayoutParams(-1, -2);
        catalogLp.topMargin = dp(10);
        catalogLp.bottomMargin = dp(10);
        top.addView(catalogButton, catalogLp);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {
            tr("Совместная", "Combined"), tr("Во весь экран", "Full screen"), tr("Рябь воды", "Water ripple"),
            tr("Кристалл", "Crystal"), tr("Огонь", "Fire"), tr("Ветер", "Wind"), tr("Гравитация", "Gravity"),
            tr("Молния", "Lightning"), tr("Эмодзи 👻", "Emoji 👻"), tr("Пружина", "Spring"), tr("Иней", "Frost")
        };
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            TextView chip = text(names[i], 12, colText, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setOnClickListener(v -> {
                animMode = mode;
                preview.setAnimMode(mode);
                updateChips();
                savePrefs();
                preview.triggerDrop(null);
            });
            chips.add(chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
            lp.rightMargin = dp(7);
            chipRow.addView(chip, lp);
        }
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(-1, -2);
        csLp.topMargin = dp(10);
        csLp.bottomMargin = dp(10);
        top.addView(chipScroll, csLp);
        updateChips();

        LinearLayout sizeHeader = row();
        sizeHeader.addView(text(tr("Размер эффекта", "Effect size"), 12, colText, false), new LinearLayout.LayoutParams(0, -2, 1f));
        sizeHeader.addView(stepButton("−", d -> setSize(effectSize - d)), new LinearLayout.LayoutParams(dp(30), dp(26)));
        sizeText = text("", 12, colPrimary, true);
        sizeText.setGravity(Gravity.CENTER);
        sizeText.setMinWidth(dp(62));
        sizeHeader.addView(sizeText);
        sizeHeader.addView(stepButton("+", d -> setSize(effectSize + d)), new LinearLayout.LayoutParams(dp(30), dp(26)));
        top.addView(sizeHeader);

        sizeSlider = slider(500, effectSize - 100);
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) setSize(100 + p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { savePrefs(); }
        });
        top.addView(sizeSlider, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout xy = row();
        xy.setPadding(0, dp(4), 0, dp(8));
        xy.addView(stepButton("−", d -> move(-d, 0)), new LinearLayout.LayoutParams(dp(30), dp(28)));
        xText = text("", 11, colPrimary, true);
        xText.setGravity(Gravity.CENTER);
        xy.addView(xText, new LinearLayout.LayoutParams(0, -2, 1f));
        xy.addView(stepButton("+", d -> move(d, 0)), new LinearLayout.LayoutParams(dp(30), dp(28)));

        Button center = button("⌖", colSecondary, colOnSecondary);
        center.setContentDescription(tr("Центр X", "Center X"));
        center.setOnClickListener(v -> {
            posX = centerX(WallpaperExtractor.screenSize(this)[0]);
            updateGeometry();
            savePrefs();
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(34), dp(28));
        cLp.leftMargin = dp(8);
        cLp.rightMargin = dp(8);
        xy.addView(center, cLp);

        xy.addView(stepButton("−", d -> move(0, -d)), new LinearLayout.LayoutParams(dp(30), dp(28)));
        yText = text("", 11, colPrimary, true);
        yText.setGravity(Gravity.CENTER);
        xy.addView(yText, new LinearLayout.LayoutParams(0, -2, 1f));
        xy.addView(stepButton("+", d -> move(0, d)), new LinearLayout.LayoutParams(dp(30), dp(28)));
        top.addView(xy);

        LinearLayout actions = row();
        Button wall = button(tr("Обои", "Wallpaper"), colSecondary, colOnSecondary);
        wall.setOnClickListener(v -> showWallpaperMenu());
        Button test = button(tr("Тест анимации", "Test animation"), colPrimary, colOnPrimary);
        test.setOnClickListener(v -> preview.triggerDrop(null));
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        a1.rightMargin = dp(4);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, dp(36), 1f);
        a2.leftMargin = dp(4);
        actions.addView(wall, a1);
        actions.addView(test, a2);
        top.addView(actions);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        topLp.leftMargin = dp(12);
        topLp.rightMargin = dp(12);
        topLp.topMargin = dp(12);
        root.addView(top, topLp);

        LinearLayout bottom = card();
        LinearLayout speedRow = row();
        speedText = text(tr("Тип сканера", "Scanner type"), 13, colText, true);
        speedRow.addView(speedText, new LinearLayout.LayoutParams(0, -2, 1f));
        Button scanner = button("", colSecondary, colOnSecondary);
        updateScannerLabel(scanner);
        scanner.setOnClickListener(v -> {
            int cur = prefs.getInt("scanner_type", TouchDetectorOverlayService.SCANNER_OPTICAL);
            int next = cur == TouchDetectorOverlayService.SCANNER_OPTICAL
                ? TouchDetectorOverlayService.SCANNER_ULTRASONIC : TouchDetectorOverlayService.SCANNER_OPTICAL;
            prefs.edit().putInt("scanner_type", next).apply();
            PrefsHelper.mirror(this);
            updateScannerLabel(scanner);
        });
        speedRow.addView(scanner, new LinearLayout.LayoutParams(dp(150), dp(30)));
        bottom.addView(speedRow);

        LinearLayout iconActions = row();
        Button iconButton = button(tr("Значок отпечатка", "Fingerprint Icon"), colSecondary, colOnSecondary);
        iconButton.setOnClickListener(v -> showIconPickerDialog());
        iconActions.addView(iconButton, new LinearLayout.LayoutParams(-1, dp(44)));
        LinearLayout.LayoutParams ia = new LinearLayout.LayoutParams(-1, -2);
        ia.topMargin = dp(6);
        ia.bottomMargin = dp(8);
        bottom.addView(iconActions, ia);

        iconSizeRow = row();
        iconSizeLabel = text("", 12, colText, false);
        iconSizeRow.addView(iconSizeLabel, new LinearLayout.LayoutParams(0, -2, 1));
        SeekBar iconSlider = slider(520, clamp(prefs.getInt("icon_size", 260), 80, 600) - 80);
        iconSizeRow.addView(iconSlider, new LinearLayout.LayoutParams(0, dp(40), 2));
        iconSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int value, boolean fromUser) {
                if (!fromUser) return;
                prefs.edit().putInt("icon_size", 80 + value).apply();
                updateGeometry();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) { PrefsHelper.mirror(MainActivity.this); }
        });
        bottom.addView(iconSizeRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams timingLp = new LinearLayout.LayoutParams(-1, -2);
        timingLp.bottomMargin = dp(8);
        bottom.addView(PreviewControls.createTimingSection(this, isRu(), preview), timingLp);

        TextView hint = text(tr("Совместите внутренний круг со сканером отпечатка", "Align the inner circle with the fingerprint sensor"), 11, colSub, false);
        hint.setGravity(Gravity.CENTER);
        bottom.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        botLp.leftMargin = dp(12);
        botLp.rightMargin = dp(12);
        botLp.bottomMargin = dp(12);
        root.addView(bottom, botLp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets in = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            FrameLayout.LayoutParams t = (FrameLayout.LayoutParams) top.getLayoutParams();
            t.topMargin = in.top + dp(8);
            top.setLayoutParams(t);
            FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bottom.getLayoutParams();
            b.bottomMargin = in.bottom + dp(8);
            bottom.setLayoutParams(b);
            return insets;
        });

        PreviewControls.polishPanels(this, root, top, bottom);
        setContentView(root);
        updateGeometry();
        updateSpeedText();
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
        sizeSlider.setProgress(effectSize - 100);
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
        sizeText.setText(effectSize + " px");
        xText.setText("X: " + posX);
        yText.setText("Y: " + posY);
    }

    private void updateSpeedText() {
        speedText.setText(tr("Тип сканера", "Scanner type"));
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
    }

    private void showIconPickerDialog() {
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
        AnimationCatalogDialog.updateCatalogButton(catalogButton, isRu(), animMode);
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

    private Status collectStatus() {
        Status s = new Status();
        try {
            RootTouchMonitor.TouchDeviceInfo d = RootTouchMonitor.discoverTouchDevice();
            if (d != null) s.touchscreen = d.shortLabel();
        } catch (Throwable ignored) {}
        String out = runSu("grep -h '^version=' /data/adb/modules/fingerprints_root/module.prop 2>/dev/null");
        if (out != null && out.trim().startsWith("version=")) s.moduleVersion = out.trim().substring(8);
        s.service = TouchDetectorOverlayService.isConnected();
        s.monitoring = TouchDetectorOverlayService.isMonitorRunning();
        s.udfps = TouchDetectorOverlayService.isUdfpsRunning();
        return s;
    }

    private String triggerModeName() {
        return PrefsHelper.triggerMode(prefs) == PrefsHelper.TRIGGER_HYBRID
            ? tr("Сканер + узкая зона касания (гибрид)", "Scanner + narrow touch zone (hybrid)")
            : tr("Только сканер отпечатка (UDFPS)", "Fingerprint scanner only (UDFPS)");
    }

    private void showTriggerModeDialog() {
        int current = PrefsHelper.triggerMode(prefs);
        String[] options = {
            tr("Только сканер отпечатка (UDFPS) (рекомендуется)", "Fingerprint scanner only (UDFPS) (recommended)"),
            tr("Сканер + узкая зона касания (гибрид)", "Scanner + narrow touch zone (hybrid)")
        };
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(tr("Триггер анимации", "Animation Trigger"))
            .setSingleChoiceItems(options, current, (d, which) -> {
                prefs.edit().putInt(PrefsHelper.PREF_TRIGGER_MODE, which).apply();
                PrefsHelper.mirror(this);
                sendCommand(TouchDetectorOverlayService.ACTION_RELOAD_MONITOR);
                d.dismiss();
                ui.postDelayed(this::showSettings, 300L);
            })
            .setNegativeButton(tr("Отмена", "Cancel"), (d, w) -> showSettings())
            .show();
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
        bg.execute(() -> {
            Status s = collectStatus();
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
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

                addSetting(box, tr("Триггер анимации", "Animation Trigger"), () -> { dlg.dismiss(); showTriggerModeDialog(); });
                addSetting(box, tr("Обновить обои", "Refresh wallpaper"), () -> { dlg.dismiss(); refreshAutoWallpaper(); });
                addSetting(box, tr("Перезапустить чтение касаний и службу", "Restart touch monitor / re-arm service"), () -> {
                    dlg.dismiss();
                    restartService();
                });
                addSetting(box, tr("Язык", "Language"), () -> {
                    dlg.dismiss();
                    LanguagePickerHelper.showLanguageDialog(this, this::recreate);
                });
                addSetting(box, tr("Открыть приветствие снова", "Re-open welcome screen"), () -> {
                    dlg.dismiss();
                    showWelcome();
                });
                dlg.show();
            });
        });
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
        statusBadge.setText(DeviceCompatProfile.detect().displayName() + " • Android " + android.os.Build.VERSION.RELEASE
            + " • " + (TouchDetectorOverlayService.isConnected() ? tr("активно", "active") : tr("служба не запущена", "service stopped")));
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
