package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/** Ô nhỏ hiện số, tốc độ và pin trên mọi app. Kéo để dời, chạm để mở HUE-EX2. Gọi trên luồng giao diện. */
final class FloatWidget {
    private static final int OVERLAY = 2038;
    private final Context context;
    private final Look look;
    private final WindowManager windows;
    private WindowManager.LayoutParams place;
    private TextView view;

    FloatWidget(Context c) {
        context = c;
        look = new Look(c);
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    private String built;

    void sync() {
        String now = look.stamp("widget", "size");
        if (now.equals(built)) return;
        hide();
        built = now;
        if (look.widget()) show();
    }

    private void show() {
        final TextView t = Ui.text(context, "Đang đọc dữ liệu xe", Look.SIZES[look.size()], Ui.TEXT, true);
        t.setPadding(Ui.dp(context, 24), Ui.dp(context, 12), Ui.dp(context, 24), Ui.dp(context, 12));
        t.setBackground(Ui.shape(context, Ui.CARD, Ui.CARD_RADIUS));
        t.setAlpha(0.92f);
        place = new WindowManager.LayoutParams(-2, -2, OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        place.gravity = Gravity.TOP | Gravity.START;
        place.x = look.x();
        place.y = look.y();
        t.setOnTouchListener(new View.OnTouchListener() {
            private float x, y;
            private int startX, startY;
            private boolean moved;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x = e.getRawX();
                        y = e.getRawY();
                        startX = place.x;
                        startY = place.y;
                        moved = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - x;
                        float dy = e.getRawY() - y;
                        if (look.locked() || !moved && Math.hypot(dx, dy) < Ui.dp(context, 16)) break;
                        moved = true;
                        place.x = Math.max(0, startX + Math.round(dx));
                        place.y = Math.max(0, startY + Math.round(dy));
                        windows.updateViewLayout(t, place);
                        break;
                    case MotionEvent.ACTION_UP:
                        if (moved) look.place(place.x, place.y);
                        else context.startActivity(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        break;
                    default: break;
                }
                return true;
            }
        });
        windows.addView(t, place);
        view = t;
    }

    void update(Snapshot s, boolean covered) {
        if (view == null) return;
        view.setVisibility(covered ? View.GONE : View.VISIBLE);
        String now = text(s);
        if (!now.contentEquals(view.getText())) view.setText(now);
    }

    static String text(Snapshot s) {
        return s.gear() + "  " + s.speed() + "  ·  " + s.soc() + "  ·  " + s.range();
    }

    void hide() {
        built = null;
        if (view == null) return;
        windows.removeView(view);
        view = null;
    }
}
