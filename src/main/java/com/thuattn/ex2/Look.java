package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Lựa chọn về hình thức: giao diện sáng tối, widget, thanh trên và thanh dưới. */
final class Look {
    static final String FILE = "giao-dien";
    static final String[] THEMES = {"Tối", "Sáng", "Theo xe"};
    static final int[] SIZES = {24, 32, 42};
    static final String[] SIZE_NAMES = {"Nhỏ", "Vừa", "Lớn"};
    private final SharedPreferences p;

    Look(Context c) { p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    boolean english() { return p.getBoolean("english", false); }
    /** commit: Lang.load đọc lại ngay sau đó. */
    void english(boolean v) { p.edit().putBoolean("english", v).commit(); }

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

    /** Bản 0.19.0 thêm IP Wi-Fi: chèn một lần vào thanh trên đã tự xếp từ trước, xóa đi thì không chèn lại. */
    void addIp() {
        if (p.getBoolean("co-ip", false)) return;
        List<String> now = icons(QuickBar.TOP);
        if (!now.contains("IP") && now.size() < QuickBar.MAX) {
            now.add(Math.min(1, now.size()), "IP");
            icons(QuickBar.TOP, now);
        }
        p.edit().putBoolean("co-ip", true).apply();
    }

    /** Thẻ điều khiển trên màn hình chính. */
    boolean card(HomeCards.Kind k) { return p.getBoolean("the-" + k.name(), false); }
    void card(HomeCards.Kind k, boolean v) { p.edit().putBoolean("the-" + k.name(), v).apply(); }
    boolean cards() {
        for (HomeCards.Kind k : HomeCards.Kind.values()) if (card(k)) return true;
        return false;
    }
    boolean everywhere() { return p.getBoolean("the-moi-app", false); }
    void everywhere(boolean v) { p.edit().putBoolean("the-moi-app", v).apply(); }
    boolean locked() { return p.getBoolean("khoa-widget", false); }
    void locked(boolean v) { p.edit().putBoolean("khoa-widget", v).apply(); }
    int cardX(HomeCards.Kind k) { return p.getInt("the-x-" + k.name(), k.x); }
    int cardY(HomeCards.Kind k) { return p.getInt("the-y-" + k.name(), k.y); }
    void cardPlace(HomeCards.Kind k, int x, int y) { p.edit().putInt("the-x-" + k.name(), x).putInt("the-y-" + k.name(), y).apply(); }
    void cardsBack() {
        SharedPreferences.Editor e = p.edit();
        for (HomeCards.Kind k : HomeCards.Kind.values()) e.remove("the-x-" + k.name()).remove("the-y-" + k.name());
        e.apply();
    }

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
