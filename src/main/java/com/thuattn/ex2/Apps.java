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
    static boolean installed(android.content.Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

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

    /** Mở app theo tên nói ra ("mở YouTube"). null nếu câu nói không phải mở app nào trên xe. */
    static String open(Context c, String heard, boolean exact) {
        PackageManager pm = c.getPackageManager();
        List<String> names = new ArrayList<String>(), pkgs = new ArrayList<String>();
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            names.add(r.loadLabel(pm).toString());
            pkgs.add(r.activityInfo.packageName);
        }
        int i = VoiceMatch.app(heard, names, exact);
        if (i < 0) return null;
        // Vào số R không được đưa app nào đè lên camera lùi.
        if (BackgroundService.reversing) return "Chưa mở được, xe đang lùi";
        Intent go = pm.getLaunchIntentForPackage(pkgs.get(i));
        if (go == null) return null;
        c.startActivity(go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return "Đang mở " + names.get(i);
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
