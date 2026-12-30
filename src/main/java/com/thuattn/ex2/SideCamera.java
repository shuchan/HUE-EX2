package com.thuattn.ex2;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hình camera một bên. Dịch vụ camera của đầu xe trả về một khung 1920x800 chia bốn ô; ở đây chỉ phóng một ô lên.
 * Cách gọi dịch vụ theo Jelly (github.com/open-jelly-ev/jelly-open-source, MIT). Gọi trên luồng giao diện.
 */
final class SideCamera {
    interface Result { void done(boolean picture, String why); }

    private static final String SERVICE = "bdstar.render.engine";
    private static final int OVERLAY = 2038;
    private static final int WIDTH = 1920;
    private static final int HEIGHT = 800;
    private static final long WAIT_MS = 7000;
    /** Bốn ô của khung: trên trái, trên phải, dưới trái, dưới phải (anh Thuật đối chiếu trên xe 30/12/2026). */
    static final String[] CELLS = {"Trước", "Sau", "Trái", "Phải"};
    private static final int REAR = 1, LEFT = 2, RIGHT = 3;
    /** Cỡ gốc của một ô camera, tức nửa khung mỗi chiều. */
    private static final int CELL_W = WIDTH / 2, CELL_H = HEIGHT / 2;
    private static SideCamera one;
    /** Ô camera đang mở: bộ ghi hình dùng chung khung "dvr" nên lúc này không có hình. */
    static volatile boolean showing;

    private final Context context;
    private final WindowManager windows;
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** Gọi dịch vụ camera ở luồng riêng: dịch vụ treo thì chỉ luồng này đứng, giao diện và việc theo dõi số R vẫn chạy. */
    private final Handler cam;
    private volatile FrameLayout view;
    private volatile long lastFrame;
    /** Hình bên, sau. */
    private final TextureView[] textures = new TextureView[2];
    private TextView name;
    private final List<Surface> surfaces = new ArrayList<Surface>();
    private boolean picture;
    private Result current;
    /** Lần nối trước chưa trả lời: không nối chồng thêm. */
    private final AtomicInteger attaching = new AtomicInteger();

    private SideCamera(Context c) {
        context = c.getApplicationContext();
        windows = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        HandlerThread t = new HandlerThread("camera-ben");
        t.start();
        cam = new Handler(t.getLooper());
    }

    static SideCamera get(Context c) {
        if (one == null) one = new SideCamera(c);
        return one;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("camera-ben", Context.MODE_PRIVATE); }

    /** Hình camera bên xoay thành ảnh đứng, đầu xe ở trên; hình sau luôn nằm ngang. */
    private static boolean tall(Context c) { return prefs(c).getBoolean("doc", false); }

    boolean on() { return view != null; }

    /** Mọi lần gọi dịch vụ camera đi chung một luồng để không chồng nhau. */
    void post(Runnable r) { cam.post(r); }

    /** Cả bốn ô nằm trong một khung nên đổi bên chỉ dời hình và cửa sổ, không nối lại dịch vụ camera. */
    void show(final boolean left, final Result out) {
        if (inside) hide();
        current = out;
        if (view != null) {
            place(left);
            if (picture) out.done(true, "");
            return;
        }
        if (attaching.get() > 0) {
            out.done(false, "lần nối camera trước chưa xong");
            return;
        }
        final FrameLayout f = new FrameLayout(context);
        String[] names = {"", "Camera sau"};
        for (int i = 0; i < textures.length; i++) {
            FrameLayout tile = new FrameLayout(context);
            textures[i] = new TextureView(context);
            tile.addView(textures[i], new FrameLayout.LayoutParams(CELL_W, CELL_H, Gravity.CENTER));
            TextView n = label(names[i]);
            if (i == 0) name = n;
            tile.addView(n, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT));
            // Hình lớn hơn ô, và khi xoay dọc thì nằm ngoài khung của nó; mép ô vẫn cắt gọn.
            tile.setClipChildren(false);
            tile.setBackground(Ui.shape(context, 0xFF000000, Ui.CARD_RADIUS));
            tile.setClipToOutline(true);
            tile.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs(context).edit().putBoolean("doc", !tall(context)).apply();
                    place(side);
                }
            });
            f.addView(tile);
        }
        TextView close = Ui.text(context, "✕", 30, 0xFFFFFFFF, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(Ui.shape(context, 0x99000000, Ui.RADIUS));
        close.setContentDescription(Lang.t("Đóng"));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hide(); }
        });
        ((FrameLayout) textures[0].getParent()).addView(close, new FrameLayout.LayoutParams(Ui.dp(context, 72), Ui.dp(context, 72), Gravity.TOP | Gravity.RIGHT));
        begin(f, textures.clone());
        f.setBackground(null);
        try {
            windows.addView(f, params(area()));
        } catch (RuntimeException e) {
            view = null;
            showing = false;
            out.done(false, "không hiện được cửa sổ: " + e);
            return;
        }
        place(left);
    }

    /** Bên đang hiện, true là trái. */
    private boolean side;

    private TextView label(String s) {
        TextView n = Ui.text(context, s, 22, 0xFFFFFFFF, true);
        n.setPadding(Ui.dp(context, 16), Ui.dp(context, 8), 0, 0);
        n.setShadowLayer(4, 0, 0, 0xFF000000);
        return n;
    }

    /** Hình nằm trong một thẻ của Trang chủ, không phải cửa sổ nổi. */
    private boolean inside;

    boolean inside() { return inside; }

    /** Hiện cả bốn ô trong host; chạm một ô để phóng to, chạm lần nữa để về bốn ô. */
    void embed(ViewGroup host, Result out) {
        if (view != null || attaching.get() > 0) {
            out.done(false, "camera đang dùng ở chỗ khác");
            return;
        }
        current = out;
        final TextureView t = new TextureView(context);
        FrameLayout f = new FrameLayout(context);
        // Khung camera là 1920x800, giữ đúng tỉ lệ để hình không méo.
        int w = Math.min(host.getWidth() - host.getPaddingLeft() - host.getPaddingRight(),
            (host.getHeight() - host.getPaddingTop() - host.getPaddingBottom()) * WIDTH / HEIGHT);
        f.addView(t, new FrameLayout.LayoutParams(w, w * HEIGHT / WIDTH, Gravity.CENTER));
        final FrameLayout names = new FrameLayout(context);
        for (int i = 0; i < 4; i++) {
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2);
            p.leftMargin = i % 2 * w / 2;
            p.topMargin = i / 2 * w * HEIGHT / WIDTH / 2;
            names.addView(label(CELLS[i]), p);
        }
        f.addView(names, new FrameLayout.LayoutParams(w, w * HEIGHT / WIDTH, Gravity.CENTER));
        t.setOnTouchListener(new View.OnTouchListener() {
            private boolean big;

            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
                big = !big;
                Matrix m = new Matrix();
                if (big) {
                    m.setScale(2, 2);
                    m.postTranslate(e.getX() < v.getWidth() / 2f ? 0 : -v.getWidth(), e.getY() < v.getHeight() / 2f ? 0 : -v.getHeight());
                }
                names.setVisibility(big ? View.GONE : View.VISIBLE);
                t.setTransform(m);
                t.invalidate();
                return true;
            }
        });
        inside = true;
        begin(f, t);
        host.addView(f, new FrameLayout.LayoutParams(-1, -1));
    }

    /** ts[0] là hình chính; hình thêm vào hỏng thì chỉ mất hình đó. */
    private void begin(final FrameLayout f, TextureView... ts) {
        if (!inside) f.setBackgroundColor(0xFF000000);
        picture = false;
        for (int i = 0; i < ts.length; i++) feed(f, ts[i], i == 0);
        view = f;
        showing = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (view != f) return;
                if (!picture) {
                    hide();
                    current.done(false, "không có hình sau 7 giây");
                } else if (android.os.SystemClock.elapsedRealtime() - lastFrame > WAIT_MS) {
                    // Hình đứng yên mà trông như thật thì nguy hiểm hơn là không có hình. Chờ đủ lâu để camera tự nối lại.
                    hide();
                    current.done(false, "mất hình từ camera");
                } else {
                    ui.postDelayed(this, 1000);
                }
            }
        }, WAIT_MS);
    }

    private void feed(final FrameLayout f, final TextureView t, final boolean main) {
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int a, int b) {
                if (view != f) return;
                s.setDefaultBufferSize(WIDTH, HEIGHT);
                final Surface mine = new Surface(s);
                surfaces.add(mine);
                attaching.incrementAndGet();
                cam.post(new Runnable() {
                    @Override public void run() {
                        String told = null;
                        // Bỏ qua khi đã đóng trong lúc chờ tới lượt, hoặc khi camera chỉ gửi được vào một khung mà đây là hình thêm.
                        if (view == f && (main || CameraLink.shared())) told = CameraLink.attach(context, mine, false);
                        attaching.decrementAndGet();
                        final String error = told;
                        if (error == null || !main) return;
                        ui.post(new Runnable() {
                            @Override public void run() {
                                if (view != f) return;
                                hide();
                                current.done(false, error);
                            }
                        });
                    }
                });
            }

            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) {
                if (!main) return;
                lastFrame = android.os.SystemClock.elapsedRealtime();
                if (picture || view != f) return;
                picture = true;
                current.done(true, "");
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int a, int b) { s.setDefaultBufferSize(WIDTH, HEIGHT); }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
        });
    }

    /** MainActivity báo chỗ của bốn thẻ Trang chủ trên màn hình; camera nằm trong chỗ đó, kể cả khi đang mở app khác. */
    static void home(Context c, View grid) {
        int[] at = new int[2];
        grid.getLocationOnScreen(at);
        int wide = c.getResources().getDisplayMetrics().widthPixels, w = grid.getWidth(), h = grid.getHeight();
        // Đang ở trang khác, hoặc app nằm trong cửa sổ nhỏ: số đo không dùng được.
        if (at[0] < 0 || at[0] + w > wide || w < 1200 || h < 500) return;
        String now = at[0] + " " + at[1] + " " + w + " " + h;
        if (!now.equals(prefs(c).getString("cho", ""))) prefs(c).edit().putString("cho", now).apply();
    }

    /** Trái, trên, rộng, cao. */
    private int[] area() {
        // Mặc định cho đầu xe 1920x1080, khi Trang chủ chưa mở lần nào.
        String[] s = prefs(context).getString("cho", "184 90 1712 860").split(" ");
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) out[i] = Integer.parseInt(s[i]);
        return out;
    }

    private WindowManager.LayoutParams params(int[] a) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(a[2], a[3], OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = a[0];
        p.y = a[1];
        return p;
    }

    /**
     * Ô của hình bên, sau trong khung w x h: trái, trên, rộng, cao. Rẽ phải thì đối xứng lại.
     * Ngang: hai thẻ Trang chủ ở phía đang rẽ, hình bên trên hình sau, nửa màn hình kia vẫn thấy. Dọc: hình bên là dải đứng sát mép, hình sau ở dưới, cạnh nó.
     */
    static int[][] cells(int w, int h, int gap, boolean left, boolean tall) {
        int row = (h - gap) / 2, low = h - row, half = (w - gap) / 2, strip = h * CELL_H / CELL_W;
        int[][] out = tall ? new int[][]{{0, 0, strip, h}, {strip + gap, low, Math.min(row * CELL_W / CELL_H, w - strip - gap), row}}
            : new int[][]{{0, 0, half, row}, {0, low, half, row}};
        if (!left) for (int[] c : out) c[0] = w - c[0] - c[2];
        return out;
    }

    /** Mỗi hình phóng gấp đôi rồi dời để chỉ còn ô cần xem. */
    private void place(boolean left) {
        side = left;
        boolean tall = tall(context);
        int[] a = area();
        // Mỗi thẻ Trang chủ có lề 6: khung lùi vào 6, giữa hai thẻ là 12.
        int edge = Ui.dp(context, 6);
        int[][] cells = cells(a[2] - 2 * edge, a[3] - 2 * edge, 2 * edge, left, tall);
        // Cửa sổ chỉ rộng vừa hai hình, để phần còn lại của app bên dưới vẫn chạm được.
        int from = Math.min(cells[0][0], cells[1][0]), to = Math.max(cells[0][0] + cells[0][2], cells[1][0] + cells[1][2]);
        for (int i = 0; i < textures.length; i++) {
            int cell = i == 1 ? REAR : left ? LEFT : RIGHT;
            boolean turned = i == 0 && tall;
            Matrix m = new Matrix();
            m.setScale(2, 2);
            m.postTranslate(cell % 2 == 0 ? 0 : -CELL_W, cell < 2 ? 0 : -CELL_H);
            // Khung gốc bị soi gương: lật lại rồi xoay thì đầu xe ở trên và thân xe nằm phía trong, như nhìn từ trên xuống.
            if (turned) m.postScale(-1, 1, CELL_W / 2f, 0);
            textures[i].setTransform(m);
            textures[i].invalidate();
            // Xoay và phóng cả khung chứ không đổi cỡ: đổi cỡ là phải tạo lại khung đang nhận hình.
            int[] c = cells[i];
            float scale = turned ? Math.max((float) c[2] / CELL_H, (float) c[3] / CELL_W) : Math.max((float) c[2] / CELL_W, (float) c[3] / CELL_H);
            textures[i].setScaleX(scale);
            textures[i].setScaleY(scale);
            textures[i].setRotation(!turned ? 0 : left ? -90 : 90);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(c[2], c[3]);
            p.leftMargin = c[0] - from;
            p.topMargin = c[1];
            ((View) textures[i].getParent()).setLayoutParams(p);
        }
        name.setText(Lang.t(left ? "Camera trái" : "Camera phải"));
        try {
            windows.updateViewLayout(view, params(new int[]{a[0] + edge + from, a[1] + edge, to - from, a[3] - 2 * edge}));
        } catch (RuntimeException e) {
            hide();
        }
    }

    void hide() {
        if (view == null) return;
        View v = view;
        view = null;
        showing = false;
        java.util.Arrays.fill(textures, null);
        try {
            if (inside) ((ViewGroup) v.getParent()).removeView(v);
            else windows.removeView(v);
            inside = false;
        } catch (RuntimeException e) {
            android.util.Log.w("HueEx2", "Không gỡ được cửa sổ camera", e);
        }
        final List<Surface> old = new ArrayList<Surface>(surfaces);
        surfaces.clear();
        for (Surface s : old) CameraLink.stop(s);
        // Nhả sau khi lần nối đang chạy (nếu có) xong, cùng luồng camera.
        cam.post(new Runnable() {
            @Override public void run() {
                for (Surface s : old) {
                    CameraLink.stop(s);
                    s.release();
                }
            }
        });
        // Trả khung "dvr" lại cho bộ ghi hình nếu đang ghi.
        Recorder.get(context).attachAgain();
    }

    private static IBinder service() throws Exception {
        return (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, SERVICE);
    }

    /** false nếu dịch vụ không còn đó. */
    static boolean watch(IBinder.DeathRecipient r) {
        try {
            IBinder b = service();
            if (b == null) return false;
            b.linkToDeath(r, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Tiến trình này gọi thẳng dịch vụ camera được không. */
    static boolean visible() {
        try {
            return service() != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** null nếu dịch vụ nhận khung hình. */
    static String attach(Surface s) {
        try {
            IBinder service = service();
            if (service == null) return "đầu xe không cho app dùng camera trực tiếp";
            IBinder producer = producer(s);
            if (producer == null) return "không tạo được khung nhận hình";
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(SERVICE);
                data.writeStrongBinder(producer);
                text(data, "dvr");
                text(data, "avm");
                return service.transact(2, data, reply, 0) ? null : "dịch vụ camera từ chối";
            } finally {
                data.recycle();
                reply.recycle();
            }
        } catch (Exception e) {
            return String.valueOf(e);
        }
    }

    /**
     * Đầu nhận khung hình nằm trong gói dữ liệu của Surface. Android 9 đặt trước nó tên, một cờ và một mã nhận dạng,
     * nhưng hãng có thể đổi thứ tự, nên thử vị trí 12 trước rồi dò lần lượt (theo EvsBinderClient của Jelly, MIT).
     */
    private static IBinder producer(Surface s) {
        Parcel p = Parcel.obtain();
        try {
            s.writeToParcel(p, 0);
            IBinder b = binderAt(p, 12);
            for (int i = 0; b == null && i < p.dataSize(); i += 4) b = binderAt(p, i);
            return b;
        } finally {
            p.recycle();
        }
    }

    private static IBinder binderAt(Parcel p, int offset) {
        try {
            p.setDataPosition(offset);
            return p.readStrongBinder();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void text(Parcel p, String s) {
        for (int w : words(s)) p.writeInt(w);
    }

    /** Chuỗi kiểu C có số 0 ở cuối, xếp thành từng 4 byte. */
    static int[] words(String s) {
        int[] out = new int[(s.length() + 4) / 4];
        for (int i = 0; i < s.length(); i++) out[i / 4] |= (s.charAt(i) & 0xFF) << (i % 4 * 8);
        return out;
    }
}
