package io.github.gxl946.homeshare;

import android.content.Context;
import android.os.SystemClock;

/** Versioned cross-process heartbeat and active-probe helpers. */
final class Heartbeat {
    static final String PREFS = "homeshare";
    static final String ACTION_PROBE = "io.github.gxl946.homeshare.action.PROBE";
    static final String EXTRA_TOKEN = "token";
    static final String EXTRA_VERSION = "version";
    private static final long BOOT_TOLERANCE_MS = 120_000L;

    private Heartbeat() {}

    static String encode(long wall, int version) {
        long bootWall = wall - SystemClock.elapsedRealtime();
        return wall + "|" + bootWall + "|" + version;
    }

    static boolean matchesBoot(String raw, int version) {
        if (raw == null || raw.isEmpty()) return false;
        String[] parts = raw.split("\\|");
        if (parts.length < 3) return false;
        try {
            long wall = Long.parseLong(parts[0]);
            long bootWall = Long.parseLong(parts[1]);
            int loadedVersion = Integer.parseInt(parts[2]);
            if (loadedVersion != version) return false;
            long nowWall = System.currentTimeMillis();
            long nowElapsed = SystemClock.elapsedRealtime();
            if (nowWall + 5000L < wall) return false;
            long currentBootWall = nowWall - nowElapsed;
            return Math.abs(currentBootWall - bootWall) <= BOOT_TOLERANCE_MS;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Called from hooks in system_server. */
    static void noteFromSystemServer(Context ctx) {
        if (ctx == null) return;
        ConfigClient.setString(ctx, ConfigClient.KEY_HOOK_ALIVE,
                encode(System.currentTimeMillis(), BuildConfig.VERSION_CODE));
    }

    static void answerProbe(Context ctx, String token, int version) {
        if (ctx == null || token == null || token.isEmpty()) return;
        if (version != BuildConfig.VERSION_CODE) return;
        ConfigClient.setString(ctx, ConfigClient.KEY_PROBE_ACK, token + "|" + version);
        noteFromSystemServer(ctx);
    }

    /** Called from the module app process. */
    static boolean hasBootHeartbeat(Context ctx) {
        if (ctx == null) return false;
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(ConfigClient.KEY_HOOK_ALIVE, "");
        return matchesBoot(raw, BuildConfig.VERSION_CODE);
    }

    static boolean isProbeAck(Context ctx, String token) {
        if (ctx == null || token == null) return false;
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(ConfigClient.KEY_PROBE_ACK, "");
        return (token + "|" + BuildConfig.VERSION_CODE).equals(raw);
    }

    static void clearProbeAck(Context ctx) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(ConfigClient.KEY_PROBE_ACK, "").apply();
    }
}