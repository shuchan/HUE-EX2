package com.thuattn.ex2;

import java.util.Arrays;

/** Dùng EQ 6 dải có sẵn trong đầu xe. Nhớ mức gốc trước khi đổi và trả lại khi tắt. */
final class CarEq {
    private static final int CUSTOM = 6;
    private final CarSound car;
    private final SoundStore store;
    private final SoundEngine.Logger logger;
    private String applied = "";
    String state = "Đang tắt";

    CarEq(CarSound car, SoundStore store, SoundEngine.Logger logger) {
        this.car = car;
        this.store = store;
        this.logger = logger;
    }

    void update(Sound s) {
        int[] want = s.carBands();
        String key = Route.NAMES[Route.car(store.route())] + Arrays.toString(want);
        if (key.equals(applied)) return;
        try {
            if (store.before() == null) store.before(encode(car.eqMode(), car.eqBands()));
            car.eq(Route.car(store.route()), CUSTOM, want);
            int[] now = car.eqBands();
            boolean ok = Arrays.equals(want, now) && car.eqMode() == CUSTOM;
            applied = key;
            SoundEngine.status = state = ok ? "Đang chạy bằng EQ của xe" : "Xe không nhận mức EQ";
            logger.note("EQ xe: gửi " + key + ", đọc lại " + Arrays.toString(now) + ", kiểu " + car.eqMode());
        } catch (Exception e) {
            applied = key;
            SoundEngine.status = state = "Lỗi EQ của xe";
            logger.note("EQ xe lỗi: " + SoundEngine.reason(e));
            car.close();
        }
    }

    /** restore = false khi app chỉ bị đóng tạm (cập nhật, tắt màn hình). */
    void stop(boolean restore) {
        applied = "";
        String old = store.before();
        if (!restore || old == null) return;
        try {
            int[] v = decode(old);
            car.eq(Route.CAR_REOPEN_MODE, v[0], Arrays.copyOfRange(v, 1, v.length));
            store.before(null);
            logger.note("EQ xe: trả lại mức gốc " + old);
        } catch (Exception e) {
            logger.note("EQ xe: chưa trả lại được mức gốc: " + SoundEngine.reason(e));
        }
        SoundEngine.status = "Đang tắt";
    }

    static String encode(int mode, int[] bands) {
        StringBuilder b = new StringBuilder().append(mode);
        for (int v : bands) b.append(',').append(v);
        return b.toString();
    }

    static int[] decode(String s) {
        String[] p = s.split(",");
        int[] v = new int[p.length];
        for (int i = 0; i < p.length; i++) v[i] = Integer.parseInt(p[i]);
        return v;
    }
}
