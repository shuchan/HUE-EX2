package com.thuattn.ex2;

import java.util.EnumMap;
import java.util.Map;

/**
 * Các lệnh được phép gửi tới xe. Mã và giá trị theo EX2ToolsIV (MIT), Meu EX2 (MIT)
 * và Energia EX2 (Apache-2.0). Chỉ gửi khi xe ở P và đứng yên, rồi đọc lại để xác nhận.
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
        /** Tiếng bíp khi khóa xe. Mã lấy từ bản đồ tín hiệu 1121, chưa thử ghi trên xe. */
        LOCK_SOUND(Signals.LOCK_SOUND, 0x20100300, 0),
        /** Xe tự đổi đèn viền theo chế độ lái và theo điều hòa. Mã từ bản đồ tín hiệu 1121, chưa thử ghi trên xe. */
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

        /** Điều hòa dùng được khi xe chạy; mọi thứ khác phải ở số P. */
        boolean needsPark() {
            switch (this) {
                case POWER: case AC: case RECIRC: case FAN: case TEMP:
                case VENT: case FRONT_DEFROST: case REAR_DEFROST: case WIRELESS: return false;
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
        if (!valid(k, value)) return "Giá trị không hợp lệ";
        if (k.needsPark() && !look(Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL).parked()) {
            return "Chưa gửi: xe phải ở số P và đứng yên";
        }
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
        if (!sent) return "Xe từ chối lệnh: " + error;
        // Kính và cốp chạy bằng mô tơ nên cần chờ lâu hơn.
        int tries = k.slow() ? 100 : 20;
        for (int i = 0; i < tries; i++) {
            pause();
            if (matches(k, value, look(k == Kind.WINDOWS ? WINDOW_SIGNALS : new Signals[]{k.check}))) return DONE;
        }
        return "Đã gửi nhưng xe không đổi";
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
            case WINDOWS: case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR: return v == 0 || v == 10 || v == 100;
            case VENT: return v == 1 || v == 2 || v == 3 || v == 4 || v == 6;
            case LINGER: return v >= 0 && v <= 16;
            default: return v == 0 || v == 1;
        }
    }

    private static Object payload(Kind k, int v) {
        switch (k) {
            case FAN: case TRUNK: case WINDOWS: case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR:
            case VENT: case AUTO_HOLD: case WIRELESS: return Integer.valueOf(v);
            case AEB: return Integer.valueOf(v == 1 ? 1 : 2);
            // Mã của xe: 30 phút là 2, từ 1 giờ trở lên là số nửa giờ cộng 2.
            case LINGER: return Integer.valueOf(v == 0 ? 0 : k.id + (v == 1 ? 2 : v + 2));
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
            case AUTO_HOLD: return Boolean.valueOf(v == 1).equals(s.autoHold());
            case WIRELESS: return Boolean.valueOf(v == 1).equals(s.wireless());
            case AEB: return Boolean.valueOf(v == 1).equals(s.aeb());
            case LINGER: return Integer.valueOf(v).equals(s.linger());
            default: return Boolean.valueOf(v == 1).equals(s.flag(k.check));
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
