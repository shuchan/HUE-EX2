package com.thuattn.ex2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Ảnh xe (res/drawable-nodpi/car_photo.webp, tách nền từ ảnh anh Thuật đưa), nhìn từ phía trước bên trái.
 * Phần đang mở thì phủ cam. Cửa và kính bên phải khuất trong ảnh nên chỉ báo bằng chữ ở Trang chủ.
 */
final class CarView extends View {
    private static final float WIDTH = 804, HEIGHT = 422;
    /** Viền từng phần theo điểm ảnh của ảnh gốc: nắp trước, cốp sau, cửa trước, cửa sau, kính trước, kính sau (bên trái). */
    private static final float[][] PARTS = {
        {70, 188, 80, 162, 112, 143, 160, 137, 275, 141, 384, 146, 372, 168, 276, 198, 180, 210, 96, 206},
        {702, 38, 734, 72, 752, 104, 782, 124, 796, 172, 776, 150, 742, 108},
        {462, 142, 592, 118, 616, 116, 626, 170, 620, 278, 486, 318, 474, 212},
        {616, 116, 719, 106, 738, 150, 712, 190, 702, 272, 622, 276, 628, 170},
        {486, 118, 522, 62, 574, 32, 590, 114, 556, 122},
        {592, 32, 656, 34, 682, 50, 700, 102, 612, 113},
    };
    private final Drawable car;
    private final Path[] parts = new Path[PARTS.length];
    private final boolean[] open = new boolean[PARTS.length];
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), ground = new Paint(Paint.ANTI_ALIAS_FLAG);

    CarView(Context c) {
        super(c);
        // Ảnh thật chưa rõ quyền dùng nên không có trên GitHub; bản dựng từ đó dùng hình vẽ.
        int photo = getResources().getIdentifier("car_photo", "drawable", c.getPackageName());
        car = c.getDrawable(photo != 0 ? photo : getResources().getIdentifier("car_drawn", "drawable", c.getPackageName()));
        car.setBounds(0, 0, (int) WIDTH, (int) HEIGHT);
        for (int i = 0; i < PARTS.length; i++) {
            Path p = new Path();
            p.moveTo(PARTS[i][0], PARTS[i][1]);
            for (int n = 2; n < PARTS[i].length; n += 2) p.lineTo(PARTS[i][n], PARTS[i][n + 1]);
            p.close();
            parts[i] = p;
        }
        fill.setColor(Color.argb(120, 255, 149, 0));
        edge.setColor(Color.rgb(255, 170, 40));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setStrokeJoin(Paint.Join.ROUND);
        ground.setShader(new RadialGradient(0, 0, 400, new int[]{Color.argb(Ui.isLight() ? 90 : 170, 0, 0, 0), 0}, null, Shader.TileMode.CLAMP));
    }

    private static boolean down(Snapshot s, Signals window) {
        Double w = s.windowValue(window);
        return w != null && w > 3;
    }

    void show(Snapshot s) {
        boolean[] now = {Boolean.TRUE.equals(s.isOpen(Signals.HOOD)), Boolean.TRUE.equals(s.isOpen(Signals.TRUNK)),
            Boolean.TRUE.equals(s.doorOpen(Signals.DOOR_FL)), Boolean.TRUE.equals(s.doorOpen(Signals.DOOR_RL)),
            down(s, Signals.WIN_FL), down(s, Signals.WIN_RL)};
        if (java.util.Arrays.equals(now, open)) return;
        System.arraycopy(now, 0, open, 0, open.length);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float k = Math.min(getWidth() / WIDTH, getHeight() / HEIGHT);
        c.save();
        c.translate(0, (getHeight() - HEIGHT * k) / 2);
        c.scale(k, k);
        c.save();
        c.translate(410, 365);
        c.scale(1, 0.13f);
        c.drawCircle(0, 0, 400, ground);
        c.restore();
        car.draw(c);
        for (int i = 0; i < parts.length; i++) {
            if (!open[i]) continue;
            c.drawPath(parts[i], fill);
            c.drawPath(parts[i], edge);
        }
        c.restore();
    }
}
