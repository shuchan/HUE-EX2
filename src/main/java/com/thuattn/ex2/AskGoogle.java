package com.thuattn.ex2;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;

/**
 * Câu nói không phải lệnh xe: mở app nếu là tên app, không thì hỏi Google (miễn phí, không cần khóa).
 * Trang tìm kiếm tải ngầm, không hiện lên màn hình; chỉ lấy câu trả lời.
 */
final class AskGoogle {
    interface Said { void answer(String s); }

    private static final Pattern WEATHER = Pattern.compile("Cao: \\d+°C? Thấp: \\d+°");
    private static final int LONGEST = 300;
    private static final long STEP_MS = 150, LIMIT_MS = 12000;
    /** Phần tóm tắt AI thường hiện sau kết quả thường nên chờ thêm chừng này. */
    private static final long OVERVIEW_MS = 1000;
    /** Tăng mỗi câu hỏi mới để câu cũ không trả lời chen vào. */
    private static volatile int turn;

    /** Trình duyệt ngầm tạo sẵn lúc bắt đầu nghe, để khỏi chờ mở khi đã có câu hỏi. */
    private static WebView ready;

    private AskGoogle() { }

    /** Gọi trên luồng chính. */
    static void warm(Context c) {
        if (ready != null || !new Memory(c).google()) return;
        try {
            ready = new WebView(c.getApplicationContext());
            // Trang rỗng của Google: chỉ để nối sẵn đường truyền.
            ready.loadUrl("https://www.google.com/generate_204");
            final WebView mine = ready;
            // Không giữ lâu: hệ thống tắt tiến trình của trình duyệt ngầm thì app cũng bị tắt theo.
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override public void run() {
                    if (ready != mine) return;
                    ready = null;
                    mine.destroy();
                }
            }, 30000);
        } catch (RuntimeException e) {
            Log.w("HueEx2", "Không tạo được WebView", e);
        }
    }

    /** Câu trả lời tới trên luồng bất kỳ. */
    static void ask(final Context c, final String question, final Said out) {
        final int mine = ++turn;
        String app = Apps.open(c, question, false);
        if (app != null) {
            out.answer(app);
            return;
        }
        if (VoiceMatch.verb(question) != VoiceMatch.NONE) {
            out.answer("Chưa thấy app hay mục nào như vậy: " + question);
            return;
        }
        if (!new Memory(c).google() || question.trim().indexOf(' ') < 0) {
            out.answer("Chưa hiểu: " + question);
            return;
        }
        final Handler ui = new Handler(Looper.getMainLooper());
        ui.post(new Runnable() {
            @Override public void run() {
                try {
                    load(c.getApplicationContext(), ui, mine, question, out);
                } catch (RuntimeException e) {
                    // Trình duyệt nhúng của xe đang cập nhật hoặc bị tắt.
                    Log.w("HueEx2", "Không tạo được WebView", e);
                    out.answer("Chưa hỏi được Google");
                }
            }
        });
    }

    private static void load(Context c, final Handler ui, final int mine, String question, final Said out) {
        final WebView w = ready != null ? ready : new WebView(c);
        ready = null;
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setBlockNetworkImage(true);
        s.setAllowFileAccess(false);
        final boolean[] failed = {false};
        w.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) failed[0] = true;
            }
        });
        // Trang cần có kích thước thì mới dàn chữ.
        w.layout(0, 0, 1080, 3000);
        w.loadUrl("https://www.google.com/search?hl=vi&q=" + Uri.encode(question));
        final long start = SystemClock.elapsedRealtime();
        ui.postDelayed(new Runnable() {
            private String found;
            private long foundAt;
            private boolean done;

            private void finish(String a) {
                if (done) return;
                done = true;
                ui.removeCallbacks(this);
                w.destroy();
                if (mine == turn) out.answer(a);
            }

            @Override public void run() {
                if (mine != turn || failed[0]) {
                    finish("Chưa hỏi được Google, hãy kiểm tra Internet");
                    return;
                }
                // Trang treo thì hàm nhận kết quả không chạy, nên giới hạn thời gian phải kiểm ở đây.
                if (SystemClock.elapsedRealtime() - start > LIMIT_MS) {
                    finish(found != null ? found : "Chưa tìm được câu trả lời");
                    return;
                }
                ui.postDelayed(this, STEP_MS);
                w.evaluateJavascript("document.body ? document.body.innerText : ''", new ValueCallback<String>() {
                    @Override public void onReceiveValue(String json) {
                        if (done) return;
                        List<String> page = lines(text(json));
                        String a = overview(page);
                        if (a == null && found == null) {
                            found = result(page);
                            foundAt = SystemClock.elapsedRealtime();
                        }
                        if (a == null && found != null && SystemClock.elapsedRealtime() - foundAt >= OVERVIEW_MS) a = found;
                        if (a != null) finish(a);
                    }
                });
            }
        }, STEP_MS);
    }

    private static String text(String json) {
        try {
            return new JSONArray("[" + json + "]").optString(0);
        } catch (JSONException e) {
            return "";
        }
    }

    /** Các dòng sau mốc kết quả; rỗng nếu trang chưa tải xong. */
    static List<String> lines(String text) {
        List<String> out = new ArrayList<String>();
        boolean started = false;
        for (String l : text.split("\n")) {
            String s = l.trim();
            if (started && s.length() > 0) out.add(s);
            else if (s.equals("Kết quả tìm kiếm")) started = true;
        }
        return out;
    }

    /** null khi không có, hoặc Google còn đang soạn (chưa thấy dòng kết). */
    static String overview(List<String> page) {
        StringBuilder b = null;
        for (String s : page) {
            if (b == null) {
                if (s.equals("Thông tin tổng quan do AI tạo")) b = new StringBuilder();
                continue;
            }
            if (s.equals("Hiện thêm") || s.startsWith("AI cũng có thể")) return b.length() < 5 ? null : cut(b.toString());
            if (s.equals("•")) continue;
            if (b.length() > 0 && b.length() + s.length() > LONGEST) return cut(b.toString());
            b.append(b.length() == 0 ? "" : " ").append(s);
        }
        return null;
    }

    /** Phép tính, tỷ giá ("... =" rồi tới số), thời tiết, không có thì đoạn trích đầu tiên. */
    static String result(List<String> page) {
        for (int i = 0; i + 1 < Math.min(10, page.size()); i++) {
            if (page.get(i).endsWith(" =")) return page.get(i).replace(" =", " bằng ") + page.get(i + 1);
        }
        for (int i = 0; i < page.size(); i++) {
            if (!page.get(i).endsWith("/ Thời tiết")) continue;
            StringBuilder b = new StringBuilder(page.get(i).replace("/ Thời tiết", "").trim()).append(": ");
            for (int k = i + 1; k < Math.min(i + 5, page.size()); k++) {
                b.append(page.get(k));
                if (WEATHER.matcher(page.get(k)).find()) return cut(b.toString().replaceAll("°C?", " độ"));
                b.append(", ");
            }
        }
        for (int i = 0; i < page.size(); i++) {
            String s = page.get(i);
            // Trang thời tiết nước ngoài ghi độ F và dặm, đọc lên chỉ gây nhầm.
            if (s.contains("° F") || s.contains("°F") || s.contains("mi/h")) continue;
            // Tên trang đứng ngay trước dòng địa chỉ "trang › mục".
            boolean title = i + 1 < page.size() && page.get(i + 1).contains(" › ");
            if (s.length() < 40 || s.contains(" › ") || s.startsWith("Được đánh giá") || title) continue;
            return cut(s.replaceFirst("^\\d{1,2} thg \\d{1,2}, \\d{4} · ", ""));
        }
        return null;
    }

    private static String cut(String s) {
        if (s.endsWith("...")) {
            // Google cắt giữa câu: bỏ câu dở nếu trước đó còn câu trọn vẹn.
            int whole = s.lastIndexOf(". ", s.length() - 4);
            s = whole > 40 ? s.substring(0, whole + 1) : s.substring(0, s.length() - 3).trim();
        }
        if (s.length() <= LONGEST) return s;
        int dot = s.lastIndexOf(". ", LONGEST);
        return s.substring(0, dot > 80 ? dot + 1 : LONGEST);
    }
}
