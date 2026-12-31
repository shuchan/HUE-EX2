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

    /** Bản chỉ dành cho xe hơi (bắt buộc android.hardware.type.automotive). */
    static boolean forCar(Context c, String pkg) {
        try {
            android.content.pm.FeatureInfo[] all = c.getPackageManager().getPackageInfo(pkg, PackageManager.GET_CONFIGURATIONS).reqFeatures;
            if (all != null) for (android.content.pm.FeatureInfo f : all) {
                if ("android.hardware.type.automotive".equals(f.name) && (f.flags & android.content.pm.FeatureInfo.FLAG_REQUIRED) != 0) return true;
            }
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        return false;
    }

    static final String REMOVED = "go-app";

    private Apps() { }

    /** Gói phủ (thư mục giu-app) thêm app nhạc và dẫn đường vào danh sách không đóng có sẵn của launcher. Cần cùng chữ ký với launcher. */
    static final String KEEP = "com.thuattn.ex2.giuapp";
    private static final String LAUNCHER = "com.flyme.auto.launcher";

    private static Object overlays() throws Exception {
        android.os.IBinder b = (android.os.IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "overlay");
        return Class.forName("android.content.om.IOverlayManager$Stub").getMethod("asInterface", android.os.IBinder.class).invoke(null, b);
    }

    /** Tăng cùng versionCode trong giu-app/AndroidManifest.xml mỗi khi thêm app vào danh sách. */
    private static final int KEEP_VERSION = 2;

    private static int version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(KEEP, 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /** Xe đang dùng danh sách cũ thì thay bằng danh sách mới. */
    static void renewKeep(final Context c) {
        if (version(c) == 0 || version(c) >= KEEP_VERSION) return;
        new Thread("giu-app") {
            @Override public void run() { if (keptAlive()) keepAlive(c, true); }
        }.start();
    }

    static boolean keptAlive() {
        try {
            Object o = overlays();
            Object info = Class.forName("android.content.om.IOverlayManager").getMethod("getOverlayInfo", String.class, int.class).invoke(o, KEEP, 0);
            return info != null && (Boolean) info.getClass().getMethod("isEnabled").invoke(info);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Launcher của xe đóng mọi app ngoài danh sách của hãng sau 30 giây ở nền (RecentAppMonitor), nhạc và dẫn đường tắt theo.
     * Khóa persist.launcher.app_monitor_disabled trong launcher là mã chết, không dùng được. Chạy trên luồng nền.
     */
    static String keepAlive(Context c, boolean v) {
        try {
            if (v && version(c) < KEEP_VERSION) {
                java.io.File f = new java.io.File(c.getCacheDir(), "giu-app.apk");
                java.io.InputStream in = c.getResources().openRawResource(c.getResources().getIdentifier("keep_apps", "raw", c.getPackageName()));
                java.io.FileOutputStream out = new java.io.FileOutputStream(f);
                try {
                    byte[] b = new byte[8192];
                    for (int n = in.read(b); n > 0; n = in.read(b)) out.write(b, 0, n);
                } finally {
                    in.close();
                    out.close();
                }
                Updater.installFile(c, f);
                for (int i = 0; i < 40 && version(c) < KEEP_VERSION; i++) Thread.sleep(500);
                // Dịch vụ gói phủ biết tới gói mới trễ hơn trình cài một chút.
                Thread.sleep(1000);
            }
            Class.forName("android.content.om.IOverlayManager").getMethod("setEnabled", String.class, boolean.class, int.class).invoke(overlays(), KEEP, v, 0);
        } catch (Exception e) {
            android.util.Log.w("HueEx2", "Không đổi được danh sách app chạy nền", e);
            return "Xe không cho đổi";
        }
        if (keptAlive() != v) return "Xe không cho đổi";
        // Launcher chỉ đọc danh sách lúc khởi động.
        stop(c, LAUNCHER);
        return v ? "App nhạc và dẫn đường không bị xe đóng nữa" : "Xe lại tự đóng app nền sau 30 giây";
    }

    /** App cài thêm, không tính app gốc của xe và HUE-EX2. */
    static List<ApplicationInfo> added(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ApplicationInfo> out = new ArrayList<ApplicationInfo>();
        for (ApplicationInfo a : pm.getInstalledApplications(0)) {
            // App gốc đã cập nhật vẫn giữ cờ SYSTEM nên không lọt vào đây.
            if ((a.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !a.packageName.equals(c.getPackageName()) && !a.packageName.equals(KEEP)) out.add(a);
        }
        Collections.sort(out, new ApplicationInfo.DisplayNameComparator(pm));
        return out;
    }

    private static void launchable(PackageManager pm, List<String> names, List<String> pkgs) {
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            names.add(r.loadLabel(pm).toString());
            pkgs.add(r.activityInfo.packageName);
        }
    }

    /**
     * "mở 2 app" mở cặp đã chọn, "mở Vietmap và SmartTube" mở đúng hai app đó và nhớ làm cặp đang chọn, "thoát 2 app" thì đóng.
     * false nếu câu nói không phải chuyện hai app. Mất vài giây nên chạy ở luồng riêng, trả lời qua out.
     */
    static boolean pair(final Context c, String heard, final VoiceIntent v, final AskGoogle.Said out) {
        boolean asked = v.type == VoiceIntent.Type.PAIR;
        if (!asked && v.type != VoiceIntent.Type.UNKNOWN && v.type != VoiceIntent.Type.MUSIC) return false;
        List<String> names = new ArrayList<String>();
        final List<String> pkgs = new ArrayList<String>();
        launchable(c.getPackageManager(), names, pkgs);
        final int[] two = asked && v.value == 0 ? null : VoiceMatch.two(heard, names, v.type == VoiceIntent.Type.MUSIC);
        if (!asked && two == null) return false;
        // HUE-EX2 không thu vào nửa màn hình được.
        if (two != null && (pkgs.get(two[0]).equals(c.getPackageName()) || pkgs.get(two[1]).equals(c.getPackageName()))) return false;
        new Thread("hai-app") {
            @Override public void run() {
                Memory m = new Memory(c);
                if (two == null && v.value == 0) {
                    out.answer(SplitWindows.close(c, m));
                    return;
                }
                if (two != null) m.pair(pkgs.get(two[0]), pkgs.get(two[1]));
                String why = SplitWindows.blocked(c, m);
                out.answer(why != null ? why : SplitWindows.open(c, m.left(), m.right(), m.split()));
            }
        }.start();
        return true;
    }

    /** Mở app theo tên nói ra ("mở YouTube"). null nếu câu nói không phải mở app nào trên xe. */
    static String open(Context c, String heard, boolean exact) {
        PackageManager pm = c.getPackageManager();
        List<String> names = new ArrayList<String>(), pkgs = new ArrayList<String>();
        launchable(pm, names, pkgs);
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
        try {
            // Android chỉ cho gỡ không hỏi khi người gỡ cũng là người cài; app cài bằng ADB thì chưa có người cài.
            c.getPackageManager().setInstallerPackageName(pkg, c.getPackageName());
        } catch (RuntimeException e) {
            android.util.Log.w("HueEx2", "Không nhận quyền gỡ " + pkg, e);
        }
        Intent done = new Intent(Updater.DONE).setPackage(c.getPackageName()).putExtra(REMOVED, true);
        c.getPackageManager().getPackageInstaller().uninstall(pkg,
            PendingIntent.getBroadcast(c, pkg.hashCode(), done, PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
    }
}
