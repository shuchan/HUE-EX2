package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Báo lỗi ẩn danh, tắt sẵn, chỉ chạy khi người dùng đồng ý. Không gửi câu nói, vị trí, tên thiết bị hay giá trị đọc từ xe,
 * và không kèm mã nhận diện. Riêng đếm số xe (count) luôn chạy, chỉ gửi những gì có trong usage(). Máy chủ nằm ở thư mục may-chu.
 */
final class Report {
    private static final String SERVER = "https://bao-loi.tranngocthuat-4691.workers.dev/";
    private static final long EVERY_MS = 24L * 3600 * 1000;
    private static final int MAX_CRASH = 12000;
    private static final String COUNT = "lenh/";

    private static SharedPreferences p;
    private static File crash;

    private Report() { }

    static synchronized void init(Context c) {
        p = c.getSharedPreferences("bao-loi", Context.MODE_PRIVATE);
        crash = new File(c.getFilesDir(), "loi-gui.txt");
    }

    static boolean asked() { return p.contains("on"); }
    static boolean on() { return p != null && p.getBoolean("on", false); }

    static synchronized void on(boolean v) {
        // Tắt là bỏ luôn những gì đang chờ gửi.
        if (!v) forget();
        p.edit().putBoolean("on", v).apply();
    }

    /** null nếu lệnh chưa tới xe (chưa ở số P, giá trị sai...), không phải lỗi tương thích. */
    static String outcome(String answer) {
        if (answer.equals(Commands.DONE)) return "ok";
        if (answer.equals(Commands.UNCHANGED)) return "khong-doi";
        return answer.startsWith(Commands.REFUSED) ? "tu-choi" : null;
    }

    static synchronized void tally(Commands.Kind k, String answer) {
        String how = outcome(answer);
        if (how == null || !on()) return;
        String key = COUNT + k.name() + ":" + how;
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply();
    }

    /** Chỉ tên lỗi và vị trí trong mã. Bỏ lời báo lỗi vì có thể chứa đường dẫn hay tên thiết bị. */
    static String trace(Throwable e) {
        StringBuilder b = new StringBuilder();
        for (int depth = 0; e != null && depth < 4; depth++, e = e.getCause()) {
            b.append(depth == 0 ? "" : "do ").append(e.getClass().getName()).append('\n');
            StackTraceElement[] at = e.getStackTrace();
            for (int i = 0; i < Math.min(at.length, 25); i++) b.append("  ").append(at[i]).append('\n');
        }
        return b.toString();
    }

    static void crashed(Throwable e) throws IOException {
        if (!on()) return;
        FileOutputStream o = new FileOutputStream(crash);
        try {
            String s = trace(e);
            o.write(s.substring(0, Math.min(s.length(), MAX_CRASH)).getBytes("UTF-8"));
        } finally {
            o.close();
        }
    }

    static boolean due() { return on() && Math.abs(System.currentTimeMillis() - p.getLong("last", 0)) >= EVERY_MS; }

    static synchronized JSONObject build(Map<Signals, Reading> read, String note) {
        try {
            boolean car = false;
            JSONArray missing = new JSONArray();
            for (Map.Entry<Signals, Reading> e : read.entrySet()) {
                if (e.getValue().ok) car = true;
                else missing.put(e.getKey().name());
            }
            JSONObject cmds = new JSONObject();
            for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
                if (e.getKey().startsWith(COUNT)) cmds.put(e.getKey().substring(COUNT.length()), e.getValue());
            }
            return new JSONObject().put("v", MainActivity.VERSION).put("sw", Build.DISPLAY).put("model", Build.MODEL).put("car", car)
                .put("cmds", cmds).put("missing", missing).put("crash", lastCrash()).put("note", note);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static String pretty(JSONObject o) {
        try {
            return o.toString(1).replace("\\n", "\n").replace("\\/", "/");
        } catch (JSONException e) {
            return o.toString();
        }
    }

    private static String lastCrash() {
        if (!crash.exists()) return "";
        try {
            FileInputStream in = new FileInputStream(crash);
            try {
                byte[] b = new byte[(int) crash.length()];
                int n = in.read(b);
                return n <= 0 ? "" : new String(b, 0, n, "UTF-8");
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * Lượt đếm cần gửi: lần đầu trong ngày, tuần (từ thứ Hai), tháng, và lần đầu tiên của xe, theo giờ UTC như máy chủ.
     * Nhờ vậy máy chủ biết số xe mà không cần mã nhận diện. last: lần gửi trước, 0 là chưa từng; rỗng là hôm nay đã gửi.
     */
    static java.util.List<String> turns(long last, long now) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        long day = now / EVERY_MS, before = last / EVERY_MS;
        if (last > 0 && day == before) return out;
        out.add("ngay");
        // 1/1/1970 là thứ Năm.
        if (last == 0 || (day + 3) / 7 != (before + 3) / 7) out.add("tuan");
        if (last == 0 || !month(now).equals(month(last))) out.add("thang");
        if (last == 0) out.add("moi");
        return out;
    }

    private static String month(long at) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(at));
    }

    /** Đếm số xe đang dùng, mỗi ngày một lần. Chạy trên luồng nền; true nếu vừa gửi. */
    static boolean count() throws IOException {
        long now = System.currentTimeMillis();
        java.util.List<String> turns = turns(p.getLong("dem", 0), now);
        if (turns.isEmpty()) return false;
        try {
            post("dem", new JSONObject().put("v", MainActivity.VERSION).put("dem", new JSONArray(turns)));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        p.edit().putLong("dem", now).apply();
        return true;
    }

    /** Chạy trên luồng nền. Gửi xong mới xóa phần đã đếm. */
    static void send(JSONObject o) throws IOException {
        post("v1", o);
        synchronized (Report.class) {
            forget();
            p.edit().putLong("last", System.currentTimeMillis()).apply();
        }
    }

    private static void post(String path, JSONObject o) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(SERVER + path).openConnection();
        try {
            h.setConnectTimeout(15000);
            h.setReadTimeout(15000);
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("User-Agent", "HUE-EX2");
            OutputStream out = h.getOutputStream();
            out.write(o.toString().getBytes("UTF-8"));
            out.close();
            if (h.getResponseCode() != 200) throw new IOException("máy chủ trả về " + h.getResponseCode());
        } finally {
            h.disconnect();
        }
    }

    private static void forget() {
        SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) if (k.startsWith(COUNT)) e.remove(k);
        e.apply();
        crash.delete();
    }
}
