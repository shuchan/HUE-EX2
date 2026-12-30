package com.thuattn.ex2;

import java.util.List;

/** So câu nói với tên các cài đặt, trang và nút của app. Không phụ thuộc Android để kiểm thử. */
final class VoiceMatch {
    static final int NONE = 0, ON = 1, OFF = 2;
    /** Từ đệm bỏ đi trước khi so. */
    private static final String[] FILLER = {"bat", "mo", "kich", "hoat", "tat", "dong", "ngat", "bo", "cho", "toi", "minh",
        "giup", "hay", "di", "nhe", "nha", "len", "lai", "trang", "muc", "che", "do", "tinh", "nang", "vao", "xem", "bam", "nut", "cai", "dat"};

    private static final java.util.regex.Pattern OPEN = java.util.regex.Pattern.compile("^ (?:mo|bat|khoi dong|chay|vao) "
        + "(?:(?:giup|cho|toi|minh|app|ung dung|phan mem) )*(.+?)(?: (?:len|di|nhe|nha|giup|cho|toi|minh|voi))* $");

    private VoiceMatch() { }

    /** Vị trí app được gọi mở, -1 nếu không có. exact: đúng cả tên, "you tube" cũng là YouTube; không thì đủ các từ đã nói. */
    static int app(String heard, List<String> names, boolean exact) {
        java.util.regex.Matcher m = OPEN.matcher(VoiceIntent.plain(heard));
        if (!m.find()) return -1;
        String said = m.group(1);
        for (int i = 0; i < names.size(); i++) {
            if (VoiceIntent.plain(names.get(i)).replace(" ", "").equals(said.replace(" ", ""))) return i;
        }
        if (exact || said.length() < 3) return -1;
        for (int i = 0; i < names.size(); i++) {
            String n = VoiceIntent.plain(names.get(i));
            boolean all = true;
            for (String w : said.split(" ")) all &= n.contains(" " + w + " ");
            if (all) return i;
        }
        return -1;
    }

    private static final java.util.regex.Pattern TWO = java.util.regex.Pattern.compile("^ (?:mo|bat|chay|chia doi|chia) "
        + "(?:(?:giup|cho|toi|minh|2|hai|app|ap|ung dung|phan mem|man hinh|chia doi) )*(.+?) (?:va|voi|cung voi|cung) (.+?) $");

    /** "mở Vietmap và SmartTube": vị trí app bên trái và bên phải, null nếu câu không gọi đúng hai app. */
    static int[] two(String heard, List<String> names, boolean exact) {
        java.util.regex.Matcher m = TWO.matcher(VoiceIntent.plain(heard));
        if (!m.find()) return null;
        int a = app("mở " + m.group(1), names, exact), b = app("mở " + m.group(2), names, exact);
        return a < 0 || b < 0 || a == b ? null : new int[]{a, b};
    }

    /** Bật hay tắt, theo từ đầu câu. */
    static int verb(String heard) {
        String p = VoiceIntent.plain(heard);
        if (p.startsWith(" tat ") || p.startsWith(" ngat ") || p.startsWith(" bo ") || p.startsWith(" dong ")) return OFF;
        if (p.startsWith(" bat ") || p.startsWith(" mo ") || p.startsWith(" kich hoat ")) return ON;
        return NONE;
    }

    private static boolean filler(String w) {
        for (String f : FILLER) if (f.equals(w)) return true;
        return false;
    }

    /**
     * Điểm khớp, 0 là không khớp. Tên một từ phải là cả câu (sau khi bỏ từ đệm);
     * tên hai, ba từ phải đủ mọi từ; tên từ bốn từ cần hai phần ba số từ.
     */
    static int score(String heard, String name) {
        String h = VoiceIntent.plain(heard);
        String[] words = VoiceIntent.plain(name).trim().split(" ");
        int total = 0, found = 0;
        for (String w : words) {
            if (w.length() == 0) continue;
            total++;
            if (h.contains(" " + w + " ")) found++;
        }
        if (total == 0) return 0;
        int rest = 0;
        for (String w : h.trim().split(" ")) if (w.length() > 0 && !filler(w)) rest++;
        // Nút tên "Mở", "Xem" không phải là thứ được gọi trong "mở Zalo".
        if (total == 1) return found == 1 && rest == 1 && !filler(VoiceIntent.plain(name).trim()) ? 100 : 0;
        if (found < total && (total < 4 || found * 3 < total * 2)) return 0;
        // Khớp nhiều từ hơn thì thắng; câu thừa nhiều từ lạ thì kém hơn.
        return found * 100 + (found == total ? 50 : 0) - Math.max(0, rest - found) * 5;
    }

    /** Vị trí tên khớp nhất, -1 nếu không có. Bằng điểm thì giữ tên đứng trước. */
    static int best(String heard, List<String> names) {
        int at = -1, top = 0;
        for (int i = 0; i < names.size(); i++) {
            int s = score(heard, names.get(i));
            if (s > top) {
                top = s;
                at = i;
            }
        }
        return at;
    }

    /** Mọi từ đã nói (trừ từ đệm) nằm trong tên, và tên còn từ chưa nói. */
    static boolean grows(String heard, String name) {
        String n = VoiceIntent.plain(name);
        String h = VoiceIntent.plain(heard);
        int said = 0;
        for (String w : h.trim().split(" ")) {
            if (w.length() == 0 || filler(w)) continue;
            if (!n.contains(" " + w + " ")) return false;
            said++;
        }
        if (said == 0) return false;
        for (String w : n.trim().split(" ")) if (w.length() > 0 && !h.contains(" " + w + " ")) return true;
        return false;
    }

    static boolean grows(String heard, java.util.List<String> names) {
        for (String n : names) if (grows(heard, n)) return true;
        return false;
    }

    /** Khớp đủ một tên từ ba từ trở lên: đủ chắc để được ưu tiên hơn lệnh xe trùng từ. */
    static boolean strong(String heard, String name) {
        String h = VoiceIntent.plain(heard);
        String[] words = VoiceIntent.plain(name).trim().split(" ");
        if (words.length < 3) return false;
        for (String w : words) if (!h.contains(" " + w + " ")) return false;
        return true;
    }
}
