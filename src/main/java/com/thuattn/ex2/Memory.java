package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

/** Chế độ cần nhớ: lựa chọn cuối cùng bấm hoặc nói trong HUE-EX2. Chưa chọn lần nào thì không đặt lại gì. */
final class Memory {
    private final SharedPreferences p;

    Memory(Context c) {
        p = c.getSharedPreferences("nho", Context.MODE_PRIVATE);
    }

    boolean on() { return p.getBoolean("on", true); }
    int drive() { return p.getInt("drive", 0); }
    int regen() { return p.getInt("regen", 0); }

    void start(int drive, int regen) {
        p.edit().putBoolean("on", true).putInt("drive", drive).putInt("regen", regen).apply();
    }

    void stop() { p.edit().putBoolean("on", false).apply(); }
    void drive(int v) { p.edit().putInt("drive", v).apply(); }
    /** Người dùng đã tắt có xác nhận: xe tự bật lại mỗi lần khởi động nên phải tắt lại (anh Thuật chọn 29/12/2026). */
    boolean aebOff() { return p.getBoolean("aebOff", false); }
    boolean avasOff() { return p.getBoolean("avasOff", false); }
    void avasOff(boolean v) { p.edit().putBoolean("avasOff", v).apply(); }
    /** Mọi mục bật tắt của xe đổi trong app: xe quên khi tắt máy thì đặt lại (anh Thuật chọn 29/12/2026). Không có điều hòa, kính, cốp. */
    static final Commands.Kind[] KEPT = {Commands.Kind.AUTO_HOLD, Commands.Kind.WIRELESS, Commands.Kind.AMBIENT, Commands.Kind.LINGER,
        Commands.Kind.LOCK_SOUND, Commands.Kind.GUIDE_LIGHT, Commands.Kind.AMBIENT_DRIVE, Commands.Kind.AMBIENT_HVAC};

    /** -1 nếu chưa chọn lần nào trong app. "denOff" là khóa cũ của đèn dẫn đường. */
    int kept(Commands.Kind k) {
        // Đèn viền đang theo đèn pha thì không có mức cố định.
        if (k == Commands.Kind.AMBIENT && ambientAuto()) return -1;
        return p.getInt("xe" + k, k == Commands.Kind.GUIDE_LIGHT && p.getBoolean("denOff", false) ? 0 : -1);
    }
    /** Thời gian đèn dẫn đường trước khi tắt, 1 = 30 giây. */
    int guideBefore() { return p.getInt("den", 1); }
    void guideBefore(int v) { p.edit().putInt("den", v).apply(); }
    boolean restores() {
        for (Commands.Kind k : KEPT) if (kept(k) >= 0) return true;
        return on() || aebOff() || avasOff();
    }
    /** Xe đã nhận lệnh: lưu nếu là chế độ cần nhớ. */
    void chosen(Commands.Kind k, int v) {
        if (k == Commands.Kind.DRIVE) drive(v);
        if (k == Commands.Kind.REGEN) regen(v);
        if (java.util.Arrays.asList(KEPT).contains(k)) p.edit().putInt("xe" + k, v).apply();
        if (k == Commands.Kind.AEB) p.edit().putBoolean("aebOff", v == 0).apply();
    }
    /** Tự dừng app chạy ngầm không phát tiếng. */
    boolean smooth() { return p.getBoolean("muot", true); }
    void smooth(boolean v) { p.edit().putBoolean("muot", v).apply(); }
    boolean camera() { return p.getBoolean("camera", false); }
    void camera(boolean v) { p.edit().putBoolean("camera", v).apply(); }
    boolean turn() { return p.getBoolean("turn", false); }
    void turn(boolean v) { p.edit().putBoolean("turn", v).apply(); }
    boolean turnSlow() { return p.getBoolean("turnSlow", true); }
    void turnSlow(boolean v) { p.edit().putBoolean("turnSlow", v).apply(); }
    boolean turnLinger() { return p.getBoolean("turnLinger", true); }
    void turnLinger(boolean v) { p.edit().putBoolean("turnLinger", v).apply(); }
    boolean recirc() { return p.getBoolean("recirc", false); }
    void recirc(boolean v) { p.edit().putBoolean("recirc", v).apply(); }
    boolean recircStart() { return p.getBoolean("recircStart", true); }
    void recircStart(boolean v) { p.edit().putBoolean("recircStart", v).apply(); }
    boolean doorPause() { return p.getBoolean("doorPause", false); }
    void doorPause(boolean v) { p.edit().putBoolean("doorPause", v).apply(); }
    boolean cap() { return p.getBoolean("cap", true); }
    void cap(boolean v) { p.edit().putBoolean("cap", v).apply(); }
    int capPercent() { return p.getInt("capPercent", 35); }
    /** Khi xi nhan chỉ hiện camera bên đang rẽ thay vì mở camera 360. */
    boolean turnSide() { return p.getBoolean("turnSide", false); }
    void turnSide(boolean v) { p.edit().putBoolean("turnSide", v).apply(); }
    /** Kiểu âm báo người đi bộ trước khi tắt. */
    int avasBefore() { return p.getInt("avas", 1); }
    void avasBefore(int v) { p.edit().putInt("avas", v).apply(); }
    boolean gear() { return p.getBoolean("gear", false); }
    void gear(boolean v) { p.edit().putBoolean("gear", v).apply(); }
    /** Mở cửa tự hé kính, đóng cửa tự kéo lên. */
    boolean doorVent() { return p.getBoolean("doorVent", false); }
    void doorVent(boolean v) { p.edit().putBoolean("doorVent", v).apply(); }

    boolean chargeAlert() { return p.getBoolean("chargeAlert", false); }
    void chargeAlert(boolean v) { p.edit().putBoolean("chargeAlert", v).apply(); }
    int chargeLevel() { return p.getInt("chargeLevel", 80); }
    void chargeLevel(int v) { p.edit().putInt("chargeLevel", v).apply(); }

    boolean ambientAuto() { return p.getBoolean("ambientAuto", false); }
    void ambientAuto(boolean v) { p.edit().putBoolean("ambientAuto", v).apply(); }

    boolean ventCycle() { return p.getBoolean("ventCycle", false); }
    void ventCycle(boolean v) { p.edit().putBoolean("ventCycle", v).apply(); }
    /** Số phút giữa hai lần tự đổi hướng gió. */
    int ventMinutes() { return p.getInt("ventMinutes", 3); }
    void ventMinutes(int v) { p.edit().putInt("ventMinutes", v).apply(); }
    boolean fresh() { return p.getBoolean("fresh", true); }
    void fresh(boolean v) { p.edit().putBoolean("fresh", v).apply(); }
    void capPercent(int v) { p.edit().putInt("capPercent", v).apply(); }
    /** Phiên bản đã chụp các trang để kiểm tra giao diện. */
    /** Đã nhắc phần còn thiếu một lần sau khi cài. */
    boolean toldKit() { return p.getBoolean("toldKit", false); }
    void toldKit(boolean v) { p.edit().putBoolean("toldKit", v).apply(); }
    int shot() { return p.getInt("shot", 0); }
    void shot(int v) { p.edit().putInt("shot", v).apply(); }
    /** Tự chạy đủ mọi việc khi bật xe; tắt thì chỉ mạng và Bluetooth, phần còn lại chờ người dùng mở app. */
    boolean autoStart() { return p.getBoolean("cungXe", true); }
    void autoStart(boolean v) { p.edit().putBoolean("cungXe", v).apply(); }
    /** "Khởi động cùng xe" đang tắt và app chưa được mở từ lúc bật xe: dịch vụ nền chỉ lo Bluetooth, Wi-Fi, Hotspot. */
    boolean quiet() { return p.getBoolean("chiMang", false); }
    void quiet(boolean v) { if (v != quiet()) p.edit().putBoolean("chiMang", v).apply(); }
    /** Có việc nào cần theo dõi tín hiệu xe liên tục không. */
    boolean watching() { return camera() || turn() || recirc() || doorPause() || gear() || fresh() || doorVent() || bright(); }
    String left() { return p.getString("left", ""); }
    String right() { return p.getString("right", ""); }
    void pair(String left, String right) { p.edit().putString("left", left).putString("right", right).apply(); }
    /** Số lần khởi động lúc bật cửa sổ tự do; hệ thống chỉ nhận sau lần khởi động kế tiếp. */
    int splitBoot() { return p.getInt("splitBoot", -1); }
    void splitBoot(int v) { p.edit().putInt("splitBoot", v).apply(); }
    /** Lần khởi động máy mà dịch vụ nền đã xử lý; -1 là chưa ghi. */
    int bootSeen() { return p.getInt("lanBat", -1); }
    void bootSeen(int v) { p.edit().putInt("lanBat", v).apply(); }
    /** Lúc màn hình tắt mà chưa sáng lại, tính theo đồng hồ của lần khởi động boot; 0 là không có. */
    long sleptAt(int boot) { return p.getInt("tatManLan", -1) == boot ? p.getLong("tatMan", 0) : 0; }
    void slept(long at, int boot) { p.edit().putLong("tatMan", at).putInt("tatManLan", boot).apply(); }
    /** App tự mở mỗi lần bật xe; rỗng là tắt, PAIR là mở hai app. */
    static final String PAIR = "2app";
    static final String OWN = "com.thuattn.ex2";
    String startApp() { return p.getString("startApp", OWN); }
    void startApp(String pkg) { p.edit().putString("startApp", pkg).apply(); }
    /**
     * Cách nối ưu tiên khi bật xe, chỉ một trong hai: true là Hotspot và Bluetooth cho CarPlay không dây, false là Wi-Fi.
     * Chưa chọn thì theo việc đã từng nối CarPlay không dây hay chưa.
     */
    boolean wireless() { return p.getBoolean("carplayKhongDay", phone().length() > 0); }
    void wireless(boolean v) { p.edit().putBoolean("carplayKhongDay", v).apply(); }
    /** Địa chỉ Bluetooth của điện thoại nối CarPlay lần cuối. Chỉ nằm trên xe, không chép vào sao lưu. */
    String phone() { return p.getString("dienThoai", ""); }
    void phone(String v) { p.edit().putString("dienThoai", v).apply(); }
    /** Tên điện thoại nối lần cuối, để thanh trên vẫn hiện khi CarPlay không dây đã tắt Bluetooth. Không chép vào sao lưu. */
    String phoneName() { return p.getString("tenDienThoai", ""); }
    void phoneName(String v) { if (!v.equals(phoneName())) p.edit().putString("tenDienThoai", v).apply(); }
    /** Các điện thoại đã từng nối, mỗi dòng "địa chỉ|tên". Chỉ nằm trên xe, không chép vào sao lưu. */
    java.util.LinkedHashMap<String, String> phones() { return phones(p.getString("dienThoaiDaNoi", "")); }
    void phones(java.util.Map<String, String> all) {
        StringBuilder b = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : all.entrySet()) b.append(e.getKey()).append('|').append(e.getValue().replace('\n', ' ')).append('\n');
        p.edit().putString("dienThoaiDaNoi", b.toString()).apply();
    }
    static java.util.LinkedHashMap<String, String> phones(String s) {
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<String, String>();
        for (String l : s.split("\n")) if (l.indexOf('|') > 0) m.put(l.substring(0, l.indexOf('|')), l.substring(l.indexOf('|') + 1));
        return m;
    }
    /** Địa chỉ điện thoại ưu tiên nối CarPlay không dây; rỗng là tự động: máy nối lần cuối trước. */
    String favorite() { return p.getString("dienThoaiUuTien", ""); }
    void favorite(String v) { p.edit().putString("dienThoaiUuTien", v).apply(); }
    /** Tên file âm thanh riêng khi tắt hoặc bật xe, chỉ để hiện; file nằm ở LockSound. */
    String soundName(String which) { return p.getString(which.equals(LockSound.OFF) ? "khoaXeTen" : "batXeTen", ""); }
    void soundName(String which, String v) { p.edit().putString(which.equals(LockSound.OFF) ? "khoaXeTen" : "batXeTen", v).apply(); }
    boolean lockOutside() { return p.getBoolean("khoaXeNgoai", true); }
    void lockOutside(boolean v) { p.edit().putBoolean("khoaXeNgoai", v).apply(); }
    /** Câu nói không phải lệnh xe thì hỏi Google. */
    boolean google() { return p.getBoolean("google", true); }
    /** Bộ nghe dùng khi mất mạng: 0 không có, còn lại theo Offline. */
    int offline() { return p.getInt("ngheMatMang", 0); }
    void offline(int v) { p.edit().putInt("ngheMatMang", v).apply(); }
    void google(boolean v) { p.edit().putBoolean("google", v).apply(); }
    /** Tự bật điều hòa khi lên xe, theo mức đã lưu. */
    boolean airStart() { return p.getBoolean("airStart", false); }
    void airStart(boolean v) { p.edit().putBoolean("airStart", v).apply(); }
    /** Ba mức điều hòa: thường, trời nóng, trời lạnh. */
    static final String ANY = "", HOT = "Hot", COLD = "Cold";
    boolean air(String which) { return which.length() == 0 || p.contains("airTemp" + which); }
    int airTemp(String which) { return p.getInt("airTemp" + which, 25); }
    int airFan(String which) { return p.getInt("airFan" + which, 3); }
    /** 0 là giữ hướng gió của xe. */
    int airVent(String which) { return p.getInt("airVent" + which, 0); }
    void air(String which, int temp, int fan, int vent) {
        p.edit().putInt("airTemp" + which, temp).putInt("airFan" + which, fan).putInt("airVent" + which, vent).apply();
    }
    void airClear(String which) { p.edit().remove("airTemp" + which).remove("airFan" + which).remove("airVent" + which).apply(); }

    static final int HOT_FROM = 30, COLD_TO = 18;
    /** Mức nào hợp với nhiệt độ ngoài trời; không đọc được thì dùng mức thường. */
    static String airFor(Double outside) {
        return outside == null ? ANY : outside >= HOT_FROM ? HOT : outside <= COLD_TO ? COLD : ANY;
    }

    /** Độ sáng màn hình theo đèn pha, tính bằng phần trăm. */
    boolean bright() { return p.getBoolean("bright", false); }
    void bright(boolean v) { p.edit().putBoolean("bright", v).apply(); }
    int brightness(boolean night) { return p.getInt(night ? "brightNight" : "brightDay", night ? 40 : 90); }
    void brightness(boolean night, int v) { p.edit().putInt(night ? "brightNight" : "brightDay", v).apply(); }

    static final int PAIRS = 3;
    static final int[] SPLITS = {30, 40, 50, 60, 70};
    /** Phần trăm bề ngang của app bên trái. */
    int split() { return p.getInt("split", 50); }
    void split(int v) { p.edit().putInt("split", v).apply(); }
    /** {trái, phải} hoặc null nếu chỗ này trống. */
    String[] saved(int i) {
        String[] s = p.getString("pair" + i, "").split("\\|");
        return s.length == 2 ? s : null;
    }
    void saved(int i, String left, String right) { p.edit().putString("pair" + i, left + "|" + right).apply(); }
    void forget(int i) { p.edit().remove("pair" + i).apply(); }
    void regen(int v) { p.edit().putInt("regen", v).apply(); }
}
