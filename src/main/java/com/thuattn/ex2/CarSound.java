package com.thuattn.ex2;

import android.content.Context;

/** Cân bằng trái/phải và trước/sau bằng chức năng gốc của xe, từ -9 đến 9. */
final class CarSound {
    private final Context context;
    private Object car;
    private Object manager;

    CarSound(Context context) {
        this.context = context;
    }

    private Object manager() throws Exception {
        if (manager == null) {
            Class<?> cls = Class.forName("android.car.Car");
            car = cls.getMethod("createCar", Context.class).invoke(null, context);
            manager = cls.getMethod("getCarManager", String.class).invoke(car, "audio");
        }
        return manager;
    }

    /** null nếu không đọc được. */
    Integer get(boolean fader) {
        try {
            Object m = manager();
            return (Integer) m.getClass().getMethod(fader ? "getFaderLevel" : "getBalanceLevel").invoke(m);
        } catch (Exception e) {
            return null;
        }
    }

    boolean set(boolean fader, int v) {
        try {
            Object m = manager();
            m.getClass().getMethod(fader ? "setFaderLevel" : "setBalanceLevel", int.class).invoke(m, Sound.clamp(v, -9, 9));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private int mediaGroup(Object m) {
        try {
            // 1 = AudioAttributes.USAGE_MEDIA
            return (Integer) m.getClass().getMethod("getVolumeGroupIdForUsage", int.class).invoke(m, 1);
        } catch (Exception e) {
            return 0;
        }
    }

    /** {mức nhạc hiện tại, mức tối đa}; null nếu không đọc được. */
    int[] volume() {
        try {
            Object m = manager();
            int g = mediaGroup(m);
            int now = (Integer) m.getClass().getMethod("getGroupVolume", int.class).invoke(m, g);
            int max = (Integer) m.getClass().getMethod("getGroupMaxVolume", int.class).invoke(m, g);
            return max > 0 ? new int[]{now, max} : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Âm báo người đi bộ: 0 = tắt; null nếu không đọc được. */
    Integer avas() {
        try {
            Object m = manager();
            return (Integer) m.getClass().getMethod("getAVASMode").invoke(m);
        } catch (Exception e) {
            return null;
        }
    }

    boolean avas(int mode) {
        try {
            Object m = manager();
            m.getClass().getMethod("setAVASMode", int.class).invoke(m, mode);
            Integer now = avas();
            return now != null && now == mode;
        } catch (Exception e) {
            return false;
        }
    }

    /** Tăng hoặc giảm âm lượng nhạc, trả về câu trả lời. */
    String step(int delta) {
        int[] v = volume();
        if (v == null) return "Chưa đọc được âm lượng";
        int to = Math.max(0, Math.min(v[1], v[0] + delta));
        volume(to);
        int[] now = volume();
        return now != null && now[0] == to ? "Âm lượng " + to : "Xe không đổi âm lượng";
    }

    /** Âm lượng từng kênh theo mục đích phát, để tìm lỗi giọng đọc nhỏ hoặc mất tiếng. */
    String channels(int... usages) {
        StringBuilder b = new StringBuilder();
        for (int u : usages) {
            try {
                Object m = manager();
                int g = (Integer) m.getClass().getMethod("getVolumeGroupIdForUsage", int.class).invoke(m, u);
                b.append("mục đích ").append(u).append(": nhóm ").append(g).append(", mức ")
                    .append(m.getClass().getMethod("getGroupVolume", int.class).invoke(m, g)).append('/')
                    .append(m.getClass().getMethod("getGroupMaxVolume", int.class).invoke(m, g)).append('\n');
            } catch (Exception e) {
                b.append("mục đích ").append(u).append(": ").append(e).append('\n');
            }
        }
        return b.toString();
    }

    boolean volume(int v) {
        try {
            Object m = manager();
            m.getClass().getMethod("setGroupVolume", int.class, int.class, int.class).invoke(m, mediaGroup(m), v, 0);
            int[] now = volume();
            return now != null && now[0] <= v;
        } catch (Exception e) {
            return false;
        }
    }

    int eqMode() throws Exception {
        Object m = manager();
        return (Integer) m.getClass().getMethod("getEqMode").invoke(m);
    }

    int[] eqBands() throws Exception {
        Object m = manager();
        return (int[]) m.getClass().getMethod("getEqBandsFreq").invoke(m);
    }

    void eq(int route, int mode, int[] bands) throws Exception {
        Object m = manager();
        java.lang.reflect.Method setMode = m.getClass().getMethod("setEqMode", int.class);
        if (route == Route.CAR_REOPEN_MODE) setMode.invoke(m, 0);
        if (route == Route.CAR_BAND_FREQ || route == Route.CAR_BAND_LEVEL) {
            setMode.invoke(m, mode);
            for (int i = 0; i < bands.length; i++) {
                if (route == Route.CAR_BAND_FREQ) {
                    m.getClass().getMethod("setEqBandFreq", int.class, float.class).invoke(m, i, (float) bands[i]);
                } else {
                    m.getClass().getMethod("setBandLevel", int.class, int.class).invoke(m, i, bands[i]);
                }
            }
            return;
        }
        m.getClass().getMethod("setEqBandsFreq", int[].class).invoke(m, new Object[]{bands});
        setMode.invoke(m, mode);
    }

    void close() {
        if (car != null) {
            try {
                car.getClass().getMethod("disconnect").invoke(car);
            } catch (Exception ignored) {
                // Đã ngắt sẵn.
            }
        }
        car = null;
        manager = null;
    }
}
