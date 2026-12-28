package com.thuattn.ex2;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * Thanh phím tắt nằm ngay trên thanh gốc của xe, không che nút Màn hình chính và điều hòa gốc.
 * Bình thường thu lại thành một tay nắm; tự thu lại sau 8 giây không dùng. Gọi trên luồng giao diện.
 */
final class QuickBar {
    enum Item {
        CLIMATE("Điều hòa", true), COOLER("Mát hơn", true), WARMER("Ấm hơn", true), RECIRC("Gió trong", true),
        QUIETER("Nhỏ tiếng", true), LOUDER("To tiếng", true), CAMERA("Camera 360", true), PAIR("2 app", false),
        TALK("Nói", true), LOCK("Khóa trẻ em", false), OPEN("HUE-EX2", true);

        final String label;
        final boolean first;

        Item(String label, boolean first) {
            this.label = label;
            this.first = first;
        }
    }

    interface Listener { void tap(Item i); }

    private static final int OVERLAY = 2038;
    private static final long IDLE_MS = 8000;
    private final Context context;
    private final Look look;
    private final Listener listener;
    private final WindowManager windows;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private View view;
    private final Runnable fold = new Runnable() {
        @Override public void run() { show(false); }
    };

    QuickBar(Context c, Listener listener) {
        context = c;
        look = new Look(c);
        this.listener = listener;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    void sync() {
        if (look.bar()) show(false);
        else hide();
    }

    private void show(boolean open) {
        hide();
        LinearLayout line = new LinearLayout(context);
        line.setBackground(Ui.shape(context, Ui.CARD, 18));
        int pad = Ui.dp(context, 6);
        line.setPadding(pad, pad, pad, pad);
        if (open) {
            for (final Item i : Item.values()) {
                if (!look.item(i)) continue;
                add(line, i.label, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        ui.removeCallbacks(fold);
                        ui.postDelayed(fold, IDLE_MS);
                        listener.tap(i);
                    }
                });
            }
            add(line, "Thu gọn", new View.OnClickListener() {
                @Override public void onClick(View v) { show(false); }
            });
            ui.postDelayed(fold, IDLE_MS);
        } else {
            Button b = add(line, "Phím tắt", new View.OnClickListener() {
                @Override public void onClick(View v) { show(true); }
            });
            b.setTextSize(18);
            b.setLayoutParams(new LinearLayout.LayoutParams(-2, Ui.dp(context, 48)));
        }
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        windows.addView(line, p);
        view = line;
    }

    private Button add(LinearLayout line, String s, View.OnClickListener go) {
        Button b = Ui.button(context, s);
        b.setTextSize(20);
        b.setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 16), 0);
        b.setOnClickListener(go);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, Ui.dp(context, 76));
        p.setMargins(Ui.dp(context, 3), 0, Ui.dp(context, 3), 0);
        line.addView(b, p);
        return b;
    }

    void hide() {
        ui.removeCallbacks(fold);
        if (view == null) return;
        windows.removeView(view);
        view = null;
    }
}
