package com.thuattn.ex2;

/**
 * Mã tín hiệu của Geely EX2 (IHU629G). Mã lấy từ Energia EX2
 * (github.com/saullomiguel-lab/Ex2-Energia, Apache-2.0) và tài liệu Jelly
 * (github.com/open-jelly-ev/jelly-open-source, MIT). live3 = đã đối chiếu trên xe 1121
 * ngày 27/12/2026: giá trị đổi đúng dù đầu xe gắn status 3.
 */
public enum Signals {
    SOC("Pin", 0x2140A6ED, 0),
    SOC_ALT("Pin (dự phòng)", 0x11600309, 0),
    RANGE("Quãng đường còn lại", 0x11400308, 0),
    SPEED_PANEL("Tốc độ đồng hồ", 0x2140A258, 0),
    SPEED("Tốc độ (dự phòng)", 0x11600207, 0),
    ODO("Tổng quãng đường", 0x11600204, 0),
    GEAR("Số", 0x11400401, 0),
    GEAR_ALT("Số (dự phòng)", 0x11400400, 0),
    IGNITION("Trạng thái khóa điện", 0x2140800B, 0),
    TEMP_OUT("Nhiệt độ ngoài", 0x2140A377, 0, true),
    TEMP_OUT_ALT("Nhiệt độ ngoài (dự phòng)", 0x11600703, 0),
    DRIVE_MODE("Chế độ lái", 0x214020D5, 0),
    DRIVE_MODE_ALT("Chế độ lái (dự phòng)", 0x214020D7, 0),
    REGEN("Phanh tái sinh", 0x2140A6F3, 0),
    AUX_BATTERY("Ắc quy 12V", 0x21408006, 0, true),
    HVAC_POWER("Điều hòa bật", 0x15200510, 5),
    HVAC_AC("Máy nén A/C", 0x15200505, 117),
    HVAC_FAN("Mức quạt", 0x15400500, 5),
    HVAC_TEMP("Nhiệt độ đặt", 0x15600503, 1),
    HVAC_TEMP_C("Nhiệt độ đặt (°C)", 0x15600503, 1),
    HVAC_RECIRC("Gió trong", 0x15200508, 117),
    HVAC_VENT("Hướng gió", 0x15400501, 1),
    DEFROST_FRONT("Sấy kính trước", 354419975, 1),
    DEFROST_REAR("Sấy kính sau", 354419988, 2),
    AUTO_HOLD("Auto Hold", 0x2140208B, 0),
    WIRELESS("Sạc không dây", 0x214020C7, 0),
    /** Hai mã của app cài đặt gốc 1121, đã đọc trên xe 28/12/2026. */
    AMBIENT("Đèn viền", 0x21051000, 0),
    LINGER("Chờ khi rời xe", 0x201B0100, 0),
    LOCK_SOUND("Âm báo khóa xe", 0x20100300, 0),
    /** 0 = tắt, còn lại là mã thời gian sáng sau khi khóa xe. Đọc trên xe 29/12/2026. */
    GUIDE_LIGHT("Đèn dẫn đường", 0x20040700, 0),
    AMBIENT_DRIVE("Đèn viền theo chế độ lái", 0x212001cd, 0),
    AMBIENT_HVAC("Đèn viền theo điều hòa", 0x2a070600, 0),
    AEB("Phanh khẩn cấp (AEB)", 0x2140403A, 0),
    HVAC_POWER_ALT("Điều hòa bật (dự phòng)", 0x2140A625, 0),
    HVAC_FAN_ALT("Mức quạt (dự phòng)", 0x2140101F, 0),
    HVAC_TEMP_ALT("Nhiệt độ đặt (dự phòng)", 0x25401036, 1),
    DOOR_FL("Cửa trước trái", 0x264020A9, 1, true),
    DOOR_FR("Cửa trước phải", 0x264020A9, 4, true),
    DOOR_RL("Cửa sau trái", 0x264020A9, 16, true),
    DOOR_RR("Cửa sau phải", 0x264020A9, 64, true),
    WIN_FL("Kính trước trái", 0x234020AB, 16, true),
    WIN_FR("Kính trước phải", 0x234020AB, 64, true),
    WIN_RL("Kính sau trái", 0x234020AB, 256, true),
    WIN_RR("Kính sau phải", 0x234020AB, 1024, true),
    WIN_FL_ALT("Kính trước trái (mã chuẩn)", 0x13400BC0, 16),
    HOOD("Cốp trước", 0x2140801E, 0, true),
    TRUNK("Cốp sau", 0x21402013, 0, true),
    CHARGE_STATE("Trạng thái sạc (thô)", 0x2140737E, 0),
    PLUG_STATE("Súng sạc (thô)", 0x21407289, 0),
    CHARGE_AMP("Dòng sạc", 0x2413C400, 0),
    CHARGE_VOLT("Điện áp sạc", 0x2413C300, 0),
    CHARGE_ETA("Thời gian sạc còn lại", 0x2413C500, 0),
    CHARGE_FUNC("Trạng thái sạc (chức năng)", 606100480, 0),
    PLUG_FUNC("Súng sạc (chức năng)", 605225472, 0),
    CHARGE_AC_KW("Công suất AC (thô)", 0x2140A6B3, 0),
    CHARGE_DC_KW("Công suất DC (thô)", 0x2140A6B4, 0),
    GRID_AMP("Dòng lưới (thô)", 0x2160B055, 0),
    GRID_VOLT("Điện áp lưới (thô)", 0x2160B056, 0),
    CHARGE_LIMIT("Giới hạn sạc", 0x2140A6E2, 0),
    /** Vị trí công tắc đèn pha: 0 tắt, 1 bật, 256 tự động. Mã 0x11400E00 luôn ra 1 trên xe 1121, không dùng được. */
    HEADLIGHTS("Đèn pha", 0x214020A3, 0),
    TURN_LEVER("Cần xi nhan", 0x2140A205, 0, true),
    AVM_SWITCH("Lệnh camera 360 (thô)", 0x2140A654, 0),
    /** 1 = đang hiện, 3 = đã tắt; đã đối chiếu 29/12/2026. */
    AVM_SHOW("Camera 360 đang hiện (thô)", 0x2140A668, 0, true),
    TIRE_FL("Lốp trước trái (thô)", 557884502, 0),
    TIRE_FR("Lốp trước phải (thô)", 557884503, 0),
    TIRE_RL("Lốp sau trái (thô)", 557884504, 0),
    TIRE_RR("Lốp sau phải (thô)", 557884505, 0);

    public final String label;
    public final int id;
    public final int area;
    public final boolean live3;

    Signals(String label, int id, int area) {
        this(label, id, area, false);
    }

    Signals(String label, int id, int area, boolean live3) {
        this.label = label;
        this.id = id;
        this.area = area;
        this.live3 = live3;
    }
}
