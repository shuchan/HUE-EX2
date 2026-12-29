package com.thuattn.ex2;

import android.app.Application;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;

/** Ghi lỗi làm app dừng vào loi.txt để máy tính chép về, rồi để Android xử lý như thường. */
public final class App extends Application {
    @Override protected void attachBaseContext(android.content.Context c) { super.attachBaseContext(Dpi.fixed(c)); }

    @Override public void onCreate() {
        super.onCreate();
        Lang.load(this);
        Report.init(this);
        final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    File dir = getExternalFilesDir(null);
                    File f = new File(dir != null ? dir : getFilesDir(), "loi.txt");
                    // Giữ các lỗi trước đó nhưng không để file lớn mãi.
                    FileOutputStream o = new FileOutputStream(f, f.length() < 100000);
                    try {
                        o.write((BackgroundService.now() + " bản " + MainActivity.VERSION + ", luồng " + t.getName() + "\n"
                            + Log.getStackTraceString(e) + "\n").getBytes("UTF-8"));
                    } finally {
                        o.close();
                    }
                } catch (Throwable ignored) {
                    // Không ghi được thì vẫn phải để Android báo lỗi gốc.
                }
                try {
                    Report.crashed(e);
                } catch (Throwable ignored) {
                    // Như trên.
                }
                if (system != null) system.uncaughtException(t, e);
            }
        });
    }
}
