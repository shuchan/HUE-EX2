package com.thuattn.ex2;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

/** Nghe bằng dịch vụ giọng nói của Google trên đầu xe, mất mạng thì bằng gói ngoại tuyến nếu đã chọn. Mọi hàm gọi trên luồng giao diện. */
final class Voice {
    interface Listener {
        void partial(String s);
        void heard(String s);
        void failed(String why);
        /** Độ to giọng nói, để vẽ hiệu ứng. */
        void level(float rms);
    }

    private static final String GOOGLE = "com.google.android.googlequicksearchbox";
    private final Context context;
    private final AudioManager audio;
    private final AudioManager.OnAudioFocusChangeListener focus = new AudioManager.OnAudioFocusChangeListener() {
        @Override public void onAudioFocusChange(int c) { }
    };
    private SpeechRecognizer recognizer;
    private final Speaker speaker;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable poll;
    /** Các mốc thời gian của lần nghe gần nhất, để đo độ trễ. */
    private String timing = "";
    /** Micro chỉ dùng được cho một nơi: nút trên màn hình hoặc nút vô lăng. */
    private static Voice current;

    Voice(Context context) {
        this.context = context;
        speaker = Speaker.get(context);
        speaker.warm();
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    /** Google vừa báo mất mạng: một phút tới dùng thẳng gói ngoại tuyến. */
    private static long lost = -60000;

    void listen(Listener out) { listen(out, !Offline.online(context) || SystemClock.elapsedRealtime() - lost < 60000); }

    private void listen(final Listener out, boolean noNet) {
        if (current != null) current.stop();
        stop();
        speaker.stop();
        ComponentName service = null;
        final String spare = Offline.ready(context);
        for (ResolveInfo r : context.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0)) {
            if (r.serviceInfo.packageName.startsWith(Offline.FAMILY)) continue;
            if (service == null || r.serviceInfo.packageName.equals(GOOGLE)) {
                service = new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name);
            }
        }
        final boolean here = spare != null && (noNet || service == null);
        if (here) service = new ComponentName(spare, "com.thuattn.ex2.nghe.Ears");
        if (service == null) {
            out.failed("Thiếu app Google. Vào Ứng dụng › Kho app");
            return;
        }
        current = this;
        final EarlyEnd early = new EarlyEnd();
        final long began = SystemClock.elapsedRealtime();
        timing = here ? "ngoại tuyến " + spare.substring(Offline.FAMILY.length()) + ", " : "";
        poll = new Runnable() {
            @Override public void run() {
                if (poll != this) return;
                if (early.done(SystemClock.elapsedRealtime())) {
                    timing += "chữ cuối " + (early.changed() - began) + ", tự chốt " + (SystemClock.elapsedRealtime() - began) + " ms";
                    String s = early.text();
                    stop();
                    out.heard(s);
                    return;
                }
                // Dịch vụ giọng nói chết giữa chừng thì không báo gì: tự thôi, không thì nhạc bị tắt tiếng mãi.
                if (early.text().length() == 0 && SystemClock.elapsedRealtime() - began > 12000) {
                    stop();
                    out.failed("Không nghe thấy gì");
                    return;
                }
                ui.postDelayed(this, 80);
            }
        };
        ui.post(poll);
        recognizer = SpeechRecognizer.createSpeechRecognizer(context, service);
        final SpeechRecognizer mine = recognizer;
        recognizer.setRecognitionListener(new RecognitionListener() {
            /** Đã chốt câu hoặc hủy thì bỏ qua tín hiệu đến muộn. */
            private boolean late() { return recognizer != mine; }
            private void mark(String s) { timing += s + " " + (SystemClock.elapsedRealtime() - began) + ", "; }
            @Override public void onReadyForSpeech(Bundle b) { mark("sẵn sàng"); }
            @Override public void onBeginningOfSpeech() { mark("bắt đầu nói"); }
            @Override public void onRmsChanged(float v) { if (!late()) out.level(v); }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() {
                mark("hết tiếng");
                early.ended();
            }
            @Override public void onEvent(int t, Bundle b) { }
            @Override public void onPartialResults(Bundle b) {
                if (late()) return;
                // Phần đuôi Google còn chưa chắc nằm ở trường riêng.
                String tail = b == null ? null : b.getString("android.speech.extra.UNSTABLE_TEXT");
                String s = (first(b) + (tail == null ? "" : " " + tail.trim())).trim();
                if (s.length() == 0) return;
                if (early.text().length() == 0) mark("chữ đầu");
                early.heard(s, SystemClock.elapsedRealtime());
                out.partial(s);
            }
            @Override public void onResults(Bundle b) {
                if (late()) return;
                mark(here ? "chốt" : "Google chốt");
                stop();
                String s = first(b);
                if (s.length() > 0) out.heard(s);
                else out.failed("Không nghe rõ");
            }
            @Override public void onError(int e) {
                if (late()) return;
                stop();
                if (!here && spare != null && (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == 12 || e == 13)) {
                    lost = SystemClock.elapsedRealtime();
                    listen(out, true);
                    out.partial("Mất mạng. Mời bạn nói lại");
                    return;
                }
                out.failed(reason(e));
            }
        });
        // Tạm ngắt nhạc để micro không nghe nhầm.
        AskGoogle.warm(context);
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE);
        recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName())
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(Offline.PHRASES, here ? VoiceGuess.grammar() : null));
    }

    private static String first(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
    }

    private static String reason(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Cần Internet để nhận giọng nói";
            case SpeechRecognizer.ERROR_AUDIO: return "Không dùng được micro, có thể app khác đang giữ";
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "Không nghe thấy gì";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Chưa có quyền micro";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Dịch vụ giọng nói đang bận";
            // 12, 13: Google không có tiếng Việt trên máy, chỉ gặp khi không ra được Internet.
            case 12: case 13: return "Cần Internet để nhận giọng nói";
            default: return "Lỗi nhận giọng nói (" + e + ")";
        }
    }

    String timing() { return timing; }

    boolean listening() { return recognizer != null; }

    void stop() {
        if (current == this) current = null;
        poll = null;
        if (recognizer == null) return;
        recognizer.cancel();
        recognizer.destroy();
        recognizer = null;
        audio.abandonAudioFocus(focus);
    }

    void say(String s) { speaker.say(s); }

    void close() { stop(); }
}
