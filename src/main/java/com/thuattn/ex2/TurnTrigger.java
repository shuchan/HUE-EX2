package com.thuattn.ex2;

/** Mở camera khi bật xi nhan và đóng sau khi tắt. Tách riêng để kiểm thử. */
final class TurnTrigger {
    static final double SLOW_KMH = 30;
    private boolean opened;
    private long offAt = -1;

    /** on hoặc kmh là null khi không đọc được: giữ nguyên. */
    DriveTrigger.Action update(Boolean on, Double kmh, boolean slowOnly, boolean linger, long now) {
        if (on == null) return DriveTrigger.Action.NONE;
        if (on) {
            offAt = -1;
            if (opened || slowOnly && (kmh == null || kmh >= SLOW_KMH)) return DriveTrigger.Action.NONE;
            opened = true;
            return DriveTrigger.Action.OPEN;
        }
        if (!opened) return DriveTrigger.Action.NONE;
        if (offAt < 0) offAt = now;
        if (now - offAt < (linger ? 5000 : 600)) return DriveTrigger.Action.NONE;
        reset();
        return DriveTrigger.Action.CLOSE;
    }

    /** Camera đang mở vì lý do khác mà xi nhan vẫn bật: từ giờ đóng theo xi nhan. */
    void adopt() {
        opened = true;
        offAt = -1;
    }

    void reset() {
        opened = false;
        offAt = -1;
    }
}
