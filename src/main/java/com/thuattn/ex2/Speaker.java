package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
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
        if (!ready) {
            status = code != TextToSpeech.SUCCESS ? "Không mở được dịch vụ đọc (" + code + ")"
                : lang == TextToSpeech.LANG_MISSING_DATA ? "Chưa có giọng tiếng Việt, bấm Cài giọng" : "Dịch vụ đọc không hỗ trợ tiếng Việt (" + lang + ")";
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

    private void release() { audio.abandonAudioFocus(focus); }

    /** Im ngay, để micro không nghe thấy chính mình. */
    void stop() {
        waiting = null;
        if (ready) tts.stop();
        release();
    }

    /** null nếu mở được màn hình cài giọng. */
    String install() {
        try {
            context.startActivity(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(GOOGLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return null;
        } catch (RuntimeException e) {
            return "Đầu xe không mở được màn hình cài giọng";
        }
    }

    /** Thông tin để tìm lỗi. */
    String report() {
        StringBuilder b = new StringBuilder(status()).append("\nkênh ").append(channelName()).append('\n');
        if (!ready) return b.toString();
        try {
            Set<android.speech.tts.Voice> all = tts.getVoices();
            if (all != null) for (android.speech.tts.Voice v : all) {
                if (!"vi".equals(v.getLocale().getLanguage())) continue;
                b.append(v.getName()).append(" mạng=").append(v.isNetworkConnectionRequired()).append(' ').append(v.getFeatures()).append('\n');
            }
        } catch (RuntimeException e) {
            b.append("không liệt kê được giọng: ").append(e).append('\n');
        }
        return b.toString();
    }
}
