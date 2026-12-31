# Final release: remove all android.util.Log calls so the app writes nothing to logcat.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(int, java.lang.String, java.lang.String);
    public static java.lang.String getStackTraceString(java.lang.Throwable);
}

# Keep app classes and members: stability over shrinking. Only log stripping is wanted.
-keep,allowshrinking class com.custom.glassfp.** { *; }
-keep,allowshrinking class com.custom.glassfp.**$* { *; }
-dontwarn **
