package io.github.gxl946.homeshare;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

/** Exported provider used by system_server hooks to write heartbeat/probe results. */
public final class ConfigProvider extends ContentProvider {
    private SharedPreferences prefs;

    @Override
    public boolean onCreate() {
        Context ctx = getContext();
        if (ctx == null) return false;
        prefs = ctx.getSharedPreferences(Heartbeat.PREFS, Context.MODE_PRIVATE);
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle out = new Bundle();
        if ("setString".equals(method) && arg != null) {
            String value = extras != null ? extras.getString("value", "") : "";
            if (value == null) value = "";
            if (prefs != null) prefs.edit().putString(arg, value).apply();
            out.putString("value", value);
            out.putBoolean("ok", true);
            return out;
        }
        if ("getString".equals(method) && arg != null) {
            String value = prefs != null ? prefs.getString(arg, "") : "";
            out.putString("value", value == null ? "" : value);
            out.putBoolean("ok", true);
            return out;
        }
        out.putBoolean("ok", false);
        return out;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        String key = uri == null ? null : uri.getLastPathSegment();
        String value = (prefs != null && key != null) ? prefs.getString(key, "") : "";
        MatrixCursor c = new MatrixCursor(new String[]{"key", "value"});
        c.addRow(new Object[]{key, value == null ? "" : value});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd." + ConfigClient.AUTHORITY;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}