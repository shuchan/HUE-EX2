package com.thuattn.ex2;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hiểu câu lệnh tiếng Việt bằng luật cố định, chạy ngay trên xe. Không chắc thì trả UNKNOWN chứ không đoán. */
final class VoiceIntent {
    enum Type { COMMAND, STEP, LEAVE, EQ, PRESET, ASK_BATTERY, ASK_OPEN, ASK_OUTSIDE, CAMERA, VOLUME, BRIGHT, BRIGHT_STEP, MUSIC, SONG, PAIR, UNSUPPORTED, UNKNOWN }

    final Type type;
    /** Chỉ có với COMMAND và STEP. */
    final Commands.Kind kind;
    final int value;

    private VoiceIntent(Type type, Commands.Kind kind, int value) {
        this.type = type;
        this.kind = kind;
        this.value = value;
    }

    private static VoiceIntent of(Type t, int v) { return new VoiceIntent(t, null, v); }
    private static VoiceIntent command(Commands.Kind k, int v) { return new VoiceIntent(Type.COMMAND, k, v); }
    private static VoiceIntent step(Commands.Kind k, int v) { return new VoiceIntent(Type.STEP, k, v); }

    /** Bỏ dấu để không phụ thuộc cách máy nhận dạng đặt dấu. */
    static String plain(String s) {
        String done = PLAIN.get(s);
        if (done == null) {
            done = strip(s);
            if (PLAIN.size() > 3000) PLAIN.clear();
            PLAIN.put(s, done);
        }
        return done;
    }

    /** Mỗi từ nghe được phải so với hàng trăm tên cài đặt; bỏ dấu lại từ đầu mỗi lần làm luồng chính đứng hơn 1 giây. */
    private static final java.util.Map<String, String> PLAIN = new java.util.concurrent.ConcurrentHashMap<String, String>();

    private static String strip(String s) {
        String t = Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD);
        return (" " + t.replaceAll("\\p{M}+", "").replace('đ', 'd').replaceAll("[^a-z0-9]+", " ").trim() + " ").replace(" car play ", " carplay ");
    }

    private static boolean has(String s, String... words) {
        for (String w : words) if (s.contains(" " + w + " ")) return true;
        return false;
    }

    /** Các cách gọi mở hai app cạnh nhau. Không có "hai cửa sổ" vì đó là kính xe. */
    private static final String[] TWO = {"2 app", "hai app", "2 ap", "hai ap", "2 phan mem", "hai phan mem", "app doi",
        "cap app", "app song song", "chia doi", "chia man hinh", "man hinh doi", "2 man hinh", "hai man hinh"};

    static VoiceIntent parse(String spoken) {
        if (Songs.wanted(spoken) != null) return of(Type.SONG, 0);
        // "của" và "cửa" cũng vậy; "đô la" không phải nhiệt độ.
        // "đóng kính lại" và "đóng kính lái" chỉ khác nhau ở dấu.
        String s = plain(Normalizer.normalize(spoken.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFC).replace("kính lại", "kính").replace("của", " ").replace("kiếng", "kính").replace("đô la", " "));
        // "chọn 2 app", "mở trang hai app" là nút và trang của app.
        // "ứng dụng" bỏ dấu có chữ "dung" như "đừng".
        if (has(s.replace(" ung dung ", " app "), TWO) && !has(s.replace(" ung dung ", " app "), "dung", "khong", "khoan", "chon", "trang")) return of(Type.PAIR, has(s, "tat", "dong", "thoat", "ngat", "bo") ? 0 : 1);
        // "... không" hoặc "... chưa" ở cuối là câu hỏi.
        if ((s.endsWith(" khong ") || s.endsWith(" chua ")) && has(s, "kinh", "cua", "cop", "dong het")) return of(Type.ASK_OPEN, 0);
        // "dừng nhạc" và "đừng" viết không dấu giống nhau, nên phải có chữ nhạc.
        if (has(s, "nhac", "bai hat", "bai") && !has(s, "khong", "khoan")) {
            if (has(s, "tiep", "ke tiep", "sau", "chuyen bai")) return of(Type.MUSIC, 1);
            if (has(s, "truoc", "lui")) return of(Type.MUSIC, -1);
            if (has(s, "dung", "tat", "tam dung", "ngung")) return of(Type.MUSIC, 0);
            if (has(s, "phat", "bat", "mo", "tiep tuc")) return of(Type.MUSIC, 2);
        }
        boolean on = has(s, "bat", "mo");
        // "tự động" bỏ dấu có chữ "dong" như "đóng".
        boolean off = has(s.replace(" tu dong ", " ").replace(" tat ca ", " "), "tat", "dong", "ngat");
        if (has(s, "sac khong day") && on != off && !has(s, "dung", "khoan")) return command(Commands.Kind.WIRELESS, on ? 1 : 0);
        if (has(s, "dung", "khong", "khoan") && !has(s, "khong khi")) return of(Type.UNKNOWN, 0);
        String same = synonym(spoken, s);
        if (same != null) return parse(same);
        boolean up = has(s, "tang", "cao hon", "len", "am hon", "manh hon");
        boolean down = has(s, "giam", "ha", "thap hon", "xuong", "mat hon", "nhe hon");
        Integer n = number(s);

        if (has(s, "cho khi roi xe", "cho roi xe", "giu dien")) {
            int half = off ? 0 : halfHours(s);
            // Không nói rõ bao lâu thì để màn hình hỏi.
            return half >= 0 && Commands.valid(Commands.Kind.LINGER, half) ? command(Commands.Kind.LINGER, half) : of(Type.UNKNOWN, 0);
        }
        if (has(s, "den vien")) return on != off ? command(Commands.Kind.AMBIENT, on ? 1 : 0) : of(Type.UNKNOWN, 0);
        if (has(s, "auto hold", "giu phanh tu dong")) return on != off ? command(Commands.Kind.AUTO_HOLD, on ? 1 : 0) : of(Type.UNKNOWN, 0);
        if (has(s, "a c") && on != off) return command(Commands.Kind.AC, on ? 1 : 0);
        // "bật độ sáng theo đèn pha" là một cài đặt, không phải chỉnh độ sáng.
        if (has(s, "do sang", "man hinh sang", "man hinh toi") && !on && !off) {
            if (has(s, "toi da", "sang nhat", "100")) return of(Type.BRIGHT, 100);
            if (n != null) return of(Type.BRIGHT, n);
            if (up != down || has(s, "sang hon", "toi hon")) return of(Type.BRIGHT_STEP, up || has(s, "sang hon") ? 15 : -15);
            return of(Type.UNKNOWN, 0);
        }
        if (has(s, "roi xe", "xuong xe")) return of(Type.LEAVE, 0);
        if (has(s, "cop")) {
            if (!on || off) return of(Type.UNSUPPORTED, 0);
            if (has(s, "cop truoc")) return command(Commands.Kind.HOOD, 1);
            if (has(s, "cop sau", "cop")) return command(Commands.Kind.TRUNK, 1);
        }
        if (has(s, "kinh", "cua so")) {
            if (has(s, "may", "chua", "nao") && !off && !has(s, "he")) return of(Type.ASK_OPEN, 0);
            if (has(s, "say", "suong", "suoi")) return defrost(s, on, off);
            Commands.Kind which = window(s);
            if (which == null) return of(Type.UNKNOWN, 0);
            if (off && !on || has(s, "keo kinh len")) return command(which, 0);
            if (has(s, "he")) return command(which, 10);
            if (on || down) return command(which, 100);
            return of(Type.UNKNOWN, 0);
        }
        if (has(s, "phanh tai sinh", "tai sinh", "phanh")) {
            if (has(s, "thap", "nhe")) return command(Commands.Kind.REGEN, 1);
            if (has(s, "vua", "trung binh")) return command(Commands.Kind.REGEN, 2);
            if (has(s, "cao", "manh")) return command(Commands.Kind.REGEN, 3);
            return of(Type.UNKNOWN, 0);
        }
        if (has(s, "eco", "e co", "tiet kiem")) return command(Commands.Kind.DRIVE, 1);
        if (has(s, "comfort", "com pho", "thoai mai", "binh thuong")) return command(Commands.Kind.DRIVE, 2);
        if (has(s, "sport", "the thao", "so pot")) return command(Commands.Kind.DRIVE, 3);
        if (has(s, "camera", "ca me ra")) return on && !off ? of(Type.CAMERA, 0) : of(Type.UNKNOWN, 0);
        if (has(s, "am luong", "tieng", "volume") && up != down) return of(Type.VOLUME, up ? 3 : -3);
        if (has(s, "to len", "to tieng")) return of(Type.VOLUME, 3);
        if (has(s, "nho lai", "nho xuong", "nho tieng")) return of(Type.VOLUME, -3);
        if (has(s, "eq", "e q", "bo chinh am")) return on != off ? of(Type.EQ, on ? 1 : 0) : of(Type.UNKNOWN, 0);
        for (int i = 0; i < Sound.PRESETS.length; i++) {
            if (s.contains(plain(Sound.PRESETS[i]))) return of(Type.PRESET, i);
        }
        if (has(s, "gio trong")) return on != off ? command(Commands.Kind.RECIRC, on ? 1 : 0) : of(Type.UNKNOWN, 0);
        if (has(s, "gio ngoai")) return on && !off ? command(Commands.Kind.RECIRC, 0) : of(Type.UNKNOWN, 0);
        // "lúc 5 giờ" không phải gió mức 5.
        if (has(s, "quat", "gio") && !CLOCK.matcher(s).find()) {
            if (n != null) return Commands.valid(Commands.Kind.FAN, n) ? command(Commands.Kind.FAN, n) : of(Type.UNKNOWN, 0);
            if (up != down) return step(Commands.Kind.FAN, up ? 1 : -1);
        }
        if (has(s, "pin", "con bao nhieu", "di duoc", "quang duong")) return of(Type.ASK_BATTERY, 0);
        if (has(s, "ngoai troi", "ben ngoai")) return of(Type.ASK_OUTSIDE, 0);
        if (has(s, "con mo", "dong het", "cua")) return of(Type.ASK_OPEN, 0);
        if (has(s, "nhiet do", "do", "dieu hoa", "may lanh", "nong", "lanh")) {
            if (n != null) return Commands.valid(Commands.Kind.TEMP, n) ? command(Commands.Kind.TEMP, n) : of(Type.UNKNOWN, 0);
            if (has(s, "nong qua")) return step(Commands.Kind.TEMP, -1);
            if (has(s, "lanh qua")) return step(Commands.Kind.TEMP, 1);
            if (up != down) return step(Commands.Kind.TEMP, up ? 1 : -1);
            if (has(s, "dieu hoa", "may lanh") && on != off) return command(Commands.Kind.POWER, on ? 1 : 0);
        }
        return of(Type.UNKNOWN, 0);
    }

    /** Câu lệnh gốc rồi các cách nói khác. Có dấu thì phải đúng dấu, vì bỏ dấu sẽ lẫn với từ khác. */
    private static final String[][] SYNONYMS = {
        {"nóng quá", "cho mat", "mat ti", "mat chut", "mat them", "nong nuc", "oi buc", "nong roi", "nong lam"},
        {"lạnh quá", "ret qua", "lanh roi", "lanh lam", "ấm tí", "ấm chút", "cho ấm", "ấm thêm"},
        {"bật điều hòa", "chay dieu hoa", "chay may lanh", "mo quat", "bat quat"},
        {"tắt điều hòa", "tat quat"},
        {"tăng quạt", "quat to len", "gio to len", "quat manh len", "quat to hon", "gio to hon", "quạt nhỏ quá", "gió nhỏ quá"},
        {"giảm quạt", "quat nho lai", "gio nho lai", "quat nho hon", "gio nho hon", "quat nhe lai", "gio nhe lai", "quạt to quá", "gió to quá"},
        {"bật gió trong", "lay gio trong", "bui qua", "hôi quá", "mùi quá", "khói quá"},
        {"bật gió ngoài", "lay gio ngoai"},
        {"hé kính", "ngot ngat", "bí quá", "ngộp quá", "cho thoang"},
        {"bật sấy kính trước", "kính mờ", "mờ kính", "kính bị mờ", "kính lái mờ"},
        {"nhỏ lại", "ồn quá", "to quá", "be lai", "van nho"},
        {"to lên", "nhỏ quá", "bé quá", "van to"},
        {"bài tiếp theo", "bai khac", "doi bai", "qua bai", "bo bai nay"},
        {"phát nhạc", "nghe nhac"},
        {"giảm độ sáng", "chói quá", "chói mắt", "sáng quá"},
        {"tăng độ sáng", "tối quá"},
        {"pin còn bao nhiêu", "chay duoc bao xa", "con bao xa", "con bao nhieu km", "con bao nhieu dien", "het dien chua"},
        {"mở cốp sau", "mo cop xe", "mo cop len"},
    };

    /** Chỉ nhận câu ngắn: "thời tiết hôm nay nóng thế nào" là câu hỏi, không phải lệnh. */
    private static String synonym(String spoken, String s) {
        if (s.trim().split(" ").length > 5 || number(s) != null) return null;
        String said = " " + Normalizer.normalize(spoken.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFC).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
        for (String[] row : SYNONYMS) {
            for (int i = 1; i < row.length; i++) {
                boolean marked = !plain(row[i]).trim().equals(row[i]);
                if ((marked ? said : s).contains(" " + row[i] + " ")) return row[0];
            }
        }
        return null;
    }

    private static final Pattern CLOCK = Pattern.compile(" (\\d{1,2}|mot|hai|ba|bon|nam|sau|bay|tam|chin|muoi|may) (gio|tieng) ");

    /** Số nửa giờ nói trong câu, -1 nếu không rõ. */
    private static int halfHours(String s) {
        Matcher m = CLOCK.matcher(s);
        boolean hours = m.find();
        if (has(s, "30 phut", "ba muoi phut", "nua tieng", "nua gio")) return hours ? -1 : 1;
        if (!hours) return -1;
        String w = m.group(1);
        int h = Character.isDigit(w.charAt(0)) ? Integer.parseInt(w) : unit(w);
        return h <= 0 ? -1 : h * 2 + (has(s, "ruoi") ? 1 : 0);
    }

    private static VoiceIntent defrost(String s, boolean on, boolean off) {
        Commands.Kind k = has(s, "sau") ? Commands.Kind.REAR_DEFROST : Commands.Kind.FRONT_DEFROST;
        return command(k, off && !on ? 0 : 1);
    }

    /** Xe vô lăng bên trái. null khi nói thiếu, ví dụ "kính sau" mà không rõ bên nào. */
    private static Commands.Kind window(String s) {
        boolean left = has(s, "trai");
        boolean right = has(s, "phai");
        if (has(s, "ghe lai", "ben lai", "kinh lai", "ben tai", "ghe tai", "tai xe", "lai xe")) return Commands.Kind.WINDOW_FL;
        if (has(s, "ghe phu", "ben phu", "kinh phu")) return Commands.Kind.WINDOW_FR;
        if (left && right) return null;
        if (has(s, "sau")) return left ? Commands.Kind.WINDOW_RL : right ? Commands.Kind.WINDOW_RR : null;
        if (has(s, "truoc")) return left ? Commands.Kind.WINDOW_FL : right ? Commands.Kind.WINDOW_FR : null;
        return left || right ? null : Commands.Kind.WINDOWS;
    }

    private static final Pattern DIGITS = Pattern.compile(" (\\d{1,2}) ");
    private static final String[] UNITS = {"khong", "mot", "hai", "ba", "bon", "nam", "sau", "bay", "tam", "chin"};

    /** Số viết bằng chữ số hoặc bằng lời từ 1 đến 39; null nếu không có. */
    static Integer number(String s) {
        Matcher m = DIGITS.matcher(s);
        if (m.find()) return Integer.valueOf(m.group(1));
        String[] w = s.trim().split(" ");
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals("muoi")) {
                int tens = i > 0 && unit(w[i - 1]) > 1 ? unit(w[i - 1]) : 1;
                int ones = i + 1 < w.length ? unit(w[i + 1]) : -1;
                return tens * 10 + Math.max(0, ones);
            }
        }
        for (int i = 0; i < w.length; i++) {
            if ((w[i].equals("muc") || w[i].equals("so")) && i + 1 < w.length && unit(w[i + 1]) > 0) return unit(w[i + 1]);
        }
        return null;
    }

    private static int unit(String w) {
        if (w.equals("tu")) return 4;
        if (w.equals("lam")) return 5;
        for (int i = 0; i < UNITS.length; i++) if (UNITS[i].equals(w)) return i;
        return -1;
    }
}
