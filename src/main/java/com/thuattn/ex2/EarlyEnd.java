package com.thuattn.ex2;

/** Chốt câu nói từ chữ tạm thời, không chờ dịch vụ giọng nói tự kết luận. Tách riêng để kiểm thử. */
final class EarlyEnd {
    private String text = "";
    private long changed;
    private boolean ended;

    void heard(String s, long now) {
        if (VoiceIntent.plain(s).equals(VoiceIntent.plain(text))) return;
        text = s;
        changed = now;
    }

    /** Dịch vụ báo đã hết tiếng nói. */
    void ended() { ended = true; }

    String text() { return text; }

    /** Thời điểm chữ đổi lần cuối. */
    long changed() { return changed; }

    boolean done(long now) {
        return text.length() > 0 && now - changed >= wait(text, ended);
    }

    /** Chữ phải đứng yên bao lâu. Câu có thể còn nói tiếp thì chờ lâu hơn. */
    static long wait(String s, boolean ended) {
        VoiceIntent v = VoiceIntent.parse(s);
        String p = VoiceIntent.plain(s);
        if (v.type == VoiceIntent.Type.UNKNOWN) return ended ? 900 : 2500;
        // "hai mươi" có thể thành "hai mươi bốn"; "mở cốp" có thể thành "mở cốp trước".
        if (p.endsWith(" muoi ") || p.endsWith(" cop ") || Talk.needsConfirm(v)) return ended ? 400 : 1000;
        return ended ? 200 : 600;
    }
}
