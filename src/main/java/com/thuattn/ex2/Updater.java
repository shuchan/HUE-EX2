package com.thuattn.ex2;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Tự cập nhật từ GitHub Releases. Chỉ cài file APK có chữ ký riêng của tác giả, cùng package, cùng chữ ký và versionCode lớn hơn bản đang chạy,
 * và chỉ khi xe ở số P, đứng yên (người gọi kiểm tra). Mọi hàm mạng chạy trên luồng nền.
 */
final class Updater {
    static final String REPO = "shuchan/HUE-EX2";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases";
    /**
     * Khóa công khai của tác giả. Khóa platform dùng để ký APK là khóa công khai của AOSP, ai cũng ký được,
     * nên mỗi bản phải kèm file .sig ký bằng khóa riêng không nằm trong repo hay trên GitHub.
     */
    private static final String KEY = "3059301306072a8648ce3d020106082a8648ce3d03010703420004f63a89d494c05be693544ca8e14484791c9c6bf8f6272f4de8c1730ba343f0d7b09566c422c4a58c8300d00d65d7de5b4a4786fa39b67d00320307d7c21c6759";
    private static final long MAX_BYTES = 50L * 1024 * 1024;
    /** Tự kiểm tra tối đa mỗi 6 giờ. */
    static final long EVERY_MS = 6L * 3600 * 1000;

    static final class Release {
        final String version;
        final String url;

        Release(String version, String url) {
            this.version = version;
            this.url = url;
        }
    }

    private final Context context;
    private final SharedPreferences p;

    Updater(Context c) {
        context = c.getApplicationContext();
        p = context.getSharedPreferences("cap-nhat", Context.MODE_PRIVATE);
    }

    boolean auto() { return p.getBoolean("auto", true); }
    void auto(boolean v) { p.edit().putBoolean("auto", v).apply(); }
    /** Có ver 2 thì lên ver 2; tắt thì chỉ nhận các bản 1.x. */
    boolean follow() { return p.getBoolean("lenVer2", true); }
    void follow(boolean v) { p.edit().putBoolean("lenVer2", v).apply(); }
    static boolean two(String version) { return newer(version, "1.999999"); }
    /** now theo đồng hồ khởi động; nhỏ hơn lần trước nghĩa là đầu xe đã khởi động lại. */
    boolean due(long now) { long last = p.getLong("last", 0); return last == 0 || now < last || now - last >= EVERY_MS; }
    void checked(long now) { p.edit().putLong("last", now).apply(); }

    String current() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "0";
        }
    }

    /** null nếu bản trên GitHub không mới hơn bản đang chạy. */
    Release latest() throws IOException {
        boolean follow = follow();
        HttpURLConnection h = open(follow ? API + "/latest" : API + "?per_page=100");
        try {
            if (h.getResponseCode() != 200) throw new IOException("GitHub trả về " + h.getResponseCode());
            String text = read(h.getInputStream(), 4 * 1024 * 1024);
            JSONObject o = follow ? new JSONObject(text) : first(new JSONArray(text));
            if (o == null) return null;
            String tag = o.getString("tag_name");
            if (!newer(tag, current())) return null;
            JSONArray assets = o.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (a.getString("name").endsWith(".apk")) return new Release(clean(tag), a.getString("browser_download_url"));
            }
            throw new IOException("bản " + clean(tag) + " chưa có file APK");
        } catch (JSONException e) {
            throw new IOException("không đọc được trả lời của GitHub: " + e.getMessage());
        } finally {
            h.disconnect();
        }
    }

    /** Bản 1.x mới nhất; GitHub xếp bản mới lên đầu. */
    private static JSONObject first(JSONArray all) throws JSONException {
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.getJSONObject(i);
            if (!o.getBoolean("prerelease") && !two(o.getString("tag_name"))) return o;
        }
        return null;
    }

    /** Tải, kiểm tra rồi giao cho hệ thống cài. App bị đóng khi cài xong và được mở lại qua BootReceiver. */
    private File file() { return new File(context.getCacheDir(), "cap-nhat.apk"); }

    /** Tải và kiểm tra; null nếu đã sẵn sàng cài. IOException là lỗi mạng, thử lại được. */
    String prepare(Release r) throws IOException {
        try {
            // Tải chữ ký trước: bản thiếu chữ ký thì không tốn mạng tải APK.
            File sig = new File(context.getCacheDir(), "cap-nhat.sig");
            download(r.url + ".sig", sig, 1024);
            download(r.url, file(), MAX_BYTES);
            return signed(file(), sig, KEY) ? verify(file()) : "File tải về không có chữ ký của tác giả, không cài";
        } catch (RuntimeException e) {
            return "Không cập nhật được: " + e;
        }
    }

    String commit(Release r) {
        try {
            // Cài là app bị đóng: đóng đoạn video đang ghi trước, không thì đoạn đó hỏng.
            Recorder.get(context).rest("Đang cập nhật");
            installFile(context, file());
            return "Đang cài bản " + r.version;
        } catch (IOException e) {
            return "Không cập nhật được: " + e.getMessage();
        } catch (RuntimeException e) {
            // Ví dụ thiếu quyền INSTALL_PACKAGES khi đầu xe không nhận khóa platform.
            return "Không cập nhật được: " + e;
        }
    }

    static final String DONE = "com.thuattn.ex2.DA_CAI";

    /**
     * Giao file APK cho hệ thống cài, không hỏi lại (cần quyền INSTALL_PACKAGES của app ký platform).
     * Kết quả gửi về broadcast DONE. Chạy trên luồng nền.
     */
    static void installFile(Context c, File f) throws IOException { installFiles(c, java.util.Collections.singletonList(f)); }

    /** Một app gồm nhiều file (base.apk và split_*.apk) thì cài chung một lần. */
    static void installFiles(Context c, java.util.List<File> files) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
        PackageInstaller.Session s = pi.openSession(id);
        try {
            for (int i = 0; i < files.size(); i++) {
                File f = files.get(i);
                OutputStream o = s.openWrite("apk" + i, 0, f.length());
                InputStream in = new FileInputStream(f);
                try {
                    copy(in, o, f.length());
                    s.fsync(o);
                } finally {
                    in.close();
                    o.close();
                }
            }
            Intent done = new Intent(DONE).setPackage(c.getPackageName());
            s.commit(PendingIntent.getBroadcast(c, id, done, 0).getIntentSender());
        } finally {
            s.close();
        }
    }

    /** sig là chữ ký ECDSA (SHA-256) của toàn bộ file f, key là khóa công khai dạng hex. */
    static boolean signed(File f, File sig, String key) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(new BigInteger(key, 16).toByteArray())));
            byte[] b = new byte[64 * 1024];
            for (int n = in.read(b); n > 0; n = in.read(b)) s.update(b, 0, n);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            InputStream si = new FileInputStream(sig);
            try {
                copy(si, o, 1024);
            } finally {
                si.close();
            }
            return s.verify(o.toByteArray());
        } catch (GeneralSecurityException e) {
            return false;
        } finally {
            in.close();
        }
    }

    /** null nếu file đúng là bản mới của chính app này, ký cùng khóa. */
    @SuppressWarnings("deprecation")
    private String verify(File f) {
        PackageManager pm = context.getPackageManager();
        PackageInfo got = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES);
        if (got == null) return "File tải về không phải APK hợp lệ";
        try {
            PackageInfo mine = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
            if (!mine.packageName.equals(got.packageName)) return "File tải về là app khác (" + got.packageName + ")";
            if (got.versionCode <= mine.versionCode) return "File tải về không mới hơn bản đang chạy";
            if (got.signatures == null || got.signatures.length == 0 || !got.signatures[0].equals(mine.signatures[0])) {
                return "File tải về ký bằng khóa khác, không cài";
            }
            return null;
        } catch (PackageManager.NameNotFoundException e) {
            return String.valueOf(e);
        }
    }

    /** So số phiên bản dạng v1.2.3; phần không phải số coi là 0. */
    static boolean newer(String tag, String current) {
        String[] a = clean(tag).split("\\.");
        String[] b = clean(current).split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? number(a[i]) : 0;
            int y = i < b.length ? number(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static String clean(String v) {
        v = v.trim();
        return v.startsWith("v") || v.startsWith("V") ? v.substring(1) : v;
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("Accept", "application/vnd.github+json, */*;q=0.5");
        h.setRequestProperty("User-Agent", "HUE-EX2");
        return h;
    }

    static void download(String url, File to, long max) throws IOException { download(url, to, max, new long[1]); }

    /** size[0] nhận cỡ file ngay khi máy chủ trả lời, để hiện phần trăm; -1 nếu máy chủ không nói. */
    static void download(String url, File to, long max, long[] size) throws IOException {
        long had = 0;
        for (int left = 5; ; left--) {
            try {
                part(url, to, had, max, size);
                return;
            } catch (IOException e) {
                // Mạng trên xe hay rớt giữa chừng: tải tiếp từ chỗ dừng, thử lại vài lần. Máy chủ từ chối thì thôi.
                if (left == 0 || size[0] == 0 || to.length() >= max) throw e;
                had = to.length();
                android.os.SystemClock.sleep(2000);
            }
        }
    }

    private static void part(String url, File to, long had, long max, long[] size) throws IOException {
        HttpURLConnection h = open(url);
        if (had > 0) h.setRequestProperty("Range", "bytes=" + had + "-");
        try {
            int code = h.getResponseCode();
            if (code != 200 && code != 206) throw new IOException("tải APK lỗi " + code);
            // Máy chủ không cho tải tiếp thì tải lại từ đầu.
            if (code == 200) had = 0;
            long rest = h.getContentLengthLong();
            size[0] = rest < 0 ? -1 : had + rest;
            InputStream in = h.getInputStream();
            OutputStream o = new FileOutputStream(to, had > 0);
            try {
                copy(in, o, max - had);
            } finally {
                o.close();
                in.close();
            }
            if (rest >= 0 && to.length() < size[0]) throw new IOException("mất mạng giữa chừng");
        } finally {
            h.disconnect();
        }
    }

    /** Địa chỉ cuối cùng sau khi trang chuyển hướng. */
    static String landing(String url) throws IOException {
        HttpURLConnection h = open(url);
        try {
            if (h.getResponseCode() != 200) throw new IOException("máy chủ trả về " + h.getResponseCode());
            return h.getURL().toString();
        } finally {
            h.disconnect();
        }
    }

    static String fetch(String url) throws IOException { return fetch(url, 1024 * 1024); }

    static String fetch(String url, long max) throws IOException {
        HttpURLConnection h = open(url);
        try {
            if (h.getResponseCode() != 200) throw new IOException("máy chủ trả về " + h.getResponseCode());
            return read(h.getInputStream(), max);
        } finally {
            h.disconnect();
        }
    }

    private static String read(InputStream in, long max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            copy(in, o, max);
        } finally {
            in.close();
        }
        return o.toString("UTF-8");
    }

    private static void copy(InputStream in, OutputStream o, long max) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) throw new IOException("file quá lớn");
            o.write(buf, 0, n);
        }
    }
}
