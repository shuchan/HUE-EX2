package com.thuattn.ex2;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.ConnectivityManager;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ResultReceiver;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * App CarPlay gốc có sẵn phần không dây nhưng hãng chỉ bật cờ có dây.
 * Cờ chỉ nằm trong bộ nhớ của app đó, nên phải bật lại mỗi lần xe khởi động; khởi động lại là trở về như gốc.
 * Mọi hàm chạy trên luồng nền.
 */
final class WirelessCarPlay {
    static final String NO_PHONE = "Hotspot đã bật nhưng chưa thấy iPhone nối Bluetooth với xe. Nối Bluetooth rồi bấm lại";
    static final String TRYING = "Đang nối CarPlay không dây. Nếu iPhone hỏi thì bấm đồng ý";
    static final String READY = "CarPlay đang chạy rồi";
    static final String OFF = "Đã tắt CarPlay không dây và Hotspot, đã bật Wi-Fi";

    private static final String SERVICE = "com.njda.carplay.connection.IConnectionManager";
    private static final int FEATURE_CONFIG = 3, UPDATED = 6, WIRELESS = 2;
    private static final String SESSION = "com.njda.carplay.session.ISessionManager";
    private static final int WAKEUP = 40;
    private static final String PLATFORM = "com.njda.carplay.platform.adapter.";
    private static final String INPUT = "com.njda.adapter.common.input.IInputManager";
    private static final int STOP_MEDIA = 8;

    private WirelessCarPlay() { }

    /** Bật cờ rồi nhờ app gốc nối iPhone đang nối Bluetooth. */
    static String connect(Context c) {
        String error = feature(c, true);
        if (error != null) return error;
        // Bật CarPlay không dây là phát Hotspot ngay, không đợi iPhone nối Bluetooth.
        keepUntil = SystemClock.elapsedRealtime() + 90000;
        if (!hotspot(c)) {
            error = openHotspot(c);
            if (error != null) return error;
            // Người dùng tắt đúng lúc Hotspot đang bật lên.
            if (!wanted(c)) return off(c);
            watch(c);
        }
        if (Phone.look(c).connected) return READY;
        bluetoothOn();
        String address = iphone();
        for (int i = 0; i < 20 && address == null && wanted(c); i++) {
            SystemClock.sleep(1000);
            address = iphone();
        }
        if (!wanted(c)) return off(c);
        if (address == null) return NO_PHONE;
        keepUntil = SystemClock.elapsedRealtime() + 90000;
        error = bridge();
        if (error != null) return error;
        // Sau mỗi lần ngắt, app gốc cấm iPhone nối lại tới khi xe thức dậy lần sau; báo thức dậy là gỡ cấm.
        error = call(c, Phone.CARPLAY, PLATFORM + "session.SessionService", SESSION, new int[][]{{WAKEUP}});
        if (error != null) return error;
        ask(c, "connect_carplay", address);
        return TRYING;
    }

    private static boolean wanted(Context c) { return new Memory(c).wireless(); }

    /** Tắt CarPlay không dây thì luôn tắt Hotspot và bật lại Wi-Fi, kể cả khi app gốc báo lỗi. */
    static String off(Context c) {
        String address = iphone();
        if (address != null) ask(c, "disconnect_carplay", address);
        String error = feature(c, false);
        String net = closeHotspot(c);
        if (error == null) error = net;
        bluetoothOn();
        return error == null ? OFF : error;
    }

    /** App gốc tắt Bluetooth của xe khi CarPlay không dây chạy và không tự bật lại. */
    private static void bluetoothOn() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a != null && !a.isEnabled()) a.enable();
    }

    private static void ask(Context c, String what, String address) {
        c.sendBroadcast(new Intent("vehicle.system.broadcast").setPackage(Phone.CARPLAY)
            .putExtra("notification", what).putExtra("device", address));
    }

    /** Không lọc theo dịch vụ iAP: iPhone thật trên xe này không báo mã đó trong danh sách xe lưu. */
    private static String iphone() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled() || a.getBondedDevices() == null) return null;
        for (BluetoothDevice d : a.getBondedDevices()) {
            try {
                if ((Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(d)) return d.getAddress();
            } catch (Exception e) {
                Log.w("HueEx2", "Không xem được điện thoại đang nối", e);
                return null;
            }
        }
        return null;
    }

    /**
     * Dừng nhạc của điện thoại đang chiếu, có dây hay không dây. App nối của hãng bỏ qua phím PAUSE, chỉ nhận phím phát/dừng
     * (có thể bật nhạc đang tắt), nên gửi thẳng lệnh dừng: nhấn rồi thả. Điện thoại không phát thì app gốc tự bỏ qua. null nếu xong.
     */
    static String stopMusic(Context c) {
        return call(c, "com.njda.adapter", "com.njda.adapter.manager.input.InputService", INPUT, new int[][]{{STOP_MEDIA, 1}, {STOP_MEDIA, 0}});
    }

    /** null nếu xong. */
    private static String feature(Context c, boolean on) {
        return call(c, Phone.CARPLAY, PLATFORM + "connection.ConnectionService", SERVICE, new int[][]{{FEATURE_CONFIG, WIRELESS, on ? 1 : 0}, {UPDATED}});
    }

    /** Mỗi lệnh gồm mã rồi tới các tham số. null nếu xong. */
    private static String call(Context c, String pkg, String service, String token, int[][] orders) {
        final CountDownLatch ready = new CountDownLatch(1);
        final IBinder[] got = new IBinder[1];
        ServiceConnection link = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, IBinder b) {
                got[0] = b;
                ready.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName n) { }
        };
        Intent i = new Intent().setClassName(pkg, service);
        try {
            if (!c.bindService(i, link, Context.BIND_AUTO_CREATE)) return "Không thấy app CarPlay gốc của xe";
            if (!ready.await(5, TimeUnit.SECONDS)) return "App CarPlay gốc không trả lời";
            for (int[] o : orders) send(got[0], token, o);
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Bị ngắt giữa chừng";
        } catch (Exception e) {
            return "App CarPlay gốc không nhận lệnh: " + e;
        } finally {
            c.unbindService(link);
        }
    }

    private static void send(IBinder b, String token, int[] order) throws RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(token);
            for (int i = 1; i < order.length; i++) in.writeInt(order[i]);
            if (!b.transact(order[0], in, out, 0)) throw new RemoteException("mã " + order[0]);
            out.readException();
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    /** Đang phát Hotspot thì không tự bật Wi-Fi: xe chạy được cả hai, nhưng dò mạng có thể làm CarPlay giật. */
    static boolean hotspot(Context c) { return state(c) == 13; }

    private static WifiManager wifi(Context c) { return (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE); }

    private static int state(Context c) {
        try {
            return (Integer) WifiManager.class.getMethod("getWifiApState").invoke(wifi(c));
        } catch (Exception e) {
            return -1;
        }
    }

    /** App gốc có lệnh bật Hotspot nhưng lệnh đó lỗi trên xe này, nên tự bật. null nếu xong. */
    private static String openHotspot(Context c) {
        try {
            // App gốc luôn báo cho iPhone băng 5 GHz kênh 149, nên phải phát đúng kênh đó.
            WifiConfiguration w = (WifiConfiguration) WifiManager.class.getMethod("getWifiApConfiguration").invoke(wifi(c));
            WifiConfiguration.class.getField("apBand").setInt(w, 1);
            WifiConfiguration.class.getField("apChannel").setInt(w, 149);
            WifiManager.class.getMethod("setWifiApConfiguration", WifiConfiguration.class).invoke(wifi(c), w);
            IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, Context.CONNECTIVITY_SERVICE);
            Object net = Class.forName("android.net.IConnectivityManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Class.forName("android.net.IConnectivityManager").getMethod("startTethering", int.class, ResultReceiver.class, boolean.class, String.class)
                .invoke(net, 0, new ResultReceiver(null), false, c.getPackageName());
            for (int i = 0; i < 30; i++) {
                if (hotspot(c)) return null;
                Thread.sleep(500);
            }
            int last = state(c);
            closeHotspot(c);
            return "Xe không phát được Hotspot (trạng thái " + last + ")";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Bị ngắt giữa chừng";
        } catch (Exception e) {
            Log.w("HueEx2", "Không bật được Hotspot", e);
            return "Xe không cho bật Hotspot";
        }
    }

    /**
     * Phần CarPlay gốc chỉ tìm địa chỉ IPv6 ở wlan0, còn Hotspot của xe nằm ở ap0 nên iPhone không bao giờ nhận được địa chỉ.
     * Cho wlan0 mang địa chỉ của ap0 và mở đường trả lời qua ap0. Tắt Hotspot là cả hai tự mất.
     * CarPlay lấy địa chỉ gắn lâu nhất, nên khi xe cũng đang nối Wi-Fi thì phải gỡ địa chỉ riêng của wlan0 rồi gắn lại sau.
     */
    private static final String BRIDGE = "sleep 2; i=0; while [ $i -lt 20 ]; do "
        + "A=$(ip -6 addr show dev ap0 scope link | grep -oE 'fe80[0-9a-f:]+' | head -1); [ -n \"$A\" ] && break; sleep 0.5; i=$((i+1)); done; "
        + "[ -n \"$A\" ] && { O=$(ip -6 addr show dev wlan0 scope link | grep -oE 'fe80[0-9a-f:]+' | grep -vx \"$A\" | head -1); [ -n \"$O\" ] && ip -6 addr del $O/64 dev wlan0; "
        + "ip -6 addr replace $A/64 dev wlan0 nodad; R=$?; [ -n \"$O\" ] && ip -6 addr add $O/64 dev wlan0 nodad; [ $R = 0 ]; } && ip -6 route replace default dev ap0 table local_network metric 512 && echo HUE-OK";

    /** null nếu xong. */
    private static String bridge() {
        try {
            String said = RootShell.run(RootShell.PORT, BRIDGE);
            if (said.contains("HUE-OK")) return null;
            Log.w("HueEx2", "Không nối được mạng Hotspot cho CarPlay: " + said);
            return "Xe không nhận cấu hình mạng cho CarPlay không dây";
        } catch (IOException e) {
            Log.w("HueEx2", "Không gọi được ADB của xe", e);
            return "CarPlay không dây cần bật ADB của xe (cổng 5555)";
        }
    }

    /** Mỗi lần thử nối lại gia hạn, để Hotspot không tắt bật liên tục giữa các lần thử. */
    private static volatile long keepUntil;

    /** Không có điện thoại nào vào Hotspot trong 90 giây sau lần thử cuối thì trả xe về Wi-Fi cũ. */
    private static void watch(final Context c) {
        new Thread("carplay-hotspot") {
            @Override public void run() {
                for (long left; (left = keepUntil - SystemClock.elapsedRealtime()) > 0; ) SystemClock.sleep(left);
                if (!hotspot(c) || joined() || Phone.look(c).connected) return;
                Log.w("HueEx2", "Không có điện thoại vào Hotspot, tắt Hotspot: " + closeHotspot(c));
            }
        }.start();
    }

    /** iPhone đang giữ kết nối tới cổng CarPlay của xe. */
    static boolean running() {
        try {
            BufferedReader r = new BufferedReader(new FileReader("/proc/net/tcp6"));
            try {
                String line;
                while ((line = r.readLine()) != null) if (live(line)) return true;
            } finally {
                r.close();
            }
        } catch (IOException e) {
            Log.w("HueEx2", "Không đọc được danh sách kết nối", e);
        }
        return false;
    }

    /** Dòng của /proc/net/tcp6: số thứ tự, địa chỉ xe:cổng, địa chỉ kia:cổng, trạng thái; 1B58 là cổng 7000, 01 là đang nối. */
    static boolean live(String line) {
        String[] f = line.trim().split(" +");
        return f.length > 3 && f[1].endsWith(":1B58") && f[3].equals("01");
    }

    private static boolean joined() {
        try {
            BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"));
            try {
                String line;
                while ((line = r.readLine()) != null) if (line.trim().endsWith("ap0") && line.contains("0x2")) return true;
            } finally {
                r.close();
            }
            return false;
        } catch (IOException e) {
            // Không biết thì giữ Hotspot, tránh cắt CarPlay đang chạy.
            return true;
        }
    }

    @SuppressWarnings("deprecation")
    private static String closeHotspot(Context c) {
        try {
            // 11 là đã tắt; đang bật dở (12) cũng phải tắt.
            if (state(c) != 11) ConnectivityManager.class.getMethod("stopTethering", int.class).invoke(c.getSystemService(Context.CONNECTIVITY_SERVICE), 0);
            for (int i = 0; i < 10 && state(c) != 11; i++) SystemClock.sleep(500);
            wifi(c).setWifiEnabled(true);
            return null;
        } catch (Exception e) {
            return "Chưa tắt được Hotspot, hãy tắt trong cài đặt Wi-Fi của xe";
        }
    }
}
