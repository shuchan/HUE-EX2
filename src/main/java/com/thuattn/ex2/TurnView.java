package com.thuattn.ex2;

import android.util.Log;
import java.io.IOException;

/**
 * Công tắc "xi nhan mở camera 360" của chính bộ vẽ camera (evsapp). Nó đọc lại công tắc này mỗi lần gạt xi nhan
 * và chỉ dùng cho xi nhan, nên tắt đi không ảnh hưởng camera lùi. Xe tự nhớ qua các lần tắt bật.
 */
final class TurnView {
    private static final String KEY = "persist.sys.avm.turn_enable";

    private TurnView() { }

    static boolean on() {
        try {
            return (Integer) Class.forName("android.os.SystemProperties").getMethod("getInt", String.class, int.class).invoke(null, KEY, 1) == 1;
        } catch (Exception e) {
            return true;
        }
    }

    /** Chạy trên luồng nền, trả về câu trả lời. */
    static String set(boolean on) {
        String want = on ? "1" : "0";
        try {
            // App không được ghi thẳng, phải qua ADB root của xe.
            if (!RootShell.run(RootShell.PORT, "setprop " + KEY + " " + want + "; getprop " + KEY).trim().equals(want)) return "Xe không nhận, camera 360 vẫn như cũ";
        } catch (IOException e) {
            Log.w("HueEx2", "Không đổi được camera 360 khi xi nhan", e);
            return "Chưa đổi được: cần ADB của xe đang mở";
        }
        return on ? "Xi nhan lại mở camera 360 của xe" : "Xi nhan chỉ còn camera bên và camera sau";
    }
}
