package io.github.gxl946.homeshare;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;

import io.github.libxposed.api.XposedInterface.ExceptionMode;
import io.github.libxposed.api.XposedModule;

/**
 * Intercepts the launcher's top-row "分享" action (ValidShareAppShortcutMenu.doShare) on the
 * system_server side.
 *
 * After the native patch makes the share button appear and clickable, the Dart code calls
 * startActivity(ACTION_SEND, type=application/vnd.android.package-archive) with the package name
 * only in extras.  On this Android 17 build the ActivityStarter refuses that implicit intent from
 * the launcher ("aInfo is null for resolve intent" / result -91), so nothing happens.  We catch
 * the very same call at ActivityTaskManagerService and hand it to our own ShareActivity, which
 * copies the APK, attaches it through FileProvider and opens the system share sheet.
 */
final class LauncherShareHook {
    private static final String LAUNCHER_PKG = "com.miui.home";
    private static final String APK_MIME = "application/vnd.android.package-archive";
    private static final String EXTRA_PKG = "android.intent.extra.PACKAGE_NAME";

    private LauncherShareHook() {}

    static void install(XposedModule module, ClassLoader cl) {
        try {
            Class<?> atms = Class.forName("com.android.server.wm.ActivityTaskManagerService",
                    false, cl);
            int hooked = 0;
            for (Method m : atms.getDeclaredMethods()) {
                if (!m.getName().startsWith("startActivity")) continue;
                if (m.getReturnType() != int.class) continue;
                Class<?>[] pts = m.getParameterTypes();
                int intentIdx = -1;
                for (int i = 0; i < pts.length; i++) {
                    if (pts[i] == Intent.class) { intentIdx = i; break; }
                }
                if (intentIdx < 0) continue;
                final int idx = intentIdx;
                final String hookId = "homeshare-lshare-" + m.getName() + "-" + pts.length;
                try {
                    module.hook(m).setId(hookId)
                            .setExceptionMode(ExceptionMode.PROTECTIVE)
                            .intercept(chain -> {
                                try {
                                    if (redirectIfLauncherShare(chain.getArgs(), idx)) {
                                        return 0;
                                    }
                                } catch (Throwable t) {
                                    Log.w(Xp.TAG, "launcher share redirect failed", t);
                                }
                                return chain.proceed();
                            });
                    hooked++;
                } catch (Throwable t) {
                    Log.w(Xp.TAG, "hook " + m.getName() + "/" + pts.length + " failed", t);
                }
            }
            Log.i(Xp.TAG, "LauncherShareHook installed hooks=" + hooked);
        } catch (Throwable t) {
            Log.e(Xp.TAG, "LauncherShareHook install failed", t);
        }
    }

    private static boolean redirectIfLauncherShare(List<Object> args, int intentIdx) {
        if (args == null || args.size() <= intentIdx) return false;
        Object rawIntent = args.get(intentIdx);
        if (!(rawIntent instanceof Intent)) return false;
        Intent intent = (Intent) rawIntent;
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return false;
        String type = intent.getType();
        if (type == null || !type.startsWith(APK_MIME)) return false;
        boolean fromLauncher = false;
        for (Object a : args) {
            if (a instanceof String && LAUNCHER_PKG.equals(a)) { fromLauncher = true; break; }
        }
        if (!fromLauncher) return false;
        String pkg = intent.getStringExtra(EXTRA_PKG);
        if (pkg == null || pkg.isEmpty()) return false;
        Log.i(Xp.TAG, "launcher share send intercepted pkg=" + pkg);
        Context ctx = ShortcutHook.systemContext();
        if (ctx == null) return false;
        return ShortcutHook.launchShare(ctx, pkg, currentUserId());
    }

    private static int currentUserId() {
        try {
            Object r = Class.forName("android.app.ActivityManager")
                    .getMethod("getCurrentUser").invoke(null);
            if (r instanceof Integer) return (Integer) r;
        } catch (Throwable ignored) {
        }
        return 0;
    }
}