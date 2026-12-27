package io.github.gxl946.homeshare;

import android.util.Log;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/** Module entry point. Only targets Redmi K80 Pro (miro) / HyperOS 4 (Android 17). */
public final class Hook extends XposedModule {
    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        try {
            ShortcutHook.install(this, param.getClassLoader());
            LauncherShareHook.install(this, param.getClassLoader());
        } catch (Throwable t) {
            Log.e(Xp.TAG, "install failed", t);
        }
    }

}