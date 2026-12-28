package com.thuattn.ex2;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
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

        Task(int id, String pkg, int mode) {
            this.id = id;
            this.pkg = pkg;
            this.mode = mode;
        }
    }

    private Tasks() { }

    /** Cửa sổ trên cùng đứng đầu. */
    @SuppressWarnings("deprecation")
    static List<Task> list(Context c) {
        List<Task> out = new ArrayList<Task>();
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningTaskInfo t : am.getRunningTasks(30)) {
            if (t.baseActivity != null) out.add(new Task(t.id, t.baseActivity.getPackageName(), mode(t)));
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
