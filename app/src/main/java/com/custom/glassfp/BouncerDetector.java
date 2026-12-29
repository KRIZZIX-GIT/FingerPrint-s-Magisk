package com.custom.glassfp;

import java.util.Locale;

/** Pure matcher for keyguard bouncer (PIN / password / pattern / SIM) views. */
public final class BouncerDetector {
    private BouncerDetector() {}

    private static final String[] ID_TOKENS = {
        "keyguard_pin_view", "keyguard_password_view", "keyguard_pattern_view", "keyguard_sim_pin_view",
        "keyguard_sim_puk_view", "pinentry", "pin_entry", "password_entry", "key_enter", "keyguard_bouncer_container",
        "bouncer_container", "keyguard_security_container", "security_container", "keyguard_pin_legacy",
        "lockpatternview", "lock_pattern_view", "keyguard_esim_area", "pin_pad", "num_pad", "numpad"
    };

    private static final String[] CLASS_TOKENS = {
        "keyguardpinview", "keyguardpasswordview", "keyguardpatternview", "keyguardsimpinview",
        "keyguardsimpukview", "keyguardabskeyinputview", "bouncer", "pinview", "numpad", "lockpatternview",
        "passwordtextview", "keyguardsecuritycontainer", "kgdsecurity"
    };

    private static final String[] TEXT_TOKENS = {
        "pin area", "enter pin", "enter password", "enter pattern", "device locked", "draw pattern",
        "введите pin", "введите пин", "пин-код", "введите пароль", "графический ключ", "введите графический",
        "область pin", "sim pin", "введите sim"
    };

    private static String n(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    /** True if a view-id resource name, class name, text or content description belongs to the bouncer. */
    public static boolean matchesBouncer(String viewId, String className, String text, String desc) {
        String id = n(viewId);
        int slash = id.lastIndexOf('/');
        if (slash >= 0) id = id.substring(slash + 1);
        for (String t : ID_TOKENS) if (!id.isEmpty() && id.contains(t)) return true;
        String cls = n(className);
        for (String t : CLASS_TOKENS) if (cls.contains(t)) return true;
        String all = n(text) + " " + n(desc);
        for (String t : TEXT_TOKENS) if (all.contains(t)) return true;
        return false;
    }

    /** True for ids/classes that clearly belong to the plain lockscreen / AOD (bouncer gone). */
    public static boolean matchesLockscreen(String viewId, String className) {
        String id = n(viewId);
        String cls = n(className);
        if (matchesBouncer(viewId, className, null, null)) return false;
        return id.contains("keyguard_clock") || id.contains("keyguard_indication") || id.contains("aod")
            || id.contains("notification_stack") || cls.contains("keyguardstat") || cls.contains("notificationshade")
            || cls.contains("keyguardrootview") || cls.contains("aod");
    }

    public static boolean isSystemUiPackage(String pkg) {
        String p = n(pkg);
        return p.isEmpty() || p.contains("systemui") || p.contains("keyguard");
    }
}
