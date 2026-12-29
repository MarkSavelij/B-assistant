# Keep log tags for diagnostics.
-keepclasseswithmembers,allowoptimization,allowshrinking class com.bassistant.app.** {
    static final java.lang.String TAG;
}

# Keep class/method names readable (open-source transparency, avoids obfuscation heuristics).
-dontobfuscate
