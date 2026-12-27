package io.github.gxl946.homeshare;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

/** Talks to the module's exported provider to read/write heartbeat values across processes. */
final class ConfigClient {
    static final String AUTHORITY = "io.github.gxl946.homeshare.prefs";
    static final Uri URI = Uri.parse("content://" + AUTHORITY);

    static final String KEY_HOOK_ALIVE = "hook_alive";
    static final String KEY_PROBE_ACK = "hook_probe_ack";

    private ConfigClient() {}

    static String getString(Context ctx, String key, String def) {
        if (ctx == null) return def;
        try {
            Bundle out = ctx.getContentResolver().call(URI, "getString", key, null);
            if (out != null) {
                String v = out.getString("value");
                if (v != null) return v;
            }
        } catch (Throwable ignored) {
        }
        return def;
    }

    static void setString(Context ctx, String key, String value) {
        if (ctx == null) return;
        try {
            Bundle b = new Bundle();
            b.putString("value", value == null ? "" : value);
            ctx.getContentResolver().call(URI, "setString", key, b);
        } catch (Throwable ignored) {
        }
    }
}