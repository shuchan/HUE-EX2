package com.thuattn.ex2;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.UserHandle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Kho app cho xe không có CH Play: dùng Aurora Store (mã nguồn mở, GPL-3, tải từ F-Droid) để lấy app thẳng từ máy chủ Google Play.
 * HUE-EX2 không chứa và không phát lại APK của hãng nào.
 */
final class Shop {
    static final String STORE = "com.aurora.store";
    /** SHA-256 chứng chỉ ký Aurora Store trên F-Droid: file ký khác thì không cài. */
    private static final String CERT = "5c83c7672b929955dc0a1db89a5e6ae4389e2eae7ec939956041694e5815f532";
    static final String SETTINGS = "com.android.settings";
    private static final String REVANCED = "app.revanced.manager.flutter";
    /** Tên, mô tả, package. App không có trên CH Play thì thêm nguồn tải thẳng (link, hoặc "chủ/kho tên-file" để lấy bản mới nhất trên GitHub) và SHA-256 chứng chỉ ký. */
    static final String[][] APPS = {
        {"Cài đặt Android", "Bảng cài đặt đầy đủ của Android 9, có nhiều mục cài đặt gốc của xe ẩn đi. Đừng đổi mục bạn không rõ. Ô tìm kiếm trong app này không chạy trên xe.", SETTINGS,
            "https://github.com/" + Updater.REPO + "/releases/download/kho-app/com.android.settings-9.apk",
            "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"},
        {"Dịch vụ microG", "Thay dịch vụ Google cho app ReVanced (YouTube, YouTube Music bản ReVanced). Không dùng cho app Google gốc.", "app.revanced.android.gms",
            "https://github.com/ReVanced/GmsCore/releases/download/v0.3.13.2.250932/app.revanced.android.gms-250932004-signed.apk",
            "d732e4055c97f8d7a43170a6dc737dc71b6f3e0410940e1b3706c6ade1ff3488"},
        {"SmartTube", "YouTube không quảng cáo cho màn hình lớn, nút to, tự báo bản mới. Nên dùng app này trước. Muốn nghe tiếp khi mở app khác: trong SmartTube vào Cài đặt › Chung › Phát lại trong nền, chọn Chỉ âm thanh.", "org.smarttube.stable", "yuliskov/SmartTube SmartTube_stable_{v}_arm64-v8a.apk",
            "109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a"},
        {"NewPipe", "YouTube không quảng cáo, nghe nhạc chạy nền, không cần tài khoản.", "org.schabi.newpipe", "TeamNewPipe/NewPipe NewPipe_v{v}.apk",
            "cb84069bd68116bafae5ee4ee5b08a567aa6d898404e7cb12f9e756df5cf5cab"},
        {"LibreTube", "YouTube không quảng cáo, lấy video qua máy chủ trung gian Piped.", "com.github.libretube", "libre-tube/LibreTube app-release.apk",
            "720c4fcecf738a41d033b9fbe0bef97ac232030ce93e274d2e0ae232e44eeace"},
        {"ReVanced Manager", "Tự tạo YouTube và YouTube Music ReVanced ngay trên xe từ app gốc. Cài microG trước. Khó hơn các app trên, mất nhiều phút.", REVANCED, "ReVanced/revanced-manager revanced-manager-{v}.apk",
            "b6362c6ea7888efd15c0800f480786ad0f5b133b4f84e12d46afba5f9eac1223"},
        {"Google", "Cần để ra lệnh bằng giọng nói. Cài xong không cần mở hay đăng nhập.", Kit.VOICE},
        {"Giọng đọc Google", "Cần để HUE-EX2 đọc câu trả lời. App chạy ngầm, không có màn hình.", Kit.SPEECH},
        {"Vietmap Live", "Dẫn đường, cảnh báo tốc độ và camera.", "vn.vietmap.live"},
        {"Google Maps", "Bản đồ, dẫn đường. Có thể cần dịch vụ Google Play để đăng nhập.", "com.google.android.apps.maps"},
        {"YouTube Music", "Nghe nhạc. Có thể cần dịch vụ Google Play để chạy và đăng nhập.", "com.google.android.apps.youtube.music"},
        {"Spotify", "Nghe nhạc.", "com.spotify.music"},
        {"TikTok", "Xem video. Chỉ xem khi xe đỗ.", "com.zhiliaoapp.musically"},
        {"VTVgo", "Xem truyền hình. Chỉ xem khi xe đỗ.", "vn.vtv.vtvgo"},
        {"Netflix", "Xem phim. Chỉ xem khi xe đỗ.", "com.netflix.mediaclient"},
        {"Tìm Trạm Sạc", "Tìm trạm sạc xe điện.", "com.phutruongck.timtramsac"},
    };

    private Shop() { }

    private static final long MAX_BYTES = 200L * 1024 * 1024;

    /** Tải Aurora Store từ F-Droid rồi cài. Chạy trên luồng nền. */
    static String install(Context c) {
        try {
            int code = new JSONObject(Updater.fetch("https://f-droid.org/api/v1/packages/" + STORE)).getInt("suggestedVersionCode");
            return install(c, STORE, "https://f-droid.org/repo/" + STORE + "_" + code + ".apk", CERT);
        } catch (IOException | JSONException e) {
            return "Không tải được app: " + e.getMessage();
        }
    }

    /** Tải, kiểm tra đúng app và đúng người ký, rồi giao cho hệ thống cài. Chạy trên luồng nền. */
    static synchronized String install(Context c, String pkg, String url, String cert) {
        File f = new File(c.getCacheDir(), "kho-app.apk");
        try {
            Updater.download(url.startsWith("https:") ? url : newest(url), f, MAX_BYTES);
            if (!genuine(c, f, pkg, cert)) return "File tải về không đúng chữ ký, không cài";
            Updater.installFile(c, f);
            return "Tải xong, đang cài";
        } catch (IOException | RuntimeException e) {
            return "Không tải được app: " + e.getMessage();
        } finally {
            f.delete();
        }
    }

    /** Không dùng api.github.com: giới hạn 60 lần mỗi giờ cho một IP, mà xe dùng mạng di động chung IP với nhiều người. */
    private static String newest(String source) throws IOException {
        int cut = source.indexOf(' ');
        String repo = "https://github.com/" + source.substring(0, cut) + "/releases/";
        return latest(repo, Updater.landing(repo + "latest"), source.substring(cut + 1));
    }

    /** page: trang mà releases/latest chuyển tới, tận cùng bằng tag; {v} trong tên file là số phiên bản. */
    static String latest(String repo, String page, String file) {
        String tag = page.substring(page.lastIndexOf('/') + 1);
        return repo + "download/" + tag + "/" + file.replace("{v}", tag.replaceAll("[^0-9.]", ""));
    }

    @SuppressWarnings("deprecation")
    private static boolean genuine(Context c, File f, String pkg, String cert) {
        PackageInfo i = c.getPackageManager().getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES);
        return i != null && pkg.equals(i.packageName) && i.signatures != null && i.signatures.length == 1 && cert.equals(sha256(i.signatures[0].toByteArray()));
    }

    private static String sha256(byte[] data) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(data)) b.append(String.format("%02x", x));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Cho kho app và ReVanced Manager quyền cài app, lưu file, để người dùng không phải tìm trong cài đặt của xe. */
    static void allow(Context c) {
        allow(c, STORE);
        allow(c, REVANCED);
    }

    private static void allow(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            ApplicationInfo i = pm.getApplicationInfo(pkg, 0);
            // 66 = OP_REQUEST_INSTALL_PACKAGES.
            AppOpsManager.class.getMethod("setMode", int.class, int.class, String.class, int.class)
                .invoke(c.getSystemService(Context.APP_OPS_SERVICE), 66, i.uid, pkg, AppOpsManager.MODE_ALLOWED);
            for (String p : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}) {
                PackageManager.class.getMethod("grantRuntimePermission", String.class, String.class, UserHandle.class)
                    .invoke(pm, pkg, p, android.os.Process.myUserHandle());
            }
        } catch (PackageManager.NameNotFoundException e) {
            // Chưa cài thì không có gì để cấp.
        } catch (Exception e) {
            Log.w("HueEx2", "Không cấp được quyền cho " + pkg, e);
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

    /** Hình của app không có trang CH Play: file ảnh, hoặc trang F-Droid. */
    private static final String[][] PICTURES = {
        {STORE, "https://f-droid.org/en/packages/com.aurora.store/"},
        {"org.schabi.newpipe", "https://f-droid.org/en/packages/org.schabi.newpipe/"},
        {"com.github.libretube", "https://f-droid.org/en/packages/com.github.libretube/"},
        {"org.smarttube.stable", "https://github.com/yuliskov.png?size=128"},
        {REVANCED, "https://github.com/ReVanced.png?size=128"},
        {"app.revanced.android.gms", "https://github.com/ReVanced.png?size=128"},
    };
    private static final long KEEP_MS = 3L * 24 * 3600 * 1000;
    private static long tried;

    /** Tải thẳng từ trang của tác giả, không cần Aurora. */
    static boolean direct(String pkg) {
        for (String[] a : APPS) if (a[2].equals(pkg)) return a.length > 3;
        return false;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("kho", Context.MODE_PRIVATE); }

    private static File picture(Context c, String pkg) { return new File(c.getFilesDir(), "kho-" + pkg + ".png"); }

    static Drawable icon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return SETTINGS.equals(pkg) ? Ui.badge(c, "m_settings", 0xFF77777C, 68) : Drawable.createFromPath(picture(c, pkg).getPath());
        }
    }

    static String version(Context c, String pkg) {
        String now = "";
        try {
            now = Lang.t("Đã cài bản") + " " + c.getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            // Chưa cài.
        }
        String latest = prefs(c).getString("ban-" + pkg, "");
        return now + (now.length() > 0 && latest.length() > 0 ? " · " : "") + (latest.length() > 0 ? Lang.t("Mới nhất") + " " + latest : "");
    }

    /** Lấy hình và số phiên bản mới nhất, tối đa 3 ngày một lần. true nếu vừa lấy. Chạy trên luồng nền. */
    static synchronized boolean look(Context c) {
        long up = android.os.SystemClock.elapsedRealtime();
        long age = System.currentTimeMillis() - prefs(c).getLong("luc2", 0);
        if (age >= 0 && age < KEEP_MS || tried != 0 && up - tried < 600000) return false;
        tried = up;
        boolean all = look(c, STORE, null);
        for (String[] app : APPS) all &= look(c, app[2], app.length > 3 ? app[3] : null);
        if (all) prefs(c).edit().putLong("luc2", System.currentTimeMillis()).apply();
        return true;
    }

    private static boolean look(Context c, String pkg, String direct) {
        try {
            String from = direct == null && !STORE.equals(pkg) ? "https://play.google.com/store/apps/details?hl=vi&gl=VN&id=" + pkg : null;
            for (String[] p : PICTURES) if (p[0].equals(pkg)) from = p[1];
            String html = from == null || from.contains(".png") ? "" : Updater.fetch(from, 4L * 1024 * 1024);
            String image = from != null && from.contains(".png") ? from : pictureIn(html);
            if (image != null) Updater.download(image, picture(c, pkg), 1024 * 1024);
            String v = STORE.equals(pkg) ? stable(new JSONObject(Updater.fetch("https://f-droid.org/api/v1/packages/" + STORE)))
                : direct == null ? versionIn(html)
                : direct.startsWith("https:") ? "" : number(Updater.landing("https://github.com/" + direct.substring(0, direct.indexOf(' ')) + "/releases/latest"));
            if (v.length() > 0) prefs(c).edit().putString("ban-" + pkg, v).apply();
            return true;
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w("HueEx2", "Không lấy được thông tin " + pkg, e);
            return false;
        }
    }

    private static String stable(JSONObject o) throws JSONException {
        org.json.JSONArray all = o.getJSONArray("packages");
        for (int i = 0; i < all.length(); i++) {
            JSONObject x = all.getJSONObject(i);
            if (x.getInt("versionCode") == o.getInt("suggestedVersionCode")) return x.getString("versionName");
        }
        return "";
    }

    private static String number(String page) { return page.substring(page.lastIndexOf('/') + 1).replaceAll("[^0-9.]", ""); }

    /** Hình đại diện trong thẻ og:image; hình của CH Play thì xin cỡ 128. */
    static String pictureIn(String html) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("og:image\" content=\"(https://[^\"]+)\"").matcher(html);
        if (!m.find()) return null;
        String url = m.group(1);
        if (!url.startsWith("https://play-lh.")) return url;
        return (url.indexOf('=') < 0 ? url : url.substring(0, url.indexOf('='))) + "=s128";
    }

    /** Số phiên bản trong trang CH Play; rỗng khi trang ghi là tùy máy. */
    static String versionIn(String html) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[\\[\\[\"([0-9][^\"]{0,24})\"\\]\\]").matcher(html);
        return m.find() ? m.group(1) : "";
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

    private static long installedAt(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(STORE, 0).firstInstallTime;
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        }
    }

    /** Kho đã được đặt làm điện thoại từ lần cài này chưa. */
    static boolean ready(Context c) { return prefs(c).getLong("may", 0) == installedAt(c); }

    /**
     * Aurora khai với Google đúng loại máy là xe hơi, nên hầu hết app bị từ chối ("App not supported").
     * Chọn sẵn một điện thoại trong danh sách có sẵn của Aurora (mục Spoof manager), giữ đúng bản Android của xe để không nhận app quá mới.
     * Tài khoản đã đăng nhập gắn với loại máy cũ nên phải xóa để đăng nhập lại. Chạy trên luồng nền; null nếu xong.
     */
    static String prepare(Context c) {
        File f = new File(c.getCacheDir(), "kho-may.xml");
        try {
            String phone = phone(c.getPackageManager().getApplicationInfo(STORE, 0).sourceDir);
            if (phone == null) return "Kho không có loại máy phù hợp";
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            try {
                o.write(("<boolean name=\"DEVICE_SPOOF_ENABLED\" value=\"true\" />\n<string name=\"DEVICE_SPOOF_PROPERTIES\">"
                    + android.text.TextUtils.htmlEncode(phone) + "</string>\n</map>\n").getBytes("UTF-8"));
            } finally {
                o.close();
            }
            String said = RootShell.run(RootShell.PORT, PREPARE).trim();
            if (!said.endsWith("XONG")) return "Xe không cho sửa cài đặt của kho";
            prefs(c).edit().putLong("may", installedAt(c)).apply();
            return null;
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w("HueEx2", "Không chuẩn bị được kho", e);
            return "Không sửa được cài đặt của kho, ADB của xe có thể đang tắt";
        } finally {
            f.delete();
        }
    }

    private static final String PREPARE = "D=/data/data/com.aurora.store; P=$D/shared_prefs/com.aurora.store_preferences.xml; "
        + "N=/data/data/com.thuattn.ex2/cache/kho-may.xml; T=/data/local/tmp/hue-kho.xml; "
        + "[ -s $N ] && [ -d $D ] || exit 1; am force-stop com.aurora.store; O=$(stat -c %u:%g $D); mkdir -p $D/shared_prefs; "
        + "if [ -f $P ]; then sed -e 's/<map *\\/>/<map>/' -e '/\"ACCOUNT_/d' -e '/\"PREFERENCE_AUTH/d' -e '/\"DEVICE_SPOOF_/d' -e '/<\\/map>/d' $P > $T; else echo '<map>' > $T; fi; "
        + "cat $N >> $T; cat $T > $P; rm -f $T $D/databases/aurora_database*; "
        + "chown $O $D/shared_prefs $P; chmod 771 $D/shared_prefs; chmod 660 $P; restorecon -R $D; grep -q DEVICE_SPOOF_PROPERTIES $P && echo XONG";

    /** Điện thoại 64 bit có bản Android thấp nhất mà không cũ hơn xe, dạng JSON như Aurora lưu; null nếu không có. */
    private static String phone(String apk) throws IOException {
        java.util.zip.ZipFile z = new java.util.zip.ZipFile(apk);
        try {
            java.util.Properties best = null;
            for (java.util.Enumeration<? extends java.util.zip.ZipEntry> all = z.entries(); all.hasMoreElements();) {
                java.util.zip.ZipEntry e = all.nextElement();
                if (!e.getName().endsWith(".properties")) continue;
                java.util.Properties p = new java.util.Properties();
                p.load(z.getInputStream(e));
                if (better(p, best, android.os.Build.VERSION.SDK_INT)) best = p;
            }
            if (best == null) return null;
            best.setProperty("Build.VERSION.SDK_INT", String.valueOf(android.os.Build.VERSION.SDK_INT));
            best.setProperty("Build.VERSION.RELEASE", android.os.Build.VERSION.RELEASE);
            return new JSONObject(best).toString();
        } finally {
            z.close();
        }
    }

    static boolean better(java.util.Properties p, java.util.Properties best, int sdk) {
        int v = sdk(p);
        if (v < sdk || !p.getProperty("Platforms", "").startsWith("arm64-v8a,armeabi-v7a") || p.getProperty("Features", "").contains("automotive")) return false;
        if (best == null || v != sdk(best)) return best == null || v < sdk(best);
        // Cùng bản Android thì lấy máy đã thử được.
        return p.getProperty("UserReadableName", "").contains("Mi A1");
    }

    private static int sdk(java.util.Properties p) {
        try {
            return Integer.parseInt(p.getProperty("Build.VERSION.SDK_INT", "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Mở trang của một app trong kho. */
    static Intent page(String pkg) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)).setPackage(STORE);
    }
}
