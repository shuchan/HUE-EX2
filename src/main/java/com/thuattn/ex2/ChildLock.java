package com.thuattn.ex2;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Lớp trong suốt chặn chạm toàn màn hình; hình ảnh, kể cả camera lùi, vẫn nhìn thấy. Giữ 3 giây để mở. */
final class ChildLock {
    private static final int OVERLAY = 2038;
    private static final long HOLD_MS = 3000;
    private static View view;

    private ChildLock() { }

    static boolean on() { return view != null; }

    static void lock(Context any) {
        if (view != null) return;
        final Context c = any.getApplicationContext();
        final TextView t = Ui.text(c, "", 24, Ui.TEXT, false);
        t.setPadding(Ui.dp(c, 32), Ui.dp(c, 14), Ui.dp(c, 32), Ui.dp(c, 14));
        t.setBackground(Ui.shape(c, Ui.CARD, 24));
        final FrameLayout f = new FrameLayout(c);
        f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        final Handler ui = new Handler(Looper.getMainLooper());
        final Runnable hint = new Runnable() {
            @Override public void run() { t.setVisibility(View.GONE); }
        };
        final Runnable open = new Runnable() {
            @Override public void run() { unlock(c); }
        };
        f.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    ui.removeCallbacks(hint);
                    t.setText("Tiếp tục giữ để mở khóa");
                    t.setVisibility(View.VISIBLE);
                    ui.postDelayed(open, HOLD_MS);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    ui.removeCallbacks(open);
                    t.setText("Màn hình đang khóa. Giữ 3 giây để mở");
                    ui.postDelayed(hint, 2500);
                }
                return true;
            }
        });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(f, p);
        view = f;
        t.setText("Màn hình đang khóa. Giữ 3 giây để mở");
        ui.postDelayed(hint, 4000);
    }

    static void unlock(Context c) {
        if (view == null) return;
        ((WindowManager) c.getApplicationContext().getSystemService(Context.WINDOW_SERVICE)).removeView(view);
        view = null;
    }
}
