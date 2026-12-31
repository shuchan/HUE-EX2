package com.thuattn.ex2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Vòng sáng giữa màn hình khi nghe giọng nói, kèm chữ nghe được và câu trả lời.
 * Không chặn chạm. Không bao giờ hiện khi xe ở số R. Mọi hàm gọi trên luồng giao diện.
 */
final class Orb {
    /** WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, có từ API 26. */
    private static final int OVERLAY = 2038;
    static final int LISTEN = 0, THINK = 1, DONE = 2, FAIL = 3;
    private static Orb shown;

    private final Context context;
    private final WindowManager windows;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private Glow glow;
    private TextView text;
    private LinearLayout choices;
    private WindowManager.LayoutParams place;
    private final Runnable hide = new Runnable() {
        @Override public void run() { hide(); }
    };

    Orb(Context c) {
        context = c;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    /** Đủ lâu để đọc hết câu trả lời dài. */
    static long time(String s) { return Math.max(3000, s.length() * 65L); }

    /** ms = 0 thì giữ tới lần gọi sau. */
    void show(int state, String s, long ms) {
        ui.removeCallbacks(hide);
        if (BackgroundService.reversing) {
            hide();
            return;
        }
        if (shown != null && shown != this) shown.hide();
        if (root == null && !create()) return;
        shown = this;
        touch(false);
        glow.state(state);
        // Câu người dùng nói thì để nguyên.
        s = state == DONE || state == FAIL ? Lang.t(s) : Lang.exact(s);
        if (!s.contentEquals(text.getText())) text.setText(s);
        text.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
        if (ms > 0) ui.postDelayed(hide, ms);
    }

    /** Hỏi lại, có hai nút để bấm. */
    void ask(String s, final Runnable yes) {
        show(DONE, s, 12000);
        if (root == null) return;
        choices.removeAllViews();
        choice("Đúng", yes);
        choice("Không", null);
        touch(true);
    }

    private void choice(String s, final Runnable go) {
        Button b = Ui.button(context, s);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hide();
                if (go != null) go.run();
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(260, 110);
        p.setMargins(16, 0, 16, 0);
        choices.addView(b, p);
    }

    /** Bình thường vòng sáng không chặn chạm; chỉ nhận chạm khi có nút. */
    private void touch(boolean on) {
        choices.setVisibility(on ? View.VISIBLE : View.GONE);
        int f = on ? place.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : place.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (f == place.flags) return;
        place.flags = f;
        windows.updateViewLayout(root, place);
    }

    /** Độ to giọng nói từ micro (dB của RecognitionListener). */
    void level(float rms) {
        if (glow != null) glow.level(rms);
    }

    boolean showing() { return root != null; }

    private boolean create() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        glow = new Glow(context);
        l.addView(glow, new LinearLayout.LayoutParams(420, 420));
        text = new TextView(context);
        text.setTextSize(30);
        text.setTextColor(Color.WHITE);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(8);
        text.setMaxWidth(1100);
        text.setPadding(40, 16, 40, 16);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xF210141A);
        g.setCornerRadius(36);
        text.setBackground(g);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = -30;
        l.addView(text, tp);
        choices = new LinearLayout(context);
        choices.setGravity(Gravity.CENTER);
        choices.setPadding(12, 24, 12, 24);
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xF210141A);
        back.setCornerRadius(36);
        choices.setBackground(back);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.topMargin = 14;
        l.addView(choices, cp);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1200, -2, OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.CENTER;
        try {
            windows.addView(l, p);
        } catch (RuntimeException e) {
            // Chưa có quyền vẽ đè thì thôi, không làm app dừng.
            glow = null;
            text = null;
            return false;
        }
        root = l;
        place = p;
        return true;
    }

    void hide() {
        ui.removeCallbacks(hide);
        if (shown == this) shown = null;
        if (root == null) return;
        glow.stop();
        try {
            windows.removeView(root);
        } catch (RuntimeException ignored) { }
        root = null;
        glow = null;
        text = null;
    }

    /** Gỡ vòng sáng đang hiện, dùng khi vào số R. */
    static void hideAll() {
        if (shown != null) shown.hide();
    }

    /** Bốn đốm màu xoay quanh tâm, phồng lên theo giọng nói. */
    private static final class Glow extends View {
        private static final int[] COLORS = {0xFF2EE6C5, 0xFF8E5CFF, 0xFFFF4F9A, 0xFF3FA9FF};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long start = SystemClock.uptimeMillis();
        private float target, level;
        private int state;
        private boolean running = true;

        Glow(Context c) {
            super(c);
            core.setStyle(Paint.Style.STROKE);
            core.setStrokeWidth(5);
        }

        void state(int s) {
            state = s;
            invalidate();
        }

        void level(float rms) { target = Math.max(0f, Math.min(1f, (rms + 2f) / 12f)); }

        void stop() { running = false; }

        @Override protected void onDraw(Canvas c) {
            float t = (SystemClock.uptimeMillis() - start) / 1000f;
            float cx = getWidth() / 2f, cy = getHeight() / 2f, base = getWidth() * 0.2f;
            level += (target - level) * 0.25f;
            target *= 0.92f;
            float speed = state == THINK ? 3.2f : 1.1f;
            float swell = state == LISTEN ? 0.35f + level : state == THINK ? 0.3f : 0.15f;
            for (int i = 0; i < COLORS.length; i++) {
                double a = t * speed * (i % 2 == 0 ? 1 : -1) + i * Math.PI / 2;
                float wob = (float) Math.sin(t * 2.3 + i * 1.7);
                float d = base * (0.35f + 0.25f * swell + 0.08f * wob);
                float x = cx + (float) Math.cos(a) * d, y = cy + (float) Math.sin(a) * d;
                float r = base * (1.05f + swell * 0.9f + 0.1f * wob);
                int col = state == DONE ? 0xFF2EE6A0 : state == FAIL ? 0xFFFF5A5A : COLORS[i];
                paint.setShader(new RadialGradient(x, y, r, col & 0xCCFFFFFF, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
                c.drawCircle(x, y, r, paint);
            }
            core.setColor(state == DONE ? 0xFF2EE6A0 : state == FAIL ? 0xFFFF5A5A : 0xEEFFFFFF);
            core.setAlpha(state == LISTEN ? 120 + (int) (level * 135) : 200);
            c.drawCircle(cx, cy, base * (0.62f + 0.25f * level), core);
            if (running) postInvalidateOnAnimation();
        }
    }
}
