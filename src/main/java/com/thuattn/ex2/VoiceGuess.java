package com.thuattn.ex2;

import android.os.SystemClock;

/** Câu nghe sai hoặc thiếu một hai từ: tìm câu lệnh gần giống nhất. Phần so chữ không phụ thuộc Android để kiểm thử. */
final class VoiceGuess {
    /** Câu mẫu. Bộ nghe B cũng chỉ nghe được các câu này. */
    static final String[] PHRASES = {"bật điều hòa", "tắt điều hòa", "bật máy lạnh", "tắt máy lạnh", "nóng quá", "lạnh quá", "cho mát tí",
        "tăng nhiệt độ", "giảm nhiệt độ", "tăng quạt", "giảm quạt", "bật gió trong", "bật gió ngoài",
        "mở kính", "đóng kính", "đóng hết kính", "hé kính", "mở kính bên lái", "đóng kính bên lái", "mở kính bên phụ", "đóng kính bên phụ",
        "mở kính sau bên trái", "đóng kính sau bên trái", "mở kính sau bên phải", "đóng kính sau bên phải",
        "mở cốp trước", "mở cốp sau", "chế độ tiết kiệm", "chế độ thoải mái", "chế độ thể thao", "chế độ eco", "chế độ comfort", "chế độ sport",
        "phanh tái sinh thấp", "phanh tái sinh vừa", "phanh tái sinh cao",
        "bật sấy kính trước", "tắt sấy kính trước", "bật sấy kính sau", "tắt sấy kính sau", "mở camera",
        "tăng âm lượng", "giảm âm lượng", "to lên", "nhỏ lại", "bài tiếp theo", "bài trước", "dừng nhạc", "tắt nhạc", "phát nhạc",
        "pin còn bao nhiêu", "còn đi được bao nhiêu", "ngoài trời bao nhiêu độ", "cửa đóng hết chưa",
        "bật đèn viền", "tắt đèn viền", "bật sạc không dây", "tắt sạc không dây", "bật giữ phanh tự động", "tắt giữ phanh tự động",
        "tăng độ sáng", "giảm độ sáng", "mở hai app", "rời xe"};

    static final class Found {
        final String phrase;
        /** Đủ giống và vô hại: làm luôn, không cần hỏi lại. */
        final boolean sure;

        Found(String phrase, boolean sure) {
            this.phrase = phrase;
            this.sure = sure;
        }
    }

    private VoiceGuess() { }

    /** Các câu gửi cho bộ nghe B, thêm câu có số và câu trả lời. */
    static String[] grammar() {
        java.util.List<String> l = new java.util.ArrayList<String>(java.util.Arrays.asList(PHRASES));
        String[] ones = {"", " mốt", " hai", " ba", " bốn", " lăm", " sáu", " bảy", " tám", " chín"};
        for (int n = 17; n <= 30; n++) {
            String s = n < 20 ? "mười" + ones[n - 10] : n == 30 ? "ba mươi" : "hai mươi" + ones[n - 20];
            l.add("điều hòa " + s + " độ");
            l.add("nhiệt độ " + s + " độ");
        }
        for (String s : new String[]{"một", "hai", "ba", "bốn", "năm", "sáu", "bảy"}) l.add("quạt mức " + s);
        l.add("đúng");
        l.add("không");
        return l.toArray(new String[0]);
    }

    /** Lệnh làm sai cũng không sao: không phải kính, cốp, rời xe hay phanh. */
    private static boolean harmless(VoiceIntent v) {
        return !Talk.needsConfirm(v) && v.type != VoiceIntent.Type.PAIR
            && (v.type != VoiceIntent.Type.COMMAND || !v.kind.window() && v.kind != Commands.Kind.AUTO_HOLD && v.kind != Commands.Kind.REGEN && v.kind != Commands.Kind.DRIVE);
    }

    /** null nếu không giống câu nào. */
    static Found find(String heard) {
        String h = VoiceIntent.plain(heard).trim();
        String padded = " " + h + " ";
        // "đừng mở kính" không được thành "mở kính".
        for (String no : new String[]{" dung ", " khong ", " khoan "}) if (padded.contains(no) && !padded.contains(" dung nhac ") && !padded.contains(" khong day ")) return null;
        String exact = heard.toLowerCase(java.util.Locale.ROOT).trim();
        double top = 0, other = 0;
        String best = null;
        VoiceIntent mean = null;
        for (String p : PHRASES) {
            // Hai câu bằng điểm khi bỏ dấu thì dấu quyết định.
            double s = like(h, VoiceIntent.plain(p).trim()) + like(exact, p) / 100;
            VoiceIntent v = VoiceIntent.parse(p);
            boolean same = mean != null && v.type == mean.type && v.kind == mean.kind && v.value == mean.value;
            if (s > top) {
                if (!same) other = top;
                top = s;
                best = p;
                mean = v;
            } else if (!same && s > other) other = s;
        }
        if (top < 0.65) return null;
        return new Found(best, top >= 0.8 && top - other >= 0.08 && harmless(mean));
    }

    /** 1 là giống hệt. */
    static double like(String a, String b) {
        int[] d = new int[b.length() + 1];
        for (int j = 0; j < d.length; j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int corner = d[0];
            d[0] = i;
            for (int j = 1; j < d.length; j++) {
                int up = d[j];
                d[j] = Math.min(Math.min(d[j], d[j - 1]) + 1, corner + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                corner = up;
            }
        }
        return 1 - (double) d[b.length()] / Math.max(1, Math.max(a.length(), b.length()));
    }

    private static final long WAIT_MS = 15000;
    private static volatile String asked;
    private static volatile long until;

    /** Nhớ câu đang hỏi lại, để lần nói sau trả lời "đúng" được. */
    static String ask(String phrase) {
        asked = phrase;
        until = SystemClock.elapsedRealtime() + WAIT_MS;
        return "Ý bạn là " + phrase + "?";
    }

    static boolean yes(String heard) {
        String h = VoiceIntent.plain(heard).trim();
        for (String s : new String[]{"dung", "dung roi", "dung vay", "phai", "phai roi", "co", "u", "uh", "um", "ok", "oke", "okay", "vang", "da", "chinh xac"}) if (s.equals(h)) return true;
        return false;
    }

    /** Câu thật cần làm: "đúng" ngay sau câu hỏi lại thì là câu vừa hỏi. */
    static String answer(String heard) {
        String s = asked;
        asked = null;
        return s != null && SystemClock.elapsedRealtime() < until && yes(heard) ? s : heard;
    }
}
