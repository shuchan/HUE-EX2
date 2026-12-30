package com.thuattn.ex2;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Region;
import android.graphics.Shader;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Hình xe nhìn từ phía sau bên trái, chạm vào nắp trước hoặc cốp sau để mở. Phần đang mở thì phủ cam.
 * Ảnh lấy lúc chạy từ app năng lượng có sẵn trên đầu xe, không chép vào app này; máy không có ảnh đó thì vẽ hình đơn giản.
 */
final class CarView extends FrameLayout {
    interface Listener { void open(boolean trunk); }

    private static final String SOURCE = "com.flyme.auto.energy";
    /** Ảnh gốc 1920x1080; mọi tọa độ dưới đây tính từ điểm (LEFT, TOP) của ảnh đó. */
    private static final int LEFT = 1000, TOP = 300, WIDTH = 772, HEIGHT = 530;
    private static final float[] OUTLINE = {23, 214, 16, 200, 16, 149, 20, 129, 27, 109, 33, 99, 46, 91, 62, 81, 103, 59, 179, 31, 221, 21, 261, 19, 294, 27, 332, 40, 347, 40, 382, 30, 414, 27, 445, 34, 494, 55, 580, 101, 630, 132, 670, 160, 684, 175, 702, 202, 717, 226, 741, 249, 748, 258, 750, 304, 755, 317, 755, 340, 752, 368, 737, 392, 672, 440, 602, 474, 540, 488, 508, 490, 492, 504, 466, 511, 436, 503, 411, 480, 397, 450, 391, 426, 275, 358, 130, 280, 112, 284, 88, 293, 64, 285, 42, 263, 32, 230};
    /** Nắp trước, cốp sau, cửa trước, cửa sau, kính trước, kính sau (bên trái). */
    private static final float[][] PARTS = {
        {67, 89, 118, 58, 215, 32, 262, 25, 309, 29, 332, 40, 233, 67, 174, 92, 134, 127, 92, 116, 69, 101},
        {512, 249, 680, 177, 722, 248, 735, 274, 752, 333, 745, 356, 656, 401, 592, 415, 584, 401, 585, 362, 554, 330},
        {151, 148, 183, 162, 304, 221, 279, 274, 274, 356, 134, 277, 124, 204, 134, 162},
        {304, 221, 454, 292, 439, 342, 421, 365, 389, 374, 374, 401, 274, 356, 279, 274},
        {180, 151, 206, 130, 256, 124, 328, 145, 301, 212, 227, 177},
        {345, 152, 392, 167, 448, 215, 455, 239, 444, 287, 322, 218},
    };
    /** Phần tối của hình vẽ: kính chắn gió, nóc, kính hông, kính sau. */
    private static final float[] DARK = {132, 136, 183, 89, 233, 67, 333, 40, 415, 28, 451, 36, 568, 92, 648, 151, 683, 174, 722, 248, 554, 330, 533, 324, 454, 292, 180, 162, 134, 138};
    /** Tâm nút trên nắp trước và cốp sau. */
    private static final int[][] SPOTS = {{174, 59}, {665, 362}};

    private final Path outline = path(OUTLINE), dark = path(DARK);
    private final Path[] parts = new Path[PARTS.length];
    private final boolean[] open = new boolean[PARTS.length];
    private final ImageView[] buttons = new ImageView[2];
    private final Listener listener;
    private final Paint car = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
        edge = new Paint(Paint.ANTI_ALIAS_FLAG), ground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean photo;
    /** 0 = dùng ảnh thật; khác 0 = vẽ xe với màu thân này. */
    private final int body;
    private float scale, left, top;

    /** Màu thân xe theo Look.CAR_COLORS từ mục thứ 2 (Hồng, Xám, Be, Xanh lá, Trắng, Ghi). */
    private static final int[] CAR_BODIES = {0xFFE3CFE0, 0xFFBCC0C7, 0xFFE9E1CD, 0xFFCAD6C1, 0xFFEDEEF0, 0xFF6E7279};

    CarView(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        setWillNotDraw(false);
        int kieu = new Look(c).carColor();
        body = kieu == 0 ? 0 : CAR_BODIES[kieu - 1];
        for (int i = 0; i < PARTS.length; i++) parts[i] = path(PARTS[i]);
        fill.setColor(Color.argb(120, 255, 149, 0));
        edge.setColor(Color.rgb(255, 170, 40));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setStrokeJoin(Paint.Join.ROUND);
        ground.setShader(new RadialGradient(0, 0, 400, new int[]{Color.argb(Ui.isLight() ? 110 : 0, 0, 0, 0), 0}, null, Shader.TileMode.CLAMP));
        Bitmap b = load(c);
        photo = b != null;
        if (photo && body == 0) car.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        String[] names = {"Mở cốp trước", "Mở cốp sau"};
        for (int i = 0; i < 2; i++) {
            final boolean trunk = i == 1;
            buttons[i] = Ui.round(c, trunk ? "trunk" : "hood", names[i], Ui.CARD, Ui.TEXT);
            buttons[i].getBackground().setAlpha(225);
            buttons[i].setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) { CarView.this.listener.open(trunk); }
            });
            addView(buttons[i], new LayoutParams(Ui.dp(c, 80), Ui.dp(c, 80)));
        }
    }

    private static Bitmap load(Context c) {
        try {
            Configuration now = new Configuration(c.getResources().getConfiguration());
            now.uiMode = now.uiMode & ~Configuration.UI_MODE_NIGHT_MASK | (Ui.isLight() ? Configuration.UI_MODE_NIGHT_NO : Configuration.UI_MODE_NIGHT_YES);
            Resources r = c.createPackageContext(SOURCE, 0).createConfigurationContext(now).getResources();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            Bitmap all = BitmapFactory.decodeResource(r, r.getIdentifier("ic_app_bg", "drawable", SOURCE), o);
            // Bản phần mềm khác có thể đổi ảnh, khi đó đường viền không còn khớp.
            if (all == null || all.getWidth() != 1920 || all.getHeight() != 1080) return null;
            Bitmap cut = Bitmap.createBitmap(all, LEFT, TOP, WIDTH, HEIGHT);
            all.recycle();
            return cut;
        } catch (Exception e) {
            Log.w("HueEx2", "Không lấy được ảnh xe có sẵn: " + e);
            return null;
        }
    }

    private static Path path(float[] v) {
        Path p = new Path();
        p.moveTo(v[0], v[1]);
        for (int n = 2; n < v.length; n += 2) p.lineTo(v[n], v[n + 1]);
        p.close();
        return p;
    }

    private static boolean down(Snapshot s, Signals window) {
        Double w = s.windowValue(window);
        return w != null && w > 3;
    }

    /** hood, trunk: mở được lúc này hay không, chỉ để làm mờ nút. */
    void show(Snapshot s, boolean hood, boolean trunk) {
        buttons[0].setAlpha(hood ? 1 : 0.45f);
        buttons[1].setAlpha(trunk ? 1 : 0.45f);
        boolean[] now = {Boolean.TRUE.equals(s.isOpen(Signals.HOOD)), Boolean.TRUE.equals(s.isOpen(Signals.TRUNK)),
            Boolean.TRUE.equals(s.doorOpen(Signals.DOOR_FL)), Boolean.TRUE.equals(s.doorOpen(Signals.DOOR_RL)),
            down(s, Signals.WIN_FL), down(s, Signals.WIN_RL)};
        if (java.util.Arrays.equals(now, open)) return;
        System.arraycopy(now, 0, open, 0, open.length);
        invalidate();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        scale = Math.min(getWidth() / (float) WIDTH, getHeight() / (float) HEIGHT);
        left = (getWidth() - WIDTH * scale) / 2;
        top = (getHeight() - HEIGHT * scale) / 2;
        for (int i = 0; i < 2; i++) {
            int half = buttons[i].getMeasuredWidth() / 2;
            int x = Math.round(left + SPOTS[i][0] * scale), y = Math.round(top + SPOTS[i][1] * scale);
            buttons[i].layout(x - half, y - half, x + half, y + half);
        }
    }

    /** Chạm vào nắp trước hoặc cốp sau ở ngoài nút tròn cũng mở. */
    @Override public boolean onTouchEvent(MotionEvent e) {
        int x = Math.round((e.getX() - left) / scale), y = Math.round((e.getY() - top) / scale);
        for (int i = 0; i < 2; i++) {
            Region area = new Region();
            area.setPath(parts[i], new Region(0, 0, WIDTH, HEIGHT));
            if (!area.contains(x, y)) continue;
            if (e.getActionMasked() == MotionEvent.ACTION_UP) buttons[i].performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override protected void onDraw(Canvas c) {
        c.save();
        c.translate(left, top);
        c.scale(scale, scale);
        c.save();
        c.translate(400, 360);
        c.rotate(24);
        c.scale(1, 0.42f);
        c.drawCircle(0, 0, 400, ground);
        c.restore();
        if (photo && body == 0) c.drawPath(outline, car);
        else drawing(c);
        for (int i = 0; i < parts.length; i++) {
            if (!open[i]) continue;
            c.drawPath(parts[i], fill);
            c.drawPath(parts[i], edge);
        }
        c.restore();
    }

    private void drawing(Canvas c) {
        car.setColor(body != 0 ? body : Color.rgb(222, 224, 230));
        c.drawPath(outline, car);
        car.setColor(Color.rgb(40, 42, 48));
        c.drawPath(dark, car);
        car.setColor(Color.rgb(74, 78, 88));
        c.drawPath(parts[4], car);
        c.drawPath(parts[5], car);
        for (int[] w : new int[][]{{74, 236, 38, 54}, {450, 449, 52, 60}}) {
            car.setColor(Color.rgb(30, 31, 35));
            c.drawOval(w[0] - w[2], w[1] - w[3], w[0] + w[2], w[1] + w[3], car);
            car.setColor(Color.rgb(140, 145, 156));
            c.drawOval(w[0] - w[2] * 0.6f, w[1] - w[3] * 0.6f, w[0] + w[2] * 0.6f, w[1] + w[3] * 0.6f, car);
        }
        car.setColor(Color.rgb(214, 40, 48));
        c.drawRoundRect(508, 346, 618, 372, 12, 12, car);
    }
}
