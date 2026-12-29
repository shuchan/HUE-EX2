package com.thuattn.ex2;

import android.app.ActivityManager;
import android.content.Context;
import android.util.Log;

/**
 * Tải của đầu xe. App không được đọc /proc/stat (SELinux), nên hỏi dịch vụ hardware_properties của Android (quyền DEVICE_POWER).
 * Chạy trên một luồng nền.
 */
final class Load {
    private static long active, total;

    private Load() { }

    /** Phần trăm CPU bận từ lần hỏi trước tới giờ, tính chung mọi nhân. */
    static String cpu(Context c) {
        try {
            Object m = c.getSystemService("hardware_properties");
            long a = 0, t = 0;
            for (Object core : (Object[]) m.getClass().getMethod("getCpuUsages").invoke(m)) {
                // Nhân đang tắt.
                if (core == null) continue;
                a += (Long) core.getClass().getMethod("getActive").invoke(core);
                t += (Long) core.getClass().getMethod("getTotal").invoke(core);
            }
            String s = percent(a - active, t - total);
            active = a;
            total = t;
            return s;
        } catch (Exception e) {
            Log.w("HueEx2", "Không đọc được tải CPU", e);
            return Snapshot.NONE;
        }
    }

    static String heat(Context c) {
        try {
            Object m = c.getSystemService("hardware_properties");
            // 0, 0 = CPU, nhiệt độ hiện tại.
            float[] v = (float[]) m.getClass().getMethod("getDeviceTemperatures", int.class, int.class).invoke(m, 0, 0);
            return v.length == 0 || v[0] <= 0 ? Snapshot.NONE : Math.round(v[0]) + "°";
        } catch (Exception e) {
            Log.w("HueEx2", "Không đọc được nhiệt độ CPU", e);
            return Snapshot.NONE;
        }
    }

    static String ram(Context c) {
        ActivityManager.MemoryInfo i = new ActivityManager.MemoryInfo();
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(i);
        return percent(i.totalMem - i.availMem, i.totalMem);
    }

    static String percent(long part, long all) {
        return all <= 0 || part < 0 ? Snapshot.NONE : Math.min(100, Math.round(part * 100.0 / all)) + "%";
    }
}
