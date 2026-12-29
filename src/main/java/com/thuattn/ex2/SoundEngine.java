package com.thuattn.ex2;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Gắn bộ xử lý DynamicsProcessing (có từ Android 9) vào từng app đang phát nhạc.
 * Gọi qua reflection vì android.jar dùng để build là API 23. Chỉ dùng trên một luồng.
 */
final class SoundEngine {
    private static final String DP = "android.media.audiofx.DynamicsProcessing";
    private static final int STEPS = 48;

    interface Logger {
        void note(String s);
        void detail(String s);
    }

    /** Phiên đang được xử lý, cho cột sóng; -1 khi không có nhạc. */
    static volatile int session = -1;
    static volatile String status = "Đang tắt";

    private final Context context;
    private final Logger logger;
    private final Map<Integer, AudioEffect> active = new HashMap<Integer, AudioEffect>();
    private final TreeSet<Integer> refused = new TreeSet<Integer>();
    private final TreeSet<Integer> previous = new TreeSet<Integer>();
    /** Phiên vừa gắn và số nấc đã lên. SmartTube mở phiên mới cho mỗi video, gắn đủ mức ngay giữa bài là tiếng vọt lên đột ngột. */
    private final Map<Integer, Integer> fade = new HashMap<Integer, Integer>();
    private static final int FADE_STEPS = 15;
    private String heard = "";
    private long askAt;
    private boolean twice;
    private String applied = "";
    private String reported = "";

    SoundEngine(Context context, Logger logger) {
        this.context = context;
        this.logger = logger;
    }

    /** Ghi một lần cho mỗi nhóm app phát nhạc: nhạc đi đường nào và hiệu ứng nào đang gắn. */
    void report(boolean force) {
        try {
            TreeSet<String> players = new TreeSet<String>();
            TreeSet<Integer> pids = new TreeSet<Integer>();
            players(players, pids);
            String key = players + "/" + active.keySet();
            if (key.equals(reported) && !force) return;
            reported = key;
            StringBuilder b = new StringBuilder("App đang phát: ").append(players).append('\n');
            android.app.ActivityManager am = (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            for (android.app.ActivityManager.RunningAppProcessInfo p : am.getRunningAppProcesses()) {
                b.append(p.pid).append('=').append(p.processName).append(' ');
            }
            b.append('\n');
            for (Map.Entry<Integer, AudioEffect> e : active.entrySet()) {
                b.append("phiên ").append(e.getKey()).append(": bật ").append(e.getValue().getEnabled())
                 .append(", có quyền ").append(e.getValue().hasControl()).append('\n');
            }
            String table = dump();
            if (active.isEmpty()) {
                int[] ids = Sound.playing(table, android.os.Process.myPid());
                session = ids.length == 0 ? -1 : ids[ids.length - 1];
            }
            logger.detail(b.append(table).toString());
        } catch (Exception e) {
            logger.detail("Không ghi được chi tiết: " + reason(e));
        }
    }

    static String reason(Exception e) {
        return String.valueOf(e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e);
    }

    /** Đang lên dần thì gọi update dày hơn, xem FADE_MS. */
    boolean fading() { return !fade.isEmpty(); }
    static final int FADE_MS = 100;

    private void fadeStep(Sound s) throws Exception {
        for (Integer id : new TreeSet<Integer>(fade.keySet())) {
            int n = fade.get(id);
            apply(active.get(id), s, s.gain, (float) n / FADE_STEPS);
            if (n >= FADE_STEPS) fade.remove(id);
            else fade.put(id, n + 1);
        }
    }

    void update(Sound s, int route) {
        try {
            if (fading()) {
                fadeStep(s);
                return;
            }
            if (calling()) {
                attach(new int[0]);
                askAt = 0;
                status = "Đang gọi điện: EQ tạm nghỉ";
                return;
            }
            // Đọc bảng của AudioFlinger từng làm audioserver của xe dừng (mất tiếng), nên chỉ đọc khi danh sách phát đổi
            // (hai lần liền, xem Sound.choose), còn lại 10 giây một lần.
            TreeSet<String> now = new TreeSet<String>();
            players(now, new TreeSet<Integer>());
            long at = android.os.SystemClock.elapsedRealtime();
            if (!now.toString().equals(heard)) {
                heard = now.toString();
                askAt = 0;
                twice = true;
            }
            if (at >= askAt) {
                // Nhạc Bluetooth không báo qua AudioManager nên phải xem bảng của AudioFlinger đều đặn.
                if (route == Route.AUTO && !Phone.look(context).connected) {
                    attach(new int[0]);
                    previous.clear();
                } else if (route == Route.TRACKS || route == Route.AUTO) {
                    String table = dump();
                    int[] playing = Sound.playing(table, route == Route.AUTO ? added() : java.util.Collections.singleton(android.os.Process.myPid()));
                    attach(Sound.choose(playing, previous, active.keySet(), Sound.allSessions(table)));
                    previous.clear();
                    for (int p : playing) previous.add(p);
                } else {
                    attach(find(route, route == Route.GLOBAL ? "" : dump()));
                }
                askAt = twice ? 0 : at + (route == Route.AUTO && attached() ? 60000 : 10000);
                twice = false;
            }
            String code = s.encode();
            if (!code.equals(applied)) {
                for (Map.Entry<Integer, AudioEffect> e : active.entrySet()) {
                    if (!fade.containsKey(e.getKey())) apply(e.getValue(), s, s.gain, 1);
                }
                applied = code;
            }
            fadeStep(s);
            status = active.isEmpty() ? "Đang chờ nhạc từ CarPlay hoặc app trên xe" : "Đang chạy, " + active.size() + " luồng nhạc";
        } catch (Exception e) {
            fail("Lỗi EQ", e);
        }
    }

    boolean attached() { return !active.isEmpty(); }

    /** App cài thêm đã đi qua EQ của xe, gắn nữa là chỉnh hai lần. */
    private TreeSet<Integer> added() {
        TreeSet<Integer> out = new TreeSet<Integer>();
        out.add(android.os.Process.myPid());
        android.app.ActivityManager am = (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        for (android.app.ActivityManager.RunningAppProcessInfo p : am.getRunningAppProcesses()) {
            if (p.uid >= android.os.Process.FIRST_APPLICATION_UID) out.add(p.pid);
        }
        return out;
    }

    private static int[] find(int route, String dump) {
        if (route == Route.GLOBAL) return new int[]{0};
        return route == Route.ALL_SESSIONS ? Sound.allSessions(dump) : Sound.playing(dump, android.os.Process.myPid());
    }

    /** Thử một cách: giảm mạnh âm lượng qua bộ xử lý. Trả về số phiên gắn được. */
    int mute(int route) throws Exception {
        attach(find(route, route == Route.GLOBAL ? "" : dump()));
        for (AudioEffect e : active.values()) apply(e, new Sound(), -24, 1);
        return active.size();
    }

    private void attach(int[] want) throws Exception {
        TreeSet<Integer> before = new TreeSet<Integer>(active.keySet());
        TreeSet<Integer> keep = new TreeSet<Integer>();
        for (int id : want) keep.add(id);
        for (Integer id : new TreeSet<Integer>(active.keySet())) {
            if (keep.contains(id)) continue;
            fade.remove(id);
            active.remove(id).release();
        }
        for (int id : want) {
            if (active.containsKey(id)) continue;
            try {
                active.put(id, create(id));
                fade.put(id, 0);
            } catch (Exception e) {
                // Một phiên không gắn được thì vẫn dùng các phiên còn lại.
                if (refused.add(id)) logger.note("EQ: phiên " + id + " không gắn được: " + reason(e));
            }
        }
        session = active.isEmpty() ? -1 : active.keySet().iterator().next();
        if (!before.equals(active.keySet())) logger.note("EQ: đang gắn vào phiên " + active.keySet());
    }

    void stop() {
        if (active.isEmpty()) return;
        for (AudioEffect e : active.values()) e.release();
        active.clear();
        fade.clear();
        askAt = 0;
        applied = "";
        session = -1;
    }

    private void fail(String what, Exception e) {
        String text = what + ": " + reason(e);
        if (!text.equals(status)) logger.note(text);
        stop();
        askAt = 0;
        status = text;
    }

    /** Có tiếng cuộc gọi đang phát, kể cả cuộc gọi qua CarPlay. */
    private boolean calling() throws Exception {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        for (Object c : (List<?>) AudioManager.class.getMethod("getActivePlaybackConfigurations").invoke(am)) {
            AudioAttributes a = (AudioAttributes) c.getClass().getMethod("getAudioAttributes").invoke(c);
            if (a.getUsage() == AudioAttributes.USAGE_VOICE_COMMUNICATION) return true;
        }
        return false;
    }

    /** Các app đang phát với mục đích nghe nhạc hoặc phim; bỏ qua chỉ đường và tiếng hệ thống. */
    private void players(TreeSet<String> players, TreeSet<Integer> pids) throws Exception {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        List<?> list = (List<?>) AudioManager.class.getMethod("getActivePlaybackConfigurations").invoke(am);
        for (Object c : list) {
            Class<?> k = c.getClass();
            AudioAttributes a = (AudioAttributes) k.getMethod("getAudioAttributes").invoke(c);
            if (a.getUsage() != AudioAttributes.USAGE_MEDIA && a.getUsage() != AudioAttributes.USAGE_GAME) continue;
            int pid = (Integer) k.getMethod("getClientPid").invoke(c);
            if (pid <= 0 || pid == android.os.Process.myPid()) continue;
            pids.add(pid);
            players.add(pid + ":" + k.getMethod("getPlayerInterfaceId").invoke(c));
        }
    }

    private static String dump() throws Exception {
        final IBinder b = (IBinder) Class.forName("android.os.ServiceManager")
            .getMethod("getService", String.class).invoke(null, "media.audio_flinger");
        final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
        final Throwable[] error = new Throwable[1];
        // Ghi ở luồng khác để ống dẫn không đầy rồi treo.
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try {
                    b.dump(pipe[1].getFileDescriptor(), new String[0]);
                } catch (Throwable e) {
                    error[0] = e;
                } finally {
                    try {
                        pipe[1].close();
                    } catch (java.io.IOException ignored) {
                        // Bên đọc sẽ thấy hết dữ liệu.
                    }
                }
            }
        });
        t.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pipe[0]);
        try {
            byte[] buf = new byte[8192];
            for (int n = in.read(buf); n > 0; n = in.read(buf)) out.write(buf, 0, n);
        } finally {
            in.close();
        }
        t.join(1000);
        if (error[0] != null) throw new IllegalStateException("không đọc được danh sách phiên: " + error[0]);
        return out.toString("UTF-8");
    }

    private static Class<?> inner(String name) throws Exception { return Class.forName(DP + "$" + name); }

    private static double edge(int i) { return 30 * Math.pow(20000.0 / 30, i / (STEPS - 1.0)); }

    private static AudioEffect create(int id) throws Exception {
        Class<?> builder = inner("Config$Builder");
        Object b = builder.getConstructor(int.class, int.class, boolean.class, int.class, boolean.class, int.class,
            boolean.class, int.class, boolean.class).newInstance(0, 2, true, STEPS, true, 1, false, 0, true);
        // Khung dài để tách được các dải trầm 31 và 63 Hz.
        builder.getMethod("setPreferredFrameDuration", float.class).invoke(b, 40f);
        Object config = builder.getMethod("build").invoke(b);
        return (AudioEffect) Class.forName(DP).getConstructor(int.class, int.class, inner("Config"))
            .newInstance(0, id, config);
    }

    /** part: 0 = phẳng, 1 = đủ mức. */
    private static void apply(AudioEffect e, Sound s, float gain, float part) throws Exception {
        Class<?> dp = e.getClass();
        Class<?> eqBand = inner("EqBand");
        java.lang.reflect.Method setBand = dp.getMethod("setPreEqBandAllChannelsTo", int.class, eqBand);
        double from = 20;
        for (int i = 0; i < STEPS; i++) {
            float level = (float) s.at(Math.sqrt(from * edge(i))) * part;
            setBand.invoke(e, i, eqBand.getConstructor(boolean.class, float.class, float.class)
                .newInstance(true, (float) edge(i), level));
            from = edge(i);
        }
        float ratio = s.compress == 2 ? 4f : 2f;
        float makeup = (s.compress == 0 ? 0f : s.compress == 1 ? 3f : 5f) * part;
        Class<?> mbc = inner("MbcBand");
        Object band = mbc.getConstructor(boolean.class, float.class, float.class, float.class, float.class, float.class,
            float.class, float.class, float.class, float.class, float.class)
            .newInstance(s.compress > 0, 20000f, 10f, 120f, ratio, -24f, 6f, -90f, 1f, 0f, makeup);
        dp.getMethod("setMbcBandAllChannelsTo", int.class, mbc).invoke(e, 0, band);
        // Chặn đỉnh để tăng dB không làm vỡ tiếng.
        Class<?> lim = inner("Limiter");
        Object limiter = lim.getConstructor(boolean.class, boolean.class, int.class, float.class, float.class,
            float.class, float.class, float.class).newInstance(true, true, 0, 1f, 60f, 10f, -1f, 0f);
        dp.getMethod("setLimiterAllChannelsTo", lim).invoke(e, limiter);
        dp.getMethod("setInputGainAllChannelsTo", float.class).invoke(e, gain * part);
        e.setEnabled(true);
    }
}
