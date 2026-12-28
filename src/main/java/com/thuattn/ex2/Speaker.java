package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Đọc trả lời bằng giọng tiếng Việt. Dùng chung cho cả app và được mở sẵn để không phải chờ. Gọi trên luồng giao diện. */
final class Speaker {
    private static final String GOOGLE = "com.google.android.tts";
    static final String[] CHANNELS = {"Chỉ đường", "Nhạc", "Trợ lý"};
    /** AudioAttributes.USAGE_*: navigation guidance, media, assistant. */
    private static final int[] USAGES = {12, 1, 16};
    private static Speaker one;

    private final Context context;
    private final SharedPreferences p;
    private final AudioManager audio;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AudioManager.OnAudioFocusChangeListener focus = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int c) { }
    };
    private TextToSpeech tts;
    private boolean ready;
    private String waiting;
    private long askedAt;
    private volatile String status = "Chưa mở giọng đọc";
    private volatile String last = "";

    private Speaker(Context c) {
        context = c.getApplicationContext();
        p = context.getSharedPreferences("doc", Context.MODE_PRIVATE);
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    static Speaker get(Context c) {
        if (one == null) one = new Speaker(c);
        return one;
    }

    boolean on() { return p.getBoolean("on", true); }
    void on(boolean v) {
        p.edit().putBoolean("on", v).apply();
        if (!v) stop();
    }

    private int channel() {
        int v = p.getInt("channel", 0);
        return v < 0 || v >= CHANNELS.length ? 0 : v;
    }

    String channelName() { return CHANNELS[channel()]; }

    void nextChannel() {
        p.edit().putInt("channel", (channel() + 1) % CHANNELS.length).apply();
        test();
    }

    String status() { return status + (last.length() > 0 ? " · " + last : ""); }

    /** Mở sẵn dịch vụ đọc. */
    void warm() {
        if (tts != null) return;
        boolean google;
        try {
            context.getPackageManager().getPackageInfo(GOOGLE, 0);
            google = true;
        } catch (PackageManager.NameNotFoundException e) {
            google = false;
        }
        TextToSpeech.OnInitListener init = new TextToSpeech.OnInitListener() {
            @Override public void onInit(final int code) {
                ui.post(new Runnable() {
                    @Override public void run() { opened(code); }
                });
            }
        };
        status = "Đang mở giọng đọc";
        tts = google ? new TextToSpeech(context, init, GOOGLE) : new TextToSpeech(context, init);
    }

    private void opened(int code) {
        if (tts == null) return;
        int lang = code == TextToSpeech.SUCCESS ? tts.setLanguage(new Locale("vi", "VN")) : -9;
        ready = lang >= TextToSpeech.LANG_AVAILABLE;
        if (ready) for (Voice v : voices()) if (v.getName().equals(p.getString("voice", ""))) tts.setVoice(v);
        if (!ready) {
            status = code != TextToSpeech.SUCCESS ? "Không mở được dịch vụ đọc (" + code + ")"
                : lang == TextToSpeech.LANG_MISSING_DATA ? "Chưa có giọng tiếng Việt, bấm Đổi giọng" : "Dịch vụ đọc không hỗ trợ tiếng Việt (" + lang + ")";
            // Lần sau mở lại, vì giọng có thể vừa được cài.
            tts.shutdown();
            tts = null;
            waiting = null;
            return;
        }
        status = "Giọng tiếng Việt đã sẵn sàng";
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { last = "bắt đầu đọc sau " + (android.os.SystemClock.elapsedRealtime() - askedAt) + " ms"; }
            @Override public void onDone(String id) { release(); }
            @Override public void onError(String id) {
                last = "lỗi khi đọc";
                release();
            }
            @Override public void onError(String id, int e) {
                last = "lỗi khi đọc (" + e + ")" + (e == TextToSpeech.ERROR_NETWORK || e == TextToSpeech.ERROR_NETWORK_TIMEOUT ? ", giọng này cần Internet" : "");
                release();
            }
        });
        String w = waiting;
        waiting = null;
        if (w != null) speak(w);
    }

    void say(String s) { if (on()) speak(s); }

    void test() { speak("Xin chào, Su Bin đây. Bạn nghe rõ không?"); }

    private void speak(String s) {
        if (!ready) {
            waiting = s;
            warm();
            return;
        }
        ui.removeCallbacks(renew);
        spoke = true;
        askedAt = android.os.SystemClock.elapsedRealtime();
        int usage = USAGES[channel()];
        tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        if (tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "tra-loi") == TextToSpeech.SUCCESS) return;
        // Dịch vụ đọc đã bị hệ thống tắt: mở lại rồi đọc.
        release();
        tts.shutdown();
        tts = null;
        ready = false;
        waiting = s;
        warm();
    }

    private void release() {
        audio.abandonAudioFocus(focus);
        ui.removeCallbacks(renew);
        ui.postDelayed(renew, 15000);
    }

    /** Giọng đọc Google trên xe để lại một luồng chạy mãi sau mỗi câu, hơn chục câu là tốn 2 nhân CPU: mở lại khi rảnh. */
    private final Runnable renew = new Runnable() {
        @Override public void run() {
            if (!ready || !spoke || tts.isSpeaking()) return;
            spoke = false;
            tts.shutdown();
            tts = null;
            ready = false;
            Apps.stop(context, GOOGLE);
            warm();
        }
    };
    private boolean spoke;

    /** Im ngay, để micro không nghe thấy chính mình. */
    void stop() {
        waiting = null;
        if (ready) tts.stop();
        release();
    }

    /** Các giọng tiếng Việt, xếp theo tên để số thứ tự không đổi. */
    private List<Voice> voices() {
        List<Voice> out = new ArrayList<Voice>();
        try {
            Set<Voice> all = tts.getVoices();
            if (all != null) for (Voice v : all) if (v.getLocale().getLanguage().startsWith("vi")) out.add(v);
        } catch (RuntimeException e) {
            last = "không liệt kê được giọng: " + e;
        }
        Collections.sort(out, new Comparator<Voice>() {
            @Override public int compare(Voice a, Voice b) { return a.getName().compareTo(b.getName()); }
        });
        return out;
    }

    /** Tên hiện trên nút, đọc từ lựa chọn đã lưu vì trang gọi lại mỗi 2 giây. */
    String voiceName() { return p.getString("voice-label", "Đổi giọng"); }

    /**
     * Đổi sang giọng kế tiếp và đọc thử. Màn hình cài giọng của Google bị crash trên đầu xe này nên không mở nó:
     * giọng chưa tải thì dịch vụ đọc qua máy chủ, cần Internet.
     */
    void nextVoice() {
        if (!ready) {
            test();
            return;
        }
        List<Voice> all = voices();
        if (all.isEmpty()) {
            last = "không có giọng tiếng Việt nào để chọn";
            return;
        }
        String now = p.getString("voice", "");
        int next = 0;
        for (int i = 0; i < all.size(); i++) if (all.get(i).getName().equals(now)) next = (i + 1) % all.size();
        Voice v = all.get(next);
        boolean missing = v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
        p.edit().putString("voice", v.getName()).putString("voice-label", "Giọng " + (next + 1) + "/" + all.size()
            + (v.isNetworkConnectionRequired() ? ", cần mạng" : missing ? ", chưa tải" : "")).apply();
        tts.setVoice(v);
        test();
    }

    /** Thông tin để tìm lỗi. */
    String report() {
        StringBuilder b = new StringBuilder(status()).append("\nkênh ").append(channelName()).append('\n');
        if (!ready) return b.toString();
        try {
            for (Voice v : voices()) {
                b.append(v.getName()).append(" mạng=").append(v.isNetworkConnectionRequired()).append(' ').append(v.getFeatures()).append('\n');
            }
        } catch (RuntimeException e) {
            b.append("không liệt kê được giọng: ").append(e).append('\n');
        }
        return b.toString();
    }
}
