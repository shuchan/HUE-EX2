package com.thuattn.ex2;

import java.util.Locale;
import java.util.Map;

/** Đổi dữ liệu thô thành chữ trên màn hình. Không có dữ liệu thật thì trả về "--". */
public final class Snapshot {
    public static final String NONE = "--";
    private static final Locale VI = new Locale("vi", "VN");
    private final Map<Signals, Reading> r;

    public Snapshot(Map<Signals, Reading> r) {
        this.r = r;
    }

    private Double num(Signals s, double min, double max) {
        Reading x = r.get(s);
        return x != null && x.ok && x.value >= min && x.value <= max ? x.value : null;
    }

    private static String fmt(Double v, int decimals, String unit) {
        return v == null ? NONE : String.format(VI, "%,." + decimals + "f", v) + unit;
    }

    public Double socValue() {
        Double v = num(Signals.SOC, 0, 1000);
        if (v != null) return v > 100 ? v / 10 : v;
        return num(Signals.SOC_ALT, 0, 100);
    }

    public String soc() { return fmt(socValue(), 1, "%"); }

    public String range() { return fmt(num(Signals.RANGE, 0, 1000), 0, " km"); }

    public Double kmh() {
        Double v = num(Signals.SPEED_PANEL, 0, 4000);
        return v != null ? Double.valueOf(v * 0.05625) : num(Signals.SPEED, 0, 220);
    }

    public String speed() {
        return fmt(kmh(), 0, " km/h");
    }

    public String odometer() { return fmt(num(Signals.ODO, 0, 2000000), 0, " km"); }

    public String gear() {
        String g = gearOf(num(Signals.GEAR, 1, 4096));
        return g != null ? g : or(gearOf(num(Signals.GEAR_ALT, 1, 4096)));
    }

    private static String gearOf(Double v) {
        if (v == null) return null;
        switch (v.intValue()) {
            case 1: return "N";
            case 2: return "R";
            case 4: return "P";
            default: return v >= 8 && (v.intValue() & 7) == 0 ? "D" : null;
        }
    }

    public String outside() {
        return fmt(outsideValue(), 1, "°C");
    }

    public Double outsideValue() {
        Double v = num(Signals.TEMP_OUT, 0, 220);
        return v != null ? Double.valueOf((v - 80) / 2) : num(Signals.TEMP_OUT_ALT, -40, 70);
    }

    public String auxBattery() { return fmt(div10(num(Signals.AUX_BATTERY, 80, 180)), 1, " V"); }

    private static Double div10(Double v) { return v == null ? null : v / 10; }

    public String driveMode() {
        String m = modeOf(num(Signals.DRIVE_MODE, 1, Integer.MAX_VALUE));
        return m != null ? m : or(modeOf(num(Signals.DRIVE_MODE_ALT, 1, Integer.MAX_VALUE)));
    }

    private static String modeOf(Double v) {
        if (v == null) return null;
        switch (v.intValue()) {
            case 1: case 0x22010102: return "Comfort";
            case 2: case 0x22010101: return "Eco";
            case 3: case 0x22010103: return "Sport";
            default: return null;
        }
    }

    public String regen() {
        Double v = num(Signals.REGEN, 0, Integer.MAX_VALUE);
        if (v == null) return NONE;
        switch (v.intValue()) {
            case 0: return "Tắt";
            case 1: case 537003265: return "Thấp";
            case 2: case 537003266: return "Vừa";
            case 3: case 537003267: return "Cao";
            case 537003268: return "Tự động";
            default: return NONE;
        }
    }

    /** null khi không đọc được. */
    public Boolean flag(Signals id) {
        Double v = num(id, 0, 1);
        return v == null ? null : Boolean.valueOf(v == 1);
    }

    public Double tempValue() { return num(Signals.HVAC_TEMP_C, 17, 32); }

    /** 1 mặt, 2 chân, 3 mặt và chân, 4 kính lái, 6 chân và kính lái. */
    public Integer vent() {
        Double v = num(Signals.HVAC_VENT, 1, 6);
        return v == null ? null : Integer.valueOf(v.intValue());
    }

    /** Xe báo 1 hoặc 2 khi Auto Hold bật, 0 khi tắt. */
    public Boolean autoHold() {
        Double v = num(Signals.AUTO_HOLD, 0, 2);
        return v == null ? null : Boolean.valueOf(v > 0);
    }

    /** 1 = bật, đã đối chiếu với cài đặt gốc của xe 28/12/2026. */
    public Boolean wireless() {
        Double v = num(Signals.WIRELESS, 0, 1);
        return v == null ? null : Boolean.valueOf(v == 1);
    }

    /** Số nửa giờ xe còn giữ điện khi rời xe: 0 tắt, -1 đang bật nhưng không rõ bao lâu, null không đọc được. */
    public Integer linger() {
        Double v = num(Signals.LINGER, 0, 0x201B0115);
        if (v == null) return null;
        int code = v.intValue() - 0x201B0100;
        return v == 0 ? 0 : code == 2 ? 1 : code >= 4 && code <= 18 ? code - 2 : -1;
    }

    static String lingerName(Integer v) {
        if (v == null) return NONE;
        if (v == 0) return "Tắt";
        if (v < 0) return "Đang bật";
        return v == 1 ? "30 phút" : v / 2 + (v % 2 == 0 ? "" : ",5") + " giờ";
    }

    /** Xe báo 1 = bật, 2 = tắt. */
    public Boolean aeb() {
        Double v = num(Signals.AEB, 1, 2);
        return v == null ? null : Boolean.valueOf(v == 1);
    }

    /** Hỗ trợ an toàn đang tắt, để nhắc trên màn hình; rỗng nếu không có. */
    public String safetyOff() {
        return Boolean.FALSE.equals(aeb()) ? "AEB" : "";
    }

    /** 1 = trái, 2 = phải, 0 = không bật. */
    public Integer turn() {
        Double v = num(Signals.TURN_LEVER, 0, 2);
        return v == null ? null : Integer.valueOf(v.intValue());
    }

    public Double windowValue(Signals s) { return num(s, 0, 100); }

    public Double fanValue() { return num(Signals.HVAC_FAN, 0, 8); }

    public String setpoint() { return fmt(tempValue(), 0, "°C"); }

    public String climate() {
        if (Boolean.FALSE.equals(flag(Signals.HVAC_POWER))) return "Tắt";
        return fmt(tempValue(), 0, "°C");
    }

    /** Điều kiện để gửi lệnh: đọc được số P và tốc độ đúng bằng 0. */
    public boolean parked() {
        Double v = num(Signals.SPEED_PANEL, 0, 4000);
        return "P".equals(gear()) && v != null && v == 0;
    }

    public String fan() {
        return fmt(fanValue(), 0, "");
    }

    /** Xe báo 1 = mở, 2 = đóng. Chỉ nói "đóng hết" khi đọc được đủ bốn cửa. */
    public String doors() {
        Signals[] list = {Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR};
        int open = 0;
        int closed = 0;
        for (Signals s : list) {
            Double v = num(s, 1, 2);
            if (v == null) continue;
            if (v == 1) open++;
            else closed++;
        }
        return openings(open, closed);
    }

    /** Kính: 0 = đóng kín, 100 = mở hết. */
    public String windows() {
        Signals[] list = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};
        int open = 0;
        int closed = 0;
        for (Signals s : list) {
            Double v = num(s, 0, 100);
            if (v == null) continue;
            if (v > 3) open++;
            else closed++;
        }
        return openings(open, closed);
    }

    /** Tên và độ mở của từng kính chưa đóng kín. */
    public String openWindows() {
        Signals[] list = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};
        String[] names = {"Trước trái", "Trước phải", "Sau trái", "Sau phải"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < list.length; i++) {
            Double v = num(list[i], 0, 100);
            if (v == null || v <= 3) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(names[i]).append(' ').append(fmt(v, 0, "%"));
        }
        return b.toString();
    }

    public String plug() {
        Double v = num(Signals.PLUG_FUNC, 1, Integer.MAX_VALUE);
        if (v == null) return "Sạc " + NONE;
        switch (v.intValue()) {
            case 605225490: return "Chưa cắm sạc";
            case 605225491: return "Đang cắm sạc AC";
            case 605225492: return "Đang cắm sạc DC";
            case 605225494: return "Đang cắm dây xả điện";
            default: return "Sạc " + NONE;
        }
    }

    private static String openings(int open, int closed) {
        if (open > 0) return "Mở " + open;
        return closed == 4 ? "Đóng hết" : NONE;
    }

    public String trunks() { return "Cốp trước " + openWord(Signals.HOOD) + " · Cốp sau " + openWord(Signals.TRUNK); }

    /** Xe báo 1 = mở, 2 = đóng. null nếu không đọc được. */
    public Boolean doorOpen(Signals s) {
        Double v = num(s, 1, 2);
        return v == null ? null : Boolean.valueOf(v == 1);
    }

    public Boolean isOpen(Signals s) {
        Double v = num(s, 0, 100);
        return v == null ? null : Boolean.valueOf(v > 0);
    }

    /** Đúng khi đọc được cả bốn kính và đều gần mức yêu cầu. */
    public boolean windowsNear(int target) {
        for (Signals s : new Signals[]{Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR}) {
            if (!windowNear(s, target)) return false;
        }
        return true;
    }

    public boolean windowNear(Signals s, int target) {
        Double v = num(s, 0, 100);
        return v != null && Math.abs(v - target) <= (target == 0 ? 3 : 6);
    }

    /** Những gì còn mở khi rời xe; rỗng nếu đã đóng hết. */
    public String stillOpen() {
        StringBuilder b = new StringBuilder();
        if (Boolean.TRUE.equals(isOpen(Signals.HOOD))) b.append("cốp trước, ");
        if (Boolean.TRUE.equals(isOpen(Signals.TRUNK))) b.append("cốp sau, ");
        if (doors().startsWith("Mở")) b.append("cửa, ");
        return b.length() == 0 ? "" : b.substring(0, b.length() - 2);
    }

    /** Dữ liệu gửi Home Assistant; mục không đọc được là null. Không có tốc độ hay số khung. */
    public String json() {
        Double soc = socValue();
        Double out = num(Signals.TEMP_OUT, 0, 220);
        String w = windows();
        String dr = doors();
        Double plug = num(Signals.PLUG_FUNC, 1, Integer.MAX_VALUE);
        Boolean plugged = plug == null || "Sạc --".equals(plug()) ? null : Boolean.valueOf(plug.intValue() != 605225490);
        return "{\"soc\":" + js(soc, 1) + ",\"range\":" + js(num(Signals.RANGE, 0, 1000), 0)
            + ",\"odometer\":" + js(num(Signals.ODO, 0, 2000000), 0) + ",\"outside\":" + js(out == null ? null : (out - 80) / 2, 1)
            + ",\"aux\":" + js(div10(num(Signals.AUX_BATTERY, 80, 180)), 1)
            + ",\"doors\":" + (NONE.equals(dr) ? null : String.valueOf(!"Đóng hết".equals(dr)))
            + ",\"windows\":" + (NONE.equals(w) ? null : String.valueOf(!"Đóng hết".equals(w)))
            + ",\"hood\":" + isOpen(Signals.HOOD) + ",\"trunk\":" + isOpen(Signals.TRUNK)
            + ",\"plugged\":" + plugged + ",\"climate\":" + flag(Signals.HVAC_POWER) + "}";
    }

    private static String js(Double v, int decimals) { return v == null ? "null" : String.format(Locale.US, "%." + decimals + "f", v); }

    private String openWord(Signals s) {
        Double v = num(s, 0, 100);
        return v == null ? NONE : v > 0 ? "mở" : "đóng";
    }

    /** Công suất tính từ dòng và áp; không đoán khi thiếu một trong hai. */
    public String chargePower() {
        Double a = num(Signals.CHARGE_AMP, -500, 500);
        Double v = num(Signals.CHARGE_VOLT, 10, 1000);
        return a == null || v == null ? NONE : fmt(Math.abs(a) * v / 1000, 1, " kW");
    }

    public String chargeLimit() { return fmt(num(Signals.CHARGE_LIMIT, 50, 100), 0, "%"); }

    private static String or(String s) { return s == null ? NONE : s; }
}
