package com.thuattn.ex2;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.Locale;

/** Chép các dòng nhật ký hệ thống liên quan tới bộ xử lý camera vào camera.txt. Gọi trên luồng nền. */
final class CameraLog {
    private static final int MAX = 200000;

    private CameraLog() { }

    static boolean about(String line) {
        String s = line.toLowerCase(Locale.ROOT);
        return s.contains("evs") || s.contains("avm") || s.contains("bufferqueue") || s.contains("bdstar") || s.contains("avc: denied") && s.contains("thuattn");
    }

    static void save(Context c, String title) {
        StringBuilder b = new StringBuilder("== ").append(BackgroundService.now()).append(' ').append(title).append('\n');
        Process p = null;
        try {
            p = new ProcessBuilder("logcat", "-d", "-v", "time", "-t", "3000").redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) if (about(line) && b.length() < 60000) b.append(line).append('\n');
        } catch (Exception e) {
            b.append(e).append('\n');
        } finally {
            if (p != null) p.destroy();
        }
        File dir = c.getExternalFilesDir(null);
        if (dir == null) return;
        File f = new File(dir, "camera.txt");
        try {
            FileOutputStream o = new FileOutputStream(f, f.length() < MAX);
            try {
                o.write(b.toString().getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (java.io.IOException e) {
            android.util.Log.w("HueEx2", "Không lưu được nhật ký camera", e);
        }
    }
}
