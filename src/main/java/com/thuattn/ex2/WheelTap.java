package com.thuattn.ex2;

/** Phân biệt bấm một lần, hai lần và giữ nút. Tách riêng để kiểm thử. */
final class WheelTap {
    enum Gesture { NONE, ONE, TWO, HOLD }

    static final long SETTLE_MS = 330;
    private static final long HOLD_MS = 1500;
    private long down = -1;
    private long lastUp;
    private int taps;

    void press(long t) { down = t; }

    /** Xe tự báo đã giữ đủ lâu; lần thả sau đó được bỏ qua. */
    Gesture held() {
        if (down < 0) return Gesture.NONE;
        reset();
        return Gesture.HOLD;
    }

    /** Thả nút mà chưa thấy nhấn (giá trị ban đầu lúc mới kết nối) thì bỏ qua. */
    Gesture release(long t) {
        if (down < 0) return Gesture.NONE;
        long held = t - down;
        down = -1;
        lastUp = t;
        if (held >= HOLD_MS) {
            taps = 0;
            return Gesture.HOLD;
        }
        if (++taps < 2) return Gesture.NONE;
        taps = 0;
        return Gesture.TWO;
    }

    /** Gọi sau khi thả SETTLE_MS: không có lần bấm thứ hai thì đó là bấm một lần. */
    Gesture settle(long t) {
        if (taps != 1 || down >= 0 || t - lastUp < SETTLE_MS) return Gesture.NONE;
        taps = 0;
        return Gesture.ONE;
    }

    void reset() {
        down = -1;
        taps = 0;
    }
}
