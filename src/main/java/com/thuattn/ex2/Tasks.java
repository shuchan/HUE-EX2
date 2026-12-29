package com.thuattn.ex2;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

/** Các hàm quản lý cửa sổ ẩn của Android 9. Cần chữ ký platform và quyền MANAGE_ACTIVITY_STACKS. */
final class Tasks {
    static final int FULLSCREEN = 1;
    static final int FREEFORM = 5;

    static final class Task {
        final int id;
        final String pkg;
        final int mode;
        final ComponentName top;
        /** Số màn hình của app đã chạy; 0 là cửa sổ vừa tạo, app chưa vẽ gì. */
        final int running;

        Task(int id, String pkg, int mode, ComponentName top, int running) {
            this.id = id;
            this.pkg = pkg;
            this.mode = mode;
            this.top = top;
            this.running = running;
        }
    }

    private Tasks() { }

    /** Cửa sổ trên cùng đứng đầu. */
    @SuppressWarnings("deprecation")
    static List<Task> list(Context c) {
        List<Task> out = new ArrayList<Task>();
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningTaskInfo t : am.getRunningTasks(30)) {
            if (t.baseActivity != null) out.add(new Task(t.id, t.baseActivity.getPackageName(), mode(t), t.topActivity, t.numRunning));
        }
        return out;
    }

    /** true khi màn hình chính của xe đang ở trên cùng, không tính danh sách ứng dụng của cùng launcher. */
    @SuppressWarnings("deprecation")
    static boolean home(Context c) {
        List<ActivityManager.RunningTaskInfo> t = ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getRunningTasks(1);
        ComponentName home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).resolveActivity(c.getPackageManager());
        return !t.isEmpty() && home != null && home.equals(t.get(0).topActivity);
    }

    static Task find(Context c, String pkg) {
        for (Task t : list(c)) if (t.pkg.equals(pkg)) return t;
        return null;
    }

    static void front(Context c, int id) {
        ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).moveTaskToFront(id, 0);
    }

    private static int mode(Object info) {
        try {
            Object config = info.getClass().getField("configuration").get(info);
            Object window = config.getClass().getField("windowConfiguration").get(config);
            return (Integer) window.getClass().getMethod("getWindowingMode").invoke(window);
        } catch (Exception e) {
            return 0;
        }
    }

    static String setMode(int id, int mode, boolean top) {
        return call("setTaskWindowingMode", new Class<?>[]{int.class, int.class, boolean.class}, id, mode, top);
    }

    static String resize(int id, Rect r) {
        return call("resizeTask", new Class<?>[]{int.class, Rect.class, int.class}, id, r, 0);
    }

    static String remove(int id) { return call("removeTask", new Class<?>[]{int.class}, id); }

    interface Watcher {
        void created(int id);
        void front(int id);
    }

    /**
     * Nghe hệ thống báo cửa sổ vừa tạo hoặc vừa lên trên. ITaskStackListener là lớp ẩn nên nhận thẳng lời gọi binder;
     * mã lời gọi đọc từ máy, không ghi cứng.
     */
    static String watch(final Watcher w) {
        try {
            final Class<?> type = Class.forName("android.app.ITaskStackListener");
            Class<?> stub = Class.forName("android.app.ITaskStackListener$Stub");
            final int created = code(stub, "onTaskCreated");
            final int front = code(stub, "onTaskMovedToFront");
            Binder b = new Binder() {
                @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
                    if (code != created && code != front) return code <= LAST_CALL_TRANSACTION || super.onTransact(code, in, out, flags);
                    in.enforceInterface(type.getName());
                    int id = in.readInt();
                    if (code == created) w.created(id);
                    else w.front(id);
                    return true;
                }
            };
            return call("registerTaskStackListener", new Class<?>[]{type}, stub.getMethod("asInterface", IBinder.class).invoke(null, b));
        } catch (Exception e) {
            return "registerTaskStackListener: " + e;
        }
    }

    interface Guard {
        /** false: không cho mở màn hình này. */
        boolean starting(Intent i);
    }

    /**
     * Được hệ thống hỏi trước mỗi lần mở màn hình (IActivityController); null thì thôi hỏi.
     * Các câu hỏi khác (app sập, app treo, hệ thống treo) trả lời như khi không có ai nghe.
     */
    static String guard(final Guard g) {
        try {
            final Class<?> type = Class.forName("android.app.IActivityController");
            Class<?> stub = Class.forName("android.app.IActivityController$Stub");
            final int starting = code(stub, "activityStarting"), resuming = code(stub, "activityResuming"),
                crashed = code(stub, "appCrashed"), stuck = code(stub, "systemNotResponding");
            Binder b = g == null ? null : new Binder() {
                @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
                    if (code > LAST_CALL_TRANSACTION) return super.onTransact(code, in, out, flags);
                    in.enforceInterface(type.getName());
                    int answer = code == resuming || code == crashed ? 1 : code == stuck ? -1 : 0;
                    if (code == starting) answer = in.readInt() == 0 || g.starting(Intent.CREATOR.createFromParcel(in)) ? 1 : 0;
                    out.writeNoException();
                    out.writeInt(answer);
                    return true;
                }
            };
            return call("setActivityController", new Class<?>[]{type, boolean.class},
                b == null ? null : stub.getMethod("asInterface", IBinder.class).invoke(null, b), false);
        } catch (Exception e) {
            return "setActivityController: " + e;
        }
    }

    private static int code(Class<?> stub, String name) throws Exception {
        java.lang.reflect.Field f = stub.getDeclaredField("TRANSACTION_" + name);
        f.setAccessible(true);
        return f.getInt(null);
    }

    /** null nếu gọi được, ngược lại là lý do lỗi. */
    private static String call(String name, Class<?>[] types, Object... args) {
        try {
            Object am = ActivityManager.class.getMethod("getService").invoke(null);
            Class.forName("android.app.IActivityManager").getMethod(name, types).invoke(am, args);
            return null;
        } catch (InvocationTargetException e) {
            return name + ": " + e.getCause();
        } catch (Exception e) {
            return name + ": " + e;
        }
    }
}
