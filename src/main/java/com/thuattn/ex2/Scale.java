package com.thuattn.ex2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Thước kéo chọn số nguyên: nhiệt độ (dải màu lạnh tới nóng), quạt (từng nấc) và âm lượng. Chỉ gửi khi thả tay. */
final class Scale extends View {
    interface Listener { void pick(int value); }

    static final int PLAIN = 0, HEAT = 1, STEPS = 2;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int style;
    private final int min;
    private final int every;
    private final Listener listener;
    private int max;
    /** null: chưa đọc được hoặc đang tắt, không kéo được. */
    private Integer value;
    private Integer drag;

    /** every: khoảng cách giữa hai số ghi dưới thước; 0 là không ghi. */
    Scale(Context c, int style, int min, int max, int every, Listener listener) {
        super(c);
        this.style = style;
        this.min = min;
        this.max = max;
        this.every = every;
        this.listener = listener;
    }

    void show(Integer v, int max) {
        if (this.max == max && (v == null ? value == null : v.equals(value))) return;
        this.max = max;
        value = v;
        invalidate();
    }

    /** Số gần ngón tay nhất. Kiểu nấc thì mỗi nấc là một ô. */
    static int at(float x, float width, int min, int max, boolean steps) {
        float part = Math.max(0, Math.min(1, x / width));
        int v = steps ? min + (int) (part * (max - min + 1)) : min + Math.round(part * (max - min));
        return Math.max(min, Math.min(max, v));
    }

    private float edge() { return style == STEPS ? 0 : Ui.dp(getContext(), 14); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (value == null) return false;
        int action = e.getActionMasked();
        // Trang cuộn và vuốt ngang được nên phải giữ lấy cử chỉ kéo.
        if (action == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            drag = at(e.getX() - edge(), getWidth() - 2 * edge(), min, max, style == STEPS);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_UP && drag != null && !drag.equals(value)) {
                value = drag;
                listener.pick(drag);
            }
            drag = null;
        }
        invalidate();
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        float in = edge();
        float w = getWidth() - 2 * in;
        float y = Ui.dp(getContext(), 14);
        float h = Ui.dp(getContext(), 5);
        Integer now = drag != null ? drag : value;
        int n = max - min + 1;
        if (style == STEPS) {
            float gap = Ui.dp(getContext(), 6);
            for (int i = 0; i < n; i++) {
                paint.setColor(now != null && i + min <= now ? Ui.ACCENT : Ui.BUTTON);
                float x = i * w / n;
                c.drawRoundRect(x + gap / 2, y - h, x + w / n - gap / 2, y + h, h, h, paint);
            }
        } else {
            float at = now == null || max == min ? 0 : (now - min) * w / (max - min);
            paint.setColor(Ui.BUTTON);
            if (style == HEAT) {
                paint.setShader(new LinearGradient(in, 0, in + w, 0,
                    new int[]{Color.rgb(70, 130, 240), Color.rgb(240, 200, 90), Color.rgb(235, 90, 80)}, null, Shader.TileMode.CLAMP));
                paint.setAlpha(now == null ? 80 : 255);
            }
            c.drawRoundRect(in, y - h, in + w, y + h, h, h, paint);
            paint.setShader(null);
            if (now != null) {
                paint.setColor(Ui.ACCENT);
                if (style == PLAIN) c.drawRoundRect(in, y - h, in + at, y + h, h, h, paint);
                paint.setColor(Ui.TEXT);
                c.drawCircle(in + at, y, in - 1, paint);
            }
        }
        if (every == 0) return;
        paint.setColor(Ui.MUTED);
        paint.setTextSize(Ui.dp(getContext(), 17));
        paint.setTextAlign(Paint.Align.CENTER);
        for (int v = min; v <= max; v += every) {
            float x = style == STEPS ? (v - min + 0.5f) * w / n : in + (v - min) * w / (max - min);
            c.drawText(String.valueOf(v), x, y + Ui.dp(getContext(), 34), paint);
        }
    }
}
