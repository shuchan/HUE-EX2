package com.thuattn.ex2;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** Màu và các thành phần dùng chung của giao diện. */
final class Ui {
    static int BG, CARD, TEXT, MUTED, ACCENT, BUTTON;

    // Màu nhấn theo Look.ACCENTS: {tối, sáng}. Bản sáng đậm hơn để chữ trên nền sáng vẫn rõ.
    private static final int[][] ACCENTS = {
        {Color.rgb(76, 194, 160), Color.rgb(16, 122, 92)},
        {Color.rgb(96, 168, 250), Color.rgb(25, 100, 200)},
        {Color.rgb(245, 125, 175), Color.rgb(195, 45, 115)},
        {Color.rgb(172, 144, 250), Color.rgb(108, 70, 200)},
        {Color.rgb(250, 166, 82), Color.rgb(185, 92, 15)},
    };

    private static void paint(boolean light) {
        BG = light ? Color.rgb(236, 240, 243) : Color.rgb(14, 17, 20);
        CARD = light ? Color.WHITE : Color.rgb(24, 30, 36);
        TEXT = light ? Color.rgb(22, 28, 34) : Color.rgb(240, 243, 245);
        MUTED = light ? Color.rgb(88, 98, 108) : Color.rgb(160, 170, 180);
        ACCENT = ACCENTS[accent][light ? 1 : 0];
        BUTTON = light ? Color.rgb(219, 226, 232) : Color.rgb(48, 58, 68);
    }

    private static boolean light;
    private static int accent;

    // Phải nằm sau ACCENTS: khối static chạy theo thứ tự trong file.
    static {
        paint(false);
    }

    static boolean isLight() { return light; }

    /** true nếu sáng tối hoặc màu nhấn đã chọn khác màu đang vẽ. */
    static boolean stale(Context c) {
        return wantsLight(c) != light || new Look(c).accent() != accent;
    }

    static boolean wantsLight(Context c) {
        int t = new Look(c).theme();
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return t == 1 || t == 2 && night == Configuration.UI_MODE_NIGHT_NO;
    }

    /** true nếu màu vừa đổi, khi đó phải dựng lại giao diện. */
    static boolean theme(Context c) {
        if (!stale(c)) return false;
        light = wantsLight(c);
        accent = new Look(c).accent();
        paint(light);
        return true;
    }

    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable shape(Context c, int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    /** Biểu tượng res/drawable/ic_*.xml (Material Symbols, Apache-2.0), tô một màu. */
    static Drawable icon(Context c, String name, int color) {
        Drawable d = c.getDrawable(c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName())).mutate();
        d.setTint(color);
        return d;
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static Button button(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(TEXT);
        b.setPadding(dp(c, 28), 0, dp(c, 28), 0);
        b.setBackground(shape(c, BUTTON, 12));
        return b;
    }

    /** Công tắc vẽ riêng vì công tắc mặc định của xe quá nhỏ. Bấm được qua cả dòng chứa nó. */
    static final class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;

        Toggle(Context c) { super(c); }

        void on(boolean v) {
            if (v == on) return;
            on = v;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight();
            float r = h / 2;
            paint.setColor(on ? ACCENT : BUTTON);
            c.drawRoundRect(0, 0, getWidth(), h, r, r, paint);
            paint.setColor(on ? BG : MUTED);
            c.drawCircle(on ? getWidth() - r : r, r, r * 0.72f, paint);
        }
    }

    /** Thanh phần trăm pin. */
    static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float part;

        Bar(Context c) { super(c); }

        /** null thì để thanh trống. */
        void percent(Double v) {
            float p = v == null ? 0 : (float) Math.max(0, Math.min(1, v / 100));
            if (p == part) return;
            part = p;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float r = getHeight() / 2f;
            paint.setColor(BUTTON);
            c.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, paint);
            if (part <= 0) return;
            paint.setColor(part <= 0.15f ? Color.rgb(230, 100, 90) : ACCENT);
            c.drawRoundRect(0, 0, Math.max(getHeight(), getWidth() * part), getHeight(), r, r, paint);
        }
    }
}
