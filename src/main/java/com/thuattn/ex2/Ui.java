package com.thuattn.ex2;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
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
    /** PANEL: thẻ trong các trang, trong suốt khi có nền; CARD luôn kín, dùng cho hộp thoại và lớp nổi. */
    static int BG, CARD, PANEL, TEXT, MUTED, ACCENT, ON, MARK, BUTTON;
    /** Mục đang bật: nền, chữ, biểu tượng. Giao diện tối dùng nền pha loãng vì mảng màu đặc chói mắt ban đêm. */
    static int LIT, LIT_TEXT, LIT_ICON;
    /** Màu nút trùng màu nền (Đen trên giao diện tối, Trắng trên giao diện sáng) thì phải có viền. */
    private static boolean outlined;

    /** Màu mức pin: trên 50% xanh lá, 20–50% cam, dưới 20% đỏ. Cố định, không đổi theo màu xe. */
    static final int SOC_GOOD = Color.rgb(76, 200, 120), SOC_WARN = Color.rgb(240, 170, 60), SOC_LOW = Color.rgb(230, 100, 90);

    /** Nền nút, chữ trắng đọc rõ trên cả hai. */
    static final int GREEN = Color.rgb(30, 132, 73), RED = Color.rgb(200, 40, 45);

    static int soc(Double pct) {
        if (pct == null) return MUTED;
        double p = pct;
        return p > 50 ? SOC_GOOD : p >= 20 ? SOC_WARN : SOC_LOW;
    }

    // Nền nút tối vẫn tươi nhưng đậm hơn màu chữ: màu nhạt thì chói trên nền đen, màu pha xám thì xỉn.
    // Màu theo Look.ACCENTS: {tối: nền nút, chữ nổi bật; sáng: nền nút, chữ nổi bật}.
    private static final int[][] ACCENTS = {
        {0xFF747C8A, 0xFFA4ABB6, 0xFF6B727D, 0xFF59606B},
        {0xFFCDB68C, 0xFFDCC8A5, 0xFFD3BD96, 0xFF7E6535},
        {0xFFE8497F, 0xFFFF6F9E, 0xFFC81E64, 0xFFC81E64},
        {0xFFA6ADB8, 0xFFC6CBD2, 0xFFA3A9B2, 0xFF5C636D},
        {0xFF8560D6, 0xFFB094F5, 0xFF6B46C1, 0xFF6B46C1},
        {0xFFE2E2E7, 0xFFF2F2F5, 0xFFFFFFFF, 0xFF1C1C1E},
        {0xFF1E9A4B, 0xFF3CC96B, 0xFF188038, 0xFF188038},
        {0xFF2478E0, 0xFF4FA0FF, 0xFF0064D2, 0xFF0064D2},
    };
    /** Bo góc: thẻ, nút. */
    static final int CARD_RADIUS = 24, RADIUS = 16;

    // Nền dịu, theo Look.THEMES từ mục thứ 3 (Hồng, Be, Xanh lá, Xanh dương): {nền, thẻ, nút}. Chữ vẫn tối như Sáng để đọc rõ.
    private static final int[][] BGS = {
        {0xFFF6E7EF, 0xFFFFFFFF, 0xFFEBD4E0},
        {0xFFF3ECDE, 0xFFFFFFFF, 0xFFE7DCC4},
        {0xFFE7F1E9, 0xFFFFFFFF, 0xFFD5E6DA},
        {0xFFE7EEF8, 0xFFFFFFFF, 0xFFD5E1F1},
    };

    private static void paint(boolean light) {
        int[] a = ACCENTS[accent];
        BG = light ? Color.rgb(242, 242, 247) : Color.BLACK;
        // Tối là đen hẳn như màn hình OLED, thẻ chỉ còn viền mảnh (xem shape), chữ dịu hơn trắng để đỡ lóa.
        CARD = light ? Color.WHITE : Color.BLACK;
        TEXT = light ? Color.rgb(28, 28, 30) : Color.rgb(230, 230, 234);
        MUTED = light ? Color.rgb(99, 99, 104) : Color.rgb(146, 146, 153);
        BUTTON = light ? Color.rgb(229, 229, 234) : Color.rgb(27, 27, 30);
        if (light && themeIndex >= 3) {
            int[] bg = BGS[themeIndex - 3];
            BG = bg[0];
            CARD = bg[1];
            BUTTON = bg[2];
        }
        PANEL = CARD;
        if (pane > 0) {
            int solid = (light ? new int[]{200, 160, 115} : new int[]{160, 115, 70})[pane - 1];
            CARD = light ? Color.rgb(250, 250, 252) : Color.rgb(36, 36, 42);
            PANEL = light ? Color.argb(solid, 255, 255, 255) : Color.argb(solid, 12, 12, 18);
            BUTTON = light ? 0x1A000000 : 0x29FFFFFF;
            MUTED = light ? Color.rgb(72, 72, 78) : Color.rgb(196, 196, 204);
        }
        ACCENT = a[light ? 2 : 0];
        MARK = a[light ? 3 : 1];
        ON = bright(ACCENT) > 0.5 ? Color.BLACK : Color.WHITE;
        outlined = ACCENT == CARD;
        LIT = light ? ACCENT : pane > 0 ? ACCENT & 0x00FFFFFF | 0x59000000 : mix(BUTTON, ACCENT, 0.28);
        LIT_TEXT = light ? ON : TEXT;
        LIT_ICON = light ? ON : MARK;
    }

    /** 0 đen, 1 trắng, theo độ sáng mắt người thấy. */
    static double bright(int c) { return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255; }

    private static int mix(int a, int b, double part) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * part), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * part),
            (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * part));
    }

    /** Nền của nút bật tắt. Giao diện tối có thêm viền để phân biệt được cả khi màu nút là trắng hay xám. */
    static void lit(View v, boolean on) {
        if (light) {
            fill(v, on);
            return;
        }
        GradientDrawable g = (GradientDrawable) v.getBackground();
        g.setColor(on ? LIT : BUTTON);
        g.setStroke(on ? dp(v.getContext(), 2) : 0, ACCENT);
    }

    /** Ô số: R, N, D tô đặc cho dễ thấy; P trên giao diện tối chỉ có viền. */
    static void gear(TextView t, String g) {
        boolean moving = "RND".contains(g);
        GradientDrawable d = (GradientDrawable) t.getBackground();
        d.setColor(moving || light ? gear(g) : BUTTON);
        d.setStroke(moving || light ? 0 : dp(t.getContext(), 2), ACCENT);
        t.setTextColor(moving ? Color.WHITE : light ? ON : MARK);
    }

    /** Nền của nút theo trạng thái chọn. */
    static void fill(View v, boolean on) {
        GradientDrawable g = (GradientDrawable) v.getBackground();
        g.setColor(on ? ACCENT : BUTTON);
        g.setStroke(on && outlined ? dp(v.getContext(), 2) : 0, MARK);
    }

    private static boolean light;
    private static int accent;
    private static int themeIndex;
    /** 0: không có nền; 1..3: độ trong của thẻ. */
    private static int pane;

    static int pane() { return pane; }

    private static int wantsPane(Look l) { return l.back() == 0 ? 0 : l.pane() + 1; }

    // Phải nằm sau ACCENTS: khối static chạy theo thứ tự trong file.
    static {
        paint(false);
    }

    static boolean isLight() { return light; }

    /** true nếu sáng tối, màu nhấn hoặc nền dịu đã chọn khác màu đang vẽ. */
    static boolean stale(Context c) {
        Look la = new Look(c);
        return wantsLight(c) != light || la.accent() != accent || la.theme() != themeIndex || wantsPane(la) != pane;
    }

    static boolean wantsLight(Context c) {
        int t = new Look(c).theme();
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return t == 1 || t >= 3 || t == 2 && night == Configuration.UI_MODE_NIGHT_NO;
    }

    /** true nếu màu vừa đổi, khi đó phải dựng lại giao diện. */
    static boolean theme(Context c) {
        if (!stale(c)) return false;
        Look la = new Look(c);
        light = wantsLight(c);
        accent = la.accent();
        themeIndex = la.theme();
        pane = wantsPane(la);
        paint(light);
        return true;
    }

    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    /** Nền widget. clear: 0 là kín, 100 là trong suốt hẳn. */
    static GradientDrawable glass(Context c, int clear) {
        int a = 255 * (100 - clear) / 100;
        GradientDrawable g = shape(c, light ? Color.argb(a, 255, 255, 255) : Color.argb(a, 34, 37, 46), CARD_RADIUS);
        int line = light ? 0 : 255;
        g.setStroke(Math.max(1, dp(c, 1)), Color.argb(a / 4, line, line, line));
        return g;
    }

    /** Chữ trên nền trong suốt cần bóng để đọc được trên mọi hình nền. */
    static void shadow(TextView t) { t.setShadowLayer(dp(t.getContext(), 5), 0, dp(t.getContext(), 1), light ? 0xE6FFFFFF : 0xE6000000); }

    static GradientDrawable shape(Context c, int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        if ((color == CARD || color == PANEL) && !light) g.setStroke(Math.max(1, dp(c, 1)), pane > 0 ? 0x22FFFFFF : Color.rgb(46, 46, 50));
        return g;
    }

    /** Biểu tượng trong trang và widget, mỗi loại một màu tươi; menu và hai thanh trên dưới không dùng. {tên..., màu nền tối, màu nền sáng}. */
    private static final Object[][] HUES = {
        {" home m_home bluetooth pair m_pair window comfort trunk route ", 0xFF4DA3FF, 0xFF0A6CDB},
        {" fan recirc ac face face_feet feet feet_glass window_up m_climate camera m_camera wifi m_screen ", 0xFF45C8DC, 0xFF0B7F93},
        {" battery charge eco fresh phone m_phone hold power car m_car m_drive ", 0xFF4CD471, 0xFF1C8A3C},
        {" temp glass rear hood linger clock leave m_apps m_door ", 0xFFFFA63D, 0xFFB86200},
        {" sun weather regen lock ", 0xFFFFD24A, 0xFF9A6F00},
        {" sport video m_video aeb ", 0xFFFF6A61, 0xFFC9302C},
        {" volume m_sound m_music play next prev m_update ", 0xFFFF7BAC, 0xFFC2306B},
        {" cpu ram ambient grid dark hotspot mic m_mic m_speech m_eq ", 0xFFBE8CFF, 0xFF7A3FC4},
    };

    static int hue(String icon) {
        for (Object[] h : HUES) if (((String) h[0]).contains(" " + icon + " ")) return (Integer) h[light ? 2 : 1];
        return TEXT;
    }

    /** P theo màu nút; R đỏ, N vàng, D xanh lá, chữ trắng. */
    static int gear(String g) {
        return g.equals("R") ? 0xFFD93A34 : g.equals("N") ? 0xFFB07A00 : g.equals("D") ? 0xFF1E9A4B : ACCENT;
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
        if (pane == 0) return;
        // Lún nhẹ khi chạm, như nút trong app Nhà của Apple.
        StateListAnimator s = new StateListAnimator();
        s.addState(new int[]{android.R.attr.state_pressed}, sink(0.95f, 90));
        s.addState(new int[0], sink(1, 180));
        v.setStateListAnimator(s);
    }

    private static ObjectAnimator sink(float to, int ms) {
        return ObjectAnimator.ofPropertyValuesHolder((Object) null, PropertyValuesHolder.ofFloat("scaleX", to), PropertyValuesHolder.ofFloat("scaleY", to)).setDuration(ms);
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
