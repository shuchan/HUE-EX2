package com.thuattn.ex2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Đường cong EQ; kéo lên xuống ở từng cột để chỉnh dải đó. */
final class EqView extends View {
    interface Listener {
        void changed(boolean finished);
    }

    private static final int RANGE = 9;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float d;
    private final Listener listener;
    private Sound sound = new Sound();
    private boolean lit;
    private int held = -1;
    private float downY;
    private boolean moving;

    EqView(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(5 * d);
        grid.setColor(Ui.BUTTON);
        grid.setStrokeWidth(d);
        label.setColor(Ui.TEXT);
        label.setTextSize(22 * d);
        label.setTextAlign(Paint.Align.CENTER);
    }

    void show(Sound s, boolean on) {
        sound = s;
        lit = on;
        invalidate();
    }

    private float left() { return 56 * d; }
    private float bottom() { return getHeight() - 76 * d; }
    private float step() { return (getWidth() - left()) / Sound.FREQS.length; }
    private float x(int i) { return left() + step() * (i + 0.5f); }
    private float y(double db) { return (float) (bottom() / 2 - Math.max(-RANGE, Math.min(RANGE, db)) / RANGE * (bottom() / 2 - 12 * d)); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        fill.setShader(new LinearGradient(0, 0, 0, bottom(), Ui.ACCENT & 0x00FFFFFF | 0x66000000, Ui.ACCENT & 0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        label.setTextAlign(Paint.Align.RIGHT);
        for (int v = -6; v <= 6; v += 3) {
            c.drawLine(left(), y(v), getWidth(), y(v), grid);
            c.drawText(v > 0 ? "+" + v : String.valueOf(v), left() - 10 * d, y(v) + 8 * d, label);
        }
        label.setTextAlign(Paint.Align.CENTER);
        path.reset();
        int points = 160;
        double lo = Math.log(Sound.FREQS[0]);
        double hi = Math.log(Sound.FREQS[Sound.FREQS.length - 1]);
        float x0 = x(0);
        float x1 = x(Sound.FREQS.length - 1);
        for (int i = 0; i <= points; i++) {
            float px = x0 + (x1 - x0) * i / points;
            float py = y(sound.at(Math.exp(lo + (hi - lo) * i / points)));
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        line.setColor(lit ? Ui.ACCENT : Ui.MUTED);
        c.drawPath(path, line);
        if (lit) {
            path.lineTo(x1, bottom());
            path.lineTo(x0, bottom());
            path.close();
            c.drawPath(path, fill);
        }
        for (int i = 0; i < Sound.FREQS.length; i++) {
            c.drawLine(x(i), 0, x(i), bottom(), grid);
            line.setStyle(Paint.Style.FILL);
            c.drawCircle(x(i), y(sound.bands[i]), (i == held ? 20 : 14) * d, line);
            line.setStyle(Paint.Style.STROKE);
            c.drawText(Sound.hz(Sound.FREQS[i]), x(i), bottom() + 32 * d, label);
            c.drawText(Sound.db(sound.bands[i]), x(i), bottom() + 64 * d, label);
        }
    }

    /** Chạm hoặc kéo dọc để chỉnh; kéo ngang được nhường cho việc lật trang. */
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            if (e.getX() < left()) return false;
            held = Sound.clamp((int) ((e.getX() - left()) / step()), 0, Sound.FREQS.length - 1);
            downY = e.getY();
            moving = false;
        }
        if (held < 0) return false;
        if (a == MotionEvent.ACTION_MOVE && !moving && Math.abs(e.getY() - downY) > 12 * d) {
            moving = true;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if ((a == MotionEvent.ACTION_MOVE && moving) || a == MotionEvent.ACTION_UP) {
            double db = (bottom() / 2 - e.getY()) / (bottom() / 2 - 12 * d) * RANGE;
            int v = Sound.clamp((int) Math.round(db), -Sound.LIMIT, Sound.LIMIT);
            if (v != sound.bands[held]) {
                sound.bands[held] = v;
                listener.changed(false);
            }
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            boolean edited = moving || a == MotionEvent.ACTION_UP;
            held = -1;
            moving = false;
            if (edited) listener.changed(true);
        }
        invalidate();
        return true;
    }
}
