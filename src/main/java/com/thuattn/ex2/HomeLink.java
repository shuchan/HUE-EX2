package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;

/**
 * Gửi trạng thái xe một chiều tới webhook của Home Assistant. Không nhận lệnh, không gửi vị trí hay tốc độ.
 * Mã webhook là bí mật, tạo ngẫu nhiên trên xe.
 */
final class HomeLink {
    private static final String DEFAULT_URL = "https://ha.thuattn.com";
    private static final long REPEAT_MS = 5 * 60000;
    static volatile String status = "Chưa gửi lần nào";
    private final SharedPreferences p;
    private String sent = "";
    private long sentAt;

    HomeLink(Context c) {
        p = c.getSharedPreferences("ha", Context.MODE_PRIVATE);
    }

    /** Phần cài đặt đang ẩn theo yêu cầu, nên cũng ngừng gửi. Lựa chọn cũ vẫn được giữ. */
    private static final boolean HIDDEN = true;

    boolean on() { return !HIDDEN && p.getBoolean("on", false); }
    void on(boolean v) { p.edit().putBoolean("on", v).apply(); }
    String url() { return p.getString("url", DEFAULT_URL); }

    /** false nếu không phải địa chỉ https hợp lệ. */
    boolean url(String v) {
        String u = clean(v);
        if (u == null) return false;
        p.edit().putString("url", u).apply();
        return true;
    }

    static String clean(String v) {
        String u = v.trim().replaceAll("/+$", "");
        return u.matches("https://[A-Za-z0-9.-]+(:\\d{1,5})?") ? u : null;
    }

    synchronized String id() {
        String id = p.getString("id", null);
        if (id == null) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder("shu_bin_");
            for (byte x : b) s.append(String.format("%02x", x & 0xff));
            id = s.toString();
            p.edit().putString("id", id).commit();
        }
        return id;
    }

    /** Gửi khi có thay đổi, hoặc 5 phút một lần để HA biết xe còn nối mạng. */
    void update(Snapshot s, long now, String time) {
        String body = s.json();
        if (body.equals(sent) && now - sentAt < REPEAT_MS) return;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url() + "/api/webhook/" + id()).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setDoOutput(true);
            OutputStream o = c.getOutputStream();
            try {
                o.write(body.getBytes("UTF-8"));
            } finally {
                o.close();
            }
            int code = c.getResponseCode();
            if (code == 200) {
                sent = body;
                sentAt = now;
                status = "Đã gửi lúc " + time;
            } else {
                status = "Máy chủ trả mã " + code + " lúc " + time;
            }
        } catch (Exception e) {
            // Không ghi địa chỉ vào trạng thái vì nó chứa mã bí mật.
            status = "Không gửi được lúc " + time + ": " + e.getClass().getSimpleName();
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Gói cấu hình để chép vào Home Assistant. */
    String yaml() { return yaml(id()); }

    static String yaml(String id) {
        StringBuilder b = new StringBuilder("# HUE-EX2: trạng thái xe Geely EX2. Giữ kín webhook_id bên dưới.\n")
            .append("template:\n  - triggers:\n      - trigger: webhook\n        webhook_id: \"").append(id)
            .append("\"\n        allowed_methods: [POST]\n        local_only: false\n    sensor:\n");
        sensor(b, "Pin", "soc", "\"%\"", "battery", "measurement");
        sensor(b, "Quãng đường còn lại", "range", "km", "distance", "measurement");
        sensor(b, "Tổng quãng đường", "odometer", "km", "distance", "total_increasing");
        sensor(b, "Nhiệt độ ngoài", "outside", "\"°C\"", "temperature", "measurement");
        sensor(b, "Ắc quy 12V", "aux", "V", "voltage", "measurement");
        b.append("      - name: \"EX2 Cập nhật\"\n        unique_id: shu_bin_updated\n        device_class: timestamp\n")
            .append("        state: \"{{ now().isoformat() }}\"\n    binary_sensor:\n");
        flag(b, "Cửa", "doors", "door");
        flag(b, "Kính", "windows", "window");
        flag(b, "Cốp trước", "hood", "opening");
        flag(b, "Cốp sau", "trunk", "opening");
        flag(b, "Cắm sạc", "plugged", "plug");
        flag(b, "Điều hòa", "climate", "running");
        return b.toString();
    }

    private static void sensor(StringBuilder b, String name, String key, String unit, String cls, String state) {
        entity(b, name, key, cls);
        b.append("        unit_of_measurement: ").append(unit).append("\n        state_class: ").append(state).append('\n');
    }

    private static void flag(StringBuilder b, String name, String key, String cls) { entity(b, name, key, cls); }

    private static void entity(StringBuilder b, String name, String key, String cls) {
        b.append("      - name: \"EX2 ").append(name).append("\"\n        unique_id: shu_bin_").append(key)
            .append("\n        device_class: ").append(cls)
            .append("\n        state: \"{{ trigger.json.").append(key).append(" }}\"")
            .append("\n        availability: \"{{ trigger.json.").append(key).append(" is not none }}\"\n");
    }
}
