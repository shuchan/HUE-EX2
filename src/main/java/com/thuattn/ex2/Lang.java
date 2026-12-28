package com.thuattn.ex2;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiếng Anh cho giao diện. Mã nguồn vẫn viết chữ tiếng Việt; res/raw/en.txt là bảng "tiếng Việt = tiếng Anh".
 * Câu ghép lúc chạy (số, tên app) thì dịch từng cụm, cụm dài trước. Lệnh giọng nói vẫn là tiếng Việt.
 */
final class Lang {
    static volatile boolean english;
    private static Map<String, String> words;
    private static List<String> keys;
    private static final Map<String, String> cache = new HashMap<String, String>();

    private Lang() { }

    static synchronized void load(Context c) {
        boolean want = new Look(c).english();
        if (want && words == null) {
            try {
                use(read(c.getResources().openRawResource(c.getResources().getIdentifier("en", "raw", c.getPackageName()))));
            } catch (IOException e) {
                want = false;
            }
        }
        english = want;
    }

    static Map<String, String> read(InputStream in) throws IOException {
        Map<String, String> m = new HashMap<String, String>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try {
            for (String s = r.readLine(); s != null; s = r.readLine()) {
                int at = s.indexOf(" = ");
                if (at > 0) m.put(s.substring(0, at).replace("\\n", "\n"), s.substring(at + 3).replace("\\n", "\n"));
            }
        } finally {
            r.close();
        }
        return m;
    }

    static synchronized void use(Map<String, String> table) {
        words = new HashMap<String, String>(table);
        // Cụm nằm giữa câu thường viết thường chữ đầu.
        for (Map.Entry<String, String> e : table.entrySet()) {
            String k = lower(e.getKey());
            if (!words.containsKey(k)) words.put(k, lower(e.getValue()));
        }
        keys = new ArrayList<String>(words.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override public int compare(String a, String b) { return b.length() - a.length(); }
        });
        cache.clear();
    }

    /** Giữ nguyên chữ viết tắt như EQ, HUE-EX2. */
    private static String lower(String s) {
        if (s.length() < 2 || Character.isUpperCase(s.charAt(1))) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    static String t(String s) { return english ? translate(s) : s; }

    /** Chỉ dịch khi cả câu có trong bảng: dùng cho tên bài hát và câu người dùng nói. */
    static synchronized String exact(String s) {
        String e = english ? words.get(s) : null;
        return e == null ? s : e;
    }

    static synchronized String translate(String s) {
        String done = words.get(s);
        if (done == null) done = cache.get(s);
        if (done != null) return done;
        // Cụm đã dịch được thay bằng một ký tự riêng để không bị dịch lần nữa.
        String out = s;
        List<String> found = new ArrayList<String>();
        for (String k : keys) {
            for (int at = out.indexOf(k); at >= 0; at = out.indexOf(k, at + 1)) {
                int end = at + k.length();
                if (at > 0 && joined(out.charAt(at - 1), k.charAt(0)) || end < out.length() && joined(out.charAt(end), k.charAt(k.length() - 1))) continue;
                out = out.substring(0, at) + (char) (0xE000 + found.size()) + out.substring(end);
                found.add(words.get(k));
            }
        }
        StringBuilder b = new StringBuilder();
        for (char c : out.toCharArray()) {
            if (c >= 0xE000 && c < 0xE000 + found.size()) b.append(found.get(c - 0xE000));
            else b.append(c);
        }
        if (cache.size() > 500) cache.clear();
        cache.put(s, b.toString());
        return b.toString();
    }

    private static boolean joined(char a, char b) { return Character.isLetterOrDigit(a) && Character.isLetterOrDigit(b); }
}
