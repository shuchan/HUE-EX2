package com.thuattn.ex2;

import android.content.Context;
import android.media.AudioManager;
import android.view.KeyEvent;

/** Các việc tự làm theo trạng thái xe: giữ gió trong, dừng nhạc khi mở cửa, giới hạn âm lượng lúc khởi động. Chạy trên worker. */
final class Habits {
    interface Logger { void note(String s); }

    private static final long RETRY_MS = 10000;
    private final Context context;
    private final Memory memory;
    private final Commands commands;
    private final Logger logger;
    private int outside;
    private int fails;
    private long next;
    private String doors = Snapshot.NONE;
    private boolean aired;
    private long freshNext;
    private int freshFails;

    Habits(Context context, Memory memory, Commands commands, Logger logger) {
        this.context = context;
        this.memory = memory;
        this.commands = commands;
        this.logger = logger;
    }

    void step(Snapshot s, long now) {
        boolean airing = memory.fresh() && s.windows().startsWith("Mở");
        if (memory.fresh()) fresh(s, now);
        if (memory.recirc() && !airing && !(memory.fresh() && aired)) recirc(s, now);
        if (memory.doorPause()) door(s);
    }

    /** Chờ ba lần đọc liền để không tranh với xe đang đổi chế độ; ba lần hỏng thì thôi tới khi bật lại điều hòa. */
    private void recirc(Snapshot s, long now) {
        if (Boolean.FALSE.equals(s.flag(Signals.HVAC_POWER))) {
            fails = 0;
            outside = 0;
        }
        boolean wrong = Boolean.TRUE.equals(s.flag(Signals.HVAC_POWER)) && Boolean.FALSE.equals(s.flag(Signals.HVAC_RECIRC));
        outside = wrong ? outside + 1 : 0;
        if (outside < 3 || fails >= 3 || now < next) return;
        String r = commands.send(Commands.Kind.RECIRC, 1);
        fails = r.equals(Commands.DONE) ? 0 : fails + 1;
        next = now + RETRY_MS;
        logger.note("Giữ gió trong: " + r);
    }

    /** Mở kính thì lấy gió ngoài; đóng hết thì trả lại gió trong nếu chính app đã đổi. */
    private void fresh(Snapshot s, long now) {
        boolean closed = s.windows().startsWith("Đóng");
        if (closed) freshFails = 0;
        if (now < freshNext) return;
        Boolean inside = s.flag(Signals.HVAC_RECIRC);
        // Đang mở cửa thì chờ: "Mở cửa tự hé kính" chỉ hé một lát rồi kéo lên.
        boolean open = s.windows().startsWith("Mở") && !s.doors().startsWith("Mở");
        if (open && Boolean.TRUE.equals(inside) && !aired && freshFails < 3) {
            // Hạ kính thường tắt luôn điều hòa: vẫn đổi cửa gió, nhưng không để xe vì thế mà bật quạt lên.
            boolean idle = Boolean.FALSE.equals(s.flag(Signals.HVAC_POWER));
            String r = commands.send(Commands.Kind.RECIRC, 0);
            if (idle && Boolean.TRUE.equals(commands.on(Commands.Kind.POWER))) commands.send(Commands.Kind.POWER, 0);
            aired = r.equals(Commands.DONE);
            freshFails = aired ? 0 : freshFails + 1;
            freshNext = now + RETRY_MS;
            logger.note("Mở kính, lấy gió ngoài" + (idle ? " (điều hòa đang tắt)" : "") + ": " + r);
        } else if (closed && aired) {
            aired = false;
            if (Boolean.FALSE.equals(inside)) logger.note("Đóng kính, trả lại gió trong: " + commands.send(Commands.Kind.RECIRC, 1));
        }
    }

    private void door(Snapshot s) {
        String now = s.doors();
        if (Snapshot.NONE.equals(now)) return;
        boolean opened = doors.startsWith("Đóng") && now.startsWith("Mở");
        doors = now;
        if (!opened || s.kmh() == null || s.kmh() > 3) return;
        // Chờ app nối của hãng có thể mất vài giây, không để chặn việc theo dõi số R.
        new Thread("dung-nhac") {
            @Override public void run() {
                String error = pause(context);
                logger.note("Mở cửa, đã gửi lệnh dừng nhạc" + (error == null ? "" : "; CarPlay: " + error));
            }
        }.start();
    }

    void reset() {
        doors = Snapshot.NONE;
        aired = false;
        freshFails = 0;
        outside = 0;
        fails = 0;
    }

    /** Chạy trên luồng nền. Trả về lỗi khi dừng nhạc CarPlay, null nếu đã gửi được. */
    static String pause(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
        CarMusic m = CarMusic.now(c);
        if (m != null && m.playing) CarMusic.press(CarMusic.PAUSE);
        return WirelessCarPlay.stopMusic(c);
    }

    /** Chỉ giảm, không bao giờ tăng. false = chưa đọc được, thử lại sau. */
    static boolean cap(CarSound sound, int percent, Logger logger) {
        int[] v = sound.volume();
        if (v == null) return false;
        int limit = limit(v[1], percent);
        if (v[0] <= limit) return true;
        boolean ok = sound.volume(limit);
        logger.note("Âm lượng lúc khởi động " + v[0] + " -> " + limit + "/" + v[1] + (ok ? "" : ": xe không nhận"));
        return ok;
    }

    static int limit(int max, int percent) { return Math.max(1, max * percent / 100); }
}
