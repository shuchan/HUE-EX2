package com.thuattn.ex2;

/** Một lần đọc. ok chỉ đúng khi có số thật và status chấp nhận được. */
public final class Reading {
    public final boolean ok;
    public final double value;
    public final String raw;

    private Reading(boolean ok, double value, String raw) {
        this.ok = ok;
        this.value = value;
        this.raw = raw;
    }

    public static Reading of(Object v, int status) {
        return of(v, status, false);
    }

    /** allow3: tín hiệu đã thấy đổi đúng trên xe thật dù đầu xe gắn status 3. */
    public static Reading of(Object v, int status, boolean allow3) {
        Double n = null;
        if (v instanceof Number) n = ((Number) v).doubleValue();
        else if (v instanceof Boolean) n = ((Boolean) v) ? 1.0 : 0.0;
        boolean ok = (status == 0 || (allow3 && status == 3)) && n != null && !n.isNaN() && !n.isInfinite();
        String raw = String.valueOf(v) + (status == 0 ? "" : " [status=" + status + "]");
        return new Reading(ok, ok ? n : 0, raw);
    }

    public static Reading error(String why) {
        return new Reading(false, 0, "lỗi: " + why);
    }
}
