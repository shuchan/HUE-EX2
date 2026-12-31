package com.thuattn.ex2;

import java.util.EnumMap;
import java.util.Map;

/**
 * Các lệnh được phép gửi tới xe. Mã và giá trị theo EX2ToolsIV (MIT), Meu EX2 (MIT)
 * và Energia EX2 (Apache-2.0). Lệnh ngoài needsPark gửi được cả khi chạy; mọi lệnh đều đọc lại để xác nhận.
 */
public final class Commands {
    public enum Kind {
        POWER(Signals.HVAC_POWER, 0x15200510, 5),
        AC(Signals.HVAC_AC, 0x15200505, 117),
        RECIRC(Signals.HVAC_RECIRC, 0x15200508, 117),
        FAN(Signals.HVAC_FAN, 0x15400500, 5),
        TEMP(Signals.HVAC_TEMP_C, 0x15600503, 1),
        DRIVE(Signals.DRIVE_MODE, 0x22010100, 0x01000000, 0, 1),
        REGEN(Signals.REGEN, 0x20020500, 0, 1),
        /** Mở cốp. Chỉ gửi khi đọc được là đang đóng, vì lệnh cốp sau có thể là đảo trạng thái. */
        HOOD(Signals.HOOD, 0x16400B01, 0x10000000),
        TRUNK(Signals.TRUNK, 0x16400B01, 0x20000000),
        /** Kính: 0 = đóng, 10 = hé, 100 = hạ hết. */
        WINDOWS(Signals.WIN_FL, 0x13400BC0, 16, 64, 256, 1024),
        WINDOW_FL(Signals.WIN_FL, 0x13400BC0, 16),
        WINDOW_FR(Signals.WIN_FR, 0x13400BC0, 64),
        WINDOW_RL(Signals.WIN_RL, 0x13400BC0, 256),
        WINDOW_RR(Signals.WIN_RR, 0x13400BC0, 1024),
        /** Hướng gió, xem Snapshot.vent. */
        VENT(Signals.HVAC_VENT, 0x15400501, 1),
        FRONT_DEFROST(Signals.DEFROST_FRONT, 354419975, 1),
        REAR_DEFROST(Signals.DEFROST_REAR, 354419988, 2),
        AUTO_HOLD(Signals.AUTO_HOLD, 0x2140208B, 0),
        WIRELESS(Signals.WIRELESS, 0x214020C7, 5),
        AEB(Signals.AEB, 0x2140403A, 0),
        AMBIENT(Signals.AMBIENT, 0x21051000, 0),
        /** Giữ điện sau khi rời và khóa xe. Giá trị là số nửa giờ, 0 = tắt. */
        LINGER(Signals.LINGER, 0x201B0100, 0),
        /** Tiếng bíp khi khóa xe. Đã ghi được trên xe 29/12/2026. */
        LOCK_SOUND(Signals.LOCK_SOUND, 0x20100300, 0),
        /** Xe tự đổi đèn viền theo chế độ lái và theo điều hòa. Đã ghi được trên xe 29/12/2026. */
        /** Đèn pha còn sáng một lúc sau khi khóa xe. 0 = tắt, còn lại là byte cuối của mã thời gian (1 = 30 giây). */
        GUIDE_LIGHT(Signals.GUIDE_LIGHT, 0x20040700, 0),
        AMBIENT_DRIVE(Signals.AMBIENT_DRIVE, 0x212001cd, 0),
        AMBIENT_HVAC(Signals.AMBIENT_HVAC, 0x2a070600, 0);

        final Signals check;
        final int id;
        final int[] areas;

        Kind(Signals check, int id, int... areas) {
            this.check = check;
            this.id = id;
            this.areas = areas;
        }

        /** Dùng được khi xe chạy: điều hòa, sạc không dây, chế độ lái, phanh tái sinh, kính, AEB. Mọi thứ khác phải ở số P. */
        boolean needsPark() {
            if (window()) return false;
            switch (this) {
                case POWER: case AC: case RECIRC: case FAN: case TEMP:
                case VENT: case FRONT_DEFROST: case REAR_DEFROST: case WIRELESS:
                case DRIVE: case REGEN: case AEB: return false;
                default: return true;
            }
        }

        boolean window() { return this == WINDOWS || single(); }

        boolean single() { return this == WINDOW_FL || this == WINDOW_FR || this == WINDOW_RL || this == WINDOW_RR; }

        /** Chạy bằng mô tơ nên cần chờ lâu. */
        boolean slow() {
            return window() || this == HOOD || this == TRUNK;
        }
    }

    public static final String DONE = "Xe đã nhận lệnh";
    static final String HOLD_LOCKED = "Xe đang khóa Auto Hold, chưa cho đổi lúc này";
    static final String UNCHANGED = "Đã gửi nhưng xe không đổi", REFUSED = "Xe từ chối lệnh: ";
    public static final String[] DRIVE_NAMES = {"Eco", "Comfort", "Sport"};
    public static final String[] REGEN_NAMES = {"Thấp", "Vừa", "Cao"};

    private static final Signals[] WINDOW_SIGNALS = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};

    private final CarSource source;
    private final long waitMs;

    public Commands(CarSource source, long waitMs) {
        this.source = source;
        this.waitMs = waitMs;
    }

    public boolean parkedNow() {
        return look(Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL).parked();
    }

    /** value: 0/1 cho nút bật tắt, số thật cho quạt và nhiệt độ, 1..3 cho chế độ. */
    public String send(Kind k, int value) {
        String answer = trySend(k, value);
        Report.tally(k, answer);
        return answer;
    }

    private String trySend(Kind k, int value) {
        if (!valid(k, value)) return "Giá trị không hợp lệ";
        if (k.needsPark() && !look(Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL).parked()) {
            return "Chưa gửi: xe phải ở số P và đứng yên";
        }
        if (k == Kind.AUTO_HOLD && look(k.check).holdLocked()) return HOLD_LOCKED;
        if (k == Kind.HOOD || k == Kind.TRUNK) {
            Boolean open = look(k.check).isOpen(k.check);
            if (open == null) return "Chưa gửi: không đọc được trạng thái cốp";
            if (open) return "Cốp đang mở sẵn";
        }
        String error = null;
        boolean sent = false;
        for (int area : k.areas) {
            String e = source.write(k.id, area, payload(k, value));
            if (e == null) sent = true;
            else error = e;
        }
        if (!sent) return REFUSED + error;
        // Kính và cốp chạy bằng mô tơ nên cần chờ lâu hơn.
        int tries = k.slow() ? 100 : 20;
        for (int i = 0; i < tries; i++) {
            pause();
            Snapshot s = look(k == Kind.WINDOWS ? WINDOW_SIGNALS : new Signals[]{k.check});
            if (matches(k, value, s)) return DONE;
            // Có kính nhận lệnh hụt hoặc dừng giữa chừng: gửi lại riêng kính đó. Chỉ khi hạ, kéo lên mà vướng tay thì không được gửi lại.
            if (k.window() && value > DoorVent.LEVEL && i % 25 == 24) {
                for (int n = 0; n < k.areas.length; n++) {
                    Signals w = k == Kind.WINDOWS ? WINDOW_SIGNALS[n] : k.check;
                    Double at = s.windowValue(w);
                    if (at != null && at < value && !s.windowNear(w, value)) source.write(k.id, k.areas[n], payload(k, value));
                }
            }
        }
        // Có xe báo 9x khi kính đã xuống tận cùng.
        if (k.window() && value == 100) {
            boolean low = true;
            Snapshot s = look(k == Kind.WINDOWS ? WINDOW_SIGNALS : new Signals[]{k.check});
            for (Signals w : k == Kind.WINDOWS ? WINDOW_SIGNALS : new Signals[]{k.check}) {
                Double at = s.windowValue(w);
                low &= at != null && at >= 90;
            }
            if (low) return DONE;
        }
        return UNCHANGED;
    }

    boolean cameraShown() {
        Reading r = source.read(Signals.AVM_SHOW);
        return r.ok && r.value == 1;
    }

    /** Tắt hình camera 360: bộ vẽ của xe nhận 1 = mở, 4 = đóng, và tự bỏ qua khi ở số R. Không động tới xe nên không cần số P. */
    boolean closeCamera() {
        for (int i = 0; i < 20; i++) {
            if (i % 10 == 0) source.write(Signals.AVM_SWITCH.id, Signals.AVM_SWITCH.area, 4);
            pause();
            if (!cameraShown()) return true;
        }
        return false;
    }

    /** Đặt lại chế độ đã nhớ. false = xe chưa sẵn sàng (chưa ở P hoặc chưa đọc được), thử lại sau. */
    public boolean restore(int drive, int regen, SignalLog log, String time) {
        Snapshot s = look(Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL, Signals.DRIVE_MODE, Signals.REGEN);
        if (!s.parked() || Snapshot.NONE.equals(s.driveMode()) || Snapshot.NONE.equals(s.regen())) return false;
        if (valid(Kind.DRIVE, drive) && !DRIVE_NAMES[drive - 1].equals(s.driveMode())) {
            log.add(time + " NHỚ DRIVE=" + drive + ": " + send(Kind.DRIVE, drive));
        }
        if (valid(Kind.REGEN, regen) && !REGEN_NAMES[regen - 1].equals(s.regen())) {
            log.add(time + " NHỚ REGEN=" + regen + ": " + send(Kind.REGEN, regen));
        }
        return true;
    }

    /** Xe tự bật lại AEB khi khởi động: tắt lại. true = vừa tắt. */
    boolean aebOffAgain(SignalLog log, String time) {
        // Người lái bấm thì tắt được cả khi chạy, còn app tự tắt thì chỉ ở P.
        if (!parkedNow() || !Boolean.TRUE.equals(look(Signals.AEB).aeb())) return false;
        String answer = send(Kind.AEB, 0);
        log.add(time + " NHỚ AEB=0: " + answer);
        return answer.equals(DONE);
    }

    /** Đặt lại một mục bật tắt đã chọn trong app nếu xe đang khác. Không đọc được thì không gửi. */
    void keep(Kind k, int v, SignalLog log, String time) {
        Object now = state(k, look(k.check));
        if (v < 0 || now == null || same(now, v)) return;
        log.add(time + " NHỚ " + k + "=" + v + ": " + send(k, v));
    }

    /** Mục bật tắt đang bật hay tắt, null nếu không đọc được. */
    Boolean on(Kind k) { return (Boolean) state(k, look(k.check)); }

    private static Object state(Kind k, Snapshot s) {
        switch (k) {
            case AUTO_HOLD: return s.autoHold();
            case WIRELESS: return s.wireless();
            case AEB: return s.aeb();
            case LINGER: return s.linger();
            case GUIDE_LIGHT: return s.guideLight();
            default: return s.flag(k.check);
        }
    }

    private static boolean same(Object now, int v) { return now instanceof Integer ? (Integer) now == v : Boolean.valueOf(v == 1).equals(now); }

    static int indexOf(String[] names, String v) {
        for (int i = 0; i < names.length; i++) if (names[i].equals(v)) return i + 1;
        return 0;
    }

    static boolean valid(Kind k, int v) {
        switch (k) {
            case FAN: return v >= 1 && v <= 8;
            case TEMP: return v >= 17 && v <= 32;
            case DRIVE: case REGEN: return v >= 1 && v <= 3;
            case HOOD: case TRUNK: return v == 1;
            case WINDOWS: case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR: return v == 0 || v == 10 || v == 50 || v == 100;
            case VENT: return v == 1 || v == 2 || v == 3 || v == 4 || v == 6;
            case LINGER: return v >= 0 && v <= 16;
            case GUIDE_LIGHT: return v >= 0 && v <= 12;
            default: return v == 0 || v == 1;
        }
    }

    private static Object payload(Kind k, int v) {
        switch (k) {
            case FAN: case TRUNK: case WINDOWS: case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR:
            case VENT: case AUTO_HOLD: case WIRELESS: case AEB: return Integer.valueOf(v);
            // Mã của xe: 30 phút là 2, từ 1 giờ trở lên là số nửa giờ cộng 2.
            case LINGER: return Integer.valueOf(v == 0 ? 0 : k.id + (v == 1 ? 2 : v + 2));
            case GUIDE_LIGHT: return Integer.valueOf(v == 0 ? 0 : k.id + v);
            case TEMP: return Float.valueOf(v);
            case DRIVE: case REGEN: return Integer.valueOf(k.id + v);
            default: return Boolean.valueOf(v == 1);
        }
    }

    private static boolean matches(Kind k, int v, Snapshot s) {
        switch (k) {
            case FAN: return s.fanValue() != null && s.fanValue() == v;
            case TEMP: return s.tempValue() != null && Math.abs(s.tempValue() - v) < 0.3;
            case DRIVE: return DRIVE_NAMES[v - 1].equals(s.driveMode());
            case REGEN: return REGEN_NAMES[v - 1].equals(s.regen());
            case HOOD: case TRUNK: return Boolean.TRUE.equals(s.isOpen(k.check));
            case WINDOWS: return s.windowsNear(v);
            case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR: return s.windowNear(k.check, v);
            case VENT: return s.vent() != null && s.vent() == v;
            default: return same(state(k, s), v);
        }
    }

    private Snapshot look(Signals... list) {
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals s : list) m.put(s, source.read(s));
        return new Snapshot(m);
    }

    private void pause() {
        try {
            Thread.sleep(waitMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
