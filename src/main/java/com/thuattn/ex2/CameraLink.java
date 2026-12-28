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
import android.util.Log;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Nối khung nhận hình với camera. Khi đầu xe bật SELinux, app không được gọi dịch vụ camera và camera cũng không được
 * gửi hình về app, nên một tiến trình phụ chạy qua ADB của xe (hàm main) nhận hình rồi vẽ lại vào khung của app.
 * Tiến trình này chỉ làm đúng việc đó và tự thoát khi app đóng khung hoặc app dừng. SELinux vẫn bật.
 */
public final class CameraLink {
    static final String FRAME = "khung";
    private static final int ASK = 1, TELL = 2;
    private static final int WIDTH = 1920, HEIGHT = 800;
    private static final long START_MS = 6000;

    private static volatile Link now;

    private CameraLink() { }

    /** Một khung đang cần hình; tiến trình phụ hỏi lại đều đặn xem còn cần không. */
    private static final class Link extends Binder {
        final Surface surface;
        final boolean turned;
        final CountDownLatch told = new CountDownLatch(1);
        volatile String error = "";
        volatile boolean open = true;

        Link(Surface s, boolean turned) {
            surface = s;
            this.turned = turned;
        }

        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code != ASK && code != TELL) return super.onTransact(code, in, out, flags);
            if (Binder.getCallingUid() != 0) throw new SecurityException("chỉ dành cho tiến trình camera");
            if (code == TELL) {
                error = in.readString();
                told.countDown();
            }
            out.writeInt(open ? 1 : 0);
            return true;
        }
    }

    /** null nếu camera nhận khung hình. turned: hình lộn ngược như khi camera gửi thẳng vào bộ ghi. Gọi trên luồng camera. */
    static String attach(Context c, Surface s, boolean turned) {
        stop();
        if (SideCamera.visible()) return SideCamera.attach(s);
        String apk = c.getPackageCodePath();
        if (!apk.matches("/data/app/[A-Za-z0-9._=/-]+[.]apk")) return "không rõ chỗ cài app";
        Link mine = new Link(s, turned);
        now = mine;
        try {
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
        return mine.error;
    }

    private static void stop() {
        Link l = now;
        now = null;
        if (l != null) l.open = false;
    }

    static void stop(Surface s) {
        Link l = now;
        if (l != null && l.surface == s) stop();
    }

    /** Trao khung cho tiến trình phụ. Chỉ gọi khi đã kiểm tra người hỏi là root. */
    static Bundle give() {
        Link l = now;
        if (l == null || !l.open) return null;
        Bundle b = new Bundle();
        b.putParcelable("khung", l.surface);
        b.putBinder("chu", l);
        b.putBoolean("nguoc", l.turned);
        return b;
    }

    // ---- Từ đây chạy trong tiến trình phụ (root) ----

    public static void main(String[] args) {
        IBinder owner = null;
        try {
            Bundle b = ask();
            if (b == null) return;
            b.setClassLoader(Surface.class.getClassLoader());
            owner = b.getBinder("chu");
            relay((Surface) b.getParcelable("khung"), owner, b.getBoolean("nguoc"));
        } catch (Throwable t) {
            Log.w("HueEx2", "Phần hỗ trợ camera dừng", t);
            if (owner != null) tell(owner, TELL, "phần hỗ trợ camera lỗi: " + t);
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

    /** false khi app không cần hình nữa hoặc đã dừng. */
    private static boolean tell(IBinder owner, int code, String s) {
        Parcel in = Parcel.obtain();
        Parcel out = Parcel.obtain();
        try {
            in.writeString(s);
            return owner.transact(code, in, out, 0) && out.readInt() == 1;
        } catch (RemoteException e) {
            return false;
        } finally {
            in.recycle();
            out.recycle();
        }
    }

    private static void relay(Surface to, IBinder owner, boolean turned) throws InterruptedException {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        check(EGL14.eglInitialize(display, v, 0, v, 1), "eglInitialize");
        EGLConfig[] configs = new EGLConfig[1];
        // 0x3142 = EGL_RECORDABLE_ANDROID, cần cho khung của bộ ghi hình.
        check(EGL14.eglChooseConfig(display, new int[]{EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142, 1, EGL14.EGL_NONE}, 0, configs, 0, 1, v, 0) && v[0] > 0, "eglChooseConfig");
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface window = EGL14.eglCreateWindowSurface(display, configs[0], to, new int[]{EGL14.EGL_NONE}, 0);
        check(EGL14.eglMakeCurrent(display, window, window, context), "eglMakeCurrent");

        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0]);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int program = program();
        GLES20.glUseProgram(program);
        float d = turned ? -1 : 1;
        FloatBuffer corners = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        // Mỗi góc: vị trí x, y rồi vị trí trong ảnh.
        corners.put(new float[]{-d, -d, 0, 0, d, -d, 1, 0, -d, d, 0, 1, d, d, 1, 1});
        for (int i = 0; i < 2; i++) {
            int at = GLES20.glGetAttribLocation(program, i == 0 ? "p" : "t");
            corners.position(i * 2);
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 16, corners);
            GLES20.glEnableVertexAttribArray(at);
        }
        int matrix = GLES20.glGetUniformLocation(program, "m");

        SurfaceTexture camera = new SurfaceTexture(tex[0]);
        camera.setDefaultBufferSize(WIDTH, HEIGHT);
        final Semaphore frames = new Semaphore(0);
        HandlerThread t = new HandlerThread("khung");
        t.start();
        camera.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
            @Override public void onFrameAvailable(SurfaceTexture s) { frames.release(); }
        }, new Handler(t.getLooper()));
        Surface mine = new Surface(camera);
        String error = SideCamera.attach(mine);
        boolean wanted = tell(owner, TELL, error == null ? "" : error);
        float[] m = new float[16];
        long asked = 0;
        while (wanted && error == null) {
            if (frames.tryAcquire(200, TimeUnit.MILLISECONDS)) {
                frames.drainPermits();
                camera.updateTexImage();
                camera.getTransformMatrix(m);
                GLES20.glViewport(0, 0, WIDTH, HEIGHT);
                GLES20.glUniformMatrix4fv(matrix, 1, false, m, 0);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                EGLExt.eglPresentationTimeANDROID(display, window, System.nanoTime());
                // Khung của app đã đóng thì dừng.
                if (!EGL14.eglSwapBuffers(display, window)) break;
            }
            long at = System.nanoTime() / 1000000;
            if (at - asked >= 200) {
                asked = at;
                wanted = tell(owner, ASK, "");
            }
        }
        mine.release();
        camera.release();
    }

    private static int program() {
        int program = GLES20.glCreateProgram();
        String[] code = {"attribute vec4 p; attribute vec4 t; uniform mat4 m; varying vec2 c; void main() { gl_Position = p; c = (m * t).xy; }",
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
