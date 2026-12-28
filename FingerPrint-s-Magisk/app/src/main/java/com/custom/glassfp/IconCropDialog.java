package com.custom.glassfp;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/**
 * Interactive circular crop, zoom (0.5x - 4.0x) and pan dialog for custom fingerprint icons.
 * Supports both static images (PNG/JPG/WebP/HEIC) and live animated GIF/WebP drawables.
 */
public final class IconCropDialog {

    public static final float MIN_ZOOM = 0.5f;
    public static final float MAX_ZOOM = 4.0f;

    public interface OnCropAppliedListener {
        void onApplied(float scale, float normDx, float normDy);
    }

    private IconCropDialog() {}

    public static float clampZoom(float z) {
        if (Float.isNaN(z) || Float.isInfinite(z)) return 1f;
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    }

    public static float clampNormOffset(float d) {
        if (Float.isNaN(d) || Float.isInfinite(d)) return 0f;
        return Math.max(-1.5f, Math.min(1.5f, d));
    }

    public static void show(
        Context ctx,
        File iconFile,
        float initZoom,
        float initDx,
        float initDy,
        boolean isRu,
        OnCropAppliedListener listener
    ) {
        if (iconFile == null || !iconFile.exists()) return;
        Drawable decoded = decodePreviewDrawable(ctx, iconFile);
        if (decoded == null) return;

        float density = ctx.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        int previewSize = Math.round(240 * density);

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(pad, pad, pad, Math.round(8 * density));

        TextView hint = new TextView(ctx);
        hint.setText(isRu
            ? "Перетаскивай пальцем и масштабируй (щипком или ползунком)"
            : "Drag to pan and pinch or use slider to zoom");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setTextColor(0xFFB8C4D4);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, Math.round(10 * density));
        container.addView(hint);

        CropPreviewView preview = new CropPreviewView(ctx, decoded, clampZoom(initZoom), clampNormOffset(initDx), clampNormOffset(initDy));
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(previewSize, previewSize);
        container.addView(preview, pvLp);

        TextView zoomLabel = new TextView(ctx);
        zoomLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        zoomLabel.setTextColor(Color.WHITE);
        zoomLabel.setPadding(0, Math.round(12 * density), 0, Math.round(4 * density));
        zoomLabel.setText(formatZoom(isRu, preview.zoom));
        container.addView(zoomLabel);

        SeekBar zoomSeek = new SeekBar(ctx);
        zoomSeek.setMax(350); // 0.50x .. 4.00x (step 0.01)
        zoomSeek.setProgress(zoomToProgress(preview.zoom));
        preview.onZoomChanged = z -> {
            zoomSeek.setProgress(zoomToProgress(z));
            zoomLabel.setText(formatZoom(isRu, z));
        };
        zoomSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    preview.zoom = progressToZoom(progress);
                    zoomLabel.setText(formatZoom(isRu, preview.zoom));
                    preview.invalidate();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        container.addView(zoomSeek, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dlg = new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(isRu ? "Обрезка и масштаб значка" : "Crop & zoom icon")
            .setView(container)
            .setPositiveButton(isRu ? "Применить" : "Apply", (d, w) -> {
                if (listener != null) {
                    listener.onApplied(clampZoom(preview.zoom), clampNormOffset(preview.normDx), clampNormOffset(preview.normDy));
                }
            })
            .setNeutralButton(isRu ? "Сбросить" : "Reset", null)
            .setNegativeButton(isRu ? "Отмена" : "Cancel", null)
            .create();

        dlg.setOnDismissListener(d -> {
            if (decoded instanceof AnimatedImageDrawable) {
                ((AnimatedImageDrawable) decoded).stop();
            }
        });
        dlg.show();

        // Keep dialog open when clicking Reset
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            preview.zoom = 1f;
            preview.normDx = 0f;
            preview.normDy = 0f;
            zoomSeek.setProgress(zoomToProgress(1f));
            zoomLabel.setText(formatZoom(isRu, 1f));
            preview.invalidate();
        });
    }

    private static String formatZoom(boolean isRu, float z) {
        return (isRu ? "Масштаб: " : "Zoom: ") + String.format(Locale.US, "%.2fx", z);
    }

    private static int zoomToProgress(float z) {
        return Math.max(0, Math.min(350, Math.round((clampZoom(z) - MIN_ZOOM) * 100f)));
    }

    private static float progressToZoom(int p) {
        return clampZoom(MIN_ZOOM + (p / 100f));
    }

    private static Drawable decodePreviewDrawable(Context ctx, File file) {
        try {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(file), (decoder, info, source) -> {
                Size sz = info.getSize();
                int[] target = LiquidDropView.computeTargetDecodeSize(sz.getWidth(), sz.getHeight(), 512);
                decoder.setTargetSize(target[0], target[1]);
            });
        } catch (Throwable err) {
            try {
                return ImageDecoder.decodeDrawable(ImageDecoder.createSource(file), (decoder, info, source) -> {
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    Size sz = info.getSize();
                    int[] target = LiquidDropView.computeTargetDecodeSize(sz.getWidth(), sz.getHeight(), 512);
                    decoder.setTargetSize(target[0], target[1]);
                });
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private static final class CropPreviewView extends View {
        final Drawable drawable;
        final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path circlePath = new Path();
        final Path outsidePath = new Path();
        final ScaleGestureDetector scaleDetector;

        float zoom;
        float normDx;
        float normDy;
        float lastX;
        float lastY;
        boolean dragging = false;

        interface ZoomCallback { void onZoom(float z); }
        ZoomCallback onZoomChanged;

        CropPreviewView(Context ctx, Drawable d, float z, float dx, float dy) {
            super(ctx);
            this.drawable = d;
            this.zoom = z;
            this.normDx = dx;
            this.normDy = dy;

            bgPaint.setColor(0xFF121820);
            scrimPaint.setColor(0xAA000000);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(2.5f * ctx.getResources().getDisplayMetrics().density);
            ringPaint.setColor(0xEEFFFFFF);

            d.setCallback(new Drawable.Callback() {
                @Override public void invalidateDrawable(Drawable who) { invalidate(); }
                @Override public void scheduleDrawable(Drawable who, Runnable what, long when) {
                    postDelayed(what, Math.max(0L, when - SystemClock.uptimeMillis()));
                }
                @Override public void unscheduleDrawable(Drawable who, Runnable what) { removeCallbacks(what); }
            });
            if (d instanceof AnimatedImageDrawable) {
                ((AnimatedImageDrawable) d).start();
            }

            scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    zoom = clampZoom(zoom * detector.getScaleFactor());
                    if (onZoomChanged != null) onZoomChanged.onZoom(zoom);
                    invalidate();
                    return true;
                }
            });
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            canvas.drawRect(0, 0, w, h, bgPaint);

            int cx = w / 2;
            int cy = h / 2;
            int radius = Math.round(Math.min(w, h) * 0.44f);
            int[] bounds = LiquidDropView.computeCroppedBounds(
                cx, cy, radius,
                drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
                zoom, normDx, normDy
            );

            canvas.save();
            circlePath.reset();
            circlePath.addCircle(cx, cy, radius, Path.Direction.CW);
            drawable.setBounds(bounds[0], bounds[1], bounds[2], bounds[3]);
            drawable.draw(canvas);
            canvas.restore();

            // Dim outside the circular scanner mask
            outsidePath.reset();
            outsidePath.addRect(0, 0, w, h, Path.Direction.CW);
            outsidePath.op(circlePath, Path.Op.DIFFERENCE);
            canvas.drawPath(outsidePath, scrimPaint);
            canvas.drawCircle(cx, cy, radius, ringPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            scaleDetector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = event.getX();
                    lastY = event.getY();
                    dragging = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging && !scaleDetector.isInProgress() && event.getPointerCount() == 1) {
                        int box = Math.max(1, Math.round(Math.min(getWidth(), getHeight()) * 0.88f));
                        float dx = event.getX() - lastX;
                        float dy = event.getY() - lastY;
                        normDx = clampNormOffset(normDx + dx / box);
                        normDy = clampNormOffset(normDy + dy / box);
                        lastX = event.getX();
                        lastY = event.getY();
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }
}
