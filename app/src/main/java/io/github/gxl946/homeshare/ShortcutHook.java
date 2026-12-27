package io.github.gxl946.homeshare;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Binder;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.util.Log;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * System-server side helpers shared by the launcher share hooks.
 *
 * Keeps the cross-process heartbeat / active-probe receiver and the launcher to ShareActivity
 * launch path.  The old synthetic "分享安装包" shortcut that was appended to the launcher's
 * long-press list has been removed: the share entry now lives only in the top icon row, which is
 * enabled by the native patch in libhomeshare_native.so and redirected by {@link LauncherShareHook}.
 */
final class ShortcutHook {
    static final String MODULE_PKG = "io.github.gxl946.homeshare";
    static final String SHARE_ACTIVITY = MODULE_PKG + ".ShareActivity";
    static final String EXTRA_TARGET = "target_package";

    private static volatile Context sSysCtx;
    private static volatile boolean sReceiverRegistered;
    private static volatile boolean sHeartbeatWritten;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final BroadcastReceiver PROBE_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                if (intent == null) return;
                Heartbeat.answerProbe(systemContext(), intent.getStringExtra(Heartbeat.EXTRA_TOKEN),
                        intent.getIntExtra(Heartbeat.EXTRA_VERSION, -1));
            } catch (Throwable t) {
                Log.w(Xp.TAG, "probe receiver failed", t);
            }
        }
    };

    private ShortcutHook() {}

    static void install(XposedModule module, ClassLoader cl) {
        MAIN.post(new Runnable() {
            @Override public void run() { initSystemContext(false); }
        });
        MAIN.postDelayed(new Runnable() {
            @Override public void run() { initSystemContext(true); }
        }, 8000L);
        MAIN.postDelayed(new Runnable() {
            @Override public void run() { initSystemContext(true); }
        }, 30000L);
    }

    private static void initSystemContext(boolean forceHeartbeat) {
        try {
            Context ctx = systemContext();
            if (ctx == null) return;
            registerProbeReceiver(ctx);
            if (forceHeartbeat || !sHeartbeatWritten) {
                sHeartbeatWritten = true;
                Heartbeat.noteFromSystemServer(ctx);
            }
        } catch (Throwable t) {
            Log.w(Xp.TAG, "initSystemContext failed", t);
        }
    }

    private static void registerProbeReceiver(Context ctx) {
        if (sReceiverRegistered || ctx == null) return;
        synchronized (ShortcutHook.class) {
            if (sReceiverRegistered) return;
            try {
                IntentFilter f = new IntentFilter(Heartbeat.ACTION_PROBE);
                ctx.registerReceiver(PROBE_RECEIVER, f, Context.RECEIVER_EXPORTED);
                sReceiverRegistered = true;
            } catch (Throwable t) {
                Log.w(Xp.TAG, "register probe receiver failed", t);
            }
        }
    }

    static Context systemContext() {
        Context cached = sSysCtx;
        if (cached != null) return cached;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method current = at.getDeclaredMethod("currentActivityThread");
            Object thread = current.invoke(null);
            if (thread == null) return null;
            Method get = at.getDeclaredMethod("getSystemContext");
            Object ctx = get.invoke(thread);
            if (ctx instanceof Context) {
                sSysCtx = (Context) ctx;
                return sSysCtx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static UserHandle userHandle(int userId) throws Exception {
        try {
            Method of = UserHandle.class.getMethod("of", int.class);
            Object h = of.invoke(null, userId);
            if (h instanceof UserHandle) return (UserHandle) h;
        } catch (Throwable ignored) {
        }
        return UserHandle.getUserHandleForUid(userId * 100000);
    }

    static boolean launchShare(Context ctx, String pkg, int userId) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.setClassName(MODULE_PKG, SHARE_ACTIVITY);
            i.putExtra(EXTRA_TARGET, pkg);
            i.setData(Uri.parse("homeshare://share?pkg=" + Uri.encode(pkg)));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            UserHandle uh = userHandle(userId);
            boolean started = false;
            Throwable firstError = null;
            // We are inside system_server but on the launcher's binder thread; clear the calling
            // identity so ActivityTaskManager sees package "android" with uid 1000 instead of the
            // launcher uid, which otherwise throws "package=android does not belong to uid=...".
            long token = Binder.clearCallingIdentity();
            try {
                try {
                    Method m = ctx.getClass().getMethod("startActivityAsUser", Intent.class, UserHandle.class);
                    m.setAccessible(true);
                    m.invoke(ctx, i, uh);
                    started = true;
                } catch (Throwable t) {
                    firstError = t;
                }
                if (!started) {
                    try {
                        Method c = Context.class.getMethod("createContextAsUser", UserHandle.class, int.class);
                        Object userCtx = c.invoke(ctx, uh, 0);
                        Method sa = userCtx.getClass().getMethod("startActivity", Intent.class);
                        sa.setAccessible(true);
                        sa.invoke(userCtx, i);
                        started = true;
                    } catch (Throwable t) {
                        Log.w(Xp.TAG, "start context fallback failed", t);
                    }
                }
            } finally {
                Binder.restoreCallingIdentity(token);
            }
            if (!started) {
                Log.e(Xp.TAG, "launch share activity failed", firstError);
                return false;
            }
            return true;
        } catch (Throwable t) {
            Log.e(Xp.TAG, "launchShare failed pkg=" + pkg, t);
            return false;
        }
    }
}