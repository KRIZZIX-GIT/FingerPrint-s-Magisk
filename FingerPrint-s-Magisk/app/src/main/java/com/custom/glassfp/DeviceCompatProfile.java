package com.custom.glassfp;

import android.os.Build;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.Locale;

/** Auto-detection for Pixel, AOSP and LineageOS-based ROMs. */
public final class DeviceCompatProfile {
    public enum RomFamily { EVOLUTION_X, PIXEL, LINEAGE_OS, CRDROID, PIXELOS, AOSP }

    public final int sdkInt;
    public final RomFamily rom;

    DeviceCompatProfile(int sdkInt, RomFamily rom) {
        this.sdkInt = sdkInt;
        this.rom = rom;
    }

    public static DeviceCompatProfile detect() {
        return new DeviceCompatProfile(Build.VERSION.SDK_INT, classify(
            Build.MANUFACTURER, Build.BRAND, Build.DISPLAY, Build.FINGERPRINT,
            sysProp("ro.evolution.version"), sysProp("ro.crdroid.version"),
            sysProp("ro.pixelos.version"), sysProp("ro.lineage.version")));
    }

    static RomFamily classify(String manufacturer, String brand, String display, String fingerprint,
                              String evo, String crdroid, String pixelos, String lineage) {
        String all = (nz(manufacturer) + " " + nz(brand) + " " + nz(display) + " " + nz(fingerprint))
            .toLowerCase(Locale.ROOT);
        if (!nz(evo).isEmpty() || all.contains("evolution")) return RomFamily.EVOLUTION_X;
        if (!nz(crdroid).isEmpty() || all.contains("crdroid")) return RomFamily.CRDROID;
        if (!nz(pixelos).isEmpty() || all.contains("pixelos")) return RomFamily.PIXELOS;
        if (!nz(lineage).isEmpty() || all.contains("lineage")) return RomFamily.LINEAGE_OS;
        if (nz(manufacturer).toLowerCase(Locale.ROOT).contains("google")) return RomFamily.PIXEL;
        return RomFamily.AOSP;
    }

    public String displayName() {
        switch (rom) {
            case EVOLUTION_X: return "Evolution X";
            case PIXEL: return "Google Pixel";
            case LINEAGE_OS: return "LineageOS";
            case CRDROID: return "crDroid";
            case PIXELOS: return "PixelOS";
            default: return "AOSP";
        }
    }

    public int defaultScannerType() {
        return TouchDetectorOverlayService.SCANNER_OPTICAL;
    }

    public boolean isTargetedAndroid() {
        return sdkInt >= 35 && sdkInt <= 38;
    }

    public String summary() {
        return displayName() + " • Android " + Build.VERSION.RELEASE + " (API " + sdkInt + ")";
    }

    public void log() {
        Log.i("GlassFP-RootTouch", "DeviceCompatProfile: " + summary());
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private static String sysProp(String key) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method m = c.getMethod("get", String.class, String.class);
            Object v = m.invoke(null, key, "");
            return v == null ? "" : v.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }
}
