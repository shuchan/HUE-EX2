package com.thuattn.ex2;

import android.os.Handler;
import android.os.HandlerThread;

/**
 * Mở cửa tự hé kính: cửa nào vừa mở thì hạ kính cửa đó một chút để đóng cửa nhẹ hơn,
 * đóng cửa xong 2 giây thì kéo kính lên lại. Chỉ chạy khi xe ở số P và đứng yên.
 * Không cần bấm xác nhận (anh Thuật chọn ngày 28/12/2026). Chỉ kéo lên kính do chính tính năng này hạ,
 * và chỉ khi kính vẫn ở mức hé (người dùng đã hạ thêm thì để nguyên).
 */
final class DoorVent {
    static final int LEVEL = 10;
    static final long CLOSE_AFTER_MS = 2000;
    static final int NONE = 0, VENT = 1, CLOSE = -1;
    private static final Signals[] DOORS = {Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR};
    static final Signals[] WINDOWS = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};
    private static final Commands.Kind[] KINDS = {Commands.Kind.WINDOW_FL, Commands.Kind.WINDOW_FR, Commands.Kind.WINDOW_RL, Commands.Kind.WINDOW_RR};

    interface Logger { void note(String s); }

    private final Boolean[] lastOpen = new Boolean[4];
    private final boolean[] vented = new boolean[4];
    private final long[] closedAt = new long[4];
    private Handler sender;

    static Signals[] signals() {
        Signals[] all = new Signals[8];
        System.arraycopy(DOORS, 0, all, 0, 4);
        System.arraycopy(WINDOWS, 0, all, 4, 4);
        return all;
    }

    /**
     * Một lượt: open[i] cửa i đang mở (null = không đọc được), window[i] độ mở kính 0..100.
     * Trả về việc cần làm cho từng kính: VENT, CLOSE hoặc NONE.
     */
    int[] step(boolean parked, Boolean[] open, Double[] window, long now) {
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            Boolean o = open[i];
            if (o == null) continue;
            if (!parked) {
                // Xe chạy: thôi theo dõi, không động vào kính.
                vented[i] = false;
                closedAt[i] = 0;
            } else if (Boolean.FALSE.equals(lastOpen[i]) && o && window[i] != null && window[i] <= 3) {
                out[i] = VENT;
                vented[i] = true;
                closedAt[i] = 0;
            } else if (Boolean.TRUE.equals(lastOpen[i]) && !o && vented[i]) {
                closedAt[i] = now;
            } else if (o) {
                closedAt[i] = 0;
            } else if (closedAt[i] > 0 && now - closedAt[i] >= CLOSE_AFTER_MS) {
                closedAt[i] = 0;
                vented[i] = false;
                if (window[i] != null && window[i] > 3 && window[i] <= LEVEL + 5) out[i] = CLOSE;
            }
            lastOpen[i] = o;
        }
        return out;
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
        int[] todo = step(s.parked(), open, window, now);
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
                    log.note((value > 0 ? "Mở cửa, hé kính " : "Đóng cửa, kéo kính ") + k.name() + ": " + commands.send(k, value));
                }
            });
        }
    }
}
