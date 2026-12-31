package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Lựa chọn về hình thức: giao diện sáng tối, widget, thanh trên và thanh dưới. */
final class Look {
    static final String FILE = "giao-dien";
    static final String[] THEMES = {"Tối", "Sáng", "Theo xe", "Hồng", "Be", "Xanh lá", "Xanh dương"};
    static final int[] SIZES = {24, 32, 42};
    static final String[] SIZE_NAMES = {"Nhỏ", "Vừa", "Lớn"};
    private final SharedPreferences p;

    Look(Context c) { p = c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    boolean english() { return p.getBoolean("english", false); }
    /** commit: Lang.load đọc lại ngay sau đó. */
    void english(boolean v) { p.edit().putBoolean("english", v).commit(); }

    int theme() { return limit(p.getInt("theme", 0), THEMES.length); }
    void theme(int v) { p.edit().putInt("theme", v).apply(); }
    /** Theo màu sơn của xe. */
    static final String[] ACCENTS = {"Xám", "Be", "Hồng", "Ghi", "Tím", "Trắng", "Xanh lá", "Xanh dương"};
    /** Trước 0.22.0 lưu ở khóa "accent" theo thứ tự Xanh lá, Xanh dương, Hồng, Tím, Cam. */
    private static final int[] OLD = {6, 7, 2, 2, 1};
    int accent() { return limit(p.getInt("mau", p.contains("accent") ? OLD[limit(p.getInt("accent", 0), OLD.length)] : 2), ACCENTS.length); }
    void accent(int v) { p.edit().putInt("mau", v).apply(); }

    /** Nền phía sau các trang; mục đầu là nền trơn, thẻ kín như trước. */
    static final String[] BACKS = {"Không", "Theo hình nền xe", "Hoàng hôn", "Biển đêm", "Rừng", "Oải hương", "Cát", "Than chì"};
    int back() { return limit(p.getInt("nen-app", 0), BACKS.length); }
    void back(int v) { p.edit().putInt("nen-app", v).apply(); }
    static final String[] PANES = {"Nhẹ", "Vừa", "Nhiều"};
    int pane() { return limit(p.getInt("do-trong", 1), PANES.length); }
    void pane(int v) { p.edit().putInt("do-trong", v).apply(); }

    /** Đổi khi và chỉ khi phần nhìn thấy của lớp nổi đổi: keys là đầu tên các khóa liên quan. */
    String stamp(String... keys) {
        StringBuilder s = new StringBuilder().append(Ui.isLight()).append(theme()).append(accent()).append(Ui.pane()).append(english());
        for (java.util.Map.Entry<String, ?> e : new java.util.TreeMap<String, Object>(p.getAll()).entrySet()) {
            for (String k : keys) if (e.getKey().startsWith(k)) s.append('|').append(e);
        }
        return s.toString();
    }
    boolean widget() { return p.getBoolean("widget", false); }
    void widget(boolean v) { p.edit().putBoolean("widget", v).apply(); }
    int size() { return limit(p.getInt("size", 1), SIZES.length); }
    void size(int v) { p.edit().putInt("size", v).apply(); }
    int x() { return p.getInt("x", 60); }
    int y() { return p.getInt("y", 120); }
    void place(int x, int y) { p.edit().putInt("x", x).putInt("y", y).apply(); }
    /** which: QuickBar.BOTTOM hoặc QuickBar.TOP. */
    boolean bar(int which) { return p.getBoolean("thanh-" + which, true); }
    void bar(int which, boolean v) { p.edit().putBoolean("thanh-" + which, v).apply(); }
    List<String> icons(int which) { return slots("icon-" + which, QuickBar.DEFAULTS[which]); }
    void icons(int which, List<String> v) { slots("icon-" + which, v); }

    /** Icon mới vào trước ô IP, không đổi thứ tự người dùng đã xếp. */
    static List<String> insert(List<String> now, String... ids) {
        for (String id : ids) {
            int ip = now.indexOf("IP");
            if (!now.contains(id) && now.size() < QuickBar.MAX) now.add(ip < 0 ? now.size() : ip, id);
        }
        return now;
    }

    /** Icon mới: chèn một lần vào thanh trên đã tự xếp từ trước, xóa đi thì không chèn lại. */
    void addNew() {
        add("co-ip", "IP");
        add("co-song", "BLUETOOTH", "HOTSPOT", "WIFI");
        add("co-cpu", "CPU", "RAM");
        if (!p.getBoolean("co-carplay", false)) {
            // Chưa sửa phím tắt thì danh sách mặc định đã có sẵn.
            if (p.contains("phim-tat")) {
                List<String> keys = slots("phim-tat", "");
                for (String id : new String[]{"Mở CarPlay", "CarPlay không dây"}) if (!keys.contains(id) && keys.size() < 9) keys.add(id);
                slots("phim-tat", keys);
            }
            p.edit().putBoolean("co-carplay", true).apply();
        }
        if (!p.getBoolean("co-dung-app", false)) {
            if (p.contains("phim-tat")) {
                List<String> keys = slots("phim-tat", "");
                for (String id : new String[]{"Khởi động lại CarPlay", "Dừng app ngầm"}) if (!keys.contains(id) && keys.size() < 12) keys.add(id);
                slots("phim-tat", keys);
            }
            p.edit().putBoolean("co-dung-app", true).apply();
        }
        if (!p.getBoolean("chin-phim-tat", false)) {
            // Trang chủ chỉ hiện 9 phím tắt: giữ hai nút vừa thêm ở 0.25.0, bỏ bớt từ cuối danh sách.
            if (p.contains("phim-tat")) {
                List<String> keys = slots("phim-tat", "");
                for (int i = keys.size() - 1; i >= 0 && keys.size() > 9; i--) {
                    if (!keys.get(i).equals("Khởi động lại CarPlay") && !keys.get(i).equals("Dừng app ngầm")) keys.remove(i);
                }
                slots("phim-tat", keys);
            }
            p.edit().putBoolean("chin-phim-tat", true).apply();
        }
        if (!p.getBoolean("doi-phim-tat", false)) {
            // Hai nút này không còn ở Trang chủ; vẫn thêm lại được trong Sửa.
            if (p.contains("phim-tat")) {
                List<String> keys = slots("phim-tat", "");
                String[][] swap = {{"Rời xe", "Sấy kính trước"}, {"Camera 360", "Tắt màn hình"}};
                for (String[] s : swap) {
                    int at = keys.indexOf(s[0]);
                    if (at < 0) continue;
                    if (keys.contains(s[1])) keys.remove(at);
                    else keys.set(at, s[1]);
                }
                slots("phim-tat", keys);
            }
            p.edit().putBoolean("doi-phim-tat", true).apply();
        }
        if (!p.getBoolean("co-luoi", false)) {
            List<String> below = icons(QuickBar.BOTTOM);
            if (!below.contains("APPS") && below.size() < QuickBar.MAX) below.add(below.indexOf("OPEN") + 1, "APPS");
            icons(QuickBar.BOTTOM, below);
            p.edit().putBoolean("co-luoi", true).apply();
        }
        if (!p.getBoolean("ngoai-troi-canh-gio", false)) {
            List<String> above = icons(QuickBar.TOP);
            if (above.contains("CLOCK") && above.remove("OUTSIDE")) above.add(above.indexOf("CLOCK") + 1, "OUTSIDE");
            icons(QuickBar.TOP, above);
            p.edit().putBoolean("ngoai-troi-canh-gio", true).apply();
        }
        // Từ 0.22.3 chỗ của nút ngôi nhà ở thanh dưới là mũi tên ẩn thanh; nút HUE-EX2 đưa về màn hình chính.
        if (p.getBoolean("bo-nha", false)) return;
        List<String> bottom = icons(QuickBar.BOTTOM);
        bottom.remove("HOME");
        icons(QuickBar.BOTTOM, bottom);
        p.edit().putBoolean("bo-nha", true).apply();
    }

    private void add(String done, String... ids) {
        if (p.getBoolean(done, false)) return;
        icons(QuickBar.TOP, insert(icons(QuickBar.TOP), ids));
        p.edit().putBoolean(done, true).apply();
    }

    /** Thẻ điều khiển trên màn hình chính. */
    boolean card(HomeCards.Kind k) { return p.getBoolean("the-" + k.name(), false); }
    void card(HomeCards.Kind k, boolean v) { p.edit().putBoolean("the-" + k.name(), v).apply(); }
    boolean cards() {
        for (HomeCards.Kind k : HomeCards.Kind.values()) if (card(k)) return true;
        return false;
    }
    /** Độ trong suốt của nền widget: 0 là kín, 100 là chỉ còn chữ. */
    int clear() { return Math.max(0, Math.min(100, p.getInt("the-trong", 60))); }
    void clear(int v) { p.edit().putInt("the-trong", v).apply(); }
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
