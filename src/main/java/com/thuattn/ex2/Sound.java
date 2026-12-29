package com.thuattn.ex2;

import java.util.Arrays;
import java.util.Locale;

/** Thiết lập âm thanh và đường cong tính ra từ đó. Không phụ thuộc Android để kiểm thử được. */
final class Sound {
    static final int[] FREQS = {31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    static final int LIMIT = 6;
    static final int[] BASS_HZ = {80, 120, 200};
    static final String[] PRESETS = {"Phẳng", "Trầm ấm", "Giọng hát", "Sôi động"};
    private static final int[][] SHAPES = {
        {0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
        {4, 4, 3, 1, 0, 0, -1, -1, 0, 0},
        {-3, -2, -1, 1, 2, 3, 3, 2, 1, 0},
        {4, 3, 1, 0, -1, 0, 1, 2, 3, 4}};

    final int[] bands = new int[FREQS.length];
    int bass;
    int treble;
    int gain;
    /** Vị trí trong BASS_HZ. */
    int bassPoint = 1;
    /** 0 = tắt, 1 = nhẹ, 2 = mạnh. */
    int compress;

    static Sound preset(int i) {
        Sound s = new Sound();
        System.arraycopy(SHAPES[i], 0, s.bands, 0, s.bands.length);
        return s;
    }

    String encode() {
        StringBuilder b = new StringBuilder();
        for (int v : bands) b.append(v).append(',');
        return b.append(bass).append(',').append(treble).append(',').append(gain).append(',')
            .append(bassPoint).append(',').append(compress).toString();
    }

    /** null nếu chuỗi hỏng. Giá trị ngoài khoảng bị kéo về giới hạn. */
    static Sound decode(String text) {
        String[] p = text == null ? new String[0] : text.split(",");
        if (p.length != FREQS.length + 5) return null;
        Sound s = new Sound();
        try {
            for (int i = 0; i < FREQS.length; i++) s.bands[i] = clamp(Integer.parseInt(p[i]), -LIMIT, LIMIT);
            int n = FREQS.length;
            s.bass = clamp(Integer.parseInt(p[n]), -LIMIT, LIMIT);
            s.treble = clamp(Integer.parseInt(p[n + 1]), -LIMIT, LIMIT);
            s.gain = clamp(Integer.parseInt(p[n + 2]), -LIMIT, LIMIT);
            s.bassPoint = clamp(Integer.parseInt(p[n + 3]), 0, BASS_HZ.length - 1);
            s.compress = clamp(Integer.parseInt(p[n + 4]), 0, 2);
        } catch (NumberFormatException e) {
            return null;
        }
        return s;
    }

    static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }

    /** Mức chỉnh (dB) tại một tần số, chưa gồm độ lợi chung. */
    double at(double hz) {
        double e;
        int last = FREQS.length - 1;
        if (hz <= FREQS[0]) {
            e = bands[0];
        } else if (hz >= FREQS[last]) {
            e = bands[last];
        } else {
            int i = 0;
            while (hz > FREQS[i + 1]) i++;
            double t = Math.log(hz / FREQS[i]) / Math.log((double) FREQS[i + 1] / FREQS[i]);
            t = t * t * (3 - 2 * t);
            e = bands[i] + (bands[i + 1] - bands[i]) * t;
        }
        double low = hz / BASS_HZ[bassPoint];
        double high = hz / 6000;
        e += bass / (1 + low * low) + treble * high * high / (1 + high * high);
        return Math.max(-12, Math.min(12, e));
    }

    /** Tần số EQ gốc của đầu xe IHU629G, đọc từ xe ngày 27/12/2026; mỗi dải từ -10 đến 10. */
    static final int[] CAR_HZ = {40, 80, 500, 1000, 5000, 16000};

    int[] carBands() {
        int[] v = new int[CAR_HZ.length];
        for (int i = 0; i < v.length; i++) v[i] = clamp((int) Math.round(at(CAR_HZ[i]) + gain), -10, 10);
        return v;
    }

    static String db(int v) { return String.format(Locale.US, "%+d dB", v).replace("+0", "0"); }

    static String hz(int f) { return f >= 1000 ? f / 1000 + "k" : String.valueOf(f); }

    /** Lấy các phiên âm thanh thuộc những tiến trình đang phát nhạc từ bảng "Global session refs" của AudioFlinger. */
    static int[] sessions(String dump, java.util.Set<Integer> pids) {
        java.util.TreeSet<Integer> out = new java.util.TreeSet<Integer>();
        boolean table = false;
        for (String line : dump.split("\n")) {
            if (line.contains("Global session refs")) {
                table = true;
                continue;
            }
            if (!table) continue;
            String[] c = line.trim().split("\\s+");
            if (c.length > 0 && c[0].equals("session")) continue;
            if (c.length < 3 || !c[0].matches("\\d+") || !c[1].matches("\\d+")) break;
            if (pids.contains(Integer.valueOf(c[1]))) out.add(Integer.valueOf(c[0]));
        }
        return array(out);
    }

    private static final java.util.regex.Pattern TRACK =
        java.util.regex.Pattern.compile("^\\D*\\d+\\s+yes\\s+(\\d+)\\s+(\\d+)\\s.*");

    /** Phiên của mọi luồng đang thật sự phát trong bảng của AudioFlinger, gồm cả nhạc Bluetooth. */
    static int[] playing(String dump, int ownPid) { return playing(dump, java.util.Collections.singleton(ownPid)); }

    static int[] playing(String dump, java.util.Set<Integer> skip) {
        java.util.TreeSet<Integer> out = new java.util.TreeSet<Integer>();
        for (String line : dump.split("\n")) {
            java.util.regex.Matcher m = TRACK.matcher(line);
            if (m.matches() && !skip.contains(Integer.valueOf(m.group(1)))) out.add(Integer.valueOf(m.group(2)));
        }
        return array(out);
    }

    static int[] allSessions(String dump) {
        java.util.TreeSet<Integer> pids = new java.util.TreeSet<Integer>() {
            @Override public boolean contains(Object o) { return true; }
        };
        return sessions(dump, pids);
    }

    /**
     * Chọn phiên để gắn: đang phát ở hai lần xem liên tiếp (bỏ tiếng bấm nút), cộng các phiên đã gắn mà vẫn tồn tại,
     * để tạm dừng hay chuyển bài không phải gắn lại.
     */
    static int[] choose(int[] playing, java.util.Set<Integer> previous, java.util.Set<Integer> attached, int[] existing) {
        java.util.TreeSet<Integer> out = new java.util.TreeSet<Integer>();
        for (int s : playing) if (previous.contains(s)) out.add(s);
        for (int s : existing) if (attached.contains(s)) out.add(s);
        return array(out);
    }

    private static int[] array(java.util.TreeSet<Integer> s) {
        int[] r = new int[s.size()];
        int i = 0;
        for (int v : s) r[i++] = v;
        return r;
    }

    @Override public String toString() { return Arrays.toString(bands) + " trầm " + bass + " bổng " + treble + " lợi " + gain; }
}
