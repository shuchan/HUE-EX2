package com.thuattn.ex2;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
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
        {"Cài đặt Android", "Bảng cài đặt đầy đủ của Android 9, có nhiều mục cài đặt gốc của xe ẩn đi. Đừng đổi mục bạn không rõ.", SETTINGS,
            "https://github.com/" + Updater.REPO + "/releases/download/kho-app/com.android.settings-9.apk",
            "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"},
        {"Dịch vụ microG", "Thay dịch vụ Google cho app ReVanced (YouTube, YouTube Music bản ReVanced). Không dùng cho app Google gốc.", "app.revanced.android.gms",
            "https://github.com/ReVanced/GmsCore/releases/download/v0.3.13.2.250932/app.revanced.android.gms-250932004-signed.apk",
            "d732e4055c97f8d7a43170a6dc737dc71b6f3e0410940e1b3706c6ade1ff3488"},
        {"SmartTube", "YouTube không quảng cáo cho màn hình lớn, nút to, tự báo bản mới. Nên dùng app này trước.", "org.smarttube.stable", "yuliskov/SmartTube SmartTube_stable_{v}_arm64-v8a.apk",
            "109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a"},
        {"NewPipe", "YouTube không quảng cáo, nghe nhạc chạy nền, không cần tài khoản.", "org.schabi.newpipe", "TeamNewPipe/NewPipe NewPipe_v{v}.apk",
            "cb84069bd68116bafae5ee4ee5b08a567aa6d898404e7cb12f9e756df5cf5cab"},
        {"LibreTube", "YouTube không quảng cáo, lấy video qua máy chủ trung gian Piped.", "com.github.libretube", "libre-tube/LibreTube app-release.apk",
            "720c4fcecf738a41d033b9fbe0bef97ac232030ce93e274d2e0ae232e44eeace"},
        {"ReVanced Manager", "Tự tạo YouTube và YouTube Music ReVanced ngay trên xe từ app gốc. Cài microG trước. Khó hơn các app trên, mất nhiều phút.", REVANCED, "ReVanced/revanced-manager revanced-manager-{v}.apk",
            "b6362c6ea7888efd15c0800f480786ad0f5b133b4f84e12d46afba5f9eac1223"},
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

    /** Mở trang của một app trong kho. */
    static Intent page(String pkg) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)).setPackage(STORE);
    }
}
