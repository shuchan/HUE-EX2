package com.thuattn.ex2;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

/** Màu và các thành phần dùng chung của giao diện. */
final class Ui {
    /** ACCENT: nền nút đang chọn. ON: chữ trên nền đó. MARK: chữ, biểu tượng nổi bật trên nền thường. */
    static int BG, CARD, TEXT, MUTED, ACCENT, ON, MARK, BUTTON;
    /** Màu nút trùng màu nền (Đen trên giao diện tối, Trắng trên giao diện sáng) thì phải có viền. */
    private static boolean outlined;

    /** Màu mức pin: trên 50% xanh lá, 20–50% cam, dưới 20% đỏ. Cố định, không đổi theo màu xe. */
    static final int SOC_GOOD = Color.rgb(76, 200, 120), SOC_WARN = Color.rgb(240, 170, 60), SOC_LOW = Color.rgb(230, 100, 90);

    static int soc(Double pct) {
        if (pct == null) return MUTED;
        double p = pct;
        return p > 50 ? SOC_GOOD : p >= 20 ? SOC_WARN : SOC_LOW;
    }

    // Màu theo Look.ACCENTS: {tối: nền nút, chữ nổi bật; sáng: nền nút, chữ nổi bật}.
    private static final int[][] ACCENTS = {
        {0xFF7E8590, 0xFFA4ABB6, 0xFF6B727D, 0xFF59606B},
        {0xFFDCC8A5, 0xFFDCC8A5, 0xFFD3BD96, 0xFF7E6535},
        {0xFFFF7AA8, 0xFFFF7AA8, 0xFFC81E64, 0xFFC81E64},
        {0xFFB9BEC6, 0xFFC6CBD2, 0xFFA3A9B2, 0xFF5C636D},
        {0xFF000000, 0xFFE6E6EA, 0xFF1C1C1E, 0xFF1C1C1E},
        {0xFFF2F2F5, 0xFFF2F2F5, 0xFFFFFFFF, 0xFF1C1C1E},
        {0xFF30D158, 0xFF30D158, 0xFF188038, 0xFF188038},
        {0xFF409CFF, 0xFF409CFF, 0xFF0064D2, 0xFF0064D2},
    };
    /** Bo góc: thẻ, nút. */
    static final int CARD_RADIUS = 24, RADIUS = 16;

    private static void paint(boolean light) {
        int[] a = ACCENTS[accent];
        BG = light ? Color.rgb(242, 242, 247) : Color.BLACK;
        // Tối là đen hẳn như màn hình OLED, thẻ chỉ còn viền mảnh (xem shape), chữ dịu hơn trắng để đỡ lóa.
        CARD = light ? Color.WHITE : Color.BLACK;
        TEXT = light ? Color.rgb(28, 28, 30) : Color.rgb(230, 230, 234);
        MUTED = light ? Color.rgb(99, 99, 104) : Color.rgb(146, 146, 153);
        BUTTON = light ? Color.rgb(229, 229, 234) : Color.rgb(27, 27, 30);
        ACCENT = a[light ? 2 : 0];
        MARK = a[light ? 3 : 1];
        ON = bright(ACCENT) > 0.5 ? Color.BLACK : Color.WHITE;
        outlined = ACCENT == CARD;
    }

    /** 0 đen, 1 trắng, theo độ sáng mắt người thấy. */
    static double bright(int c) { return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255; }

    /** Nền của nút theo trạng thái chọn. */
    static void fill(View v, boolean on) {
        GradientDrawable g = (GradientDrawable) v.getBackground();
        g.setColor(on ? ACCENT : BUTTON);
        g.setStroke(on && outlined ? dp(v.getContext(), 2) : 0, MARK);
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
        if (color == CARD && !light) g.setStroke(Math.max(1, dp(c, 1)), Color.rgb(46, 46, 50));
        return g;
    }

    /** Biểu tượng res/drawable/ic_*.xml (Material Symbols, Apache-2.0), tô một màu. */
    static Drawable icon(Context c, String name, int color) {
        Drawable d = c.getDrawable(c.getResources().getIdentifier("ic_" + name, "drawable", c.getPackageName())).mutate();
        d.setTint(color);
        return d;
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new Words(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) strong(t);
        return t;
    }

    private static final Typeface MEDIUM = font("Inter-Medium.otf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
    private static final Typeface BOLD = font("Inter-Bold.otf", Typeface.DEFAULT_BOLD);

    /** Đầu xe có sẵn phông Inter, dáng chữ gần SF Pro của Apple; máy khác dùng phông mặc định. */
    private static Typeface font(String file, Typeface other) {
        java.io.File f = new java.io.File("/system/fonts/" + file);
        return f.exists() ? Typeface.createFromFile(f) : other;
    }

    /** Chữ đậm, sát nhau; chữ số rộng bằng nhau để số đang chạy không giật ngang. */
    static void strong(TextView t) {
        t.setTypeface(BOLD);
        t.setLetterSpacing(-0.015f);
        t.setFontFeatureSettings("tnum");
    }

    static void medium(TextView t) { t.setTypeface(MEDIUM); }

    /** Sáng lên khi chạm. Dùng foreground vì nền phải là GradientDrawable để đổi màu theo trạng thái. */
    static void press(Context c, View v, int radius) {
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(TEXT & 0x00FFFFFF | 0x30000000), null, shape(c, Color.WHITE, radius)));
    }

    /** Nút tròn chỉ có biểu tượng. */
    static ImageView round(Context c, String icon, String name, int background, int tint) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(icon(c, icon, tint));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp(c, 20);
        v.setPadding(pad, pad, pad, pad);
        v.setContentDescription(Lang.t(name));
        v.setBackground(shape(c, background, 40));
        press(c, v, 40);
        return v;
    }

    /** Biểu tượng trắng trên ô màu bo góc, như danh sách Cài đặt của iOS. */
    static Drawable badge(Context c, String icon, int color, int size) {
        LayerDrawable d = new LayerDrawable(new Drawable[]{shape(c, color, 10), icon(c, icon, Color.WHITE)});
        int in = dp(c, size / 6f);
        d.setLayerInset(1, in, in, in, in);
        d.setBounds(0, 0, dp(c, size), dp(c, size));
        return d;
    }

    static Button button(Context c, String s) {
        Button b = new Press(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(TEXT);
        medium(b);
        b.setStateListAnimator(null);
        b.setPadding(dp(c, 28), 0, dp(c, 28), 0);
        b.setBackground(shape(c, BUTTON, RADIUS));
        press(c, b, RADIUS);
        return b;
    }

    /** Chữ tự dịch theo ngôn ngữ đang chọn; raw là chữ tiếng Việt gốc. */
    static final class Words extends TextView {
        String raw;
        /** Tên bài hát: không dịch từng cụm. */
        boolean name;
        /** Số to, đơn vị phía sau nhỏ lại. */
        boolean unit;

        Words(Context c) { super(c); }

        /** Android gọi lại setText bằng chữ đang hiện khi đổi kiểu một dòng hoặc chữ hoa: không được dịch hay bỏ qua lần đó. */
        private boolean again;

        @Override public void setAllCaps(boolean v) {
            again = true;
            super.setAllCaps(v);
            again = false;
        }

        @Override public void setSingleLine(boolean v) {
            again = true;
            super.setSingleLine(v);
            again = false;
        }

        @Override public void setText(CharSequence s, BufferType type) {
            if (again) {
                super.setText(s, type);
                return;
            }
            if (s instanceof String) {
                if (s.equals(raw)) return;
                raw = (String) s;
                s = name ? Lang.exact(raw) : Lang.t(raw);
                int at = unit ? raw.indexOf(' ') : -1;
                if (at > 0) {
                    android.text.SpannableString small = new android.text.SpannableString(raw);
                    small.setSpan(new android.text.style.RelativeSizeSpan(0.4f), at, raw.length(), 0);
                    s = small;
                }
            }
            super.setText(s, type);
        }
    }

    static final class Press extends Button {
        String raw;

        Press(Context c) { super(c); }

        /** Android gọi lại setText bằng chữ đang hiện khi đổi kiểu một dòng hoặc chữ hoa: không được dịch hay bỏ qua lần đó. */
        private boolean again;

        @Override public void setAllCaps(boolean v) {
            again = true;
            super.setAllCaps(v);
            again = false;
        }

        @Override public void setSingleLine(boolean v) {
            again = true;
            super.setSingleLine(v);
            again = false;
        }

        @Override public void setText(CharSequence s, BufferType type) {
            if (again) {
                super.setText(s, type);
                return;
            }
            if (s instanceof String) {
                if (s.equals(raw)) return;
                raw = (String) s;
                s = Lang.t(raw);
            }
            super.setText(s, type);
        }
    }

    /** Công tắc vẽ riêng vì công tắc mặc định của xe quá nhỏ. Bấm được qua cả dòng chứa nó. */
    static final class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;
        /** 0 tắt, 1 bật; chạy dần khi đổi. */
        private float at;
        private ValueAnimator run;

        Toggle(Context c) { super(c); }

        void on(boolean v) {
            if (v == on) return;
            on = v;
            if (run != null) run.cancel();
            if (!isShown()) {
                at = v ? 1 : 0;
                invalidate();
                return;
            }
            run = ValueAnimator.ofFloat(at, v ? 1 : 0);
            run.setDuration(160);
            run.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    at = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            run.start();
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight();
            float r = h / 2;
            if (outlined && at > 0) {
                paint.setColor(MARK);
                c.drawRoundRect(0, 0, getWidth(), h, r, r, paint);
            }
            float in = outlined ? at * h * 0.05f : 0;
            paint.setColor((Integer) COLORS.evaluate(at, OFF[light ? 1 : 0], ACCENT));
            c.drawRoundRect(in, in, getWidth() - in, h - in, r, r, paint);
            paint.setColor(bright(ACCENT) > 0.85 ? (Integer) COLORS.evaluate(at, Color.WHITE, ON) : Color.WHITE);
            c.drawCircle(r + at * (getWidth() - h), r, r - h * 0.07f, paint);
        }

        private static final ArgbEvaluator COLORS = new ArgbEvaluator();
        private static final int[] OFF = {Color.rgb(84, 84, 88), Color.rgb(174, 174, 180)};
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
            paint.setColor(soc(part * 100.0));
            c.drawRoundRect(0, 0, Math.max(getHeight(), getWidth() * part), getHeight(), r, r, paint);
        }
    }
}
