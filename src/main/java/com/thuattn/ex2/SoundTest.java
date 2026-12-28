package com.thuattn.ex2;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;

/** Lần lượt làm nhỏ tiếng bằng từng cách rồi trả lại, để người dùng nghe xem cách nào có tác dụng. Chỉ giảm, không tăng âm. */
final class SoundTest {
    interface Progress {
        /** route = -1 khi xong. */
        void step(int route, boolean low);
    }

    private final Context context;
    private final StringBuilder log = new StringBuilder();
    private volatile boolean cancelled;

    SoundTest(Context context) {
        this.context = context;
    }

    void cancel() { cancelled = true; }

    void run(Progress p) {
        // Chờ dịch vụ nền gỡ EQ đang chạy và trả mức gốc.
        pause(1500);
        SoundStore store = new SoundStore(context);
        CarSound car = new CarSound(context);
        SoundEngine engine = new SoundEngine(context, new SoundEngine.Logger() {
            @Override public void note(String s) { log.append(s).append('\n'); }
            @Override public void detail(String s) { log.append(s).append('\n'); }
        });
        int mode = 6;
        int[] bands = null;
        try {
            // Nếu HUE-EX2 đang giữ mức gốc thì dùng mức đó, không lấy mức app đã đổi.
            int[] old = store.before() == null ? CarEq.decode(CarEq.encode(car.eqMode(), car.eqBands())) : CarEq.decode(store.before());
            mode = old[0];
            bands = java.util.Arrays.copyOfRange(old, 1, old.length);
        } catch (Exception e) {
            log.append("Không đọc được EQ xe: ").append(SoundEngine.reason(e)).append('\n');
        }
        engine.report(true);
        for (int r = 0; r < Route.NAMES.length && !cancelled; r++) {
            p.step(r, true);
            try {
                if (Route.isCar(r)) {
                    if (bands != null) car.eq(r, 6, new int[]{-10, -10, -10, -10, -10, -10});
                    log.append(Route.NAMES[r]).append(": đã gửi\n");
                } else {
                    log.append(Route.NAMES[r]).append(": gắn ").append(engine.mute(r)).append(" phiên\n");
                    engine.report(true);
                }
            } catch (Exception e) {
                log.append(Route.NAMES[r]).append(" lỗi: ").append(SoundEngine.reason(e)).append('\n');
            }
            pause(4000);
            engine.stop();
            restore(car, r, mode, bands);
            p.step(r, false);
            pause(2500);
        }
        restore(car, Route.CAR_REOPEN_MODE, mode, bands);
        car.close();
        save();
        p.step(-1, false);
    }

    private void restore(CarSound car, int route, int mode, int[] bands) {
        if (bands == null || !Route.isCar(route)) return;
        try {
            car.eq(route, mode, bands);
        } catch (Exception e) {
            log.append("Không trả lại được EQ xe: ").append(SoundEngine.reason(e)).append('\n');
        }
    }

    void chosen(String s) {
        log.append("Người dùng chọn: ").append(s).append('\n');
        save();
    }

    private void save() {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) return;
        try {
            FileOutputStream o = new FileOutputStream(new File(dir, "do-am-thanh.txt"));
            try {
                o.write(log.toString().getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (java.io.IOException e) {
            android.util.Log.w("HueEx2", "Không lưu được kết quả dò", e);
        }
    }

    private void pause(long ms) {
        for (long t = 0; t < ms && !cancelled; t += 100) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                cancelled = true;
            }
        }
    }
}
