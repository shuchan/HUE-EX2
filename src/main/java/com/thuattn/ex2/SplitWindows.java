package com.thuattn.ex2;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Point;
import android.graphics.Rect;
import android.provider.Settings;
import android.view.WindowManager;

/**
 * Hai app cạnh nhau bằng cửa sổ tự do. Không dùng chia đôi chuẩn của Android vì trên IHU629G
 * giao diện Flyme không có thanh chia và bị treo (dự án MyEX2Center đã đo trên xe).
 */
final class SplitWindows {
    private static final String[] KEYS = {"enable_freeform_support", "force_resizable_activities"};

    private SplitWindows() { }

    static boolean enabled(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), KEYS[0], 0) == 1;
    }

    static void enable(Context c) {
        for (String k : KEYS) Settings.Global.putInt(c.getContentResolver(), k, 1);
    }

    static int bootCount(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), "boot_count", 0);
    }

    static boolean active(Context c, Memory m) {
        for (Tasks.Task t : Tasks.list(c)) {
            if (t.mode == Tasks.FREEFORM && (t.pkg.equals(m.left()) || t.pkg.equals(m.right()))) return true;
        }
        return false;
    }

    /** Chạy trên luồng nền. Trả về kết quả đọc lại từ hệ thống. */
    static String open(Context c, String left, String right, int percent) {
        Resources res = c.getResources();
        float d = res.getDisplayMetrics().density;
        int id = res.getIdentifier("status_bar_height", "dimen", "android");
        int top = id == 0 ? 0 : res.getDimensionPixelSize(id);
        int width = Math.round(res.getConfiguration().screenWidthDp * d);
        int bottom = top + Math.round(res.getConfiguration().screenHeightDp * d);
        int middle = width * percent / 100;
        Rect a = new Rect(0, top, middle, bottom);
        Rect b = new Rect(middle, top, width, bottom);
        String error = launch(c, left, a);
        if (error == null) error = launch(c, right, b);
        if (error != null) return error;
        // App đang mở sẵn không tự vào cửa sổ, nên đặt lại hai lần.
        for (int i = 0; i < 2; i++) {
            sleep(900);
            error = place(c, left, a);
            String e = place(c, right, b);
            if (error == null) error = e;
        }
        Tasks.Task l = Tasks.find(c, left);
        Tasks.Task r = Tasks.find(c, right);
        boolean ok = l != null && r != null && l.mode == Tasks.FREEFORM && r.mode == Tasks.FREEFORM;
        return ok ? "Đã mở hai app" : "Chưa chia được: trái=" + (l == null ? "không chạy" : l.mode)
            + " phải=" + (r == null ? "không chạy" : r.mode) + (error == null ? "" : " · " + error);
    }

    private static String launch(Context c, String pkg, Rect r) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return "Không tìm thấy app " + pkg;
        ActivityOptions o = ActivityOptions.makeBasic();
        try {
            ActivityOptions.class.getMethod("setLaunchBounds", Rect.class).invoke(o, r);
            ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, Tasks.FREEFORM);
        } catch (Exception ignored) {
            // Bước place bên dưới vẫn chuyển được app vào cửa sổ.
        }
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), o.toBundle());
        return null;
    }

    private static String place(Context c, String pkg, Rect r) {
        Tasks.Task t = Tasks.find(c, pkg);
        if (t == null) return pkg + " không chạy";
        String e = t.mode == Tasks.FREEFORM ? null : Tasks.setMode(t.id, Tasks.FREEFORM, true);
        String e2 = Tasks.resize(t.id, r);
        return e != null ? e : e2;
    }

    /** Phóng to trước rồi mới đổi chế độ, vì cửa sổ toàn màn hình không cho đổi cỡ nữa. */
    static String close(Context c, Memory m) {
        Point p = new Point();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(p);
        Rect full = new Rect(0, 0, p.x, p.y);
        String error = null;
        for (int pass = 0; pass < 2; pass++) {
            for (Tasks.Task t : Tasks.list(c)) {
                if (t.mode != Tasks.FREEFORM || !(t.pkg.equals(m.left()) || t.pkg.equals(m.right()))) continue;
                String e = pass == 0 ? Tasks.resize(t.id, full) : Tasks.setMode(t.id, Tasks.FULLSCREEN, false);
                if (e != null) error = e;
            }
        }
        return error == null ? "Đã thoát hai app" : error;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
