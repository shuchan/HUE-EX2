package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

/** Lựa chọn về hình thức: giao diện sáng tối, widget nổi và thanh dưới. */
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
    boolean bar() { return p.getBoolean("bar", false); }
    void bar(boolean v) { p.edit().putBoolean("bar", v).apply(); }
    boolean item(QuickBar.Item i) { return p.getBoolean("nut-" + i.name(), i.first); }
    void item(QuickBar.Item i, boolean v) { p.edit().putBoolean("nut-" + i.name(), v).apply(); }

    private static int limit(int v, int count) { return v < 0 || v >= count ? 0 : v; }
}
