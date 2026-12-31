package com.thuattn.ex2;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Context;
import android.os.SystemClock;

/** Gỡ sạch: trả lại những gì app đã đổi ngoài bộ nhớ của mình, vì gỡ app kiểu thường không trả được. */
final class Removal {
    private Removal() { }

    /** Gọi sau Workshop.enter, để dịch vụ nền không tắt lại AEB, AVAS. Chạy trên luồng nền. Trả về những mục chưa trả lại được, rỗng nếu xong hết. */
    static String undo(Context c, Memory m, Commands commands, CarSound sound) {
        StringBuilder left = new StringBuilder();
        // Dịch vụ nền trả EQ gốc trong lúc dừng.
        SoundStore eq = new SoundStore(c);
        for (int i = 0; i < 40 && eq.before() != null; i++) SystemClock.sleep(200);
        if (eq.before() != null) add(left, "EQ gốc");
        if (m.aebOff() && !Commands.DONE.equals(commands.send(Commands.Kind.AEB, 1))) add(left, "AEB");
        if (m.avasOff() && !sound.avas(m.avasBefore())) add(left, "AVAS");
        if (!TurnView.on()) {
            TurnView.set(true);
            if (!TurnView.on()) add(left, "Camera 360 khi xi nhan");
        }
        if (SplitWindows.enabled(c)) SplitWindows.disable(c);
        WallpaperInfo w = WallpaperManager.getInstance(c).getWallpaperInfo();
        if (w != null && w.getPackageName().equals(c.getPackageName())) {
            MovingWallpaper.factory(c);
            w = WallpaperManager.getInstance(c).getWallpaperInfo();
            if (w != null && w.getPackageName().equals(c.getPackageName())) add(left, "Hình nền");
        }
        if (Apps.keptAlive()) {
            Apps.keepAlive(c, false);
            if (Apps.keptAlive()) add(left, "Danh sách app chạy nền");
        }
        return left.toString();
    }

    private static void add(StringBuilder b, String s) { b.append(b.length() > 0 ? ", " : "").append(Lang.t(s)); }

    /** Gỡ các gói đi kèm rồi gỡ chính app; app đóng ngay sau đó. */
    static void remove(Context c) {
        for (String p : new String[]{Apps.KEEP, Offline.pkg(Offline.A), Offline.pkg(Offline.B), c.getPackageName()}) {
            if (Apps.installed(c, p)) Apps.uninstall(c, p);
        }
    }
}
