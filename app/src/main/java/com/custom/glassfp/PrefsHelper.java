package com.custom.glassfp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;

/** Direct-Boot-safe preferences. */
public final class PrefsHelper {
    public static final String PREFS_NAME = "fp_prefs";
    public static final String DE_PREFS_NAME = "fp_prefs_boot";

    private PrefsHelper() {}

    public static float animSpeed(SharedPreferences sp) {
        if (sp.contains("anim_speed")) {
            return AnimationTiming.clampSpeed(sp.getFloat("anim_speed", 1.0f));
        }
        return AnimationTiming.clampSpeed(sp.getInt("anim_speed_pct", 100) / 100f);
    }

    public static int tailMode(SharedPreferences sp) {
        return AnimationTiming.normalizeMode(sp.getInt("tail_mode", AnimationTiming.TAIL_NORMAL));
    }

    public static int tailDelay(SharedPreferences sp) {
        return AnimationTiming.normalizeDelay(sp.getInt("tail_delay_ms", AnimationTiming.DEFAULT_DELAY_MS));
    }

    public static void applyTiming(Context ctx, LiquidDropView view) {
        SharedPreferences sp = getPrefs(ctx);
        view.setAnimSpeedMultiplier(animSpeed(sp));
        view.setTail(tailMode(sp), tailDelay(sp));
    }

    private static void mirrorTimingAndIcons(SharedPreferences src, SharedPreferences.Editor ed) {
        ed.putFloat("anim_speed", animSpeed(src));
        ed.putInt("tail_mode", tailMode(src));
        ed.putInt("tail_delay_ms", tailDelay(src));
        ed.putInt("icon_type", src.getInt("icon_type", 0));
        ed.putInt("icon_preset_id", src.getInt("icon_preset_id", 0));
        ed.putInt("icon_size", src.getInt("icon_size", src.getInt("size", 260)));
        ed.putString("custom_symbol", src.getString("custom_symbol", "👻"));
        ed.putFloat("icon_crop_scale", src.getFloat("icon_crop_scale", 1f));
        ed.putFloat("icon_crop_dx", src.getFloat("icon_crop_dx", 0f));
        ed.putFloat("icon_crop_dy", src.getFloat("icon_crop_dy", 0f));
        ed.putLong("icon_updated_ms", src.getLong("icon_updated_ms", 0L));
    }

    public static boolean isUserUnlocked(Context ctx) {
        try {
            UserManager um = (UserManager) ctx.getSystemService(Context.USER_SERVICE);
            return um == null || um.isUserUnlocked();
        } catch (Throwable t) {
            return true;
        }
    }

    public static SharedPreferences getPrefs(Context ctx) {
        if (isUserUnlocked(ctx)) {
            try {
                return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            } catch (IllegalStateException ignored) {}
        }
        return ctx.createDeviceProtectedStorageContext().getSharedPreferences(DE_PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Single unified effect size; migrates values saved by earlier editions. */
    public static int effectSize(SharedPreferences sp) {
        return sp.getInt("effect_size", sp.getInt("icon_size", sp.getInt("size", 260)));
    }

    public static final String PREF_TRIGGER_MODE = "trigger_mode";
    public static final int TRIGGER_UDFPS_ONLY = 0;
    public static final int TRIGGER_HYBRID = 1;
    public static final int DEFAULT_TRIGGER_MODE = TRIGGER_HYBRID;

    public static int triggerMode(SharedPreferences sp) {
        return normalizeTriggerMode(sp.getInt(PREF_TRIGGER_MODE, DEFAULT_TRIGGER_MODE));
    }

    /** Pure helper: resolves raw stored pref (or default) into a valid trigger mode. */
    public static int normalizeTriggerMode(int rawMode) {
        return rawMode == TRIGGER_UDFPS_ONLY ? TRIGGER_UDFPS_ONLY : TRIGGER_HYBRID;
    }

    /** Fixed physical UDFPS sensor radius, independent of the visual animation size. */
    public static float computeScannerHitRadiusPx(float density) {
        if (!(density > 0f)) density = 2.625f;
        return Math.max(64f, Math.min(125f, 30f * density));
    }

    public static void mirrorCriticalToDeviceProtected(Context ctx) {
        mirror(ctx);
    }

    public static void mirror(Context ctx) {
        if (!isUserUnlocked(ctx)) return;
        try {
            SharedPreferences src = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = ctx.createDeviceProtectedStorageContext()
                .getSharedPreferences(DE_PREFS_NAME, Context.MODE_PRIVATE).edit().clear();
            ed.putInt("pos_x", src.getInt("pos_x", 540));
            ed.putInt("pos_y", src.getInt("pos_y", 1750));
            ed.putInt("effect_size", effectSize(src));
            ed.putInt("anim_mode", src.getInt("anim_mode", LiquidDropView.MODE_EMOJI));
            ed.putInt("emoji_trail", src.getInt("emoji_trail", LiquidDropView.EMOJI_TRAIL_FAN));
            ed.putString("emoji_burst_set", src.getString("emoji_burst_set", LiquidDropView.DEFAULT_EMOJI_SET));
            ed.putInt("anim_speed_pct", src.getInt("anim_speed_pct", 100));
            ed.putInt("scanner_type", src.getInt("scanner_type", TouchDetectorOverlayService.SCANNER_OPTICAL));
            ed.putInt(PREF_TRIGGER_MODE, triggerMode(src));
            ed.putBoolean("setup_completed", src.getBoolean("setup_completed", false));
            mirrorTimingAndIcons(src, ed);
            ed.apply();
        } catch (Throwable ignored) {}
    }
}
