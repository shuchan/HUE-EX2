package com.thuattn.ex2;

/** Giữ một nút vô lăng: báo đúng một lần cho mỗi lần giữ. Tách riêng để kiểm thử. */
final class HoldKey {
    static final long HOLD_MS = 1200;
    private long down = -1;
    private boolean fired;

    /** Xe có thể gửi lại "nhấn" khi đang giữ; chỉ lần đầu trả về true. */
    boolean press(long t) {
        // Lần giữ trước đã chạy mà mất tín hiệu thả thì vẫn nhận lần nhấn mới.
        if (down >= 0 && t - down < (fired ? 3000 : 30000)) return false;
        down = t;
        fired = false;
        return true;
    }

    /** Hết thời gian chờ, hoặc xe tự báo đang giữ. */
    boolean held(long t, boolean carSays) {
        if (down < 0 || fired || !carSays && t - down < HOLD_MS) return false;
        fired = true;
        return true;
    }

    /** Trả true nếu lần giữ này đã kích hoạt tính năng. */
    boolean release() {
        boolean was = down >= 0 && fired;
        down = -1;
        fired = false;
        return was;
    }
}
