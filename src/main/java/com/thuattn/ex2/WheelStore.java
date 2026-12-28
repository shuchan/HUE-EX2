package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

/** Lựa chọn cho các nút trên vô lăng. */
final class WheelStore {
    static final int NOTHING = 0, LISTEN = 1, CLIMATE = 2, OPEN = 3, CAMERA = 4, PAIR = 5,
        RECIRC = 6, DEFROST = 7, PLAY = 8, EQ = 9, HOME = 10, LOCK = 11, DARK = 12, KEEP = 13;
    /** Số thứ tự được lưu trên xe: chỉ thêm vào cuối. */
    static final String[] ACTIONS = {"Không làm gì", "Nghe lệnh", "Bật tắt điều hòa", "Mở HUE-EX2", "Camera 360", "Mở 2 app",
        "Đổi gió trong, gió ngoài", "Bật tắt sấy kính trước", "Dừng hoặc phát nhạc", "Bật tắt EQ", "Màn hình chính", "Khóa trẻ em", "Tắt màn hình", "Giữ đoạn đang ghi"};

    /** Mã tín hiệu 4 nút theo EX2ToolsIV (MIT): 1 = nhấn, 4 = đang giữ, 2 = thả. */
    enum Key {
        LOUDER(0x41020100, "Giữ nút to tiếng", OPEN),
        QUIETER(0x41020300, "Giữ nút nhỏ tiếng", HOME),
        NEXT(0x41020200, "Giữ nút bài sau", PAIR),
        PREVIOUS(0x41020400, "Giữ nút bài trước", PLAY);

        final int id;
        final String label;
        private final int first;

        Key(int id, String label, int first) {
            this.id = id;
            this.label = label;
            this.first = first;
        }

        boolean volume() { return this == LOUDER || this == QUIETER; }

        static Key of(int id) {
            for (Key k : values()) if (k.id == id) return k;
            return null;
        }

        static int[] ids() {
            int[] all = new int[values().length];
            for (Key k : values()) all[k.ordinal()] = k.id;
            return all;
        }
    }

    private final SharedPreferences p;

    WheelStore(Context c) { p = c.getSharedPreferences("volang", Context.MODE_PRIVATE); }

    boolean on() { return p.getBoolean("on", true); }
    void on(boolean v) { p.edit().putBoolean("on", v).apply(); }

    /** Nút mic khi có CarPlay hoặc Android Auto. */
    static final int MIC_AUTO = 0, MIC_PHONE = 1, MIC_APP = 2;
    static final String[] MIC_MODES = {"Tự động", "Luôn Siri", "Luôn HUE-EX2"};
    int micMode() { return p.getInt("micMode", MIC_AUTO); }
    void micMode(int v) { p.edit().putInt("micMode", v).apply(); }

    int action(WheelTap.Gesture g) {
        return read(g.name(), g == WheelTap.Gesture.ONE ? LISTEN : g == WheelTap.Gesture.TWO ? CAMERA : NOTHING);
    }
    void action(WheelTap.Gesture g, int v) { p.edit().putInt(g.name(), v).apply(); }

    int action(Key k) { return read(k.name(), k.first); }
    void action(Key k, int v) { p.edit().putInt(k.name(), v).apply(); }

    private int read(String name, int first) {
        int v = p.getInt(name, first);
        return v < 0 || v >= ACTIONS.length ? NOTHING : v;
    }

    /**
     * Có nhường cho điện thoại không. Luôn HUE-EX2: không bao giờ. Luôn Siri: nút mic luôn nhường.
     * Còn lại, khi có CarPlay: chỉ nhường bấm 1 lần (Siri) và việc nghe lệnh (micro đang thuộc điện thoại).
     * mic: kiểu bấm nút mic, null nếu là 4 nút kia.
     */
    static boolean yields(int mode, WheelTap.Gesture mic, int action, boolean phone) {
        if (mode == MIC_APP) return false;
        if (mode == MIC_PHONE && mic != null) return true;
        return phone && (mic == WheelTap.Gesture.ONE || action == LISTEN);
    }

    /** Các việc che màn hình: không làm khi đang lùi. */
    static boolean covers(int action) {
        return action == OPEN || action == CAMERA || action == PAIR || action == HOME || action == LOCK || action == DARK;
    }
}
