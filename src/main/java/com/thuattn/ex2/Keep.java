package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Sao lưu mọi cài đặt ra USB để còn lại sau khi khôi phục xuất xưởng. */
final class Keep {
    static final String FILE = "hue-ex2-cai-dat.txt";
    private static final String HEADER = "HUE-EX2 cai dat 1";
    private static final String[] FILES = {"nho", "giao-dien", "ghi-hinh", "camera-ben", "am", "doc", "volang", "cap-nhat", "tu-dong"};
    /** "am/before" là EQ gốc của xe, không được chép. Các khóa còn lại chỉ đúng với lần cài này. */
    private static final String[] SKIP = {"am/before", "nho/splitBoot", "nho/lanBat", "nho/tatMan", "nho/tatManLan", "nho/shot", "nho/aebOff", "nho/avasOff", "nho/dienThoai", "nho/wifiDienThoai", "nho/tenDienThoai", "nho/dienThoaiDaNoi", "nho/dienThoaiUuTien", "nho/khoaXeTen", "nho/batXeTen", "nho/chiMang"};

    private Keep() { }

    private static SharedPreferences own(Context c) { return c.getSharedPreferences("ban-sao", Context.MODE_PRIVATE); }

    /** Mỗi lần cài app có một mã, để tự sao lưu không đè lên bản sao của lần cài trước. */
    private static String id(Context c) {
        String s = own(c).getString("id", "");
        if (s.length() == 0) {
            s = UUID.randomUUID().toString();
            own(c).edit().putString("id", s).apply();
        }
        return s;
    }

    static String write(String id, Map<String, Map<String, ?>> all) {
        StringBuilder b = new StringBuilder(HEADER).append('\n').append(id).append('\n');
        for (Map.Entry<String, Map<String, ?>> f : all.entrySet()) {
            for (Map.Entry<String, ?> e : f.getValue().entrySet()) {
                Object v = e.getValue();
                char type = v instanceof Boolean ? 'b' : v instanceof Integer ? 'i' : v instanceof Long ? 'l' : v instanceof Float ? 'f' : v instanceof String ? 's' : '?';
                if (type == '?' || skipped(f.getKey() + "/" + e.getKey())) continue;
                b.append(f.getKey()).append(' ').append(type).append(' ').append(code(e.getKey())).append(' ').append(code(v.toString())).append('\n');
            }
        }
        return b.append("het\n").toString();
    }

    /** null nếu file hỏng hoặc ghi dở; không nhận một phần. */
    static Map<String, Map<String, Object>> read(String text) {
        String[] lines = text.split("\n");
        if (lines.length < 3 || !lines[0].equals(HEADER) || !lines[lines.length - 1].equals("het")) return null;
        Map<String, Map<String, Object>> all = new LinkedHashMap<String, Map<String, Object>>();
        try {
            for (int i = 2; i < lines.length - 1; i++) {
                String[] p = lines[i].split(" ", -1);
                if (p.length != 4) return null;
                // Bản khác của app có thể ghi thêm nhóm cài đặt mà bản này chưa biết.
                if (!known(p[0])) continue;
                String key = URLDecoder.decode(p[2], "UTF-8"), v = URLDecoder.decode(p[3], "UTF-8");
                if (skipped(p[0] + "/" + key)) continue;
                Object o = p[1].equals("b") ? Boolean.valueOf(v) : p[1].equals("i") ? Integer.valueOf(v) : p[1].equals("l") ? Long.valueOf(v)
                    : p[1].equals("f") ? Float.valueOf(v) : (Object) v;
                if (!all.containsKey(p[0])) all.put(p[0], new LinkedHashMap<String, Object>());
                all.get(p[0]).put(key, o);
            }
        } catch (IllegalArgumentException e) {
            return null;
        } catch (UnsupportedEncodingException e) {
            return null;
        }
        return all;
    }

    private static boolean known(String file) {
        for (String f : FILES) if (f.equals(file)) return true;
        return false;
    }

    private static boolean skipped(String path) {
        for (String s : SKIP) if (s.equals(path)) return true;
        return false;
    }

    private static String code(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** mine: chỉ ghi vào nơi chưa có bản sao hoặc bản sao của chính lần cài này. Chạy trên luồng nền. */
    static String save(Context c, boolean mine) {
        Map<String, Map<String, ?>> all = new LinkedHashMap<String, Map<String, ?>>();
        for (String f : FILES) all.put(f, c.getSharedPreferences(f, Context.MODE_PRIVATE).getAll());
        String text = write(id(c), all);
        int usb = 0;
        boolean inside = false;
        java.util.List<File> stores = Recorder.stores(c);
        for (int i = 0; i < stores.size(); i++) {
            File f = new File(stores.get(i), FILE);
            try {
                String old = f.exists() ? Files.read(f) : "";
                if (mine && old.length() > 0 && !old.contains("\n" + id(c) + "\n")) continue;
                if (!old.equals(text)) Files.write(f, text);
                if (i == 0) inside = true;
                else usb++;
            } catch (IOException e) {
                android.util.Log.w("HueEx2", "Không sao lưu được vào " + f, e);
            }
        }
        return usb > 0 ? "Đã sao lưu cài đặt ra USB" : inside ? "Chỉ lưu được trong máy: hãy cắm USB rồi sao lưu lại" : "Không ghi được bản sao";
    }

    /** Bản sao mới nhất trên USB hoặc trong máy; null nếu chưa có. */
    static File newest(Context c) {
        File best = null;
        for (File dir : Recorder.stores(c)) {
            File f = new File(dir, FILE);
            if (f.exists() && (best == null || f.lastModified() > best.lastModified())) best = f;
        }
        return best;
    }

    static String date(File f) { return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date(f.lastModified())); }

    /** Bản sao của lần cài trước, chỉ báo một lần để hỏi người dùng. */
    static File fromBefore(Context c) {
        if (own(c).getBoolean("asked", false)) return null;
        File f = newest(c);
        if (f == null) return null;
        own(c).edit().putBoolean("asked", true).apply();
        try {
            return Files.read(f).contains("\n" + id(c) + "\n") ? null : f;
        } catch (IOException e) {
            return null;
        }
    }

    static String restore(Context c) {
        File f = newest(c);
        if (f == null) return "Chưa có bản sao nào";
        String text;
        try {
            text = Files.read(f);
        } catch (IOException e) {
            return "Không đọc được bản sao";
        }
        Map<String, Map<String, Object>> all = read(text);
        if (all == null) return "Bản sao bị hỏng, chưa đổi gì";
        for (Map.Entry<String, Map<String, Object>> e : all.entrySet()) {
            SharedPreferences.Editor to = c.getSharedPreferences(e.getKey(), Context.MODE_PRIVATE).edit();
            for (Map.Entry<String, Object> x : e.getValue().entrySet()) {
                Object v = x.getValue();
                if (v instanceof Boolean) to.putBoolean(x.getKey(), (Boolean) v);
                else if (v instanceof Integer) to.putInt(x.getKey(), (Integer) v);
                else if (v instanceof Long) to.putLong(x.getKey(), (Long) v);
                else if (v instanceof Float) to.putFloat(x.getKey(), (Float) v);
                else to.putString(x.getKey(), (String) v);
            }
            to.commit();
        }
        // Nhận bản sao này là của mình để lần sau tự sao lưu tiếp vào đó.
        own(c).edit().putString("id", text.split("\n")[1]).apply();
        return "Đã khôi phục cài đặt";
    }
}
