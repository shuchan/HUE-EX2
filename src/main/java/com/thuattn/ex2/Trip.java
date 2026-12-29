package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;

/** Chuyến đang đi: bắt đầu khi lên xe, tính giờ từ lúc rời số P tới lần cuối còn chạy. Tắt màn hình dưới 10 phút vẫn là một chuyến. */
final class Trip {
    private final SharedPreferences p;

    Trip(Context c) { p = c.getSharedPreferences("chuyen", Context.MODE_PRIVATE); }

    void begin() { p.edit().clear().apply(); }

    /** Chưa có mốc đầu thì cần đọc thêm số km và pin. */
    boolean fresh() { return !p.contains("km"); }

    void look(Snapshot s, long now) {
        Double km = s.odoValue(), soc = s.socValue();
        if (fresh() && km != null && soc != null) p.edit().putFloat("km", km.floatValue()).putFloat("pin", soc.floatValue()).apply();
        String g = s.gear();
        if (Snapshot.NONE.equals(g) || g.equals("P")) return;
        long from = p.getLong("tu", 0), to = p.getLong("toi", 0);
        // Đồng hồ xe có thể bị chỉnh lùi khi có mạng.
        if (from == 0 || now < to) p.edit().putLong("tu", now).putLong("toi", now).apply();
        else if (now - to >= 60000) p.edit().putLong("toi", now).apply();
    }

    /** {quãng đường, thời gian, pin đã dùng}. */
    String[] text(Snapshot s) {
        return text(fresh() ? null : p.getFloat("km", 0), fresh() ? null : p.getFloat("pin", 0), s.odoValue(), s.socValue(),
            p.getLong("toi", 0) - p.getLong("tu", 0));
    }

    static String[] text(Float km0, Float soc0, Double km, Double soc, long ms) {
        long min = ms / 60000;
        return new String[]{
            km0 == null || km == null ? Snapshot.NONE : one(km - km0) + " km",
            min < 60 ? min + " phút" : min / 60 + ":" + (min % 60 < 10 ? "0" : "") + min % 60,
            soc0 == null || soc == null ? Snapshot.NONE : one(soc0 - soc) + "%"};
    }

    /** Cắm sạc giữa chuyến thì pin tăng: không hiện số âm. */
    private static String one(double v) { return String.format(new java.util.Locale("vi"), "%.1f", Math.max(0, v)); }
}
