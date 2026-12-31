package com.thuattn.ex2.nghe;

import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.RemoteException;
import android.os.SystemClock;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import android.util.Log;
import java.util.ArrayList;

/** Nhận giọng nói ngay trên xe, không gửi âm thanh đi đâu. HUE-EX2 gọi như gọi dịch vụ của Google. */
public final class Ears extends RecognitionService {
    /** HUE-EX2 gửi kèm các câu lệnh nó hiểu. */
    static final String PHRASES = "com.thuattn.ex2.CAU";
    static final int RATE = 16000;
    /** 30 ms. */
    private static final int FRAME = RATE * 30 / 1000;
    private static final int LONGEST_MS = 12000, WAIT_MS = 7000, QUIET_MS = 650;

    private static Engine engine;
    private volatile Turn turn;

    /** Mở mô hình mất một lúc; giữ lại tới khi hệ thống thu hồi tiến trình. */
    private synchronized Engine engine() throws Exception {
        if (engine == null) {
            long t = SystemClock.elapsedRealtime();
            engine = new Engine(this);
            Log.i("HueNghe", "mở mô hình " + (SystemClock.elapsedRealtime() - t) + " ms");
        }
        return engine;
    }

    @Override protected void onStartListening(Intent i, Callback out) {
        Turn old = turn;
        if (old != null) old.cancelled = true;
        turn = new Turn(out, i.getStringArrayExtra(PHRASES));
        turn.start();
    }

    @Override protected void onStopListening(Callback out) { if (turn != null) turn.finish = true; }

    @Override protected void onCancel(Callback out) { if (turn != null) turn.cancelled = true; }

    @Override public void onDestroy() {
        if (turn != null) turn.cancelled = true;
        super.onDestroy();
    }

    private static Bundle words(String s) {
        ArrayList<String> l = new ArrayList<String>();
        l.add(s);
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, l);
        return b;
    }

    private final class Turn extends Thread {
        private final Callback out;
        private final String[] phrases;
        volatile boolean cancelled, finish;

        Turn(Callback out, String[] phrases) {
            super("nghe");
            this.out = out;
            this.phrases = phrases == null ? new String[0] : phrases;
        }

        @Override public void run() {
            try {
                listen();
            } catch (RemoteException ignored) {
                // HUE-EX2 đã thôi nghe.
            } catch (Exception e) {
                Log.w("HueNghe", "Không nghe được", e);
                fail(SpeechRecognizer.ERROR_CLIENT);
            } catch (LinkageError e) {
                Log.w("HueNghe", "Không nạp được thư viện", e);
                fail(SpeechRecognizer.ERROR_CLIENT);
            }
        }

        private void fail(int code) {
            try {
                if (!cancelled) out.error(code);
            } catch (RemoteException ignored) { }
        }

        private void listen() throws Exception {
            // Bộ đệm 8 giây: lúc đang mở mô hình hoặc đang giải mã thì tiếng nói không bị mất.
            AudioRecord mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, RATE * 2 * 8);
            try {
                if (mic.getState() != AudioRecord.STATE_INITIALIZED) {
                    fail(SpeechRecognizer.ERROR_AUDIO);
                    return;
                }
                mic.startRecording();
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    fail(SpeechRecognizer.ERROR_AUDIO);
                    return;
                }
                out.readyForSpeech(new Bundle());
                Engine e = engine();
                synchronized (e) { hear(mic, e); }
            } finally {
                mic.release();
            }
        }

        private void hear(AudioRecord mic, Engine e) throws Exception {
            if (cancelled) return;
            e.begin(phrases);
            Loud loud = new Loud();
            short[] b = new short[FRAME];
            // Giữ 300 ms trước lúc bắt đầu nói để không mất âm đầu.
            short[] before = new short[FRAME * 10];
            int kept = 0, ms = 0, quiet = 0;
            boolean spoke = false;
            String last = "";
            while (!cancelled && !finish) {
                int n = 0;
                while (n < FRAME) {
                    int r = mic.read(b, n, FRAME - n);
                    if (r <= 0) {
                        fail(SpeechRecognizer.ERROR_AUDIO);
                        return;
                    }
                    n += r;
                }
                ms += 30;
                boolean voice = loud.voice(b);
                if (ms % 90 == 0) out.rmsChanged(loud.level());
                if (!spoke) {
                    System.arraycopy(before, FRAME, before, 0, before.length - FRAME);
                    System.arraycopy(b, 0, before, before.length - FRAME, FRAME);
                    kept = Math.min(before.length, kept + FRAME);
                    if (loud.run() >= 4) {
                        spoke = true;
                        out.beginningOfSpeech();
                        e.add(java.util.Arrays.copyOfRange(before, before.length - kept, before.length));
                    } else if (ms >= WAIT_MS) {
                        fail(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
                        return;
                    }
                    continue;
                }
                e.add(b);
                quiet = voice ? 0 : quiet + 30;
                if (quiet >= QUIET_MS || ms >= LONGEST_MS) break;
                String s = e.partial();
                if (s != null && s.length() > 0 && !s.equals(last)) {
                    last = s;
                    out.partialResults(words(s));
                }
            }
            if (cancelled) return;
            if (!spoke) {
                fail(SpeechRecognizer.ERROR_NO_MATCH);
                return;
            }
            out.endOfSpeech();
            String s = e.finish();
            if (cancelled) return;
            if (s.length() == 0) fail(SpeechRecognizer.ERROR_NO_MATCH);
            else out.results(words(s));
        }
    }
}
