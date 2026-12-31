package com.thuattn.ex2;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

/** Hai gói nghe ngoại tuyến cài thêm (thư mục nghe/). Tách khỏi app để app nhẹ và gói lỗi không kéo app dừng theo. */
final class Offline {
    static final String FAMILY = "com.thuattn.ex2.nghe.";
    static final String PHRASES = "com.thuattn.ex2.CAU";
    static final String[] NAMES = {"Chỉ Google", "Google, mất mạng dùng bộ A", "Google, mất mạng dùng bộ B"};
    static final int A = 1, B = 2;
    private static final String CERT = "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8";

    private Offline() { }

    static String pkg(int which) { return which == A ? FAMILY + "a" : which == B ? FAMILY + "b" : null; }

    /** Gói đang chọn và đã cài, null nếu không có. */
    static String ready(Context c) {
        String p = pkg(new Memory(c).offline());
        return p != null && Apps.installed(c, p) ? p : null;
    }

    /** Chạy trên luồng nền. */
    static String install(Context c, int which) {
        return Shop.install(c, pkg(which), "https://github.com/" + Updater.REPO + "/releases/download/kho-app/HUE-EX2-nghe-" + (which == A ? "a" : "b") + "-arm64-v8a.apk", CERT);
    }

    /** Có mạng nào nói là ra được Internet không. Không đòi VALIDATED: chưa biết xe có kiểm tra được mạng ở Việt Nam không. */
    static boolean online(Context c) {
        ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n != null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
