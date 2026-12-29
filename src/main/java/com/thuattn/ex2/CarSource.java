package com.thuattn.ex2;

import android.content.Context;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.Map;

/** Đọc và ghi dữ liệu xe qua android.car. Chỉ Commands được gọi write. */
public final class CarSource {
    private static final int DEAD_LIMIT = 3;
    private final Context context;
    interface Listener { void changed(Object value); }
    interface Keys { void changed(int id, Object value); }

    private Object car;
    private volatile Object callback;
    private Object manager;
    private Method get, valueOf, statusOf;
    private boolean typed;
    private int deadRounds;
    private volatile String status = "Chưa kết nối xe";

    public CarSource(Context context) {
        this.context = context;
    }

    static final String CONNECTED = "Đã kết nối xe";

    public String status() {
        return status;
    }

    public Map<Signals, Reading> readAll() {
        Map<Signals, Reading> out = new EnumMap<Signals, Reading>(Signals.class);
        boolean connected = connect();
        boolean any = false;
        for (Signals s : Signals.values()) {
            Reading r = connected ? read(s) : Reading.error("chưa kết nối");
            any |= r.ok;
            out.put(s, r);
        }
        if (connected) {
            deadRounds = any ? 0 : deadRounds + 1;
            status = any ? CONNECTED : "Có dịch vụ xe nhưng chưa đọc được tín hiệu nào";
            if (deadRounds >= DEAD_LIMIT) close();
        }
        return out;
    }

    /** Tín hiệu đổi chậm hoặc chỉ để dò lỗi. */
    private static final java.util.Set<Signals> SLOW = java.util.EnumSet.of(Signals.SOC_ALT, Signals.SPEED, Signals.ODO, Signals.IGNITION,
        Signals.TEMP_OUT_ALT, Signals.DRIVE_MODE_ALT, Signals.AUX_BATTERY, Signals.HVAC_TEMP, Signals.HVAC_POWER_ALT, Signals.HVAC_FAN_ALT,
        Signals.HVAC_TEMP_ALT, Signals.WIN_FL_ALT, Signals.CHARGE_STATE, Signals.PLUG_STATE, Signals.CHARGE_AMP, Signals.CHARGE_VOLT,
        Signals.CHARGE_ETA, Signals.CHARGE_FUNC, Signals.CHARGE_AC_KW, Signals.CHARGE_DC_KW, Signals.GRID_AMP, Signals.GRID_VOLT,
        Signals.CHARGE_LIMIT, Signals.HEADLIGHTS, Signals.AVM_SWITCH, Signals.AVM_SHOW, Signals.TIRE_FL, Signals.TIRE_FR, Signals.TIRE_RL, Signals.TIRE_RR);

    /** Như readAll nhưng tín hiệu chậm chỉ đọc lại một phần năm mỗi lượt: khung của xe ghi 3 dòng nhật ký cho mỗi lần đọc, đọc hết rất tốn CPU. */
    Map<Signals, Reading> readSome(Map<Signals, Reading> before, int turn) {
        if (before == null || manager == null) return readAll();
        Map<Signals, Reading> out = new EnumMap<Signals, Reading>(before);
        boolean any = false;
        for (Signals s : Signals.values()) {
            if (SLOW.contains(s) && s.ordinal() % 5 != turn % 5) continue;
            Reading r = read(s);
            any |= r.ok;
            out.put(s, r);
        }
        return any ? out : readAll();
    }

    private boolean connect() {
        if (manager != null) return true;
        try {
            Class<?> cls = Class.forName("android.car.Car");
            car = cls.getMethod("createCar", Context.class).invoke(null, context);
            manager = cls.getMethod("getCarManager", String.class).invoke(car, "property");
            if (manager == null) throw new IllegalStateException("không có dịch vụ property");
            try {
                get = manager.getClass().getMethod("getProperty", int.class, int.class);
                typed = false;
            } catch (NoSuchMethodException e) {
                get = manager.getClass().getMethod("getProperty", Class.class, int.class, int.class);
                typed = true;
            }
            deadRounds = 0;
            return true;
        } catch (ClassNotFoundException e) {
            status = "Máy này không phải đầu xe";
        } catch (Throwable t) {
            status = "Chưa kết nối xe: " + reason(t);
        }
        close();
        return false;
    }

    Reading read(Signals s) {
        if (!connect()) return Reading.error("chưa kết nối");
        try {
            // Đọc kiểu float để đầu xe tự đổi nấc thô sang độ C.
            if (s == Signals.HVAC_TEMP_C) {
                return Reading.of(manager.getClass().getMethod("getFloatProperty", int.class, int.class)
                    .invoke(manager, s.id, s.area), 0);
            }
            Object p = typed ? get.invoke(manager, typeOf(s.id), s.id, s.area)
                             : get.invoke(manager, s.id, s.area);
            if (p == null) return Reading.error("không có giá trị");
            if (valueOf == null || valueOf.getDeclaringClass() != p.getClass()) {
                valueOf = p.getClass().getMethod("getValue");
                statusOf = null;
                try {
                    statusOf = p.getClass().getMethod("getStatus");
                } catch (NoSuchMethodException ignored) {
                    // Bản android.car cũ không có status.
                }
            }
            Object v = valueOf.invoke(p);
            int st = statusOf == null ? 0 : ((Number) statusOf.invoke(p)).intValue();
            return Reading.of(v, st, s.live3);
        } catch (Throwable t) {
            return Reading.error(reason(t));
        }
    }

    /** Trả null nếu xe nhận lời gọi, ngược lại là lý do lỗi. */
    String write(int id, int area, Object value) {
        if (!connect()) return "chưa kết nối";
        try {
            Class<?> m = manager.getClass();
            if (value instanceof Boolean) {
                m.getMethod("setBooleanProperty", int.class, int.class, boolean.class).invoke(manager, id, area, value);
            } else if (value instanceof Float) {
                m.getMethod("setFloatProperty", int.class, int.class, float.class).invoke(manager, id, area, value);
            } else {
                m.getMethod("setIntProperty", int.class, int.class, int.class).invoke(manager, id, area, value);
            }
            return null;
        } catch (Throwable t) {
            return reason(t);
        }
    }

    /** Theo dõi một tín hiệu. Trả null nếu đăng ký được. */
    String listen(int id, final Listener out) {
        return listen(new int[]{id}, new Keys() {
            @Override public void changed(int from, Object value) { out.changed(value); }
        });
    }

    /** Theo dõi nhiều tín hiệu; mỗi CarSource chỉ gọi một lần. Trả null nếu xe nhận ít nhất một tín hiệu. */
    String listen(final int[] ids, final Keys out) {
        if (!connect()) return status;
        try {
            Method m = method("registerCallback", "registerListener", 3);
            Class<?> type = m.getParameterTypes()[0];
            final Object[] self = new Object[1];
            self[0] = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new InvocationHandler() {
                @Override public Object invoke(Object proxy, Method call, Object[] a) throws Throwable {
                    String n = call.getName();
                    if (n.equals("hashCode")) return System.identityHashCode(proxy);
                    if (n.equals("equals")) return proxy == a[0];
                    if (n.equals("toString")) return "ShuBin";
                    // Đã đóng thì bỏ qua tín hiệu đến muộn.
                    if (n.equals("onChangeEvent") && callback == self[0]) {
                        int from = ((Number) a[0].getClass().getMethod("getPropertyId").invoke(a[0])).intValue();
                        for (int id : ids) {
                            if (id == from) out.changed(from, a[0].getClass().getMethod("getValue").invoke(a[0]));
                        }
                    }
                    return null;
                }
            });
            callback = self[0];
            String error = "xe không nhận đăng ký";
            boolean any = false;
            for (int id : ids) {
                try {
                    any |= !Boolean.FALSE.equals(m.invoke(manager, callback, id, 0f));
                } catch (InvocationTargetException e) {
                    error = reason(e);
                }
            }
            if (any) return null;
            callback = null;
            return error;
        } catch (Throwable t) {
            callback = null;
            return reason(t);
        }
    }

    private Method method(String name, String older, int args) throws NoSuchMethodException {
        for (String want : new String[]{name, older}) {
            for (Method m : manager.getClass().getMethods()) {
                if (m.getName().equals(want) && m.getParameterTypes().length == args) return m;
            }
        }
        throw new NoSuchMethodException(name);
    }

    /** Kiểu dữ liệu nằm trong mã tín hiệu theo quy ước VHAL. */
    static Class<?> typeOf(int id) {
        int t = id & 0x00FF0000;
        if (t == 0x00200000) return Boolean.class;
        if (t == 0x00600000) return Float.class;
        return Integer.class;
    }

    private static String reason(Throwable t) {
        if (t instanceof InvocationTargetException && t.getCause() != null) t = t.getCause();
        return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
    }

    public void close() {
        if (callback != null) {
            try {
                method("unregisterCallback", "unregisterListener", 1).invoke(manager, callback);
            } catch (Throwable ignored) {
                // Dịch vụ xe đã mất thì đăng ký cũng mất theo.
            }
            callback = null;
        }
        if (car != null) {
            try {
                car.getClass().getMethod("disconnect").invoke(car);
            } catch (Throwable ignored) {
                // Kết nối đã mất sẵn.
            }
        }
        car = null;
        manager = null;
        get = null;
        deadRounds = 0;
    }
}
