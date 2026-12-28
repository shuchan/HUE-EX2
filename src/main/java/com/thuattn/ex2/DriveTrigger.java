package com.thuattn.ex2;

/** Quyết định lúc nào mở và đóng camera, tách riêng để kiểm thử. */
final class DriveTrigger {
    enum Action { NONE, OPEN, CLOSE }

    private static final double OPEN_MAX_KMH = 5;
    private static final double CLOSE_MIN_KMH = 15;
    private String last;
    private boolean opened;

    /** gear là "--" hoặc speed là null khi không đọc được: giữ nguyên, không làm gì. */
    Action update(String gear, Double kmh) {
        if (Snapshot.NONE.equals(gear) || kmh == null) return Action.NONE;
        String before = last;
        last = gear;
        if ("D".equals(gear) && ("P".equals(before) || "R".equals(before)) && kmh <= OPEN_MAX_KMH) {
            opened = true;
            return Action.OPEN;
        }
        if (opened && kmh >= CLOSE_MIN_KMH) {
            opened = false;
            return Action.CLOSE;
        }
        if (!"D".equals(gear)) opened = false;
        return Action.NONE;
    }

    /** Quên số cũ sau khi xe ngủ, để không mở camera nhầm lúc đang chạy. */
    void reset() {
        last = null;
        opened = false;
    }
}
