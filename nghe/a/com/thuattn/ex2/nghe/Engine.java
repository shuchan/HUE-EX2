package com.thuattn.ex2.nghe;

import android.content.Context;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;

/** Bộ A: sherpa-onnx với mô hình Zipformer-30M. Nghe được câu bất kỳ. */
final class Engine {
    private final OfflineRecognizer r;
    private float[] all = new float[Ears.RATE * 4];
    private int n, decoded;
    private long cost;

    Engine(Context c) {
        OfflineModelConfig m = new OfflineModelConfig();
        m.getTransducer().setEncoder("encoder.int8.onnx");
        m.getTransducer().setDecoder("decoder.onnx");
        m.getTransducer().setJoiner("joiner.int8.onnx");
        m.setTokens("tokens.txt");
        m.setModelType("transducer");
        m.setNumThreads(2);
        OfflineRecognizerConfig k = new OfflineRecognizerConfig();
        k.setModelConfig(m);
        r = new OfflineRecognizer(c.getAssets(), k);
    }

    void begin(String[] phrases) { n = decoded = 0; }

    void add(short[] b) {
        if (n + b.length > all.length) all = java.util.Arrays.copyOf(all, Math.max(all.length * 2, n + b.length));
        for (short x : b) all[n++] = x / 32768f;
    }

    /** Mô hình đọc lại cả câu mỗi lần, nên giãn ra theo tốc độ của máy. null nếu chưa tới lượt. */
    String partial() { return (n - decoded) * 1000L / Ears.RATE < Math.max(400, cost * 2) ? null : finish(); }

    String finish() {
        long t = SystemClock.elapsedRealtime();
        OfflineStream s = r.createStream();
        try {
            // Mô hình cần một chút im lặng ở cuối mới ra chữ cuối.
            s.acceptWaveform(java.util.Arrays.copyOf(java.util.Arrays.copyOf(all, n), n + Ears.RATE * 3 / 10), Ears.RATE);
            r.decode(s);
            return r.getResult(s).getText().trim().toLowerCase(java.util.Locale.ROOT);
        } finally {
            s.release();
            decoded = n;
            cost = SystemClock.elapsedRealtime() - t;
            android.util.Log.i("HueNghe", "giải mã " + n * 1000L / Ears.RATE + " ms tiếng hết " + cost + " ms");
        }
    }
}
