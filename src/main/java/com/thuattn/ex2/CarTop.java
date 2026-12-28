package com.thuattn.ex2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Hình xe nhìn từ trên, đầu xe bên trái. Cửa, kính, cốp đang mở thì tô cam. */
final class CarTop extends View {
    private static final int OPEN = Color.rgb(240, 150, 60);
    private static final int TAIL = Color.rgb(225, 80, 75);
    private static final Signals[] DOORS = {Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR};
    private static final Signals[] WINDOWS = {Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean[] doors = new boolean[4];
    private final boolean[] glass = new boolean[4];
    private boolean hood, trunk;

    CarTop(Context c) { super(c); }

    void show(Snapshot s) {
        for (int i = 0; i < 4; i++) {
            doors[i] = Boolean.TRUE.equals(s.doorOpen(DOORS[i]));
            Double w = s.windowValue(WINDOWS[i]);
            glass[i] = w != null && w > 3;
        }
        hood = Boolean.TRUE.equals(s.isOpen(Signals.HOOD));
        trunk = Boolean.TRUE.equals(s.isOpen(Signals.TRUNK));
        invalidate();
    }

    private void box(Canvas c, int color, float l, float t, float r, float b, float round) {
        paint.setColor(color);
        c.drawRoundRect(l, t, r, b, round, round, paint);
    }

    /** Vẽ trong khung 420x200, thân xe từ (30,45) tới (390,155). */
    @Override protected void onDraw(Canvas c) {
        float k = Math.min(getWidth() / 420f, getHeight() / 200f);
        c.translate((getWidth() - 420 * k) / 2, (getHeight() - 200 * k) / 2);
        c.scale(k, k);
        for (int x : new int[]{78, 290}) for (int y : new int[]{39, 149}) box(c, Ui.MUTED, x, y, x + 54, y + 12, 5);
        box(c, Ui.BUTTON, 30, 45, 390, 155, 42);
        box(c, hood ? OPEN : Ui.CARD, 46, 60, 112, 140, 20);
        box(c, trunk ? OPEN : Ui.CARD, 350, 62, 378, 138, 12);
        // Kính bao quanh nóc xe.
        box(c, Ui.BG, 122, 58, 340, 142, 22);
        box(c, Ui.BUTTON, 158, 68, 312, 132, 14);
        for (int y : new int[]{66, 116}) {
            box(c, Ui.TEXT, 34, y, 40, y + 18, 3);
            box(c, TAIL, 381, y, 386, y + 18, 3);
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 4; i++) {
            // Đầu xe bên trái nên bên trái xe nằm phía dưới hình.
            float side = i % 2 == 0 ? 1 : -1;
            float x = i < 2 ? 150 : 236;
            float edge = 100 + side * 52;
            paint.setStrokeWidth(6);
            paint.setColor(glass[i] ? OPEN : Ui.MUTED);
            c.drawLine(x + 6, edge - side * 13, x + 68, edge - side * 13, paint);
            paint.setStrokeWidth(8);
            paint.setColor(doors[i] ? OPEN : Ui.MUTED);
            if (doors[i]) c.drawLine(x, edge, x + 52, edge + side * 38, paint);
            else c.drawLine(x, edge, x + 74, edge, paint);
        }
    }
}
