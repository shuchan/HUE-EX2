package com.thuattn.ex2;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;

/** Đổi DPI của cả màn hình: chữ và nút của mọi app to nhỏ theo. Không đổi độ phân giải vì camera lùi vẽ theo 1920x1080. */
final class Dpi {
    static final int[] STEPS = {120, 140, 160, 180, 200, 240};
    static final long TRY_MS = 15000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Mức trước khi thử, 0 nếu không đang thử. */
    private static int old;
    private static long endAt;
    private static final Runnable BACK = new Runnable() {
        @Override public void run() {
            int v = old;
            old = 0;
            if (v != 0) put(v);
        }
    };

    private Dpi() { }

    static int stock() {
        try {
            return DisplayMetrics.class.getField("DENSITY_DEVICE_STABLE").getInt(null);
        } catch (Exception e) {
            return DisplayMetrics.DENSITY_MEDIUM;
        }
    }

    static int now(Context c) {
        DisplayMetrics m = new DisplayMetrics();
        ((android.view.WindowManager) c.getApplicationContext().getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        return m.densityDpi;
    }

    /** null nếu đổi được. Không bấm giữ trong 15 giây thì tự về mức cũ, phòng khi màn hình không bấm được nữa. */
    static String attempt(Context c, int v) {
        int from = old != 0 ? old : now(c);
        String error = put(v);
        if (error != null) return error;
        MAIN.removeCallbacks(BACK);
        old = from;
        endAt = SystemClock.elapsedRealtime() + TRY_MS;
        MAIN.postDelayed(BACK, TRY_MS);
        return null;
    }

    static long left() { return old == 0 ? 0 : Math.max(0, endAt - SystemClock.elapsedRealtime()); }

    static void keep() {
        MAIN.removeCallbacks(BACK);
        old = 0;
    }

    static void back() {
        MAIN.removeCallbacks(BACK);
        BACK.run();
    }

    private static String put(int v) {
        try {
            Object wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
            Class<?> k = Class.forName("android.view.IWindowManager");
            // Màn hình 0, người dùng 0: đầu xe chỉ có một người dùng, và -2 đòi thêm quyền.
            if (v == stock()) k.getMethod("clearForcedDisplayDensityForUser", int.class, int.class).invoke(wm, 0, 0);
            else k.getMethod("setForcedDisplayDensityForUser", int.class, int.class, int.class).invoke(wm, 0, v, 0);
            return null;
        } catch (Exception e) {
            android.util.Log.w("HueEx2", "Không đổi được DPI", e);
            return "Xe không cho đổi DPI";
        }
    }

    /** Giao diện HUE-EX2, hai thanh và widget xếp vừa khít màn hình nên luôn dùng DPI gốc. */
    static Context fixed(Context c) {
        Configuration f = new Configuration();
        f.densityDpi = stock();
        return c.createConfigurationContext(f);
    }
}
