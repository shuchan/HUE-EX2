package com.thuattn.ex2;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * Chế độ xưởng: trước khi đưa xe đi bảo dưỡng, ẩn biểu tượng app, dừng mọi việc chạy nền và lớp nổi,
 * trả EQ gốc cho xe. Cài đặt của app giữ nguyên để bật lại như cũ.
 * Thoát: chạm nhanh 5 lần vào ô vô hình ở góc dưới bên trái (ngay trên thanh gốc của xe),
 * hoặc từ máy tính: adb shell am start -n com.thuattn.ex2/.MainActivity
 */
public final class Workshop extends Service {
    private static final String FILE = "xuong";
    private static final String LAUNCHER = "com.thuattn.ex2.Launcher";
    private static final int OVERLAY = 2038;
    static final int TAPS = 5;
    static final long TAP_WINDOW_MS = 3000;

    static boolean on(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("on", false); }

    private static void on(Context c, boolean v) {
        // commit: BackgroundService.sync ngay sau đó phải đọc được giá trị mới.
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("on", v).commit();
    }

    static void enter(Context c) {
        on(c, true);
        Recorder.get(c).stopSoon("Chế độ xưởng");
        icon(c, false);
        // Dịch vụ nền tự dừng khi thấy cờ, và trả EQ gốc trong onDestroy.
        BackgroundService.sync(c, new Memory(c));
        start(c);
    }

    static void exit(Context c) {
        if (!on(c)) return;
        on(c, false);
        icon(c, true);
        c.stopService(new Intent(c, Workshop.class));
        BackgroundService.sync(c, new Memory(c));
    }

    static void start(Context c) {
        try {
            Context.class.getMethod("startForegroundService", Intent.class).invoke(c, new Intent(c, Workshop.class));
        } catch (Throwable t) {
            Log.w("HueEx2", "Không chạy được ô thoát chế độ xưởng", t);
        }
    }

    private static void icon(Context c, boolean show) {
        try {
            c.getPackageManager().setComponentEnabledSetting(new ComponentName(c.getPackageName(), LAUNCHER),
                show ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP);
        } catch (RuntimeException e) {
            Log.w("HueEx2", "Không đổi được biểu tượng app", e);
        }
    }

    /** true khi đủ TAPS lần chạm trong TAP_WINDOW_MS. times giữ thời điểm các lần chạm gần nhất. */
    static boolean tapped(long[] times, long now) {
        System.arraycopy(times, 1, times, 0, times.length - 1);
        times[times.length - 1] = now;
        return times[0] > 0 && now - times[0] <= TAP_WINDOW_MS;
    }

    private View zone;

    @Override public void onCreate() {
        super.onCreate();
        startForeground(2, notification());
        final long[] times = new long[TAPS];
        View v = new View(this);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View x, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN && tapped(times, SystemClock.uptimeMillis())) {
                    exit(Workshop.this);
                    startActivity(new Intent(Workshop.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
                return true;
            }
        });
        int size = Ui.dp(this, 110);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size, OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSPARENT);
        p.gravity = Gravity.BOTTOM | Gravity.START;
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, p);
            zone = v;
        } catch (RuntimeException e) {
            Log.w("HueEx2", "Không hiện được ô thoát chế độ xưởng", e);
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (!on(this)) stopSelf();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (zone != null) {
            try {
                ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(zone);
            } catch (RuntimeException ignored) { }
            zone = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private Notification notification() {
        Notification.Builder b = new Notification.Builder(this);
        try {
            Class<?> ch = Class.forName("android.app.NotificationChannel");
            Object channel = ch.getConstructor(String.class, CharSequence.class, int.class).newInstance("nho", "Chạy nền", 1);
            NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(getSystemService(NOTIFICATION_SERVICE), channel);
            b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, "nho");
        } catch (Throwable t) {
            Log.w("HueEx2", "Không tạo được kênh thông báo", t);
        }
        return b.setSmallIcon(android.R.drawable.ic_menu_save).setContentTitle(Lang.t("Chế độ xưởng")).build();
    }
}
