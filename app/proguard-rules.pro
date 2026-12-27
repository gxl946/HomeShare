# LSPosed loads the entry class by name from META-INF/xposed/java_init.list.
-keep class io.github.gxl946.homeshare.Hook { *; }

# Keep module classes that are looked up by Android / reflection.
-keep class io.github.gxl946.homeshare.MainActivity { *; }
-keep class io.github.gxl946.homeshare.ShareActivity { *; }
-keep class io.github.gxl946.homeshare.ConfigProvider { *; }
-keep class io.github.gxl946.homeshare.ShortcutHook { *; }
-keep class io.github.gxl946.homeshare.Heartbeat { *; }
-keep class io.github.gxl946.homeshare.ConfigClient { *; }

# The libxposed API is supplied by the Xposed framework at runtime.
-dontwarn io.github.libxposed.**

-keepclassmembers class * extends io.github.libxposed.api.XposedModule {
    protected *;
    public *;
}

# AndroidX FileProvider is declared in the manifest.
-keep class androidx.core.content.FileProvider { *; }

# Size shrink: merge access + repackage everything that isn't kept above.
-allowaccessmodification
-repackageclasses ''