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
    static final String NO_PHONE = "Hotspot đã bật, đang chờ iPhone. Thấy iPhone vào Hotspot là xe tự nối Bluetooth với máy đó";
    static final String TRYING = "Đang nối CarPlay không dây. Nếu iPhone hỏi thì bấm đồng ý";
    static final String FAILED = "Đã khởi động lại CarPlay nhưng điện thoại chưa nối. Đang dùng cáp thì rút ra cắm lại";
    static final String READY = "CarPlay đang chạy rồi";
    static final String OFF = "Đã tắt CarPlay không dây và Hotspot, đã bật Wi-Fi";
    static final String STOPPED = "Đã thôi nối CarPlay không dây";
    static final String BUSY = "Đang mở CarPlay, chờ một chút";
    static final String NO_LINK = "Chưa có điện thoại nào nối CarPlay. Hãy cắm cáp, hoặc bật CarPlay không dây";

    private static final String SERVICE = "com.njda.carplay.connection.IConnectionManager";
    private static final int FEATURE_CONFIG = 3, UPDATED = 6, WIRELESS = 2;
    private static final String SESSION = "com.njda.carplay.session.ISessionManager";
    private static final int WAKEUP = 40, LOCAL_VOICE = 9, VOICE_KEY = 25;
    private static final String PLATFORM = "com.njda.carplay.platform.adapter.";
    private static final String INPUT = "com.njda.adapter.common.input.IInputManager";
    private static final int STOP_MEDIA = 8;
    /** Vai của xe khi nối điện thoại. */
    private static final int HEADSET_CLIENT = 16;

    private WirelessCarPlay() { }

    /** Tăng mỗi khi người dùng chọn lại cách nối: việc đang chạy dở thấy số đổi thì dừng, không giành lại Wi-Fi. */
    private static final java.util.concurrent.atomic.AtomicInteger orders = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicBoolean opening = new java.util.concurrent.atomic.AtomicBoolean();
    /** Hotspot này do app bật. */
    private static volatile boolean ours;
    /** Người dùng đã tự vào Wi-Fi: thôi tự nối tới lần bật xe sau hoặc tới khi họ bấm CarPlay. */
    private static volatile boolean yielded;
    /** Máy đang nhờ app gốc nối: app gốc khóa 60 giây, từ chối mọi máy khác. */
    private static volatile String asked = "";
    private static volatile long askedAt;
    /** Máy vừa được gọi mà không trả lời: lần sau gọi máy khác trước. */
    private static volatile String missed = "";
    /** Lúc CarPlay không dây nối xong lần gần nhất. */
    private static volatile long readyAt;
    /** Lần nối đầu sau khi bật xe thì dừng app gốc trước, để nó quên máy cũ. */
    private static volatile boolean renew;

    /** Dừng mọi lần nối đang chạy; trả về số của lần chọn mới. */
    static int cancel() {
        yielded = false;
        // Bật xe lại thì Hotspot cũ đã tắt sẵn, không phải do người dùng.
        ours = false;
        return orders.incrementAndGet();
    }

    /** Xe vừa bật: app gốc còn nhớ iPhone từng gắn lần trước, tự đòi nối máy đó qua cáp rồi 15 giây sau hiện "Kết nối thất bại". */
    static void woke() {
        cancel();
        asked = missed = "";
        renew = true;
    }

    static boolean current(int order) { return orders.get() == order; }

    static boolean yielded() { return yielded; }

    /** Hotspot của app bị nơi khác tắt và Wi-Fi đang bật: người dùng vừa chọn Wi-Fi ở cài đặt gốc của xe. */
    static void look(Context c) {
        if (!ours || state(c) != 11 || !wifi(c).isWifiEnabled()) return;
        ours = false;
        yielded = true;
        orders.incrementAndGet();
        // App gốc tắt Bluetooth lúc CarPlay chạy và không tự bật lại.
        bluetoothOn();
        Log.w("HueEx2", "Wi-Fi được bật ở nơi khác, thôi nối CarPlay không dây");
    }

    private static boolean stale(Context c, int order) {
        look(c);
        return !current(order) || !wanted(c);
    }

    /** Lần nối đã cũ: người dùng tắt hẳn thì dọn Hotspot, chỉ đổi ý thì để lần chọn mới tự lo. */
    private static String leave(Context c) { return wanted(c) || yielded ? STOPPED : off(c); }

    /**
     * Bật Bluetooth rồi gọi lần lượt các điện thoại đã ghép, máy nối CarPlay lần cuối trước. Có máy vào Hotspot thì chỉ gọi đúng máy mang tên đó.
     * Trả về địa chỉ máy đã nối, null nếu không thấy.
     */
    private static String dial(Context c, int order, int seconds, String here) {
        bluetoothOn();
        Memory m = new Memory(c);
        String address, favorite = prefer(m.favorite(), here, m.phone(), missed), guest = null;
        for (int i = 0; i < seconds && !stale(c, order); i++) {
            if (guest == null && i % 3 == 0 && (guest = guest()) != null) {
                Log.i("HueEx2", "Nhận ra iPhone vừa vào Hotspot, nối Bluetooth với máy đó");
                // Vừa biết tên: gọi ngay và cho đủ giờ, dù trước đó đang gọi máy khác.
                i = 0;
                seconds = 30;
                ring(c, 0, guest);
            }
            boolean early = i < seconds / 2;
            address = iphone(c, guest != null ? guest : early ? favorite : "");
            if (address != null && !(early && guest == null && address.equals(missed))) return address;
            // Mỗi lần gọi một máy mất khoảng 5 giây; giây đầu chờ Bluetooth bật xong.
            if (i % 6 == (guest == null ? 1 : 5)) ring(c, i / 6, guest);
            SystemClock.sleep(1000);
        }
        return null;
    }

    /** Địa chỉ Bluetooth của máy đang vào Hotspot, tìm theo tên máy; null nếu chưa có máy nào hoặc không nhận ra. */
    private static String guest() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled() || a.getBondedDevices() == null || !joined()) return null;
        java.util.Map<String, String> phones = new java.util.HashMap<String, String>();
        for (BluetoothDevice d : a.getBondedDevices()) if (phone(d) && d.getName() != null) phones.put(d.getAddress(), d.getName());
        try {
            return named(phones, RootShell.run(RootShell.PORT, "cat /data/misc/dhcp/dnsmasq.leases"));
        } catch (IOException e) {
            Log.w("HueEx2", "Không xem được máy nào vào Hotspot", e);
            return null;
        }
    }

    /**
     * Mỗi dòng của leases: giờ hết hạn, địa chỉ mạng, IP, tên máy, mã. iPhone đổi "iPhone của Thuật" thành "iPhone-cua-Thuat" nên chỉ so chữ và số không dấu.
     * Nhiều máy cùng khớp thì lấy máy vào sau cùng; hai máy ghép trùng tên thì không đoán.
     */
    static String named(java.util.Map<String, String> phones, String leases) {
        String best = null;
        long latest = -1;
        for (String line : leases.split("\n")) {
            String[] f = line.trim().split(" +");
            if (f.length < 4 || !f[0].matches("[0-9]{1,18}")) continue;
            String name = letters(f[3]), found = null;
            int n = 0;
            for (java.util.Map.Entry<String, String> e : phones.entrySet()) {
                if (name.length() == 0 || !name.equals(letters(e.getValue()))) continue;
                found = e.getKey();
                n++;
            }
            if (n != 1 || Long.parseLong(f[0]) < latest) continue;
            latest = Long.parseLong(f[0]);
            best = found;
        }
        return best;
    }

    private static String letters(String s) { return VoiceIntent.plain(s).replace(" ", ""); }

    private static int turn;

    /** guest khác null thì chỉ gọi máy đó và ngắt máy khác đang chiếm chỗ. */
    private static void ring(Context c, int n, final String guest) {
        final BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled() || a.getBondedDevices() == null) return;
        java.util.List<String> phones = new java.util.ArrayList<String>();
        for (BluetoothDevice d : a.getBondedDevices()) if (phone(d)) phones.add(d.getAddress());
        if (phones.size() > 1) phones.remove(missed);
        Memory m = new Memory(c);
        String next = guest != null ? guest : next(phones, m.favorite(), m.phone(), n == 0 ? 0 : ++turn);
        if (next == null) return;
        final BluetoothDevice to = a.getRemoteDevice(next);
        a.getProfileProxy(c.getApplicationContext(), new android.bluetooth.BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, android.bluetooth.BluetoothProfile p) {
                try {
                    if (guest != null) for (BluetoothDevice d : p.getConnectedDevices()) {
                        if (!d.equals(to)) p.getClass().getMethod("disconnect", BluetoothDevice.class).invoke(p, d);
                    }
                    p.getClass().getMethod("connect", BluetoothDevice.class).invoke(p, to);
                } catch (Exception e) {
                    Log.w("HueEx2", "Không gọi được điện thoại qua Bluetooth", e);
                }
                a.closeProfileProxy(profile, p);
            }
            @Override public void onServiceDisconnected(int profile) { }
        }, HEADSET_CLIENT);
    }

    private static boolean phone(BluetoothDevice d) {
        android.bluetooth.BluetoothClass k = d.getBluetoothClass();
        return k == null || k.getMajorDeviceClass() == android.bluetooth.BluetoothClass.Device.Major.PHONE;
    }

    /** Điện thoại đã nối trước đây và đang ghép Bluetooth: địa chỉ, tên. Bluetooth đang tắt thì chỉ có phần đã nhớ. */
    static java.util.LinkedHashMap<String, String> phones(Context c) {
        java.util.LinkedHashMap<String, String> all = new Memory(c).phones();
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled() || a.getBondedDevices() == null) return all;
        for (BluetoothDevice d : a.getBondedDevices()) if (phone(d)) all.put(d.getAddress(), d.getName() == null ? d.getAddress() : d.getName());
        return all;
    }

    private static void remember(Context c, String address) {
        Memory m = new Memory(c);
        m.phone(address);
        String name = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address).getName();
        if (name != null) m.phoneName(name);
        java.util.LinkedHashMap<String, String> all = m.phones();
        // CarPlay chạy là Bluetooth tắt, có thể không đọc được tên: giữ tên cũ.
        if (name != null || !all.containsKey(address)) all.put(address, name == null ? address : name);
        m.phones(all);
    }

    /** Có máy ưu tiên thì cứ hai lần gọi có một lần gọi máy đó. */
    static String next(java.util.List<String> phones, String favorite, String last, int n) {
        boolean has = phones.contains(favorite);
        return has && n % 2 == 0 ? favorite : next(phones, last, has ? n / 2 : n);
    }

    /** n = 0 là máy nối lần cuối; các lần sau xoay vòng. */
    static String next(java.util.List<String> phones, String last, int n) {
        if (phones.isEmpty()) return null;
        return n == 0 && phones.contains(last) ? last : phones.get(n % phones.size());
    }

    /** Dò lại mạng đã lưu ngay, vì Android dò thưa dần. true nếu còn phải dò. */
    @SuppressWarnings("deprecation")
    static boolean seekWifi(Context c) {
        WifiManager w = wifi(c);
        if (hotspotBusy(c) || !w.isWifiEnabled()) return true;
        if (w.getConnectionInfo() != null && w.getConnectionInfo().getIpAddress() != 0) return false;
        java.util.List<WifiConfiguration> saved = w.getConfiguredNetworks();
        // Android tạm khóa mạng nối hỏng vài lần, hay gặp khi điện thoại phát chậm.
        if (saved != null) for (WifiConfiguration k : saved) if (k.status == WifiConfiguration.Status.DISABLED) w.enableNetwork(k.networkId, false);
        w.reconnect();
        return true;
    }

    /** Bật cờ rồi nhờ app gốc nối iPhone đang nối Bluetooth. */
    static String connect(Context c) { return connect(c, orders.get()); }

    static synchronized String connect(Context c, int order) {
        if (stale(c, order)) return leave(c);
        ours = hotspot(c);
        // Đang chạy thì không đụng tới Bluetooth: app gốc cố ý tắt nó.
        if (running() && ours) return READY;
        // Bật CarPlay không dây là bật Bluetooth và phát Hotspot ngay, không đợi iPhone.
        bluetoothOn();
        String error;
        if (asked.length() > 0 && !Phone.look(c).connected) {
            // Quá 60 giây thì app gốc đã tự gỡ khóa.
            if (SystemClock.elapsedRealtime() - askedAt > 65000) asked = missed = "";
            else if ((error = stop(c)) != null) return error;
        }
        if (renew && !Phone.look(c).connected && !Phone.cable(c) && (error = stop(c)) != null) return error;
        renew = false;
        // Xem trước khi gọi máy nào: máy đang nối Bluetooth là máy người dùng vừa chọn.
        String here = iphone(c, "");
        String bad = feature(c, true);
        keepUntil = SystemClock.elapsedRealtime() + 90000;
        if (stale(c, order)) return leave(c);
        if (!hotspot(c)) {
            // Gọi điện thoại luôn, không đợi Hotspot lên xong.
            if (here == null) ring(c, 0, null);
            error = openHotspot(c, order);
            step(c, "Hotspot: " + (error == null ? "đã phát" : error));
            // Người dùng tắt đúng lúc Hotspot đang bật lên.
            if (stale(c, order)) return leave(c);
            if (error != null) return error;
            watch(c);
        }
        if (bad != null) return bad;
        if (Phone.look(c).connected) return READY;
        String address = dial(c, order, 20, here);
        step(c, address == null ? "không máy nào nối Bluetooth, " + (joined() ? "có" : "chưa có") + " máy vào Hotspot" : "Bluetooth đã nối");
        if (stale(c, order)) return leave(c);
        if (address == null) return NO_PHONE;
        keepUntil = SystemClock.elapsedRealtime() + 90000;
        error = bridge();
        if (stale(c, order)) return leave(c);
        if (error != null) return error;
        // Sau mỗi lần ngắt, app gốc cấm iPhone nối lại tới khi xe thức dậy lần sau; báo thức dậy là gỡ cấm.
        error = session(c, new int[][]{{WAKEUP}});
        if (error != null) return error;
        asked = address;
        askedAt = SystemClock.elapsedRealtime();
        ask(c, "connect_carplay", address);
        step(c, "đã nhờ app gốc nối");
        for (int s = 0; s < 25 && !running(); s++) {
            if (stale(c, order)) return leave(c);
            SystemClock.sleep(1000);
        }
        step(c, running() ? "iPhone đã nối" : "25 giây iPhone chưa nối, " + (joined() ? "có" : "chưa có") + " máy vào Hotspot");
        if (!running()) return TRYING;
        asked = missed = "";
        readyAt = SystemClock.elapsedRealtime();
        remember(c, address);
        return READY;
    }

    /** Nhật ký từng bước, không có tên hay địa chỉ điện thoại: để biết lần nối hỏng dừng ở đâu. */
    private static void step(Context c, String what) { BackgroundService.bootLog(c, "CarPlay: " + what); }

    /** Dừng app gốc để gỡ khóa, ghi lại máy không trả lời. null nếu xong. */
    private static String stop(Context c) {
        step(c, asked.length() > 0 ? "máy đã gọi không trả lời, dừng app gốc" : "dừng app gốc");
        if (asked.length() > 0) missed = phones(c).size() > 1 ? asked : "";
        asked = "";
        String error = Phone.stop(c, Phone.CARPLAY);
        if (error != null) return "Không dừng được CarPlay: " + error;
        SystemClock.sleep(1500);
        return null;
    }

    /** Người dùng bấm khởi động lại lúc tapped. Trong lúc chờ tới lượt mà CarPlay đã nối xong thì thôi: dừng nó lúc đó làm màn hình đen. */
    static synchronized String restart(Context c, long tapped) {
        if (readyAt > tapped && running()) return READY;
        String error = stop(c);
        return error != null ? error : open(c);
    }

    /**
     * Người dùng bấm mở CarPlay. Đang ưu tiên Wi-Fi thì chỉ hiện màn hình CarPlay, không đụng tới Wi-Fi hay app gốc.
     * Ưu tiên không dây mà không lên được thì khởi động lại app CarPlay rồi nối lại một lần, có thể mất hơn một phút.
     */
    static String open(Context c) {
        if (Phone.open(c, Phone.CARPLAY) == null) return "Không thấy app CarPlay gốc của xe";
        if (!opening.compareAndSet(false, true)) return BUSY;
        try {
            if (BackgroundService.reversing) return "Chưa mở được, xe đang lùi";
            if (!wanted(c)) return show(c, false) ? READY : NO_LINK;
            yielded = false;
            return open(c, orders.get());
        } finally {
            opening.set(false);
        }
    }

    private static synchronized String open(Context c, int order) {
        for (int i = 0; i < 2; i++) {
            if (stale(c, order)) return STOPPED;
            if (BackgroundService.reversing) return "Chưa mở được, xe đang lùi";
            if (i > 0) {
                String error = stop(c);
                if (error != null) return error;
            }
            boolean fresh = !Phone.cable(c) && !running();
            if (fresh) {
                String told = connect(c, order);
                // Không có điện thoại hoặc người dùng vừa đổi ý: khởi động lại cũng không giúp gì.
                if (NO_PHONE.equals(told) || stale(c, order)) return told;
                if (!READY.equals(told)) continue;
            }
            if (show(c, fresh)) return READY;
        }
        return FAILED;
    }

    /** true khi màn hình CarPlay đã ở trên cùng. fresh: vừa nối, app gốc tự mở màn hình; mở hộ quá sớm thì nó tự đóng và xóa bộ vẽ hình. */
    private static boolean show(Context c, boolean fresh) {
        for (int i = fresh ? -8 : 0; i < 12; i++) {
            if (BackgroundService.reversing) return false;
            if (i == 0) c.startActivity(Phone.open(c, Phone.CARPLAY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(500);
            java.util.List<Tasks.Task> t = Tasks.list(c);
            if (!t.isEmpty() && Phone.CARPLAY.equals(Phone.screen(t.get(0)))) return true;
        }
        return false;
    }

    private static boolean wanted(Context c) { return new Memory(c).wireless(); }

    /** Tắt CarPlay không dây thì luôn tắt Hotspot và bật lại Wi-Fi, kể cả khi app gốc báo lỗi. */
    static synchronized String off(Context c) {
        String address = iphone(c, "");
        if (address != null) ask(c, "disconnect_carplay", address);
        String error = feature(c, false);
        String net = closeHotspot(c);
        if (error == null) error = net;
        bluetoothOn();
        return error == null ? OFF : error;
    }

    /** App gốc tắt Bluetooth của xe khi CarPlay không dây chạy và không tự bật lại. */
    static void bluetoothOn() {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a != null && !a.isEnabled()) a.enable();
    }

    private static void ask(Context c, String what, String address) {
        c.sendBroadcast(new Intent("vehicle.system.broadcast").setPackage(Phone.CARPLAY)
            .putExtra("notification", what).putExtra("device", address));
    }

    /** Không lọc theo dịch vụ iAP: iPhone thật trên xe này không báo mã đó trong danh sách xe lưu. */
    private static String iphone(Context c, String only) { return pick(answered(c), only, missed); }

    /** Máy chờ trước: máy ưu tiên đã chọn, rồi máy đang nối Bluetooth sẵn, rồi máy nối lần trước. Rỗng là máy nào cũng được. */
    static String prefer(String favorite, String here, String last, String missed) {
        String first = favorite.length() > 0 ? favorite : here != null ? here : last;
        return first.equals(missed) ? "" : first;
    }

    /** only khác rỗng thì chỉ nhận máy đó; máy vừa không trả lời CarPlay để sau cùng. */
    static String pick(java.util.List<String> connected, String only, String missed) {
        String silent = null;
        for (String d : connected) {
            if (only.length() > 0 && !only.equals(d)) continue;
            if (!missed.equals(d)) return d;
            silent = d;
        }
        return silent;
    }

    /** Các máy đã nối Bluetooth xong. Không dùng BluetoothDevice.isConnected: xe này báo true ngay khi mới gọi, dù máy đó không có mặt. */
    private static java.util.List<String> answered(Context c) {
        final java.util.List<String> all = new java.util.concurrent.CopyOnWriteArrayList<String>();
        final BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled()) return all;
        final CountDownLatch done = new CountDownLatch(1);
        boolean asking = a.getProfileProxy(c.getApplicationContext(), new android.bluetooth.BluetoothProfile.ServiceListener() {
            @Override public void onServiceConnected(int profile, android.bluetooth.BluetoothProfile p) {
                for (BluetoothDevice d : p.getConnectedDevices()) all.add(d.getAddress());
                a.closeProfileProxy(profile, p);
                done.countDown();
            }
            @Override public void onServiceDisconnected(int profile) { }
        }, HEADSET_CLIENT);
        try {
            if (asking) done.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return all;
    }

    /**
     * Dừng nhạc của điện thoại đang chiếu, có dây hay không dây. App nối của hãng bỏ qua phím PAUSE, chỉ nhận phím phát/dừng
     * (có thể bật nhạc đang tắt), nên gửi thẳng lệnh dừng: nhấn rồi thả. Điện thoại không phát thì app gốc tự bỏ qua. null nếu xong.
     */
    static String stopMusic(Context c) {
        return call(c, "com.njda.adapter", "com.njda.adapter.manager.input.InputService", INPUT, new int[][]{{STOP_MEDIA, 1}, {STOP_MEDIA, 0}});
    }

    /**
     * Nút mic có được gọi Siri không. App gốc chỉ gọi Siri khi trạng thái giọng nói của xe là 0; số dương là xe đang nói nên nó mượn loa và màn hình,
     * số âm thì mọi chỗ khác coi như không nói gì. Chỉ nằm trong bộ nhớ của app gốc. null nếu xong.
     */
    static String siriKey(Context c, boolean on) { return session(c, new int[][]{{LOCAL_VOICE, on ? 0 : -1}}); }

    /** Bấm hộ nút giọng nói: Siri đang nghe thì bấm nữa là tắt. */
    static String closeSiri(Context c) { return session(c, new int[][]{{VOICE_KEY, 1}, {VOICE_KEY, 0}}); }

    private static String session(Context c, int[][] orders) { return call(c, Phone.CARPLAY, PLATFORM + "session.SessionService", SESSION, orders); }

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

    static boolean hotspot(Context c) { return state(c) == 13; }

    /**
     * Hotspot đang bật dở (12) hoặc đang phát (13) thì không tự bật Wi-Fi: phát Hotspot làm xe rời Wi-Fi, bật lại giữa chừng là
     * hai bên giành nhau wlan0, nơi đang giữ địa chỉ cho CarPlay (xem BRIDGE).
     */
    static boolean hotspotBusy(Context c) { return state(c) == 12 || hotspot(c); }

    private static WifiManager wifi(Context c) { return (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE); }

    private static int state(Context c) {
        try {
            return (Integer) WifiManager.class.getMethod("getWifiApState").invoke(wifi(c));
        } catch (Exception e) {
            return -1;
        }
    }

    /** App gốc có lệnh bật Hotspot nhưng lệnh đó lỗi trên xe này, nên tự bật. null nếu xong. */
    private static String openHotspot(Context c, int order) {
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
            for (int i = 0; i < 30 && !stale(c, order); i++) {
                if (hotspot(c)) {
                    ours = true;
                    return null;
                }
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
                // Đang dùng qua cáp thì không cần Hotspot, giữ lại chỉ làm xe mất Wi-Fi.
                if (!hotspot(c) || joined() || Phone.look(c).connected && !Phone.cable(c)) return;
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
        ours = false;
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
