package com.thuattn.ex2.nghe;

/** Phân biệt tiếng nói với tiếng ồn nền theo độ to. */
final class Loud {
    private double floor = 300, now;
    private int run;

    /** Một khung 30 ms. */
    boolean voice(short[] b) {
        double sum = 0;
        for (short x : b) sum += (double) x * x;
        now = Math.sqrt(sum / b.length);
        // Nền hạ nhanh, dâng chậm: tiếng nói không kéo nền lên theo.
        floor = now < floor ? floor * 0.8 + now * 0.2 : Math.min(floor * 1.004, now);
        boolean v = now > Math.max(floor * 2.2, 130);
        run = v ? run + 1 : 0;
        return v;
    }

    /** Số khung có tiếng liền nhau. */
    int run() { return run; }

    /** Cùng thang với Google, khoảng -2 tới 10. */
    float level() { return (float) Math.max(-2, Math.min(10, 10 * Math.log10(Math.max(1, now) / Math.max(60, floor)) - 2)); }
}
