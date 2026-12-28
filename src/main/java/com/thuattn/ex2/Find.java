package com.thuattn.ex2;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tìm chức năng theo chữ gõ không dấu, và tìm file APK để cài. */
final class Find {
    private Find() { }

    /** Bỏ dấu tiếng Việt và viết thường: "Điều hòa" thành "dieu hoa". */
    static String fold(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
    }

    /** Mọi từ trong câu tìm đều có trong chữ. */
    static boolean matches(String query, String text) {
        if (query.trim().length() == 0) return false;
        String t = fold(text);
        for (String w : fold(query).trim().split("\\s+")) if (!t.contains(w)) return false;
        return true;
    }

    /** File trong Download, thư mục gốc của bộ nhớ và các ổ USB (/storage/*). Chạy trên luồng nền. */
    static List<File> apks(File internal) { return files(internal, ".apk"); }

    static List<File> files(File internal, String... ends) { return in(roots(internal), ends); }

    /** Như files, thêm hai lớp thư mục con để thấy bộ cài chép nguyên thư mục. */
    static List<File> deep(File internal, String... ends) {
        List<File> dirs = roots(internal);
        int from = 0;
        for (int level = 0; level < 2; level++) {
            int to = dirs.size();
            for (; from < to; from++) {
                File[] fs = dirs.get(from).listFiles();
                if (fs != null) for (File f : fs) if (f.isDirectory() && !f.getName().equals("Android") && !dirs.contains(f)) dirs.add(f);
            }
        }
        return in(dirs, ends);
    }

    private static List<File> roots(File internal) {
        List<File> roots = new ArrayList<File>();
        roots.add(internal);
        roots.add(new File(internal, "Download"));
        File[] mounts = new File("/storage").listFiles();
        if (mounts != null) for (File m : mounts) {
            if (m.getName().equals("emulated") || m.getName().equals("self")) continue;
            roots.add(m);
            roots.add(new File(m, "Download"));
        }
        return roots;
    }

    private static List<File> in(List<File> roots, String... ends) {
        List<File> out = new ArrayList<File>();
        for (File r : roots) {
            File[] fs = r.listFiles();
            if (fs == null) continue;
            for (File f : fs) for (String e : ends) if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(e)) out.add(f);
        }
        return out;
    }
}
