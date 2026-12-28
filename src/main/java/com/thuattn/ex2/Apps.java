package com.thuattn.ex2;

import android.app.ActivityManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Dừng và gỡ app cài thêm. Cần chữ ký platform (FORCE_STOP_PACKAGES, DELETE_PACKAGES). */
final class Apps {
    static final String REMOVED = "go-app";

    private Apps() { }

    /** App cài thêm, không tính app gốc của xe và HUE-EX2. */
    static List<ApplicationInfo> added(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ApplicationInfo> out = new ArrayList<ApplicationInfo>();
        for (ApplicationInfo a : pm.getInstalledApplications(0)) {
            // App gốc đã cập nhật vẫn giữ cờ SYSTEM nên không lọt vào đây.
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !a.packageName.equals(c.getPackageName())) out.add(a);
        }
        Collections.sort(out, new ApplicationInfo.DisplayNameComparator(pm));
        return out;
    }

    /** null nếu dừng được. */
    static String stop(Context c, String pkg) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.class.getMethod("forceStopPackage", String.class).invoke(am, pkg);
            return null;
        } catch (Exception e) {
            return String.valueOf(e.getCause() != null ? e.getCause() : e);
        }
    }

    /** Giữ lại dịch vụ nhận giọng nói và giọng đọc vì HUE-EX2 cần. */
    static String stopAll(Context c) {
        String speech = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service") + " "
            + Settings.Secure.getString(c.getContentResolver(), "tts_default_synth");
        int n = 0;
        for (ApplicationInfo a : added(c)) {
            if (speech.contains(a.packageName) || (a.flags & ApplicationInfo.FLAG_STOPPED) != 0) continue;
            if (stop(c, a.packageName) == null) n++;
        }
        return "Đã dừng " + n + " app";
    }

    /** Kết quả gửi về broadcast Updater.DONE. */
    static void uninstall(Context c, String pkg) {
        Intent done = new Intent(Updater.DONE).setPackage(c.getPackageName()).putExtra(REMOVED, true);
        c.getPackageManager().getPackageInstaller().uninstall(pkg,
            PendingIntent.getBroadcast(c, pkg.hashCode(), done, PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
    }
}
