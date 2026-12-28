package com.thuattn.ex2;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Environment;
import android.os.UserHandle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Phần app khác mà HUE-EX2 cần nhưng đầu xe mới cài lại không có. Tìm bộ cài trong USB hoặc Download rồi cài. Chạy trên luồng nền. */
final class Kit {
    private static final String VOICE = "com.google.android.googlequicksearchbox", SPEECH = "com.google.android.tts";

    /** Một app: file chính và các file split_*.apk cùng thư mục. */
    static final class Pack {
        final String name;
        final List<File> files;

        Pack(String name, List<File> files) {
            this.name = name;
            this.files = files;
        }
    }

    private Kit() { }

    private static int version(Context c, String pkg) {
        try {
            return c.getPackageManager().getPackageInfo(pkg, 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        }
    }

    /** Mỗi dòng là một phần còn thiếu và tính năng cần nó; rỗng là đủ. adb: kiểm tra cả ADB, chỉ dùng trên luồng nền. */
    static List<String> missing(Context c, boolean adb) {
        List<String> out = new ArrayList<String>();
        if (version(c, VOICE) < 0) out.add("App Google: ra lệnh bằng giọng nói");
        if (version(c, SPEECH) < 0) out.add("Giọng đọc Google: đọc trả lời");
        if (adb && !root()) out.add("ADB của xe: CarPlay không dây, camera từng bên, ghi hình");
        return out;
    }

    private static boolean root() {
        try {
            return RootShell.run(RootShell.PORT, "id").contains("uid=0");
        } catch (IOException e) {
            return false;
        }
    }

    /** Các app có bộ cài mà xe chưa có hoặc đang cũ hơn. */
    static List<Pack> found(Context c) {
        List<Pack> out = new ArrayList<Pack>();
        List<String> seen = new ArrayList<String>();
        PackageManager pm = c.getPackageManager();
        for (List<File> files : group(Find.deep(Environment.getExternalStorageDirectory(), ".apk"))) {
            String base = files.get(0).getPath();
            PackageInfo i = pm.getPackageArchiveInfo(base, 0);
            if (i == null || i.packageName.equals(c.getPackageName()) || version(c, i.packageName) >= i.versionCode || seen.contains(i.packageName)) continue;
            seen.add(i.packageName);
            i.applicationInfo.sourceDir = base;
            i.applicationInfo.publicSourceDir = base;
            out.add(new Pack(String.valueOf(i.applicationInfo.loadLabel(pm)), files));
        }
        return out;
    }

    /** File split_*.apk đi cùng base.apk trong thư mục của nó; split không có base thì bỏ. */
    static List<List<File>> group(List<File> apks) {
        List<List<File>> out = new ArrayList<List<File>>();
        for (File f : apks) {
            if (f.getName().startsWith("split_")) continue;
            List<File> one = new ArrayList<File>();
            one.add(f);
            if (f.getName().equals("base.apk")) for (File s : apks) {
                if (s.getName().startsWith("split_") && s.getParentFile().equals(f.getParentFile())) one.add(s);
            }
            out.add(one);
        }
        return out;
    }

    static String install(Context c, List<Pack> packs) {
        StringBuilder bad = new StringBuilder();
        for (Pack p : packs) {
            try {
                Updater.installFiles(c, p.files);
            } catch (IOException | RuntimeException e) {
                bad.append(' ').append(p.name).append(": ").append(e.getMessage()).append('.');
            }
        }
        return bad.length() == 0 ? "Đã gửi " + packs.size() + " app cho hệ thống cài" : "Không cài được:" + bad;
    }

    /** App Google vừa cài chưa có quyền micro nên chưa nghe được. */
    static void allowMic(Context c) {
        PackageManager pm = c.getPackageManager();
        if (version(c, VOICE) < 0 || pm.checkPermission(Manifest.permission.RECORD_AUDIO, VOICE) == PackageManager.PERMISSION_GRANTED) return;
        try {
            PackageManager.class.getMethod("grantRuntimePermission", String.class, String.class, UserHandle.class)
                .invoke(pm, VOICE, Manifest.permission.RECORD_AUDIO, android.os.Process.myUserHandle());
        } catch (Exception e) {
            Log.w("HueEx2", "Không cấp được micro cho app Google", e);
        }
    }
}
