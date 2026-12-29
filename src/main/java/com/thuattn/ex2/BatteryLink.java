package com.thuattn.ex2;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.io.IOException;

/**
 * Đầu xe không có dịch vụ pin "batteryproperties" của Android nên app nào hỏi pin (Google Maps) là sập ngay khi mở.
 * Tiến trình phụ này (root, chạy qua ADB của xe) đăng ký dịch vụ đó và luôn trả lời pin đầy. Mất khi tắt đầu xe, bật xe thì đăng ký lại.
 */
public final class BatteryLink {
    private static final String NAME = "batteryproperties";
    private static final String TYPE = "android.os.IBatteryPropertiesRegistrar";
    /** Theo BatteryManager: 4 = phần trăm, 6 = trạng thái (5 là đầy). */
    private static final int CAPACITY = 4, STATUS = 6;

    private BatteryLink() { }

    /** Chỉ khi xe thiếu dịch vụ và có app cần. Chạy trên luồng nền. */
    static void start(Context c) {
        if (!Apps.installed(c, "com.google.android.apps.maps")) return;
        String apk = c.getPackageCodePath();
        if (!apk.matches("/data/app/[A-Za-z0-9._=/-]+[.]apk")) return;
        try {
            RootShell.run(RootShell.PORT, "service check " + NAME + " | grep -q 'not found' && (CLASSPATH=" + apk
                + " setsid app_process /system/bin --nice-name=hue-pin " + BatteryLink.class.getName() + " </dev/null >/dev/null 2>&1 &); sleep 0.3");
        } catch (IOException e) {
            Log.w("HueEx2", "Không bật được dịch vụ pin", e);
        }
    }

    static long value(int id) { return id == CAPACITY ? 100 : id == STATUS ? 5 : 0; }

    // ---- Từ đây chạy trong tiến trình phụ (root) ----

    public static void main(String[] args) throws Exception {
        java.lang.reflect.Field f = Class.forName(TYPE + "$Stub").getDeclaredField("TRANSACTION_getProperty");
        f.setAccessible(true);
        final int ask = f.getInt(null);
        Class<?> manager = Class.forName("android.os.ServiceManager");
        if (manager.getMethod("checkService", String.class).invoke(null, NAME) != null) return;
        manager.getMethod("addService", String.class, IBinder.class).invoke(null, NAME, new Binder() {
            @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
                if (code != ask) return super.onTransact(code, in, out, flags);
                in.enforceInterface(TYPE);
                int id = in.readInt();
                out.writeNoException();
                out.writeInt(0);
                out.writeInt(1);
                out.writeLong(value(id));
                return true;
            }
        });
        Looper.prepare();
        Looper.loop();
    }
}
