package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Mở nhạc của Sơn Tùng": tìm trên YouTube rồi bảo SmartTube phát bài đầu tiên. SmartTube không có lệnh tìm và phát luôn. */
final class Songs {
    private static final String PLAYER = "org.smarttube.stable";
    private static final Pattern ASK = Pattern.compile("^(?:mở|bật|phát|nghe|tìm|cho)(?: cho)?(?: tôi| anh| em| mình)?(?: nghe)? (nhạc|bài hát|bài|ca khúc|video|playlist) (?:của |cửa )?(.+)$");
    /** "mở nhạc lên", "phát bài tiếp theo"... là điều khiển nhạc đang có, không phải tên bài. */
    private static final Pattern CONTROL = Pattern.compile("^(?:lên|đi|lại|to|nhỏ|lớn|tiếp|sau|trước|kế tiếp|nữa|nào|này|đó|khác|trên|bằng|qua|từ|ở)(?: .*)?$");
    private static final Pattern FIRST = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"");

    private Songs() { }

    /** Chữ để tìm, null nếu câu nói không nêu tên bài hay ca sĩ. */
    static String wanted(String spoken) {
        String s = java.text.Normalizer.normalize(spoken.trim().toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFC);
        Matcher m = ASK.matcher(s.replaceAll("[.,!?]+$", ""));
        if (!m.matches() || CONTROL.matcher(m.group(2)).matches()) return null;
        String kind = m.group(1);
        return kind.startsWith("bài") || kind.equals("video") ? m.group(2) : kind + " " + m.group(2);
    }

    static String first(String page) {
        Matcher m = FIRST.matcher(page);
        return m.find() ? m.group(1) : null;
    }

    /** App YouTube để mở bài: app đang phát trước, rồi tới app đã cài. null nếu chưa có. */
    static String tubeApp(Context c) {
        String[] all = {PLAYER, "app.revanced.android.youtube", "com.google.android.youtube"};
        String now = Player.now(c).app();
        for (String x : all) if (x.equals(now)) return x;
        for (String x : all) if (Apps.installed(c, x)) return x;
        return null;
    }

    /** Trả lời trên luồng khác: mạng chậm không được giữ luồng đọc xe. */
    static void play(final Context c, final String what, final AskGoogle.Said out) {
        final String app = tubeApp(c);
        if (app == null) {
            out.answer("Chưa cài SmartTube, vào Ứng dụng, Kho app để cài");
            return;
        }
        new Thread("tim-bai") {
            @Override public void run() {
                String url = "https://www.youtube.com/results?search_query=" + Uri.encode(what);
                String id = null;
                try {
                    // sp: chỉ lấy video, bỏ kênh và danh sách.
                    id = first(Updater.fetch(url + "&sp=EgIQAQ%3D%3D", 6 * 1024 * 1024));
                } catch (IOException e) {
                    android.util.Log.w("HueEx2", "Không tìm được bài", e);
                }
                if (BackgroundService.reversing) {
                    out.answer("Chưa mở được, xe đang lùi");
                    return;
                }
                try {
                    c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(id == null ? url : "https://www.youtube.com/watch?v=" + id))
                        .setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    out.answer((id == null ? "Đang tìm " : "Đang mở ") + what);
                } catch (RuntimeException e) {
                    android.util.Log.w("HueEx2", app + " không mở", e);
                    out.answer("Chưa mở được YouTube");
                }
            }
        }.start();
    }
}
