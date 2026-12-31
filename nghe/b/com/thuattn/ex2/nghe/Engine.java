package com.thuattn.ex2.nghe;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Bộ B: Vosk small-vn. Nghe tự do rất kém nên chỉ nghe theo các câu lệnh HUE-EX2 gửi kèm. */
final class Engine {
    private final Model model;
    private Recognizer r;
    private int fresh;

    Engine(Context c) throws IOException {
        File dir = new File(c.getFilesDir(), "mo-hinh"), done = new File(dir, "xong");
        // Vosk chỉ đọc được mô hình từ file.
        if (!done.exists()) {
            copy(c.getAssets(), "vosk", dir);
            if (!done.createNewFile()) throw new IOException("không ghi được mô hình");
        }
        model = new Model(dir.getPath());
    }

    private static void copy(AssetManager a, String from, File to) throws IOException {
        String[] in = a.list(from);
        if (in != null && in.length > 0) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("không ghi được mô hình");
            for (String s : in) copy(a, from + "/" + s, new File(to, s));
            return;
        }
        InputStream i = a.open(from);
        FileOutputStream o = new FileOutputStream(to);
        try {
            byte[] b = new byte[65536];
            for (int n = i.read(b); n > 0; n = i.read(b)) o.write(b, 0, n);
        } finally {
            i.close();
            o.close();
        }
    }

    void begin(String[] phrases) throws IOException {
        if (r != null) r.close();
        JSONArray g = new JSONArray();
        for (String s : phrases) g.put(s);
        // Tiếng không giống câu nào thì ra [unk], không ép vào một câu lệnh.
        g.put("[unk]");
        r = phrases.length == 0 ? new Recognizer(model, Ears.RATE) : new Recognizer(model, Ears.RATE, g.toString());
        // Lúc nào hết câu do Ears quyết định, không để Vosk tự cắt đôi câu.
        r.setEndpointerDelays(20, 20, 20);
        fresh = 0;
    }

    void add(short[] b) {
        r.acceptWaveForm(b, b.length);
        fresh += b.length;
    }

    String partial() throws JSONException {
        if (fresh < Ears.RATE / 5) return null;
        fresh = 0;
        return clean(new JSONObject(r.getPartialResult()).optString("partial"));
    }

    String finish() throws JSONException { return clean(new JSONObject(r.getFinalResult()).optString("text")); }

    private static String clean(String s) { return s.replace("[unk]", " ").replaceAll("\\s+", " ").trim(); }
}
