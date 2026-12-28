package com.thuattn.ex2;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

/** Dòng chữ nổi ở mép trên, không chặn thao tác với app đang mở. Gọi trên luồng giao diện. */
final class Bubble {
    /** WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, có từ API 26. */
    private static final int OVERLAY = 2038;
    private final WindowManager windows;
    private final Context context;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView view;
    private final Runnable hide = new Runnable() {
        @Override public void run() { hide(); }
    };

    Bubble(Context c) {
        context = c;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    private int size = 28;

    Bubble size(int sp) {
        size = sp;
        return this;
    }

    /** ms = 0 thì giữ tới khi có dòng khác. */
    void show(String s, long ms) {
        ui.removeCallbacks(hide);
        if (view == null) {
            float d = context.getResources().getDisplayMetrics().density;
            TextView t = new TextView(context);
            t.setTextSize(size);
            t.setTextColor(Ui.TEXT);
            t.setMaxLines(2);
            t.setMaxWidth(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.6f));
            t.setPadding(Math.round(36 * d), Math.round(18 * d), Math.round(36 * d), Math.round(18 * d));
            GradientDrawable g = new GradientDrawable();
            g.setColor(Ui.CARD);
            g.setCornerRadius(28 * d);
            g.setStroke(Math.round(2 * d), Ui.ACCENT);
            t.setBackground(g);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            p.y = Math.round(16 * d);
            windows.addView(t, p);
            view = t;
        }
        view.setText(s);
        if (ms > 0) ui.postDelayed(hide, ms);
    }

    void hide() {
        ui.removeCallbacks(hide);
        if (view == null) return;
        windows.removeView(view);
        view = null;
    }
}
