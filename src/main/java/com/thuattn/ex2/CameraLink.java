package com.thuattn.ex2;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Nối khung nhận hình với camera. Khi đầu xe bật SELinux, app không được gọi dịch vụ camera và camera cũng không được
 * gửi hình về app, nên một tiến trình phụ chạy qua ADB của xe (hàm main) nhận hình rồi vẽ lại vào các khung của app.
 *
 * Bộ xử lý camera của xe (evsengine, dùng chung với camera lùi) có lúc sập ngay khi bị đổi khung nhận hình
 * (tombstone 21:02 và 22:34 ngày 29/12/2026). Vì vậy tiến trình phụ giữ MỘT khung duy nhất với camera và tự chia hình
 * cho ô xem và bộ ghi; mở, đóng ô xem không đụng tới camera. Vào số R thì thoát hẳn.
 */
public final class CameraLink {
    static final String FRAME = "khung";
    private static final int ASK = 1, TELL = 2;
    private static final int WIDTH = 1920, HEIGHT = 800;
    /** Hết khung cần hình thì còn giữ camera IDLE_MS, để lần xi nhan sau không phải nối lại. */
    private static final long START_MS = 6000, IDLE_MS = 180000;

    /** Một khung của app đang cần hình. */
    private static final class Target {
        final int id;
        final Surface surface;
        final boolean turned;

        Target(int id, Surface s, boolean turned) {
            this.id = id;
            surface = s;
            this.turned = turned;
        }
    }

    /** Khóa bằng chính nó, cùng với ids, version và idleFrom. */
    private static final List<Target> targets = new ArrayList<Target>();
    private static int ids, version;
    private static long idleFrom;
    private static volatile Link now;

    private CameraLink() { }

    /** Tiến trình phụ hỏi đều đặn: còn cần hình không, và vẽ vào những khung nào. */
    private static final class Link extends Binder {
        final CountDownLatch told = new CountDownLatch(1);
        volatile String error = "";
        volatile boolean open = true;
        private volatile long asked, frameAge;

        boolean healthy() {
            return open && told.getCount() == 0 && error.length() == 0
                && SystemClock.elapsedRealtime() - asked < 1500 && frameAge < 3000;
        }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code != ASK && code != TELL) return super.onTransact(code, in, out, flags);
            if (Binder.getCallingUid() != 0) throw new SecurityException("chỉ dành cho tiến trình camera");
            asked = SystemClock.elapsedRealtime();
            if (code == TELL) {
                error = in.readString();
                told.countDown();
                return true;
            }
            int known = in.readInt();
            frameAge = in.readLong();
            synchronized (targets) {
                if (targets.isEmpty() && asked - idleFrom > IDLE_MS) open = false;
                out.writeInt(open ? 1 : 0);
                out.writeInt(version);
                if (version == known) return true;
                out.writeInt(targets.size());
                for (Target t : targets) {
                    out.writeInt(t.id);
                    out.writeInt(t.turned ? 1 : 0);
                    t.surface.writeToParcel(out, 0);
                }
            }
            return true;
        }
    }

    /** null nếu camera nhận khung hình. turned: hình lộn ngược như khi camera gửi thẳng vào bộ ghi. Gọi trên luồng camera. */
    static String attach(Context c, Surface s, boolean turned) {
        if (BackgroundService.reversing) return "đang lùi, dùng camera lùi của xe";
        add(s, turned);
        Link old = now;
        if (old != null && old.healthy()) return null;
        if (old != null) old.open = false;
        String apk = c.getPackageCodePath();
        Link mine = new Link();
        now = mine;
        try {
            if (!apk.matches("/data/app/[A-Za-z0-9._=/-]+[.]apk")) throw new IOException("không rõ chỗ cài app");
            // setsid và chờ một chút: ADB tắt mọi lệnh cùng phiên ngay khi kết nối đóng.
            RootShell.run(RootShell.PORT, "(CLASSPATH=" + apk + " setsid app_process /system/bin --nice-name=hue-camera "
                + CameraLink.class.getName() + " </dev/null >/dev/null 2>&1 &); sleep 0.3");
            if (!mine.told.await(START_MS, TimeUnit.MILLISECONDS)) mine.error = "phần hỗ trợ camera không trả lời, cần ADB root của xe";
        } catch (IOException e) {
            Log.w("HueEx2", "Không gọi được ADB của xe", e);
            mine.error = "cần bật ADB của xe (cổng 5555)";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            mine.error = "bị ngắt";
        }
        if (mine.error.length() == 0) return null;
        mine.open = false;
        stop(s);
        // Xe không bật ADB nhưng cho app gọi thẳng dịch vụ camera.
        return !BackgroundService.reversing && SideCamera.visible() ? SideCamera.attach(s) : mine.error;
    }

    /** Đang qua tiến trình phụ, nên chia được hình cho nhiều khung. */
    static boolean shared() {
        Link l = now;
        return l != null && l.healthy();
    }

    private static void add(Surface s, boolean turned) {
        synchronized (targets) {
            for (Target t : targets) if (t.surface == s) return;
            targets.add(new Target(++ids, s, turned));
            version++;
        }
    }

    /** Thôi vẽ vào khung này. Camera vẫn nối, xem IDLE_MS. */
    static void stop(Surface s) {
        synchronized (targets) {
            for (int i = targets.size() - 1; i >= 0; i--) {
                if (targets.get(i).surface != s) continue;
                targets.remove(i);
                version++;
                if (targets.isEmpty()) idleFrom = SystemClock.elapsedRealtime();
            }
        }
    }

    /** Vào số R: trả hẳn camera cho xe. */
    static void close() {
        Link l = now;
        now = null;
        if (l != null) {
            l.open = false;
            // Đang chờ tiến trình phụ thì thôi chờ ngay.
            if (l.told.getCount() > 0) {
                l.error = "đang lùi, dùng camera lùi của xe";
                l.told.countDown();
            }
        }
        synchronized (targets) {
            targets.clear();
            version++;
            idleFrom = SystemClock.elapsedRealtime();
        }
    }

    /** Trao đầu liên lạc cho tiến trình phụ. Chỉ gọi khi đã kiểm tra người hỏi là root. */
    static Bundle give() {
        Link l = now;
        if (l == null || !l.open) return null;
        Bundle b = new Bundle();
        b.putBinder("chu", l);
        return b;
    }

    // ---- Từ đây chạy trong tiến trình phụ (root) ----

    /** Lần cuối vòng lặp còn chạy. */
    private static volatile long beat;

    public static void main(String[] args) {
        IBinder owner = null;
        try {
            Bundle b = ask();
            if (b == null) return;
            owner = b.getBinder("chu");
            relay(owner);
        } catch (Throwable t) {
            Log.w("HueEx2", "Phần hỗ trợ camera dừng", t);
            if (owner != null) tell(owner, "phần hỗ trợ camera lỗi: " + t);
        } finally {
            // Luồng nhận khung vẫn chạy, phải thoát hẳn.
            System.exit(0);
        }
    }

    /** Hỏi StateProvider qua dịch vụ hệ thống, vì tiến trình này không phải app nên không có ContentResolver. */
    private static Bundle ask() throws Exception {
        String name = "com.thuattn.ex2.state";
        Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        Class<?> type = Class.forName("android.app.IActivityManager");
        IBinder token = new Binder();
        Object holder = type.getMethod("getContentProviderExternal", String.class, int.class, IBinder.class).invoke(am, name, 0, token);
        if (holder == null) return null;
        try {
            Object provider = holder.getClass().getField("provider").get(holder);
            return (Bundle) Class.forName("android.content.IContentProvider")
                .getMethod("call", String.class, String.class, String.class, Bundle.class).invoke(provider, "root", FRAME, null, null);
        } finally {
            type.getMethod("removeContentProviderExternal", String.class, IBinder.class).invoke(am, name, token);
        }
    }

    private static void tell(IBinder owner, String s) {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeString(s);
            owner.transact(TELL, in, out, 0);
        } catch (RemoteException e) {
            // App đã dừng: vòng lặp tự thấy ở lần hỏi sau.
            Log.w("HueEx2", "App không còn chạy", e);
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    /** Một khung của app nhìn từ tiến trình phụ. */
    private static final class Out {
        Surface surface;
        EGLSurface window;
        boolean turned;
    }

    private static final class Relay {
        final EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        final EGLConfig[] configs = new EGLConfig[1];
        final EGLContext context;
        /** Để vẫn nhận được hình khi không có khung nào cần. */
        final EGLSurface idle;
        final Map<Integer, Out> outs = new HashMap<Integer, Out>();
        int known = -1;

        Relay() {
            int[] v = new int[2];
            check(EGL14.eglInitialize(display, v, 0, v, 1), "eglInitialize");
            // 0x3142 = EGL_RECORDABLE_ANDROID, cần cho khung của bộ ghi hình.
            check(EGL14.eglChooseConfig(display, new int[]{EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142, 1, EGL14.EGL_NONE}, 0, configs, 0, 1, v, 0) && v[0] > 0, "eglChooseConfig");
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            idle = EGL14.eglCreatePbufferSurface(display, configs[0], new int[]{EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            current(idle);
        }

        void current(EGLSurface s) { check(EGL14.eglMakeCurrent(display, s, s, context), "eglMakeCurrent"); }

        /** Hỏi app; false khi app không cần camera nữa hoặc đã dừng. */
        boolean sync(IBinder owner, long frameAge) {
            Parcel in = Parcel.obtain();
            Parcel out = Parcel.obtain();
            try {
                in.writeInt(known);
                in.writeLong(frameAge);
                if (!owner.transact(ASK, in, out, 0) || out.readInt() != 1) return false;
                int version = out.readInt();
                if (version == known) return true;
                known = version;
                Set<Integer> keep = new HashSet<Integer>();
                for (int n = out.readInt(); n > 0; n--) {
                    int id = out.readInt();
                    boolean turned = out.readInt() == 1;
                    Surface s = Surface.CREATOR.createFromParcel(out);
                    keep.add(id);
                    if (outs.containsKey(id)) s.release();
                    else open(id, s, turned);
                }
                for (Integer id : new ArrayList<Integer>(outs.keySet())) if (!keep.contains(id)) drop(id);
                return true;
            } catch (RemoteException e) {
                return false;
            } finally {
                in.recycle();
                out.recycle();
            }
        }

        private void open(int id, Surface s, boolean turned) {
            Out o = new Out();
            o.surface = s;
            o.turned = turned;
            try {
                o.window = EGL14.eglCreateWindowSurface(display, configs[0], s, new int[]{EGL14.EGL_NONE}, 0);
                current(o.window);
                // Khung của app chậm thì bỏ hình chứ không đợi: đợi ở đây là camera của xe cũng phải đợi.
                EGL14.eglSwapInterval(display, 0);
                outs.put(id, o);
            } catch (RuntimeException e) {
                // Khung vừa bị đóng ở phía app.
                Log.w("HueEx2", "Không vẽ được vào khung " + id, e);
                current(idle);
                s.release();
            }
        }

        void drop(int id) {
            Out o = outs.remove(id);
            current(idle);
            EGL14.eglDestroySurface(display, o.window);
            o.surface.release();
        }
    }

    private static void relay(IBinder owner) throws InterruptedException {
        Relay r = new Relay();
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0]);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int program = program();
        GLES20.glUseProgram(program);
        FloatBuffer corners = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        // Mỗi góc: vị trí x, y rồi vị trí trong ảnh.
        corners.put(new float[]{-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1});
        for (int i = 0; i < 2; i++) {
            int at = GLES20.glGetAttribLocation(program, i == 0 ? "p" : "t");
            corners.position(i * 2);
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 16, corners);
            GLES20.glEnableVertexAttribArray(at);
        }
        int matrix = GLES20.glGetUniformLocation(program, "m");
        int turn = GLES20.glGetUniformLocation(program, "d");

        SurfaceTexture camera = new SurfaceTexture(tex[0]);
        camera.setDefaultBufferSize(WIDTH, HEIGHT);
        final Semaphore frames = new Semaphore(0);
        HandlerThread t = new HandlerThread("khung");
        t.start();
        camera.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
            @Override public void onFrameAvailable(SurfaceTexture s) { frames.release(); }
        }, new Handler(t.getLooper()));
        Surface mine = new Surface(camera);
        AtomicBoolean died = new AtomicBoolean();
        String error = SideCamera.attach(mine);
        tell(owner, error == null ? "" : error);
        if (error != null) return;
        watch(died);
        guard();
        float[] m = new float[16];
        long asked = 0, frame = SystemClock.elapsedRealtime(), diedAt = 0;
        while (true) {
            long at = SystemClock.elapsedRealtime();
            beat = at;
            if (frames.tryAcquire(100, TimeUnit.MILLISECONDS)) {
                frames.drainPermits();
                camera.updateTexImage();
                frame = at;
                camera.getTransformMatrix(m);
                for (Integer id : new ArrayList<Integer>(r.outs.keySet())) {
                    Out o = r.outs.get(id);
                    boolean ok = EGL14.eglMakeCurrent(r.display, o.window, o.window, r.context);
                    if (ok) {
                        GLES20.glViewport(0, 0, WIDTH, HEIGHT);
                        GLES20.glUniformMatrix4fv(matrix, 1, false, m, 0);
                        GLES20.glUniform1f(turn, o.turned ? -1 : 1);
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                        EGLExt.eglPresentationTimeANDROID(r.display, o.window, System.nanoTime());
                        ok = EGL14.eglSwapBuffers(r.display, o.window);
                    }
                    // App vừa đóng khung này: các khung khác vẫn chạy.
                    if (!ok) r.drop(id);
                }
            }
            if (at - asked >= 100) {
                asked = at;
                if (!r.sync(owner, at - frame)) return;
            }
            if (!died.get()) continue;
            // Bộ xử lý camera sập thì xe tự mở lại nó: chờ nó đứng vững 3 giây rồi mới nối, không nối dồn dập.
            if (diedAt == 0) diedAt = at;
            if (at - diedAt < 3000) continue;
            diedAt = 0;
            if (!SideCamera.visible()) continue;
            died.set(false);
            SideCamera.attach(mine);
            watch(died);
        }
    }

    private static void watch(final AtomicBoolean died) {
        if (!SideCamera.watch(new IBinder.DeathRecipient() {
            @Override public void binderDied() { died.set(true); }
        })) died.set(true);
    }

    /** Vòng lặp kẹt thì thoát ngay: camera của xe đang chờ khung trống từ đây, kể cả lúc nó phải vẽ camera lùi. */
    private static void guard() {
        beat = SystemClock.elapsedRealtime();
        Thread t = new Thread("canh") {
            @Override public void run() {
                while (SystemClock.elapsedRealtime() - beat < 2500) SystemClock.sleep(500);
                Runtime.getRuntime().halt(1);
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private static int program() {
        int program = GLES20.glCreateProgram();
        String[] code = {"attribute vec4 p; attribute vec4 t; uniform mat4 m; uniform float d; varying vec2 c; void main() { gl_Position = vec4(p.xy * d, 0.0, 1.0); c = (m * t).xy; }",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; uniform samplerExternalOES s; varying vec2 c; void main() { gl_FragColor = texture2D(s, c); }"};
        for (int i = 0; i < 2; i++) {
            int shader = GLES20.glCreateShader(i == 0 ? GLES20.GL_VERTEX_SHADER : GLES20.GL_FRAGMENT_SHADER);
            GLES20.glShaderSource(shader, code[i]);
            GLES20.glCompileShader(shader);
            GLES20.glAttachShader(program, shader);
        }
        GLES20.glLinkProgram(program);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0);
        check(ok[0] != 0, "glLinkProgram " + GLES20.glGetProgramInfoLog(program));
        return program;
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new IllegalStateException(what + " lỗi 0x" + Integer.toHexString(EGL14.eglGetError()));
    }
}
