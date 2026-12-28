package com.thuattn.ex2;

import java.util.HashMap;
import java.util.Map;

/** Bản sao cấu hình EQ dạng chữ, mỗi dòng một mục. */
final class Backup {
    static final String FILE = "sao-luu-eq.txt";
    /** Máy tính chép bản sao vào đây sau khi cài lại app. */
    static final String INCOMING = "khoi-phuc-eq.txt";
    private static final String HEADER = "Shu-Bin EQ 1";

    private Backup() { }

    static String write(Sound now, Sound[] slots, int route) {
        StringBuilder b = new StringBuilder(HEADER).append("\nnow=").append(now.encode()).append("\nroute=").append(route).append('\n');
        for (int i = 0; i < slots.length; i++) if (slots[i] != null) b.append("slot").append(i).append('=').append(slots[i].encode()).append('\n');
        return b.toString();
    }

    /** null nếu không phải bản sao hợp lệ; không nhận một phần. */
    static Map<String, Sound> read(String text) {
        String[] lines = text.trim().split("\\r?\\n");
        if (!lines[0].trim().equals(HEADER)) return null;
        Map<String, Sound> m = new HashMap<String, Sound>();
        for (int i = 1; i < lines.length; i++) {
            int e = lines[i].indexOf('=');
            if (e < 0) return null;
            String k = lines[i].substring(0, e).trim();
            if (k.equals("route")) continue;
            Sound s = Sound.decode(lines[i].substring(e + 1).trim());
            if (s == null) return null;
            m.put(k, s);
        }
        return m.containsKey("now") ? m : null;
    }

    static int route(String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^route=(\\d)\\s*$").matcher(text);
        int r = m.find() ? Integer.parseInt(m.group(1)) : Route.TRACKS;
        return r < Route.NAMES.length ? r : Route.TRACKS;
    }
}
