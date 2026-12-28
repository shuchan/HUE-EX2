package com.thuattn.ex2;

import android.content.ComponentName;
import android.content.Intent;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Locale;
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

    private Phone() { }

    static boolean isProjection(String pkg) {
        return CARPLAY.equals(pkg) || AUTO.equals(pkg);
    }

    static State look(Context c) {
        boolean yes = false;
        TreeSet<String> seen = new TreeSet<String>();
        try {
            for (Tasks.Task t : Tasks.list(c)) {
                if (!isProjection(t.pkg)) continue;
                yes = true;
                seen.add("màn hình " + t.pkg);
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

    static String name(String pkg) { return AUTO.equals(pkg) ? "Android Auto" : "CarPlay"; }

    /** App chiếu không có biểu tượng trong danh sách app, chỉ mở được qua app nối của hãng. null nếu xe không có. */
    static Intent open(Context c, String pkg) {
        if (!isProjection(pkg)) return c.getPackageManager().getLaunchIntentForPackage(pkg);
        Intent i = new Intent(Intent.ACTION_MAIN).setClassName("com.njda.adapter",
            "com.njda.adapter.view." + (AUTO.equals(pkg) ? "AutoMainActivity" : "CarplayMainActivity"));
        return c.getPackageManager().resolveActivity(i, 0) == null ? null : i;
    }

    /**
     * Dừng hẳn app chiếu rồi mở lại, như rút cáp cắm lại. Cần chữ ký platform (FORCE_STOP_PACKAGES).
     * reverse: đang ở số R thì chỉ dừng, không mở đè lên camera lùi. Chạy trên luồng nền.
     */
    static String restart(Context c, String pkg, boolean reverse) {
        String error = Apps.stop(c, pkg);
        if (error != null) return "Không dừng được " + name(pkg) + ": " + error;
        if (reverse) return "Đã dừng " + name(pkg) + ", chưa mở lại vì đang ở số R";
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Intent i = open(c, pkg);
        if (i == null) return "Xe chưa cài " + name(pkg);
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "Đã khởi động lại " + name(pkg) + ". Nếu điện thoại chưa nối lại, rút cáp cắm lại";
    }

    /** Thuộc tính hệ thống có tên liên quan, để tìm dấu hiệu kết nối chắc chắn hơn. Giá trị dài bị lược bỏ. */
    static String properties() {
        StringBuilder b = new StringBuilder();
        Process p = null;
        try {
            p = Runtime.getRuntime().exec("getprop");
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String s = line.toLowerCase(Locale.ROOT);
                if (!s.contains("carplay") && !s.contains("aauto") && !s.contains("njda")) continue;
                int at = line.indexOf("]: [");
                if (at < 0) continue;
                String v = line.substring(at + 4);
                b.append(line.substring(1, at)).append('=').append(v.length() > 13 ? "(dài)" : v.replace("]", "")).append('\n');
            }
        } catch (java.io.IOException e) {
            return "getprop: " + e;
        } finally {
            if (p != null) p.destroy();
        }
        return b.toString();
    }
}
