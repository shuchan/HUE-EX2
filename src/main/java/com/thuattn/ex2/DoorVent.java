package com.thuattn.ex2;

import android.os.Handler;
import android.os.HandlerThread;

/**
 * Mở cửa tự hé kính: cửa nào vừa mở thì hạ kính cửa đó một chút để đóng cửa nhẹ hơn,
 * đóng cửa xong thì kéo kính lên lại ngay. Chỉ chạy khi xe ở số P và đứng yên.
 * Không cần bấm xác nhận (anh Thuật chọn ngày 28/12/2026). Chỉ kéo lên kính do chính tính năng này hạ,
 * và chỉ khi kính vẫn ở mức hé (người dùng đã hạ thêm thì để nguyên).
 */
final class DoorVent {
    static final int LEVEL = 10;
    private static final long GIVE_UP_MS = 15000;
    /** Từ SHUT trở xuống là kính đóng; trên MOST là người dùng đã hạ thêm. Kính hé 10 có thể dừng quá mức một chút. */
    static final int SHUT = 3, MOST = 25;
    static final int NONE = 0, VENT = 1, CLOSE = -1;
    private static final Signals[] DOORS = {Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR};
    static final Signals[] WINDOWS = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};
    private static final Commands.Kind[] KINDS = {Commands.Kind.WINDOW_FL, Commands.Kind.WINDOW_FR, Commands.Kind.WINDOW_RL, Commands.Kind.WINDOW_RR};

    interface Logger { void note(String s); }

    private final Boolean[] lastOpen = new Boolean[4];
    private final boolean[] vented = new boolean[4];
    private final long[] closedAt = new long[4];
    private long seen;
    private Handler sender;

    static Signals[] signals() {
        Signals[] all = new Signals[8];
        System.arraycopy(DOORS, 0, all, 0, 4);
        System.arraycopy(WINDOWS, 0, all, 4, 4);
        return all;
    }

    /**
     * Một lượt: open[i] cửa i đang mở (null = không đọc được), window[i] độ mở kính 0..100.
     * parked null = chưa đọc được số hoặc tốc độ: chờ, không quên kính đã hé.
     * Trả về việc cần làm cho từng kính: VENT, CLOSE hoặc NONE.
     */
    int[] step(Boolean parked, Boolean[] open, Double[] window, long now) {
        seen = now;
        boolean still = Boolean.TRUE.equals(parked);
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            Boolean o = open[i];
            if (o == null) continue;
            Double w = window[i];
            if (Boolean.FALSE.equals(parked)) {
                // Xe chạy: thôi theo dõi, không động vào kính.
                vented[i] = false;
            } else if (o) {
                closedAt[i] = 0;
                if (still && Boolean.FALSE.equals(lastOpen[i]) && w != null && w <= SHUT) {
                    out[i] = VENT;
                    vented[i] = true;
                }
            } else if (vented[i]) {
                if (closedAt[i] == 0) closedAt[i] = now;
                long since = now - closedAt[i];
                if (since > GIVE_UP_MS || (w != null && w > MOST)) vented[i] = false;
                // Kính còn ở 0 là lệnh hé chưa chạy tới (mở rồi đóng cửa thật nhanh): chờ nó hé rồi mới kéo lên.
                // Chỉ kéo một lần: kính tự lùi lại khi vướng tay thì không được kéo tiếp.
                else if (still && w != null && w > SHUT) {
                    out[i] = CLOSE;
                    vented[i] = false;
                }
            }
            if (!vented[i]) closedAt[i] = 0;
            lastOpen[i] = o;
        }
        return out;
    }

    /** Màn hình vừa sáng lại. Chỉ quên khi đã nghỉ lâu: mở cửa cũng làm màn hình sáng, quên ngay thì kính nằm hé mãi. */
    void wake(long now) {
        if (now - seen > 60000) reset();
    }

    void reset() {
        for (int i = 0; i < 4; i++) {
            lastOpen[i] = null;
            vented[i] = false;
            closedAt[i] = 0;
        }
    }

    /** Gọi trên luồng đọc xe. Lệnh kính chờ mô tơ vài giây nên gửi ở luồng riêng để việc theo dõi số R không bị trễ. */
    void run(Snapshot s, final Commands commands, final Logger log, long now) {
        Boolean[] open = new Boolean[4];
        Double[] window = new Double[4];
        for (int i = 0; i < 4; i++) {
            open[i] = s.doorOpen(DOORS[i]);
            window[i] = s.windowValue(WINDOWS[i]);
        }
        boolean moving = !(Snapshot.NONE.equals(s.gear()) || "P".equals(s.gear())) || (s.kmh() != null && s.kmh() > 0);
        int[] todo = step(moving ? Boolean.FALSE : s.parked() ? Boolean.TRUE : null, open, window, now);
        for (int i = 0; i < 4; i++) {
            if (todo[i] == NONE) continue;
            if (sender == null) {
                HandlerThread t = new HandlerThread("he-kinh");
                t.start();
                sender = new Handler(t.getLooper());
            }
            final Commands.Kind k = KINDS[i];
            final int value = todo[i] == VENT ? LEVEL : 0;
            sender.post(new Runnable() {
                @Override public void run() {
                    // Lệnh nằm chờ kính trước chạy xong, lúc tới lượt xe có thể đã đi.
                    if (value > 0 && !commands.parkedNow()) return;
                    log.note((value > 0 ? "Mở cửa, hé kính " : "Đóng cửa, kéo kính ") + k.name() + ": " + commands.send(k, value));
                }
            });
        }
    }
}
