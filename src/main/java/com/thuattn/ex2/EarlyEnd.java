package com.thuattn.ex2;

/** Chốt câu nói từ chữ tạm thời, không chờ dịch vụ giọng nói tự kết luận. Tách riêng để kiểm thử. */
final class EarlyEnd {
    /** App biết câu này là tên một cài đặt, trang hay nút. Gọi trên luồng giao diện. */
    interface Known {
        /** Khớp hẳn một tên. */
        boolean knows(String s);
        /** Có tên dài hơn bắt đầu bằng câu này, người nói có thể chưa nói hết. */
        boolean grows(String s);
    }
    static volatile Known extra;

    private String text = "";
    private long changed;
    private boolean ended;
    /** Tính một lần mỗi khi chữ đổi, không tính lại mỗi 80 ms. */
    private long need;

    void heard(String s, long now) {
        if (VoiceIntent.plain(s).equals(VoiceIntent.plain(text))) return;
        text = s;
        changed = now;
        need = wait(text, ended);
    }

    /** Dịch vụ báo đã hết tiếng nói. */
    void ended() {
        ended = true;
        need = wait(text, true);
    }

    String text() { return text; }

    /** Thời điểm chữ đổi lần cuối. */
    long changed() { return changed; }

    boolean done(long now) {
        return text.length() > 0 && now - changed >= need;
    }

    /** Chữ phải đứng yên bao lâu. Câu có thể còn nói tiếp thì chờ lâu hơn. */
    static long wait(String s, boolean ended) {
        VoiceIntent v = VoiceIntent.parse(s);
        String p = VoiceIntent.plain(s);
        Known k = extra;
        // "bật camera" có thể thành "bật camera khi lùi": chờ thêm một chút trước khi làm.
        if (k != null && k.grows(s)) return ended ? 300 : 800;
        if (v.type == VoiceIntent.Type.UNKNOWN) return k != null && k.knows(s) ? (ended ? 150 : 450) : (ended ? 400 : 1200);
        // "mở nhạc" có thể thành "mở nhạc của Sơn Tùng", tên bài hát còn dài thêm; "mở 2 app" cũng có thể kèm tên hai app.
        if (v.type == VoiceIntent.Type.SONG || v.type == VoiceIntent.Type.PAIR || v.type == VoiceIntent.Type.MUSIC && v.value == 2) return ended ? 400 : 1000;
        // "hai mươi" có thể thành "hai mươi bốn"; "mở cốp" có thể thành "mở cốp trước".
        if (p.endsWith(" muoi ") || p.endsWith(" cop ") || Talk.needsConfirm(v)
            || v.type == VoiceIntent.Type.COMMAND && v.kind.window()) return ended ? 350 : 900;
        return ended ? 150 : 450;
    }
}
