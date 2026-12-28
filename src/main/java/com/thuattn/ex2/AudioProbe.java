package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.TreeSet;

/** Chỉ đọc: liệt kê hiệu ứng âm thanh đầu xe hỗ trợ và mức đang đặt. Không bật, không đổi âm thanh. */
final class AudioProbe {
    private AudioProbe() { }

    static String run(Context c) {
        StringBuilder b = new StringBuilder("== Âm thanh ==\n");
        b.append("Cửa sổ tự do: ").append(SplitWindows.enabled(c)).append(", boot_count ").append(SplitWindows.bootCount(c)).append('\n');
        try {
            for (AudioEffect.Descriptor d : AudioEffect.queryEffects()) {
                b.append("Hiệu ứng: ").append(d.name).append(" | ").append(d.implementor).append(" | ")
                 .append(d.connectMode).append(" | ").append(d.type).append(" | ").append(d.uuid).append('\n');
            }
        } catch (Throwable t) {
            b.append("queryEffects: ").append(t).append('\n');
        }
        equalizer(b);
        try {
            BassBoost x = new BassBoost(0, 0);
            b.append("Bass: chỉnh được ").append(x.getStrengthSupported()).append(", mức ").append(x.getRoundedStrength())
             .append(", bật ").append(x.getEnabled()).append('\n');
            x.release();
        } catch (Throwable t) {
            b.append("Bass: ").append(t).append('\n');
        }
        try {
            Virtualizer x = new Virtualizer(0, 0);
            b.append("Vòm: chỉnh được ").append(x.getStrengthSupported()).append(", mức ").append(x.getRoundedStrength())
             .append(", bật ").append(x.getEnabled()).append('\n');
            x.release();
        } catch (Throwable t) {
            b.append("Vòm: ").append(t).append('\n');
        }
        try {
            LoudnessEnhancer x = new LoudnessEnhancer(0);
            b.append("Tăng âm: mức ").append(x.getTargetGain()).append(", bật ").append(x.getEnabled()).append('\n');
            x.release();
        } catch (Throwable t) {
            b.append("Tăng âm: ").append(t).append('\n');
        }
        carAudio(c, b);
        apps(c, b);
        for (String a : new String[]{"com.flyme.auto.settings.action.space_effect", "com.flyme.auto.settings.action.VOLUME"}) {
            b.append("Màn hình gốc ").append(a).append(": ")
             .append(c.getPackageManager().resolveActivity(new Intent(a), 0) != null).append('\n');
        }
        return b.toString();
    }

    private static void equalizer(StringBuilder b) {
        try {
            Equalizer e = new Equalizer(0, 0);
            b.append("EQ: ").append(e.getNumberOfBands()).append(" dải, khoảng ").append(Arrays.toString(e.getBandLevelRange()))
             .append(" mB, bật ").append(e.getEnabled()).append(", có quyền ").append(e.hasControl())
             .append(", preset ").append(e.getCurrentPreset()).append('\n');
            for (short i = 0; i < e.getNumberOfBands(); i++) {
                b.append("  dải ").append(i).append(": ").append(e.getCenterFreq(i) / 1000).append(" Hz = ")
                 .append(e.getBandLevel(i)).append(" mB\n");
            }
            for (short i = 0; i < e.getNumberOfPresets(); i++) b.append("  preset ").append(i).append(": ").append(e.getPresetName(i)).append('\n');
            e.release();
        } catch (Throwable t) {
            b.append("EQ: ").append(t).append('\n');
        }
    }

    private static void carAudio(Context c, StringBuilder b) {
        Object car = null;
        try {
            Class<?> cls = Class.forName("android.car.Car");
            car = cls.getMethod("createCar", Context.class).invoke(null, c);
            Object m = cls.getMethod("getCarManager", String.class).invoke(car, "audio");
            TreeSet<String> values = new TreeSet<String>();
            for (Method x : m.getClass().getMethods()) {
                String n = x.getName();
                Class<?>[] p = x.getParameterTypes();
                if (!(n.startsWith("get") || n.startsWith("is")) || x.getDeclaringClass() == Object.class) continue;
                if (p.length == 0) {
                    values.add(n + " = " + value(x, m));
                } else if (INDEXED.contains(n)) {
                    for (int i = 0; i < 10; i++) values.add(n + "(" + i + ") = " + value(x, m, i));
                }
            }
            for (String s : values) b.append("CarAudio: ").append(s).append('\n');
        } catch (Throwable t) {
            b.append("CarAudio: ").append(t).append('\n');
        }
        if (car != null) {
            try {
                car.getClass().getMethod("disconnect").invoke(car);
            } catch (Throwable ignored) {
                // Đã ngắt sẵn.
            }
        }
    }

    private static final java.util.List<String> INDEXED = Arrays.asList("getBandLevel", "getCenterFreq", "getBandFreqRange",
        "getEqBandFreq", "getEqModeFreq", "getPresetName", "getHarmanBandLevel", "isCompensationSettingSupported");

    private static String value(Method x, Object target, Object... args) {
        try {
            Object v = x.invoke(target, args);
            if (v instanceof int[]) return Arrays.toString((int[]) v);
            if (v instanceof Object[]) return Arrays.toString((Object[]) v);
            return String.valueOf(v);
        } catch (java.lang.reflect.InvocationTargetException e) {
            return "lỗi " + e.getCause();
        } catch (Exception e) {
            return "lỗi " + e;
        }
    }

    /** Thông tin công khai trong manifest của các app EQ đang cài, không đọc mã của chúng. */
    private static void apps(Context c, StringBuilder b) {
        PackageManager pm = c.getPackageManager();
        for (PackageInfo p : pm.getInstalledPackages(PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES)) {
            String label = String.valueOf(p.applicationInfo.loadLabel(pm));
            if (!label.contains("EQ") && !label.toLowerCase().contains("equal")) continue;
            b.append("App: ").append(label).append(" | ").append(p.packageName).append(" | ").append(p.versionName).append('\n');
            if (p.requestedPermissions != null) b.append("  quyền: ").append(Arrays.toString(p.requestedPermissions)).append('\n');
            if (p.services != null) for (ServiceInfo s : p.services) b.append("  dịch vụ: ").append(s.name).append('\n');
        }
    }
}
