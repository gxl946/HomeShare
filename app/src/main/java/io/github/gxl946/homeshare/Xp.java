package io.github.gxl946.homeshare;

import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Small reflection helpers used by the system_server hooks. */
final class Xp {
    static final String TAG = "HomeShare";

    private Xp() {}

    static Method findMethod(Class<?> clazz, String name, int paramCount) {
        if (clazz == null) return null;
        for (Class<?> k = clazz; k != null && k != Object.class; k = k.getSuperclass()) {
            Method[] methods;
            try {
                methods = k.getDeclaredMethods();
            } catch (Throwable t) {
                continue;
            }
            for (Method m : methods) {
                if (m.getName().equals(name) && m.getParameterCount() == paramCount) {
                    try { m.setAccessible(true); } catch (Throwable ignored) {}
                    return m;
                }
            }
        }
        return null;
    }

    static Object call(Object obj, String name, Class<?>[] types, Object... args) {
        if (obj == null) return null;
        Class<?>[] pts = types == null ? new Class<?>[0] : types;
        Method m = null;
        for (Class<?> k = obj.getClass(); k != null && k != Object.class && m == null; k = k.getSuperclass()) {
            try {
                m = k.getDeclaredMethod(name, pts);
            } catch (Throwable ignored) {
            }
        }
        if (m == null) return null;
        try {
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean setIntField(Object obj, String name, int value) {
        if (obj == null) return false;
        for (Class<?> k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                f.setInt(obj, value);
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }
}