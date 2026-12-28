package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Ba hồ sơ người lái. Mỗi hồ sơ giữ chế độ lái, EQ, nút vô lăng, giọng đọc và giao diện. */
final class Profiles {
    static final int COUNT = 3;
    private static final String[] FILES = {"nho", "volang", "am", "doc", Look.FILE};
    /** Trạng thái của chính chiếc xe hoặc app, không thuộc về người lái nào. "before" là EQ gốc của xe. */
    private static final Set<String> SHARED = new HashSet<String>(Arrays.asList("before", "shot", "splitBoot", "route"));
    private final Context context;
    private final SharedPreferences p;

    Profiles(Context c) {
        context = c;
        p = c.getSharedPreferences("ho-so", Context.MODE_PRIVATE);
    }

    int current() { return Math.max(0, Math.min(COUNT - 1, p.getInt("current", 0))); }
    String name(int i) { return p.getString("name" + i, "Người lái " + (i + 1)); }

    void name(int i, String v) {
        String t = v.trim();
        if (t.length() > 0) p.edit().putString("name" + i, t.length() > 20 ? t.substring(0, 20) : t).apply();
    }

    /** Lưu cài đặt đang dùng vào hồ sơ cũ rồi nạp hồ sơ mới; hồ sơ chưa dùng lần nào thì bắt đầu từ cài đặt hiện tại. */
    void open(int next) {
        int old = current();
        if (next == old) return;
        for (String f : FILES) {
            copy(prefs(f), prefs(f + "-" + old), false);
            if (p.getBoolean("used" + next, false)) copy(prefs(f + "-" + next), prefs(f), true);
        }
        p.edit().putBoolean("used" + old, true).putBoolean("used" + next, true).putInt("current", next).commit();
    }

    private SharedPreferences prefs(String name) { return context.getSharedPreferences(name, Context.MODE_PRIVATE); }

    /** keep: giữ nguyên các mục chung đang có ở nơi nhận. */
    @SuppressWarnings("unchecked")
    static void copy(SharedPreferences from, SharedPreferences to, boolean keep) {
        SharedPreferences.Editor e = to.edit();
        for (String k : to.getAll().keySet()) if (!keep || !SHARED.contains(k)) e.remove(k);
        for (Map.Entry<String, ?> x : from.getAll().entrySet()) {
            String k = x.getKey();
            Object v = x.getValue();
            if (SHARED.contains(k)) continue;
            if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
            else if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Long) e.putLong(k, (Long) v);
            else if (v instanceof Float) e.putFloat(k, (Float) v);
            else if (v instanceof String) e.putString(k, (String) v);
            else if (v instanceof Set) e.putStringSet(k, (Set<String>) v);
        }
        e.commit();
    }
}
