package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Environment;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Ghi hình kiểu camera hành trình: khung "dvr" 1920x800 của dịch vụ camera (đủ bốn camera trong một hình)
 * đi thẳng vào bộ mã hóa H.264, cắt thành đoạn 1, 2, 3 hoặc 5 phút. Hết giới hạn dung lượng thì xóa đoạn cũ nhất,
 * trừ các đoạn đã giữ. Tạm dừng khi vào số R để không giành bộ xử lý camera với camera lùi.
 */
final class Recorder {
    static final String DIR = "ghi-hinh";
    static final String KEEP = "giu";
    static final int[] LIMITS_GB = {10, 20, 30, 40};
    private static final long GB = 1024L * 1024 * 1024;
    private static final int WIDTH = 1920, HEIGHT = 800, FPS = 25, BITRATE = 6000000;
    static final int[] MINUTES = {1, 2, 3, 5};
    /** Ước lượng một đoạn, cộng dư 20% vì bộ mã hóa không giữ đúng tốc độ bit. */
    static long segmentBytes(int minutes) { return (long) BITRATE / 8 * minutes * 60 * 6 / 5; }
    /** Chừa lại cho đầu xe dù giới hạn còn chỗ. */
    private static final long SPARE = 500L * 1024 * 1024;
    private static final long NO_PICTURE_MS = 8000, RETRY_MS = 60000, AFTER_REVERSE_MS = 3000;

    private static Recorder one;

    private final Context context;
    private final SharedPreferences p;
    private volatile Thread thread;
    private volatile boolean running;
    private volatile boolean keepCurrent;
    private volatile Surface input;
    private volatile String state = "Đang tắt";
    private volatile File current;
    private long lastTry = -1;
    private long leftReverse;
    private volatile long lastTick;
    private volatile Double kmh;
    /** Phụ đề của đoạn đang ghi, chỉ dùng trên luồng ghi hình. */
    private StringBuilder words = new StringBuilder();

    private Recorder(Context c) {
        context = c.getApplicationContext();
        p = context.getSharedPreferences(DIR, Context.MODE_PRIVATE);
    }

    static synchronized Recorder get(Context c) {
        if (one == null) one = new Recorder(c);
        return one;
    }

    boolean on() { return p.getBoolean("on", false); }

    void on(boolean v) {
        p.edit().putBoolean("on", v).apply();
        lastTry = -1;
        if (!v) stopSoon("Đang tắt");
        else if (!running) state = "Chờ xe bật để ghi";
    }

    int store() { return p.getInt("store", 0); }

    void nextStore() {
        p.edit().putInt("store", (store() + 1) % Math.max(1, stores(context).size())).apply();
        if (running) stopSoon("Đổi chỗ lưu");
        lastTry = -1;
    }

    int limit() { int i = p.getInt("limit", 0); return i < 0 || i >= LIMITS_GB.length ? 0 : i; }
    void nextLimit() { p.edit().putInt("limit", (limit() + 1) % LIMITS_GB.length).apply(); }
    /** Mặc định 3 phút như trước. */
    int minutes() { int i = p.getInt("minutes", 2); return MINUTES[i < 0 || i >= MINUTES.length ? 2 : i]; }
    void nextMinutes() {
        int i = 0;
        while (i < MINUTES.length - 1 && MINUTES[i] != minutes()) i++;
        p.edit().putInt("minutes", (i + 1) % MINUTES.length).apply();
    }
    /** Ghi ngày giờ và tốc độ thành phụ đề .srt cạnh video, nhẹ hơn nhiều so với vẽ lên từng khung hình. */
    boolean subtitles() { return p.getBoolean("phu-de", true); }
    void subtitles(boolean v) { p.edit().putBoolean("phu-de", v).apply(); }

    static File words(File video) { return new File(video.getParentFile(), video.getName().replace(".mp4", ".srt")); }

    /** Một dòng phụ đề cho giây thứ n của đoạn. */
    static String cue(int n, String text) {
        return (n + 1) + "\n" + clock(n) + ",000 --> " + clock(n + 1) + ",000\n" + text + "\n\n";
    }

    private static String clock(int s) { return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60); }

    /** Chữ theo từng giây; giây không có chữ thì null. */
    static java.util.Map<Integer, String> cues(String srt) {
        java.util.Map<Integer, String> m = new java.util.HashMap<Integer, String>();
        for (String block : srt.split("\n\n")) {
            String[] l = block.trim().split("\n");
            if (l.length < 3) continue;
            try { m.put(Integer.parseInt(l[0].trim()) - 1, l[2]); } catch (NumberFormatException ignored) { }
        }
        return m;
    }

    /** Dời và xóa luôn phụ đề đi kèm. */
    static boolean move(File f, File to) {
        if (!f.renameTo(to)) return false;
        words(f).renameTo(words(to));
        return true;
    }

    static boolean erase(File f) {
        words(f).delete();
        return f.delete();
    }

    boolean running() { return running; }
    String state() { return state; }

    /** Chỗ lưu ghi được: [0] là bộ nhớ trong, sau đó là thẻ nhớ và USB đang cắm. */
    static List<File> stores(Context c) {
        List<File> out = new ArrayList<File>();
        File[] dirs = c.getExternalFilesDirs(null);
        for (int i = 0; dirs != null && i < dirs.length; i++) {
            if (dirs[i] == null) continue;
            if (i > 0 && !Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(dirs[i]))) continue;
            out.add(dirs[i]);
        }
        return out;
    }

    String storeName() {
        int n = stores(context).size();
        int i = store();
        if (i == 0) return "Bộ nhớ trong";
        if (i >= n) return "Thẻ nhớ / USB (chưa cắm)";
        return n > 2 ? "Thẻ nhớ / USB " + i : "Thẻ nhớ / USB";
    }

    /** null khi chỗ lưu đã chọn không còn (rút thẻ, rút USB): khi đó không ghi chứ không tự ghi sang chỗ khác. */
    File folder() {
        List<File> s = stores(context);
        return store() < s.size() ? new File(s.get(store()), DIR) : null;
    }

    /** Gọi mỗi vòng đọc xe của dịch vụ nền. */
    synchronized void tick(boolean reverse, Double speed) {
        kmh = speed;
        // Không dùng giờ trên đồng hồ: xe chỉnh giờ lùi lại là ngừng chia đoạn.
        long now = android.os.SystemClock.elapsedRealtime();
        lastTick = now;
        if (reverse) {
            leftReverse = now;
            CameraLink.close();
            if (running) stop("Tạm dừng khi lùi");
            return;
        }
        if (!on() || running || now - leftReverse < AFTER_REVERSE_MS) return;
        // Lần trước hỏng thì chờ 1 phút mới thử lại, trừ khi vừa lùi xong hoặc vừa đổi cài đặt.
        if (lastTry > 0 && now - lastTry < RETRY_MS && leftReverse < lastTry) return;
        Thread t = thread;
        // USB chậm: lần ghi trước còn đang đóng file.
        if (t != null && t.isAlive()) return;
        lastTry = now;
        start();
    }

    private void start() {
        final File dir = folder();
        if (dir == null) { state = "Chưa thấy thẻ nhớ hoặc USB đã chọn"; return; }
        if (!dir.isDirectory() && !dir.mkdirs()) { state = "Không ghi được vào " + storeName(); return; }
        new File(dir, KEEP).mkdirs();
        MediaCodec made = null;
        try {
            made = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, BITRATE);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            made.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            input = made.createInputSurface();
            made.start();
        } catch (Exception e) {
            state = "Đầu xe không mã hóa được video: " + e.getMessage();
            input = null;
            if (made != null) made.release();
            return;
        }
        final MediaCodec codec = made;
        running = true;
        state = "Đang nối camera";
        attachAgain();
        Thread t = new Thread(new Runnable() {
            @Override public void run() { drain(codec, dir); }
        }, "ghi-hinh");
        thread = t;
        t.start();
    }

    /** Nối lại khung nhận hình, ví dụ sau khi ô camera bên (dùng chung khung "dvr") vừa đóng. */
    void attachAgain() {
        final Surface s = input;
        if (!running || s == null || BackgroundService.reversing) return;
        SideCamera.get(context).post(new Runnable() {
            @Override public void run() {
                if (!running || input != s || BackgroundService.reversing) return;
                String error = CameraLink.attach(context, s, true);
                if (error != null && running && input == s) stop("Không nối được camera: " + error);
            }
        });
    }

    /** Từ luồng giao diện: USB chậm thì đóng file mất vài giây, không được làm đứng màn hình. */
    void stopSoon(final String why) {
        state = why;
        new Thread(new Runnable() {
            @Override public void run() { stop(why); }
        }, "dung-ghi").start();
    }

    /** Dừng và chưa ghi lại trong 1 phút, đủ để cài bản mới. */
    synchronized void rest(String why) {
        lastTry = android.os.SystemClock.elapsedRealtime();
        stop(why);
    }

    synchronized void stop(String why) {
        state = why;
        if (!running) return;
        running = false;
        // Trả bộ xử lý camera ngay, không chờ đóng file.
        Surface s = input;
        if (s != null) CameraLink.stop(s);
        Thread t = thread;
        if (t != null && t != Thread.currentThread()) {
            try { t.join(3000); } catch (InterruptedException ignored) { }
        }
        state = why;
    }

    /** Giữ đoạn vừa xong và đoạn đang ghi: không bị xóa khi hết chỗ. */
    String keep() {
        File dir = folder();
        if (dir == null) return "Chưa thấy chỗ lưu";
        File cur = current;
        File last = null;
        for (File f : files(dir)) if (!f.equals(cur)) last = f;
        boolean moved = last != null && move(last, new File(new File(dir, KEEP), last.getName()));
        if (running) keepCurrent = true;
        if (!moved && !running) return "Chưa có đoạn nào để giữ";
        return "Đã giữ " + (moved ? "đoạn vừa ghi" : "") + (moved && running ? " và " : "") + (running ? "đoạn đang ghi" : "");
    }

    private void drain(MediaCodec codec, File dir) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        MediaFormat format = null;
        MediaMuxer muxer = null;
        int track = -1;
        long started = android.os.SystemClock.elapsedRealtime(), segment = 0, frame = 0;
        int second = -1;
        final boolean subtitles = subtitles();
        final SimpleDateFormat day = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US);
        // Đọc một lần mỗi lượt ghi; đổi giữa chừng thì áp dụng từ lần ghi sau.
        final long segmentMs = minutes() * 60000L;
        String error = null;
        try {
            while (running) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastTick > 15000) { error = "Tạm dừng: xe đang nghỉ"; break; }
                if (now - (frame > 0 ? frame : started) > NO_PICTURE_MS) {
                    error = frame > 0 ? "Mất hình từ camera" : "Không nhận được hình từ camera";
                    break;
                }
                int i = codec.dequeueOutputBuffer(info, 100000);
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { format = codec.getOutputFormat(); continue; }
                if (i < 0) continue;
                ByteBuffer b = codec.getOutputBuffer(i);
                boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                if (!config && b != null && info.size > 0 && format != null) {
                    frame = now;
                    boolean key = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    if (key && (muxer == null || now - segment >= segmentMs)) {
                        close(muxer, dir);
                        muxer = null;
                        String room = makeRoom(dir);
                        if (room != null) {
                            error = room;
                            codec.releaseOutputBuffer(i, false);
                            break;
                        }
                        File f = new File(dir, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".mp4");
                        muxer = new MediaMuxer(f.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                        // Khung gửi vào bộ mã hóa bị lộn ngược cả bốn ô. Ô camera bên (TextureView) đã xuôi sẵn, đừng xoay.
                        muxer.setOrientationHint(180);
                        track = muxer.addTrack(format);
                        muxer.start();
                        // Đóng đoạn cũ trên USB chậm mất vài giây, không phải mất hình.
                        frame = android.os.SystemClock.elapsedRealtime();
                        current = f;
                        segment = now;
                        second = -1;
                        state = "Đang ghi vào " + storeName();
                    }
                    if (muxer != null) {
                        b.position(info.offset);
                        b.limit(info.offset + info.size);
                        muxer.writeSampleData(track, b, info);
                        int s = (int) ((now - segment) / 1000);
                        if (subtitles && s > second) {
                            second = s;
                            Double v = kmh;
                            words.append(cue(s, day.format(new Date()) + (v == null ? "" : "   " + Math.round(v) + " km/h")));
                        }
                    }
                }
                codec.releaseOutputBuffer(i, false);
            }
        } catch (Exception e) {
            error = "Lỗi ghi: " + e.getMessage();
        } finally {
            close(muxer, dir);
            try { codec.stop(); } catch (RuntimeException ignored) { }
            codec.release();
            final Surface s = input;
            input = null;
            // Nhả trên luồng camera, sau lần nối đang chạy nếu có.
            if (s != null) SideCamera.get(context).post(new Runnable() {
                @Override public void run() {
                    CameraLink.stop(s);
                    s.release();
                }
            });
            running = false;
            if (error != null) state = error;
        }
    }

    private void close(MediaMuxer m, File dir) {
        File f = current;
        current = null;
        String said = words.toString();
        words = new StringBuilder();
        if (m == null) return;
        boolean ok = true;
        try { m.stop(); } catch (RuntimeException e) { ok = false; }
        m.release();
        if (f == null) return;
        if (!ok || f.length() < 1024) {
            f.delete();
            return;
        }
        if (said.length() > 0) {
            try { Files.write(words(f), said); } catch (java.io.IOException ignored) { }
        }
        if (keepCurrent) {
            keepCurrent = false;
            move(f, new File(new File(dir, KEEP), f.getName()));
        }
    }

    /** Xóa đoạn cũ nhất (không đụng đoạn đã giữ) tới khi đủ chỗ cho một đoạn nữa. null nếu đủ chỗ. */
    String makeRoom(File dir) {
        return makeRoom(dir, LIMITS_GB[limit()] * GB, segmentBytes(minutes()), SPARE);
    }

    static String makeRoom(File dir, long limit, long next, long spare) {
        List<File> loose = files(dir);
        long used = size(loose) + size(files(new File(dir, KEEP)));
        while (used + next > limit || dir.getUsableSpace() < next + spare) {
            if (loose.isEmpty()) return used + next > limit ? "Đầy: đoạn đã giữ chiếm hết giới hạn, hãy xóa bớt" : "Chỗ lưu đã đầy";
            File old = loose.remove(0);
            used -= old.length();
            erase(old);
        }
        return null;
    }

    /** Các file .mp4 trong thư mục, cũ nhất trước (tên là ngày giờ). */
    static List<File> files(File dir) {
        File[] all = dir.listFiles();
        List<File> out = new ArrayList<File>();
        if (all == null) return out;
        for (File f : all) if (f.isFile() && f.getName().endsWith(".mp4")) out.add(f);
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
        });
        return out;
    }

    static long size(List<File> files) {
        long n = 0;
        for (File f : files) n += f.length();
        return n;
    }

    /** Mọi đoạn, mới nhất trước, cả đoạn đã giữ. */
    List<File> all() {
        File dir = folder();
        List<File> out = new ArrayList<File>();
        if (dir == null) return out;
        out.addAll(files(dir));
        out.addAll(files(new File(dir, KEEP)));
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File x, File y) { return y.getName().compareTo(x.getName()); }
        });
        return out;
    }

    private volatile String usage = "";
    private long usageAt = -1;

    /** Giao diện hỏi mỗi 2 giây; USB có hàng trăm file nên đếm ở luồng khác, 10 giây một lần. */
    synchronized String usage() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (usageAt < 0 || now - usageAt > 10000) {
            usageAt = now;
            new Thread("dung-luong") {
                @Override public void run() { usage = count(); }
            }.start();
        }
        return usage;
    }

    private String count() {
        File dir = folder();
        if (dir == null) return "";
        long loose = size(files(dir)), kept = size(files(new File(dir, KEEP)));
        return String.format(Locale.US, "%.1f/%d GB, đã giữ %.1f GB", (loose + kept) / (double) GB, LIMITS_GB[limit()], kept / (double) GB)
            .replace('.', ',');
    }

    static boolean kept(File f) { return KEEP.equals(f.getParentFile().getName()); }

    /** Đổi giữa giữ và không giữ. */
    static boolean toggleKeep(File f) {
        File to = kept(f) ? new File(f.getParentFile().getParentFile(), f.getName()) : new File(new File(f.getParentFile(), KEEP), f.getName());
        to.getParentFile().mkdirs();
        return move(f, to);
    }

    boolean isCurrent(File f) { return f.equals(current); }
}
