package com.thuattn.ex2;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.SurfaceHolder;
import java.io.File;
import java.io.IOException;

/** Hình nền động: phát lại mãi một video không tiếng, chỉ khi hình nền đang được nhìn thấy. */
public final class MovingWallpaper extends WallpaperService {
    static final String[] ENDS = {".mp4", ".mov", ".webm"};
    private static final long MAX_BYTES = 200L * 1024 * 1024;
    /** Hình nền có sẵn của xe cũng là một dịch vụ như thế này. */
    private static final ComponentName FACTORY = new ComponentName("com.flyme.auto.wallpaperlauncher", "com.flyme.auto.wallpaper.WallpaperLauncher");
    private static volatile Movie current;

    private static File own(Context c) { return new File(c.getFilesDir(), "hinh-nen-dong"); }

    /** Chép vào trong app để rút USB vẫn còn. Chạy trên luồng nền, trả về câu trả lời. */
    static String choose(Context c, File f) {
        if (f.length() > MAX_BYTES) return "File quá lớn, chọn video dưới 200 MB";
        File fresh = new File(c.getFilesDir(), "hinh-nen-dong.moi");
        try {
            Film.check(f);
            Files.copy(f, fresh);
        } catch (IOException e) {
            Log.w("HueEx2", "Không dùng được " + f.getName(), e);
            fresh.delete();
            return "Đầu xe không phát được video này";
        }
        if (!fresh.renameTo(own(c))) return "Không lưu được file";
        String told = use(c, new ComponentName(c, MovingWallpaper.class));
        // Đang dùng sẵn hình nền động thì hệ thống không dựng lại, phải tự đổi video.
        Movie m = current;
        if (m != null) m.again();
        return told;
    }

    static String factory(Context c) {
        try {
            c.getPackageManager().getServiceInfo(FACTORY, 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "Không thấy hình nền gốc của xe";
        }
        return use(c, FACTORY);
    }

    private static String use(Context c, ComponentName n) {
        WallpaperManager w = WallpaperManager.getInstance(c);
        try {
            // Hàm ẩn, cần quyền SET_WALLPAPER_COMPONENT.
            WallpaperManager.class.getMethod("setWallpaperComponent", ComponentName.class).invoke(w, n);
        } catch (Exception e) {
            Log.w("HueEx2", "Không đổi được hình nền", e);
            return "Xe không cho đổi hình nền";
        }
        WallpaperInfo now = w.getWallpaperInfo();
        return now != null && n.equals(now.getComponent()) ? "Đã đổi hình nền" : "Xe không nhận hình nền này";
    }

    @Override public Engine onCreateEngine() { return new Movie(); }

    private final class Movie extends Engine {
        private final Handler ui = new Handler();
        private Film film;
        private int fails;

        @Override public void onCreate(SurfaceHolder h) {
            super.onCreate(h);
            if (!isPreview()) current = this;
        }

        @Override public void onSurfaceCreated(SurfaceHolder h) { play(); }
        @Override public void onSurfaceDestroyed(SurfaceHolder h) { stop(); }

        /** Bị che thì nhả bộ giải mã, để dành cho app xem video và việc ghi hình. */
        @Override public void onVisibilityChanged(boolean on) {
            fails = 0;
            if (on) play();
            else stop();
        }

        @Override public void onDestroy() {
            stop();
            if (current == this) current = null;
            super.onDestroy();
        }

        void again() {
            ui.post(new Runnable() {
                @Override public void run() {
                    stop();
                    fails = 0;
                    play();
                }
            });
        }

        private final Runnable start = new Runnable() {
            @Override public void run() { play(); }
        };

        private void stop() {
            ui.removeCallbacks(start);
            if (film != null) film.close();
            film = null;
        }

        private void play() {
            if (film != null || !isVisible() || !getSurfaceHolder().getSurface().isValid()) return;
            final Film[] mine = new Film[1];
            film = mine[0] = new Film(own(MovingWallpaper.this), getSurfaceHolder().getSurface(), new Film.Failed() {
                @Override public void run() {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (film != mine[0]) return;
                            stop();
                            // Lần trước có thể chưa nhả xong khung hình: thử lại vài lần rồi thôi.
                            if (fails++ < 5) ui.postDelayed(start, 1000);
                        }
                    });
                }
            }, true);
        }
    }
}
