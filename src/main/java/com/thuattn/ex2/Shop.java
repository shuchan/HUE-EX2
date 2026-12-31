package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Kho app cho xe không có CH Play: tải thẳng từ trang của tác giả hoặc từ APKPure, kiểm tra đúng chữ ký của hãng rồi cài.
 * HUE-EX2 không chứa và không phát lại APK của hãng nào.
 */
final class Shop {
    /** Kho cũ, bỏ từ 0.25.0; xe đã cài thì vẫn duyệt hộ app tải từ đó. */
    private static final String STORE = "com.aurora.store";
    static final String SETTINGS = "com.android.settings";
    /** Khóa ký các app của Google trên Android 7 tới 12. */
    private static final String GOOGLE = "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83";
    /**
     * Tên, mô tả, package, nguồn tải, SHA-256 chứng chỉ ký (file ký khác thì không cài).
     * Nguồn: link; link thư mục và tên file có {v}; "chủ/kho tên-file" là bản mới nhất trên GitHub; rỗng là APKPure.
     */
    static final String WAZE = "com.waze";
    static final String[][] APPS = {
        {"Google", "Cần để ra lệnh bằng giọng nói. Cài xong không cần mở hay đăng nhập.", Kit.VOICE, "", GOOGLE},
        {"Giọng đọc Google", "Cần để HUE-EX2 đọc câu trả lời. App chạy ngầm, không có màn hình.", Kit.SPEECH, "", GOOGLE},
        {"SmartTube", "YouTube không quảng cáo cho màn hình lớn, nút to. Muốn nghe tiếp khi mở app khác: trong SmartTube vào Cài đặt › Chung › Phát lại trong nền, chọn Chỉ âm thanh.", "org.smarttube.stable", "yuliskov/SmartTube SmartTube_stable_{v}_arm64-v8a.apk",
            "109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a"},
        {"YouTube ReVanced", "YouTube giống trên điện thoại, không quảng cáo, nghe tiếp khi mở app khác. Cần cài Dịch vụ microG ở cuối danh sách trước.", "app.revanced.android.youtube",
            "https://github.com/NoName-exe/revanced/releases/download/120/youtube-revanced-v20.40.45-all.apk",
            "637c226c67aec0cdbc6f49cd476d5247f999122606286273e16233a913a088b4"},
        {"Metrolist (YouTube Music)", "Nghe nhạc từ YouTube Music, không quảng cáo, chạy nền. App YouTube Music gốc cần dịch vụ Google Play nên không mở được trên xe.", "com.metrolist.music", "MetrolistGroup/Metrolist Metrolist-foss.apk",
            "e32c4f2efd7ee9548faee22e45a60425f7728a55a610fd5e8ab9364f74b7bcc9"},
        {"Spotify", "Nghe nhạc.", "com.spotify.music", "", "6505b181933344f93893d586e399b94616183f04349cb572a9e81a3335e28ffd"},
        {"SoundCloud", "Nghe nhạc.", "com.soundcloud.android", "", "aff930d671fa0a57b8c41d1678cc2a8ea717075a74e346942a140afa441339d2"},
        {"VLC", "Xem video và nghe nhạc từ USB.", "org.videolan.vlc", "https://get.videolan.org/vlc-android/last/VLC-Android-{v}-arm64-v8a.apk",
            "c8768d2cea0c4b622e419b4b4715981946821e4ebc035fb41776cad395a7f68e"},
        {"Vietmap Live", "Dẫn đường, cảnh báo tốc độ và camera.", "vn.vietmap.live", "", "684cedb49ccaca3e114de682417001b14e9d945d6f73cf05b25ca354d4a8bfee"},
        {"Waze", "Dẫn đường, cảnh báo giao thông.", WAZE, "", "03637f6c5d8f604e6fdb79a6ffbfa578de4e318f8da22fc6106665247f8807d7"},
        {"Waze Mod", "Waze bản tiếng Việt của wazemod.io.vn: biển giới hạn tốc độ to, đọc tốc độ cho phép, báo khi chạy quá. Dùng thay Waze gốc, không cài cùng lúc được.", WAZE,
            "https://media.chisadin.id.vn/Waze/V17/Legacy/Waze_Mod_8.0_release_20261122_014157.apk",
            "4305d945e2a61cd6e36e81ceb8bc64ac083112a18e45e5e550feabd5b7f48f8a"},
        {"Google Maps", "Bản đồ, dẫn đường. Có thể cần dịch vụ Google Play để đăng nhập.", "com.google.android.apps.maps", "", GOOGLE},
        {"Tìm Trạm Sạc", "Tìm trạm sạc xe điện.", "com.phutruongck.timtramsac", "", "2e815f297a11220c50884fdd2adebb0d560bb370c52d37b88e79cf0b9838f4ff"},
        {"VTVgo", "Xem truyền hình. Chỉ xem khi xe đỗ.", "vn.vtv.vtvgo", "", "651a068b47d26e1a79ba6fcdae64eab8b512bde27d1ca60e20686cf06c94f227"},
        {"Netflix", "Xem phim. Chỉ xem khi xe đỗ.", "com.netflix.mediaclient", "", "363863596ea99241eb71b1a985553aa604de3ea3c5f0c546742390e682164e6b"},
        {"TikTok", "Xem video. Chỉ xem khi xe đỗ.", "com.zhiliaoapp.musically", "", "9041803e91bcb814b4b4399fb5c85a91640b755e5e8ba76813814bf4cf2ab5ba"},
        {"Cài đặt Android", "Bảng cài đặt đầy đủ của Android 9, có nhiều mục cài đặt gốc của xe ẩn đi. Đừng đổi mục bạn không rõ. Ô tìm kiếm trong app này không chạy trên xe.", SETTINGS,
            "https://github.com/" + Updater.REPO + "/releases/download/kho-app/com.android.settings-9.apk",
            "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"},
        {"Dịch vụ microG", "Thay dịch vụ Google cho app ReVanced (YouTube, YouTube Music bản ReVanced). Không dùng cho app Google gốc.", "app.revanced.android.gms",
            "https://github.com/ReVanced/GmsCore/releases/download/v0.3.13.2.250932/app.revanced.android.gms-250932004-signed.apk",
            "d732e4055c97f8d7a43170a6dc737dc71b6f3e0410940e1b3706c6ade1ff3488"},
    };

    /**
     * SHA-256 của các file có link cố định: Cài đặt Android, bộ nghe A, bộ nghe B, microG, YouTube ReVanced, Waze Mod.
     * Khóa ký của chúng công khai hoặc không phải của hãng nên phải đúng từng byte. Đổi link thì sửa ở đây.
     */
    private static final List<String> OWN = java.util.Arrays.asList(
        "ae6783a16518782c9ebf013f06484cd666614e2c3362cba5805a8f4e920dbff0",
        "510dca9d39c167622b389f27beca2d1c93807f15e0d431c0cc7204f61d730bc5",
        "b78972230cfb68b5ae10d7ed96576afa2980c5e296125f5df275cdcf8a74d41e",
        "62119f040d629a9cd3225f280649a464936730c6466cafb5b9dd5ded14269a65",
        "7d236ad2a7596bc603977555bf23df69b94d57cd01dba3883dfe429582b4c750",
        "23c7fdf3699ede18ae8e6cc31a26f6cdb3eed3624fb040f919e986a75c2e26e8");

    /** Link cố định, không tự có bản mới. */
    static boolean fixed(String source) { return source.startsWith("https:") && !source.contains("{v}"); }

    static boolean modded(String[] app) { return app[2].equals("app.revanced.android.youtube") || WAZE.equals(app[2]) && fixed(app[3]); }

    /** Waze và Waze Mod chung tên gói: phải xem chữ ký mới biết đang cài bản nào. */
    static boolean installed(Context c, String[] app) {
        if (!Apps.installed(c, app[2])) return false;
        if (!WAZE.equals(app[2])) return true;
        try {
            return signed(c.getPackageManager().getPackageInfo(WAZE, PackageManager.GET_SIGNATURES), app[4]);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private Shop() { }

    private static final long MAX_BYTES = 700L * 1024 * 1024;

    /** App đang tải và file đang ghi, để hiện phần trăm. */
    private static volatile String loading = "";
    private static volatile String from = "";
    private static volatile File target;
    private static volatile long[] size = new long[1];

    /** Phần trăm đã tải, -1 nếu app này không đang tải. */
    static int progress(String pkg) {
        File f = target;
        if (!loading.equals(pkg) || f == null) return -1;
        long all = size[0];
        return all <= 0 ? 0 : (int) Math.min(100, f.length() * 100 / all);
    }

    static int progress(String[] app) { return from.equals(app[3]) ? progress(app[2]) : -1; }

    /** Tải, kiểm tra đúng app và đúng người ký, rồi giao cho hệ thống cài. Chạy trên luồng nền. */
    static synchronized String install(Context c, String pkg, String source, String cert) {
        File dir = new File(c.getCacheDir(), "kho");
        empty(dir);
        File f = new File(dir, "tai-ve");
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return "Không tải được app: không ghi được vào bộ nhớ";
            size = new long[1];
            target = f;
            from = source;
            loading = pkg;
            Updater.download(source.length() == 0 ? pure(pkg).url : link(source), f, MAX_BYTES, size);
            List<File> parts = parts(f, dir);
            if (fixed(source) && !OWN.contains(sha256(f)) || !genuine(c, parts.get(0), pkg, cert)) return "File tải về không đúng chữ ký, không cài";
            if (WAZE.equals(pkg) && !clear(c, cert)) return "Chưa gỡ được bản Waze đang có. Gỡ ở Quản lý app rồi bấm Tải lại";
            Updater.installFiles(c, parts);
            return "Tải xong, đang cài";
        } catch (IOException | JSONException | RuntimeException e) {
            return "Không tải được app: " + e.getMessage();
        } finally {
            loading = "";
            empty(dir);
        }
    }

    /** Gỡ bản Waze ký khác, vì Android không cho cài đè. */
    private static boolean clear(Context c, String cert) {
        if (!Apps.installed(c, WAZE) || installed(c, new String[]{"", "", WAZE, "", cert})) return true;
        Apps.uninstall(c, WAZE);
        for (int i = 0; i < 60 && Apps.installed(c, WAZE); i++) android.os.SystemClock.sleep(500);
        return !Apps.installed(c, WAZE);
    }

    private static void empty(File dir) {
        File[] all = dir.listFiles();
        if (all != null) for (File f : all) f.delete();
    }

    /** File tải về là một APK, hoặc gói XAPK chứa base và các phần tách. File đầu là base. */
    private static List<File> parts(File f, File dir) throws IOException, JSONException {
        List<File> out = new ArrayList<File>();
        ZipFile z = new ZipFile(f);
        try {
            ZipEntry about = z.getEntry("manifest.json");
            if (about == null || z.getEntry("AndroidManifest.xml") != null) {
                out.add(f);
                return out;
            }
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            copy(z.getInputStream(about), text, 4L * 1024 * 1024);
            JSONArray all = new JSONObject(text.toString("UTF-8")).getJSONArray("split_apks");
            for (int i = 0; i < all.length(); i++) {
                ZipEntry e = z.getEntry(all.getJSONObject(i).getString("file"));
                if (e == null) throw new IOException("gói tải về thiếu file");
                // Tự đặt tên file, không lấy tên trong gói.
                File part = new File(dir, "phan-" + i + ".apk");
                copy(z.getInputStream(e), new FileOutputStream(part), MAX_BYTES);
                if ("base".equals(all.getJSONObject(i).getString("id"))) out.add(0, part);
                else out.add(part);
            }
            if (out.isEmpty()) throw new IOException("gói tải về rỗng");
            return out;
        } finally {
            z.close();
        }
    }

    private static void copy(InputStream in, OutputStream o, long max) throws IOException {
        try {
            byte[] b = new byte[64 * 1024];
            long all = 0;
            for (int n = in.read(b); n > 0; n = in.read(b)) {
                all += n;
                if (all > max) throw new IOException("file quá lớn");
                o.write(b, 0, n);
            }
        } finally {
            in.close();
            o.close();
        }
    }

    /** Một bản trên APKPure. */
    static final class Pure {
        final String url, name;
        final long code;

        Pure(String url, String name, long code) {
            this.url = url;
            this.name = name;
            this.code = code;
        }
    }

    /** Hỏi APKPure bản mới nhất chạy được trên Android và chip của xe này. */
    private static Pure pure(String pkg) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.pureapk.com/m/v3/cms/app_version?hl=en-US&package_name=" + pkg).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("User-Agent", "HUE-EX2");
        h.setRequestProperty("x-cv", "3172501");
        h.setRequestProperty("x-sv", String.valueOf(android.os.Build.VERSION.SDK_INT));
        h.setRequestProperty("x-abis", android.text.TextUtils.join(",", android.os.Build.SUPPORTED_ABIS));
        h.setRequestProperty("x-gp", "1");
        try {
            if (h.getResponseCode() != 200) throw new IOException("APKPure trả về " + h.getResponseCode());
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            copy(h.getInputStream(), o, 8L * 1024 * 1024);
            Pure p = newest(o.toString("ISO-8859-1"));
            if (p == null) throw new IOException("APKPure không có bản cho xe này");
            return p;
        } finally {
            h.disconnect();
        }
    }

    private static final Pattern LINK = Pattern.compile("(X?APK)J([\\x00-\\xff]{1,2}?)https://download\\.pureapk\\.com/", Pattern.DOTALL);

    /**
     * Câu trả lời là protobuf, mới nhất đứng trước: loại file, rồi link có độ dài đi trước.
     * Lấy gói XAPK đầu tiên vì đó là bản nguyên của CH Play; file APK đơn có khi do người dùng tải lên. null nếu không có gì.
     */
    static Pure newest(String answer) {
        Pure apk = null;
        Matcher m = LINK.matcher(answer);
        while (m.find()) {
            String n = m.group(2);
            int length = n.charAt(0) & 127 | (n.length() > 1 ? n.charAt(1) << 7 : 0);
            int from = m.end(2);
            if (from + length > answer.length()) continue;
            String url = answer.substring(from, from + length);
            Pure p = new Pure(url, field(url, "vn"), number(field(url, "vc")));
            // Bản cho TV (SoundCloud) không dùng được bằng cảm ứng.
            if (p.name.contains("-tv-")) continue;
            if (m.group(1).equals("XAPK")) return p;
            if (apk == null) apk = p;
        }
        return apk;
    }

    /** Tham số c của link là "1|LOẠI|base64", bên trong có vn (tên phiên bản) và vc (mã phiên bản). */
    private static String field(String url, String key) {
        try {
            Matcher m = Pattern.compile("[?&]c=([^&]+)").matcher(url);
            if (!m.find()) return "";
            String[] c = URLDecoder.decode(m.group(1), "UTF-8").split("\\|");
            Matcher f = Pattern.compile("(?:^|&)" + key + "=([^&]*)").matcher(unbase64(c[c.length - 1]));
            return f.find() ? URLDecoder.decode(f.group(1), "UTF-8") : "";
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /** Tự giải vì android.util.Base64 không chạy trong kiểm thử, còn java.util.Base64 không có trong android-23. */
    private static String unbase64(String s) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int bits = 0, n = 0;
        for (char x : s.replace('-', '+').replace('_', '/').toCharArray()) {
            int v = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".indexOf(x);
            if (v < 0) break;
            bits = bits << 6 | v;
            n += 6;
            if (n >= 8) o.write(bits >> (n -= 8));
        }
        return o.toString("UTF-8");
    }

    private static long number(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Không dùng api.github.com: giới hạn 60 lần mỗi giờ cho một IP, mà xe dùng mạng di động chung IP với nhiều người. */
    private static String link(String source) throws IOException {
        if (source.startsWith("https:")) return source.contains("{v}") ? source.replace("{v}", listed(source)) : source;
        int cut = source.indexOf(' ');
        String repo = "https://github.com/" + source.substring(0, cut) + "/releases/";
        return latest(repo, Updater.landing(repo + "latest"), source.substring(cut + 1));
    }

    /** Số phiên bản trong trang liệt kê file của thư mục chứa source. */
    private static String listed(String source) throws IOException {
        int cut = source.lastIndexOf('/') + 1;
        String v = listed(Updater.fetch(source.substring(0, cut)), source.substring(cut));
        if (v.length() == 0) throw new IOException("không thấy bản mới nhất");
        return v;
    }

    static String listed(String html, String file) {
        int at = file.indexOf("{v}");
        Matcher m = Pattern.compile(Pattern.quote(file.substring(0, at)) + "([0-9.]+)" + Pattern.quote(file.substring(at + 3))).matcher(html);
        return m.find() ? m.group(1) : "";
    }

    /** page: trang mà releases/latest chuyển tới, tận cùng bằng tag; {v} trong tên file là số phiên bản. */
    static String latest(String repo, String page, String file) {
        String tag = page.substring(page.lastIndexOf('/') + 1);
        return repo + "download/" + tag + "/" + file.replace("{v}", tag.replaceAll("[^0-9.]", ""));
    }

    @SuppressWarnings("deprecation")
    private static boolean genuine(Context c, File f, String pkg, String cert) {
        PackageInfo i = c.getPackageManager().getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES);
        return i != null && pkg.equals(i.packageName) && signed(i, cert);
    }

    @SuppressWarnings("deprecation")
    private static boolean signed(PackageInfo i, String cert) {
        return i.signatures != null && i.signatures.length == 1 && cert.equals(sha256(i.signatures[0].toByteArray()));
    }

    private static String sha256(File f) throws IOException {
        InputStream in = new java.io.FileInputStream(f);
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[64 * 1024];
            for (int n = in.read(b); n > 0; n = in.read(b)) d.update(b, 0, n);
            return hex(d.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        } finally {
            in.close();
        }
    }

    private static String hex(byte[] all) {
        StringBuilder b = new StringBuilder();
        for (byte x : all) b.append(String.format("%02x", x));
        return b.toString();
    }

    private static String sha256(byte[] data) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Màn hình cài đặt có sẵn của xe; cài thêm Cài đặt Android thì hai app cùng nhận, hệ thống sẽ hỏi chọn nếu không chỉ rõ. */
    static Intent setting(Context c, String action) {
        Intent i = new Intent(action);
        for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)) {
            if (!SETTINGS.equals(r.activityInfo.packageName)) return i.setClassName(r.activityInfo.packageName, r.activityInfo.name);
        }
        return i;
    }

    /** Hình của app không có trang CH Play. */
    private static final String[][] PICTURES = {
        {"org.smarttube.stable", "https://github.com/yuliskov.png?size=128"},
        {"com.metrolist.music", "https://github.com/MetrolistGroup.png?size=128"},
        {"app.revanced.android.gms", "https://github.com/ReVanced.png?size=128"},
        {"app.revanced.android.youtube", "https://github.com/ReVanced.png?size=128"},
    };
    private static final long KEEP_MS = 24L * 3600 * 1000;
    private static long tried;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("kho", Context.MODE_PRIVATE); }

    private static File picture(Context c, String pkg) { return new File(c.getFilesDir(), "kho-" + pkg + ".png"); }

    static Drawable icon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return SETTINGS.equals(pkg) ? Ui.badge(c, "m_settings", 0xFF77777C, 68) : Drawable.createFromPath(picture(c, pkg).getPath());
        }
    }

    static String version(Context c, String[] app) {
        String pkg = app[2];
        String now = "";
        try {
            if (installed(c, app)) now = Lang.t("Đã cài bản") + " " + c.getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            // Chưa cài.
        }
        String latest = fixed(app[3]) ? "" : prefs(c).getString("ban-" + pkg, "");
        return now + (now.length() > 0 && latest.length() > 0 ? " · " : "") + (latest.length() > 0 ? Lang.t("Mới nhất") + " " + latest : "");
    }

    /** Kho đang có bản mới hơn bản đã cài. */
    static boolean stale(Context c, String[] app) {
        if (fixed(app[3])) return false;
        String pkg = app[2];
        try {
            PackageInfo i = c.getPackageManager().getPackageInfo(pkg, 0);
            long code = prefs(c).getLong("ma-" + pkg, 0);
            String latest = prefs(c).getString("ban-" + pkg, "");
            return code > 0 ? code > i.versionCode : latest.length() > 0 && i.versionName != null && Updater.newer(latest, i.versionName);
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Lấy hình và số phiên bản mới nhất, tối đa mỗi ngày một lần. true nếu vừa lấy. Chạy trên luồng nền. */
    static boolean look(Context c) {
        long up = android.os.SystemClock.elapsedRealtime();
        long age = System.currentTimeMillis() - prefs(c).getLong("luc4", 0);
        if (age >= 0 && age < KEEP_MS || tried != 0 && up - tried < 600000) return false;
        tried = up;
        boolean all = true;
        for (String[] app : APPS) all &= look(c, app[2], app[3]);
        if (all) prefs(c).edit().putLong("luc4", System.currentTimeMillis()).apply();
        return true;
    }

    private static boolean look(Context c, String pkg, String source) {
        try {
            if (!SETTINGS.equals(pkg) && !picture(c, pkg).isFile()) {
                String image = null;
                for (String[] p : PICTURES) if (p[0].equals(pkg)) image = p[1];
                if (image == null) image = pictureIn(Updater.fetch("https://play.google.com/store/apps/details?hl=vi&gl=VN&id=" + pkg, 4L * 1024 * 1024));
                if (image != null) Updater.download(image, picture(c, pkg), 1024 * 1024);
            }
            SharedPreferences.Editor e = prefs(c).edit();
            if (source.length() == 0) {
                Pure p = pure(pkg);
                e.putString("ban-" + pkg, p.name).putLong("ma-" + pkg, p.code);
            } else if (!source.startsWith("https:")) {
                String page = Updater.landing("https://github.com/" + source.substring(0, source.indexOf(' ')) + "/releases/latest");
                e.putString("ban-" + pkg, page.substring(page.lastIndexOf('/') + 1).replaceAll("[^0-9.]", ""));
            } else if (source.contains("{v}")) {
                e.putString("ban-" + pkg, listed(source));
            }
            e.apply();
            return true;
        } catch (IOException | RuntimeException e) {
            Log.w("HueEx2", "Không lấy được thông tin " + pkg, e);
            return false;
        }
    }

    /** Hình đại diện trong thẻ og:image; hình của CH Play thì xin cỡ 128. */
    static String pictureIn(String html) {
        Matcher m = Pattern.compile("og:image\" content=\"(https://[^\"]+)\"").matcher(html);
        if (!m.find()) return null;
        String url = m.group(1);
        if (!url.startsWith("https://play-lh.")) return url;
        return (url.indexOf('=') < 0 ? url : url.substring(0, url.indexOf('='))) + "=s128";
    }

    private static final java.util.Set<Integer> APPROVED = new java.util.HashSet<Integer>();

    /** Duyệt app mà người dùng đã bấm cài trong Aurora Store. true nếu còn app của kho đang cài dở. */
    static synchronized boolean approve(Context c) {
        boolean wait = false;
        android.content.pm.PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        for (android.content.pm.PackageInstaller.SessionInfo s : pi.getAllSessions()) {
            if (!STORE.equals(s.getInstallerPackageName()) || APPROVED.contains(s.getSessionId())) continue;
            try {
                if (!s.getClass().getField("sealed").getBoolean(s)) {
                    wait = true;
                    continue;
                }
                // Duyệt hai lần thì hệ thống cài lại từ đầu và báo lỗi.
                APPROVED.add(s.getSessionId());
                pi.getClass().getMethod("setPermissionsResult", int.class, boolean.class).invoke(pi, s.getSessionId(), true);
            } catch (Exception e) {
                Log.w("HueEx2", "Không duyệt được app từ kho", e);
            }
        }
        return wait;
    }
}
