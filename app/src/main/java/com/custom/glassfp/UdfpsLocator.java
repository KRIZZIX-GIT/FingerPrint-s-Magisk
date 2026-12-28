package com.custom.glassfp;

import android.content.Context;
import android.content.res.Resources;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the hardware UDFPS sensor center (screen pixels) for the "re-center to scanner" action. */
public final class UdfpsLocator {
    public static final class Location {
        public final int x;
        public final int y;
        /** "framework", "dumpsys" or "default". */
        public final String source;

        Location(int x, int y, String source) {
            this.x = x;
            this.y = y;
            this.source = source;
        }

        public boolean detected() { return !"default".equals(source); }
    }

    private UdfpsLocator() {}

    /** Blocking; call off the main thread. Always returns a usable location. */
    public static Location locate(Context ctx, int screenW, int screenH) {
        int[] p = fromFrameworkResources(ctx);
        if (valid(p, screenW, screenH)) return new Location(p[0], p[1], "framework");
        p = parseDumpsys(runRoot("dumpsys fingerprint"), screenW, screenH);
        if (valid(p, screenW, screenH)) return new Location(p[0], p[1], "dumpsys");
        return defaultLocation(screenW, screenH);
    }

    /** Device profile default: horizontally centered, ~73% down the screen. */
    public static Location defaultLocation(int screenW, int screenH) {
        return new Location(Math.max(0, screenW / 2), Math.round(screenH * 0.73f), "default");
    }

    static boolean valid(int[] p, int w, int h) {
        return p != null && p.length >= 2 && p[0] > 0 && p[1] > 0 && p[0] < w && p[1] < h;
    }

    /** config_udfps_sensor_props = [x, y, radius, (sensorType,) ...] in natural-orientation pixels. */
    static int[] fromFrameworkResources(Context ctx) {
        try {
            Resources res = Resources.getSystem();
            int id = res.getIdentifier("config_udfps_sensor_props", "array", "android");
            if (id == 0) return null;
            int[] props = res.getIntArray(id);
            if (props == null || props.length < 3) return null;
            return new int[]{props[0], props[1]};
        } catch (Throwable t) {
            return null;
        }
    }

    private static final Pattern PAIR = Pattern.compile(
        "(?:sensorlocation|sensor_location|udfps(?:sensor)?location|location)\\D{0,24}?(-?\\d+(?:\\.\\d+)?)\\D{1,12}?(-?\\d+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern XY = Pattern.compile(
        "\\bx\\s*[=:]\\s*(-?\\d+(?:\\.\\d+)?).{0,40}?\\by\\s*[=:]\\s*(-?\\d+(?:\\.\\d+)?)",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Best-effort parse of "dumpsys fingerprint" output. */
    static int[] parseDumpsys(String dump, int screenW, int screenH) {
        if (dump == null || dump.isEmpty()) return null;
        String lower = dump.toLowerCase(Locale.ROOT);
        List<int[]> candidates = new ArrayList<>();
        Matcher m = PAIR.matcher(lower);
        while (m.find()) candidates.add(toInts(m.group(1), m.group(2)));
        Matcher m2 = XY.matcher(lower);
        while (m2.find()) {
            // Only trust bare x=/y= pairs on lines that mention the sensor.
            int lineStart = lower.lastIndexOf('\n', m2.start()) + 1;
            String ctx = lower.substring(lineStart, m2.start());
            if (ctx.contains("sensor") || ctx.contains("udfps")) candidates.add(toInts(m2.group(1), m2.group(2)));
        }
        for (int[] c : candidates) if (valid(c, screenW, screenH)) return c;
        return null;
    }

    private static int[] toInts(String a, String b) {
        try {
            return new int[]{Math.round(Float.parseFloat(a)), Math.round(Float.parseFloat(b))};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String runRoot(String cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null && sb.length() < 400_000) sb.append(line).append('\n');
            }
            if (!p.waitFor(4, TimeUnit.SECONDS)) p.destroy();
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (p != null) p.destroy();
        }
    }
}
