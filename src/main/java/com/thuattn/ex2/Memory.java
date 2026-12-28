package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

/** Chế độ cần nhớ. Mặc định tắt; chỉ lưu lựa chọn bấm trong HUE-EX2. */
final class Memory {
    private final SharedPreferences p;

    Memory(Context c) {
        p = c.getSharedPreferences("nho", Context.MODE_PRIVATE);
    }

    boolean on() { return p.getBoolean("on", false); }
    int drive() { return p.getInt("drive", 0); }
    int regen() { return p.getInt("regen", 0); }

    void start(int drive, int regen) {
        p.edit().putBoolean("on", true).putInt("drive", drive).putInt("regen", regen).apply();
    }

    void stop() { p.edit().putBoolean("on", false).apply(); }
    void drive(int v) { p.edit().putInt("drive", v).apply(); }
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
    boolean doorPause() { return p.getBoolean("doorPause", false); }
    void doorPause(boolean v) { p.edit().putBoolean("doorPause", v).apply(); }
    boolean cap() { return p.getBoolean("cap", false); }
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
    boolean fresh() { return p.getBoolean("fresh", false); }
    void fresh(boolean v) { p.edit().putBoolean("fresh", v).apply(); }
    /** 20 tới 60, mỗi lần 5. */
    void nextCapPercent() { p.edit().putInt("capPercent", capPercent() >= 60 ? 20 : capPercent() + 5).apply(); }
    /** Phiên bản đã chụp các trang để kiểm tra giao diện. */
    int shot() { return p.getInt("shot", 0); }
    void shot(int v) { p.edit().putInt("shot", v).apply(); }
    /** Có việc nào cần theo dõi tín hiệu xe liên tục không. */
    boolean watching() { return camera() || turn() || recirc() || doorPause() || gear() || fresh() || doorVent(); }
    String left() { return p.getString("left", ""); }
    String right() { return p.getString("right", ""); }
    void pair(String left, String right) { p.edit().putString("left", left).putString("right", right).apply(); }
    /** Số lần khởi động lúc bật cửa sổ tự do; hệ thống chỉ nhận sau lần khởi động kế tiếp. */
    int splitBoot() { return p.getInt("splitBoot", -1); }
    void splitBoot(int v) { p.edit().putInt("splitBoot", v).apply(); }
    /** App chiếu điện thoại tự mở mỗi lần bật xe; rỗng là tắt. */
    String startApp() { return p.getString("startApp", ""); }
    void startApp(String pkg) { p.edit().putString("startApp", pkg).apply(); }
    void regen(int v) { p.edit().putInt("regen", v).apply(); }
}
