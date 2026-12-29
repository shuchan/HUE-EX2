package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

final class SoundStore {
    static final int SLOTS = 3;
    private final SharedPreferences p;

    SoundStore(Context c) {
        p = c.getSharedPreferences("am", Context.MODE_PRIVATE);
    }

    boolean on() { return p.getBoolean("on", false); }
    void on(boolean v) { p.edit().putBoolean("on", v).apply(); }
    boolean meter() { return p.getBoolean("meter", false); }
    void meter(boolean v) { p.edit().putBoolean("meter", v).apply(); }

    /** Cách chỉnh, xem Route. */
    // Khóa mới: bản cũ chưa có cách Tự động nên lựa chọn cũ chỉ đúng cho một nguồn nhạc.
    int route() { return p.getInt("cach", Route.AUTO); }
    void route(int v) { p.edit().putInt("cach", v).apply(); }
    boolean useCar() { return Route.isCar(route()); }
    /** Kiểu và mức EQ của xe trước khi HUE-EX2 đổi; null nếu chưa đổi. */
    String before() { return p.getString("before", null); }
    void before(String v) { p.edit().putString("before", v).apply(); }

    Sound current() {
        Sound s = Sound.decode(p.getString("now", null));
        return s == null ? new Sound() : s;
    }

    void current(Sound s) { p.edit().putString("now", s.encode()).apply(); }
    Sound slot(int i) { return Sound.decode(p.getString("slot" + i, null)); }
    void slot(int i, Sound s) { p.edit().putString("slot" + i, s.encode()).apply(); }
}
