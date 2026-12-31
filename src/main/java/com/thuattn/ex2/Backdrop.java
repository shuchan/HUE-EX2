package com.thuattn.ex2;

import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;

/** Nền mờ phía sau các thẻ trong suốt. Vẽ một lần thành ảnh nhỏ rồi để GPU phóng to, lúc dùng không tính lại. */
final class Backdrop {
    static final int WALLPAPER = 1;
    private static final int W = 480, H = 224, SMALL_W = 60, SMALL_H = 28;

    /** Theo Look.BACKS từ mục thứ 2. Màu nền, rồi từng đốm màu: {x, y, bán kính theo phần của màn hình, màu}. */
    static final double[][][] SCENES = {
        {{0x3A1D4A}, {0.1, 0.95, 0.6, 0xE8684A}, {0.55, 1.1, 0.5, 0xF2A65A}, {0.95, 0.1, 0.6, 0x5B3B8C}, {0.3, -0.1, 0.5, 0xA23B72}},
        {{0x0B2A4A}, {0.05, 0.1, 0.6, 0x1F7A8C}, {0.95, 0.85, 0.6, 0x3A4FA0}, {0.45, 1.1, 0.5, 0x19A0A8}, {0.8, -0.1, 0.4, 0x6A5ACD}},
        {{0x12352B}, {0.1, 0.95, 0.6, 0x3C8D5A}, {0.95, 0.2, 0.6, 0x1E6F70}, {0.45, -0.1, 0.5, 0xA8B65A}, {0.8, 1.1, 0.4, 0xC9A24B}},
        {{0x2E2A5E}, {0.05, 0.1, 0.6, 0x8F7AE5}, {0.95, 0.95, 0.6, 0xC86DD7}, {0.5, 0.7, 0.5, 0x4B6FE0}, {0.9, -0.1, 0.4, 0xF08CB0}},
        {{0x4A3B30}, {0.1, 0.95, 0.6, 0xC98B5E}, {0.95, 0.1, 0.6, 0x8C6A78}, {0.45, -0.1, 0.5, 0xD9B48F}, {0.9, 1.1, 0.4, 0x6D7F8F}},
        {{0x1C1F26}, {0.05, 0.05, 0.6, 0x5A6374}, {0.95, 0.95, 0.6, 0x3F4757}, {0.6, -0.1, 0.4, 0x78808F}},
    };

    private static String key = "";
    private static Bitmap done;

    private Backdrop() { }

    /** Đặt nền cho cả màn hình. Gọi lại được: hình nền xe chưa đổi thì không làm gì thêm. */
    static void put(final Activity a, final View root) {
        final int back = new Look(a).back();
        if (back == 0) {
            root.setBackgroundColor(Ui.BG);
            return;
        }
        final boolean light = Ui.isLight();
        final String want = back + "|" + light + (back == WALLPAPER ? wallpaper(a) : "");
        if (want.equals(key)) {
            show(a, root);
            return;
        }
        if (back != WALLPAPER) {
            key = want;
            done = bitmap(scene(back - 2, light));
            show(a, root);
            return;
        }
        if (root.getBackground() == null) root.setBackgroundColor(Ui.BG);
        // Đọc hình nền của xe mất vài phần mười giây.
        new Thread("nen-app") {
            @Override public void run() {
                final Bitmap b = bitmap(soft(picture(a.getApplicationContext()), light));
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (a.isDestroyed()) return;
                        key = want;
                        done = b;
                        show(a, root);
                    }
                });
            }
        }.start();
    }

    private static void show(Activity a, View root) {
        Drawable now = root.getBackground();
        if (now instanceof BitmapDrawable && ((BitmapDrawable) now).getBitmap() == done) return;
        BitmapDrawable d = new BitmapDrawable(a.getResources(), done);
        d.setFilterBitmap(true);
        root.setBackground(d);
    }

    /** Đổi khi hình nền xe đổi. */
    private static String wallpaper(Activity a) {
        WallpaperManager m = WallpaperManager.getInstance(a);
        WallpaperInfo live = m.getWallpaperInfo();
        return "|" + m.getWallpaperId(WallpaperManager.FLAG_SYSTEM) + (live == null ? "" : live.getServiceName() + MovingWallpaper.own(a).lastModified());
    }

    /** Hình nền xe thu nhỏ; null nếu không lấy được. */
    private static int[] picture(android.content.Context c) {
        try {
            WallpaperManager m = WallpaperManager.getInstance(c);
            WallpaperInfo live = m.getWallpaperInfo();
            Bitmap b;
            if (live != null && live.getPackageName().equals(c.getPackageName())) b = Film.picture(MovingWallpaper.own(c), W, H);
            else {
                Drawable d = live == null ? m.getDrawable() : live.loadThumbnail(c.getPackageManager());
                if (d == null) return null;
                b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
                // Cắt vừa khung như hình nền thật, không bóp méo.
                float s = Math.max(W / (float) Math.max(1, d.getIntrinsicWidth()), H / (float) Math.max(1, d.getIntrinsicHeight()));
                int w = Math.round(d.getIntrinsicWidth() * s), h = Math.round(d.getIntrinsicHeight() * s);
                d.setBounds((W - w) / 2, (H - h) / 2, (W + w) / 2, (H + h) / 2);
                d.draw(new Canvas(b));
                m.forgetLoadedWallpaper();
            }
            int[] all = new int[b.getWidth() * b.getHeight()];
            b.getPixels(all, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
            return average(all, b.getWidth(), b.getHeight());
        } catch (Exception e) {
            Log.w("HueEx2", "Không lấy được hình nền của xe", e);
            return null;
        }
    }

    /** Thu về SMALL_W x SMALL_H bằng cách lấy trung bình từng ô. */
    static int[] average(int[] all, int w, int h) {
        int[] out = new int[SMALL_W * SMALL_H];
        for (int y = 0; y < SMALL_H; y++) for (int x = 0; x < SMALL_W; x++) {
            int r = 0, g = 0, b = 0, n = 0;
            for (int v = y * h / SMALL_H; v < Math.max(y * h / SMALL_H + 1, (y + 1) * h / SMALL_H); v++) {
                for (int u = x * w / SMALL_W; u < Math.max(x * w / SMALL_W + 1, (x + 1) * w / SMALL_W); u++) {
                    int p = all[v * w + u];
                    r += p >> 16 & 255;
                    g += p >> 8 & 255;
                    b += p & 255;
                    n++;
                }
            }
            out[y * SMALL_W + x] = r / n << 16 | g / n << 8 | b / n;
        }
        return out;
    }

    /** Làm mờ ảnh nhỏ rồi phóng ra W x H. Không có ảnh thì dùng cảnh cuối (Than chì). */
    static int[] soft(int[] small, boolean light) {
        if (small == null) return scene(SCENES.length - 1, light);
        float[] v = new float[small.length * 3];
        for (int i = 0; i < small.length; i++) for (int k = 0; k < 3; k++) v[i * 3 + k] = small[i] >> 16 - 8 * k & 255;
        for (int pass = 0; pass < 3; pass++) {
            v = blur(v, 1, 0);
            v = blur(v, 0, 1);
        }
        int[] out = new int[W * H];
        double[] c = new double[3];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            float fx = Math.max(0, Math.min(SMALL_W - 1.001f, (x + 0.5f) * SMALL_W / W - 0.5f)), fy = Math.max(0, Math.min(SMALL_H - 1.001f, (y + 0.5f) * SMALL_H / H - 0.5f));
            int at = ((int) fy * SMALL_W + (int) fx) * 3, down = at + SMALL_W * 3;
            float px = fx - (int) fx, py = fy - (int) fy;
            for (int k = 0; k < 3; k++) c[k] = (v[at + k] * (1 - px) + v[at + 3 + k] * px) * (1 - py) + (v[down + k] * (1 - px) + v[down + 3 + k] * px) * py;
            out[y * W + x] = tone(c[0], c[1], c[2], light, grain(x, y));
        }
        return out;
    }

    private static float[] blur(float[] v, int dx, int dy) {
        final int reach = 3;
        float[] out = new float[v.length];
        for (int y = 0; y < SMALL_H; y++) for (int x = 0; x < SMALL_W; x++) for (int k = 0; k < 3; k++) {
            float sum = 0;
            for (int i = -reach; i <= reach; i++) {
                int u = Math.max(0, Math.min(SMALL_W - 1, x + i * dx)), t = Math.max(0, Math.min(SMALL_H - 1, y + i * dy));
                sum += v[(t * SMALL_W + u) * 3 + k];
            }
            out[(y * SMALL_W + x) * 3 + k] = sum / (2 * reach + 1);
        }
        return out;
    }

    static int[] scene(int n, boolean light) {
        double[][] s = SCENES[n];
        int[] out = new int[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double all = 0, r = 0, g = 0, b = 0;
            for (int i = 0; i < s.length; i++) {
                double w = 0.35;
                if (i > 0) {
                    double dx = x / (double) W - s[i][0], dy = (y / (double) H - s[i][1]) * 0.6;
                    w = Math.exp(-2.5 * (dx * dx + dy * dy) / (s[i][2] * s[i][2]));
                }
                all += w;
                int c = (int) s[i][s[i].length - 1];
                r += w * (c >> 16 & 255);
                g += w * (c >> 8 & 255);
                b += w * (c & 255);
            }
            out[y * W + x] = tone(r / all, g / all, b / all, light, grain(x, y));
        }
        return out;
    }

    /** Hạt rất nhẹ, để dải màu chuyển dần không bị thành từng vạch. */
    private static double grain(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 255) / 255.0 - 0.5;
    }

    /** Ghìm độ sáng để chữ luôn đọc được: giao diện tối thì nền không quá 0,46; giao diện sáng thì không dưới 0,6. */
    static int tone(double r, double g, double b, boolean light, double grain) {
        double grey = 0.299 * r + 0.587 * g + 0.114 * b;
        // Màu trộn và làm mờ bị xám đi, kéo tươi lại.
        r = clip(grey + (r - grey) * 1.3);
        g = clip(grey + (g - grey) * 1.3);
        b = clip(grey + (b - grey) * 1.3);
        double k = light ? 0.38 : 0.85 / (0.85 + grey / 255), add = (light ? 255 * 0.62 : 0) + grain * 1.5 + 0.5;
        return 0xFF000000 | clip(r * k + add) << 16 | clip(g * k + add) << 8 | clip(b * k + add);
    }

    private static int clip(double v) { return (int) Math.max(0, Math.min(255, v)); }

    private static Bitmap bitmap(int[] p) { return Bitmap.createBitmap(p, W, H, Bitmap.Config.ARGB_8888); }
}
