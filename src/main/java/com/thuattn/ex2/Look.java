package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Lựa chọn về hình thức: giao diện sáng tối, widget nổi, thanh trên và thanh dưới. */
final class Look {
    static final String FILE = "giao-dien";
    static final String[] THEMES = {"Tối", "Sáng", "Theo xe"};
    static final int[] SIZES = {24, 32, 42};
    static final String[] SIZE_NAMES = {"Nhỏ", "Vừa", "Lớn"};
    private final SharedPreferences p;

    Look(Context c) { p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    int theme() { return limit(p.getInt("theme", 0), THEMES.length); }
    void nextTheme() { p.edit().putInt("theme", (theme() + 1) % THEMES.length).apply(); }
    static final String[] ACCENTS = {"Xanh lá", "Xanh dương", "Hồng", "Tím", "Cam"};
    int accent() { return limit(p.getInt("accent", 0), ACCENTS.length); }
    void nextAccent() { p.edit().putInt("accent", (accent() + 1) % ACCENTS.length).apply(); }
    boolean widget() { return p.getBoolean("widget", false); }
    void widget(boolean v) { p.edit().putBoolean("widget", v).apply(); }
    int size() { return limit(p.getInt("size", 1), SIZES.length); }
    void nextSize() { p.edit().putInt("size", (size() + 1) % SIZES.length).apply(); }
    int x() { return p.getInt("x", 60); }
    int y() { return p.getInt("y", 120); }
    void place(int x, int y) { p.edit().putInt("x", x).putInt("y", y).apply(); }
    /** which: QuickBar.BOTTOM hoặc QuickBar.TOP. */
    boolean bar(int which) { return p.getBoolean("thanh-" + which, false); }
    void bar(int which, boolean v) { p.edit().putBoolean("thanh-" + which, v).apply(); }
    List<String> icons(int which) { return slots("icon-" + which, QuickBar.DEFAULTS[which]); }
    void icons(int which, List<String> v) { slots("icon-" + which, v); }

    /** Danh sách nút người dùng tự xếp, mỗi dòng một mã. */
    List<String> slots(String key, String first) { return lines(p.getString(key, first)); }
    void slots(String key, List<String> v) {
        StringBuilder b = new StringBuilder();
        for (String s : v) b.append(b.length() == 0 ? "" : "\n").append(s);
        p.edit().putString(key, b.toString()).apply();
    }

    static List<String> lines(String s) {
        List<String> out = new ArrayList<String>();
        for (String x : s.split("\n")) if (x.length() > 0 && !out.contains(x)) out.add(x);
        return out;
    }

    private static int limit(int v, int count) { return v < 0 || v >= count ? 0 : v; }
}
