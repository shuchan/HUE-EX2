package com.thuattn.ex2;

import android.content.ComponentName;
import android.content.Intent;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import java.util.List;
import java.util.TreeSet;

/** Nhận biết CarPlay hoặc Android Auto đang dùng: có màn hình của app chiếu, hoặc app chiếu đang phát nhạc. */
final class Phone {
    static final class State {
        final boolean connected;
        /** Chỉ gồm tên app và trạng thái, không có tên bài hát hay tên điện thoại. */
        final String detail;

        State(boolean connected, String detail) {
            this.connected = connected;
            this.detail = detail;
        }
    }

    static final String CARPLAY = "com.njda.carplay";
    static final String AUTO = "com.njda.aauto";
    static final String ADAPTER = "com.njda.adapter";

    private Phone() { }

    static boolean isProjection(String pkg) {
        return CARPLAY.equals(pkg) || AUTO.equals(pkg);
    }

    /** Màn hình chiếu nằm ở app nối của hãng, không phải ở app CarPlay; chưa có điện thoại thì nó tự đóng ngay. null nếu không phải. */
    static String screen(String pkg, String activity) {
        if (isProjection(pkg)) return pkg;
        if (!ADAPTER.equals(pkg)) return null;
        return activity.endsWith(".CarplayMainActivity") ? CARPLAY : activity.endsWith(".AutoMainActivity") ? AUTO : null;
    }

    static String screen(Tasks.Task t) {
        return t.top == null ? null : screen(t.top.getPackageName(), t.top.getClassName());
    }

    static State look(Context c) {
        boolean yes = false;
        TreeSet<String> seen = new TreeSet<String>();
        try {
            for (Tasks.Task t : Tasks.list(c)) {
                String on = screen(t);
                if (on == null) continue;
                yes = true;
                seen.add("màn hình " + on);
            }
        } catch (RuntimeException e) {
            seen.add("không đọc được màn hình: " + e);
        }
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> all = m.getActiveSessions((ComponentName) null);
            for (MediaController s : all) {
                if (!isProjection(s.getPackageName())) continue;
                PlaybackState p = s.getPlaybackState();
                int state = p == null ? -1 : p.getState();
                yes |= state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING;
                seen.add("nhạc " + s.getPackageName() + "=" + state);
            }
        } catch (RuntimeException e) {
            seen.add("không đọc được phiên nhạc: " + e);
        }
        if (WirelessCarPlay.running()) {
            yes = true;
            seen.add("CarPlay không dây");
        }
        return new State(yes, seen.toString());
    }

    /** CarPlay đang nối. Qua cáp thì phải có cả màn hình hoặc nhạc của app chiếu, vì iPhone có thể chỉ cắm để sạc. */
    static boolean carPlay(Context c) { return WirelessCarPlay.running() || cable(c) && look(c).connected; }

    /** Có thiết bị Apple đang cắm cổng USB. */
    static boolean cable(Context c) {
        android.hardware.usb.UsbManager m = (android.hardware.usb.UsbManager) c.getSystemService(Context.USB_SERVICE);
        if (m == null) return false;
        for (android.hardware.usb.UsbDevice d : m.getDeviceList().values()) if (d.getVendorId() == 0x05AC) return true;
        return false;
    }

    static String name(String pkg) { return AUTO.equals(pkg) ? "Android Auto" : "CarPlay"; }

    /** App chiếu không có biểu tượng trong danh sách app, chỉ mở được qua app nối của hãng. null nếu xe không có. */
    static Intent open(Context c, String pkg) {
        if (!isProjection(pkg)) return c.getPackageManager().getLaunchIntentForPackage(pkg);
        Intent i = new Intent(Intent.ACTION_MAIN).setClassName(ADAPTER,
            "com.njda.adapter.view." + (AUTO.equals(pkg) ? "AutoMainActivity" : "CarplayMainActivity"));
        return c.getPackageManager().resolveActivity(i, 0) == null ? null : i;
    }

    /** Dừng app chiếu, đóng cả màn hình cũ: màn hình đó đã giao khung hình cho tiến trình vừa bị dừng nên sẽ đen mãi. null nếu xong. */
    static String stop(Context c, String pkg) {
        for (Tasks.Task t : Tasks.list(c)) if (pkg.equals(screen(t))) Tasks.remove(t.id);
        return Apps.stop(c, pkg);
    }

    /**
     * Dừng hẳn app chiếu rồi mở lại, như rút cáp cắm lại. Cần chữ ký platform (FORCE_STOP_PACKAGES).
     * reverse: đang ở số R thì chỉ dừng, không mở đè lên camera lùi. Chạy trên luồng nền.
     */
    static String restart(Context c, String pkg, boolean reverse) {
        String error = stop(c, pkg);
        if (error != null) return "Không dừng được " + name(pkg) + ": " + error;
        if (reverse) return "Đã dừng " + name(pkg) + ", chưa mở lại vì đang ở số R";
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (BackgroundService.reversing) return "Đã dừng " + name(pkg) + ", chưa mở lại vì đang ở số R";
        Intent i = open(c, pkg);
        if (i == null) return "Xe chưa cài " + name(pkg);
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "Đã khởi động lại " + name(pkg) + ". Nếu điện thoại chưa nối lại, rút cáp cắm lại";
    }
}
