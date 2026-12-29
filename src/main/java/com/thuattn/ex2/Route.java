package com.thuattn.ex2;

/** Các cách đưa EQ vào âm thanh. Chưa biết trước cách nào có tác dụng nên phải thử trên xe. */
final class Route {
    static final int CAR_BANDS_THEN_MODE = 0;
    static final int CAR_REOPEN_MODE = 1;
    static final int CAR_BAND_FREQ = 2;
    static final int CAR_BAND_LEVEL = 3;
    static final int TRACKS = 4;
    static final int ALL_SESSIONS = 5;
    static final int GLOBAL = 6;
    /** Đã nghe trên xe 29/12/2026: SmartTube chỉ nhỏ tiếng với bốn cách Xe, CarPlay chỉ với App A. Nên chạy cả hai, mỗi bên lo nhạc của mình. */
    static final int AUTO = 7;
    static final String[] NAMES = {"Xe A", "Xe B", "Xe C", "Xe D", "App A", "App B", "App C", "Tự động"};

    private Route() { }

    static boolean isCar(int r) { return r <= CAR_BAND_LEVEL; }

    /** Cách gửi tới EQ của xe. */
    static int car(int r) { return r == AUTO ? CAR_REOPEN_MODE : r; }
}
