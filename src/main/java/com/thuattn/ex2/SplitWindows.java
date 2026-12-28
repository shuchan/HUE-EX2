package com.thuattn.ex2;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Point;
import android.graphics.Rect;
import android.provider.Settings;
import android.util.Log;
import android.view.WindowManager;
import java.util.List;

/**
 * Hai app cạnh nhau bằng cửa sổ tự do. Không dùng chia đôi chuẩn của Android vì trên IHU629G
 * giao diện Flyme không có thanh chia và bị treo (dự án MyEX2Center đã đo trên xe).
 */
final class SplitWindows {
    private static final String[] KEYS = {"enable_freeform_support", "force_resizable_activities"};

    private SplitWindows() { }

    /** Cặp đang mở, null khi đã thoát. */
    private static final class Pair {
        final String[] pkg;
        final Rect[] half;

        Pair(String[] pkg, Rect[] half) {
            this.pkg = pkg;
            this.half = half;
        }

        int side(String p) { return pkg[0].equals(p) ? 0 : pkg[1].equals(p) ? 1 : -1; }
    }

    private static volatile Pair pair;
    private static boolean watching;

    /**
     * SmartTube mở mỗi màn hình (danh sách, video, tìm kiếm) thành một cửa sổ mới toàn màn hình, và tự thoát nếu bị
     * thu nhỏ khi đã vẽ. Nên phải thu nhỏ ngay lúc cửa sổ vừa tạo, trước khi app chạy.
     */
    private static synchronized void watch(final Context c) {
        if (watching) return;
        String error = Tasks.watch(new Tasks.Watcher() {
            @Override public void created(int id) {
                Pair p = pair;
                if (p == null) return;
                for (Tasks.Task t : Tasks.list(c)) {
                    if (t.id != id) continue;
                    int side = p.side(t.pkg);
                    if (side < 0 || t.mode == Tasks.FREEFORM) return;
                    if (t.running > 0) {
                        Log.w("HueEx2", "Không kịp thu nhỏ " + t.top);
                        return;
                    }
                    Tasks.setMode(id, Tasks.FREEFORM, true);
                    Tasks.resize(id, p.half[side]);
                    return;
                }
            }

            @Override public void front(int id) {
                Pair p = pair;
                if (p == null) return;
                int other = partner(Tasks.list(c), id, p.pkg[0], p.pkg[1]);
                if (other < 0) return;
                Tasks.front(c, other);
                Tasks.front(c, id);
            }
        });
        watching = error == null;
        if (error != null) Log.w("HueEx2", error);
    }

    /** Mở lại một app của cặp từ màn hình chính: trả về cửa sổ app kia nếu nó đang bị che, -1 nếu không cần làm gì. */
    static int partner(List<Tasks.Task> list, int id, String left, String right) {
        if (list.isEmpty() || list.get(0).id != id || list.get(0).mode != Tasks.FREEFORM) return -1;
        String me = list.get(0).pkg;
        String want = me.equals(left) ? right : me.equals(right) ? left : null;
        if (want == null) return -1;
        boolean covered = false;
        for (Tasks.Task t : list) {
            if (t.mode != Tasks.FREEFORM) covered = true;
            else if (t.pkg.equals(want)) return covered ? t.id : -1;
        }
        return -1;
    }

    static boolean enabled(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), KEYS[0], 0) == 1;
    }

    static void enable(Context c) {
        for (String k : KEYS) Settings.Global.putInt(c.getContentResolver(), k, 1);
    }

    /** Lý do chưa mở được hai app, null nếu mở được. */
    static String blocked(Context c, Memory m) {
        if (m.left().length() == 0 || !enabled(c)) return "Chọn hai app trong HUE-EX2 trước";
        return m.splitBoot() == bootCount(c) ? "Chưa mở được hai app: cần khởi động lại màn hình một lần" : null;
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
        Pair p = new Pair(new String[]{left, right}, new Rect[]{a, b});
        pair = p;
        watch(c);
        for (Tasks.Task t : Tasks.list(c)) {
            if (p.side(t.pkg) >= 0 && t.mode != Tasks.FREEFORM && single(c, t)) Tasks.remove(t.id);
        }
        String error = launch(c, left, a);
        if (error == null) error = launch(c, right, b);
        if (error != null) {
            pair = null;
            return error;
        }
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

    /** App kiểu SmartTube: đang mở toàn màn hình thì phải đóng rồi mở lại, thu nhỏ là tự thoát. */
    private static boolean single(Context c, Tasks.Task t) {
        try {
            return c.getPackageManager().getActivityInfo(t.top, 0).launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static String launch(Context c, String pkg, Rect r) {
        Intent i = Phone.open(c, pkg);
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
        if (t.mode != Tasks.FREEFORM && single(c, t)) return pkg + " không thu nhỏ được";
        String e = t.mode == Tasks.FREEFORM ? null : Tasks.setMode(t.id, Tasks.FREEFORM, true);
        String e2 = Tasks.resize(t.id, r);
        // Các màn hình nằm dưới của cùng app cũng phải đúng nửa màn hình, vì phím quay lại sẽ lộ chúng ra.
        for (Tasks.Task o : Tasks.list(c)) if (o.id != t.id && o.mode == Tasks.FREEFORM && o.pkg.equals(pkg)) Tasks.resize(o.id, r);
        return e != null ? e : e2;
    }

    /** Phóng to trước rồi mới đổi chế độ, vì cửa sổ toàn màn hình không cho đổi cỡ nữa. */
    static String close(Context c, Memory m) {
        pair = null;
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
