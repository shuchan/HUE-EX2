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
    static final String[] CELLS = {"trên trái", "trên phải", "dưới trái", "dưới phải"};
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
    private TextureView texture;
    private TextView name;
    private Surface surface;
    private boolean picture;
    private Result current;
    /** Lần nối trước chưa trả lời: không nối chồng thêm. */
    private volatile boolean attaching;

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

    static int cell(Context c, boolean left) { return prefs(c).getInt(left ? "trai" : "phai", left ? 0 : 1) & 3; }

    static void nextCell(Context c, boolean left) {
        prefs(c).edit().putInt(left ? "trai" : "phai", (cell(c, left) + 1) & 3).apply();
    }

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
        if (attaching) {
            out.done(false, "lần nối camera trước chưa xong");
            return;
        }
        final TextureView t = new TextureView(context);
        final FrameLayout f = new FrameLayout(context);
        f.addView(t, new FrameLayout.LayoutParams(Ui.dp(context, 960), Ui.dp(context, 400)));
        name = Ui.text(context, "", 22, 0xFFFFFFFF, true);
        name.setPadding(Ui.dp(context, 16), Ui.dp(context, 8), 0, 0);
        f.addView(name, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hide(); }
        });
        begin(f, t);
        try {
            windows.addView(f, params(left));
        } catch (RuntimeException e) {
            view = null;
            showing = false;
            out.done(false, "không hiện được cửa sổ: " + e);
            return;
        }
        place(left);
    }

    /** Hình nằm trong một thẻ của Trang chủ, không phải cửa sổ nổi. */
    private boolean inside;

    boolean inside() { return inside; }

    /** Hiện cả bốn ô trong host; chạm một ô để phóng to, chạm lần nữa để về bốn ô. */
    void embed(ViewGroup host, Result out) {
        if (view != null || attaching) {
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
                t.setTransform(m);
                t.invalidate();
                return true;
            }
        });
        inside = true;
        begin(f, t);
        host.addView(f, new FrameLayout.LayoutParams(-1, -1));
    }

    private void begin(final FrameLayout f, TextureView t) {
        if (!inside) f.setBackgroundColor(0xFF000000);
        picture = false;
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int a, int b) {
                if (view != f) return;
                s.setDefaultBufferSize(WIDTH, HEIGHT);
                final Surface mine = new Surface(s);
                surface = mine;
                attaching = true;
                cam.post(new Runnable() {
                    @Override public void run() {
                        // Đã đóng trong lúc chờ tới lượt.
                        if (view != f) {
                            attaching = false;
                            return;
                        }
                        final String error = CameraLink.attach(context, mine, false);
                        attaching = false;
                        if (error == null) return;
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
                lastFrame = android.os.SystemClock.elapsedRealtime();
                if (picture || view != f) return;
                picture = true;
                current.done(true, "");
            }

            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int a, int b) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
        });
        texture = t;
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

    private WindowManager.LayoutParams params(boolean left) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(Ui.dp(context, 960), Ui.dp(context, 400), OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | (left ? Gravity.START : Gravity.END);
        return p;
    }

    /** Phóng gấp đôi rồi dời để chỉ còn ô cần xem trong khung. */
    private void place(boolean left) {
        int cell = cell(context, left);
        int w = Ui.dp(context, 960);
        int h = Ui.dp(context, 400);
        Matrix m = new Matrix();
        m.setScale(2, 2);
        m.postTranslate(cell % 2 == 0 ? 0 : -w, cell < 2 ? 0 : -h);
        texture.setTransform(m);
        name.setText(left ? "Camera trái" : "Camera phải");
        try {
            windows.updateViewLayout(view, params(left));
        } catch (RuntimeException e) {
            hide();
        }
    }

    void hide() {
        if (view == null) return;
        View v = view;
        view = null;
        showing = false;
        texture = null;
        try {
            if (inside) ((ViewGroup) v.getParent()).removeView(v);
            else windows.removeView(v);
            inside = false;
        } catch (RuntimeException e) {
            android.util.Log.w("HueEx2", "Không gỡ được cửa sổ camera", e);
        }
        final Surface s = surface;
        surface = null;
        if (s != null) CameraLink.stop(s);
        // Nhả sau khi lần nối đang chạy (nếu có) xong, cùng luồng camera.
        if (s != null) cam.post(new Runnable() {
            @Override public void run() {
                CameraLink.stop(s);
                s.release();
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
