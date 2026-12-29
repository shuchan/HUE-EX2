package com.thuattn.ex2;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.media.AudioManager;
import android.provider.Settings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Dừng app cài thêm còn chạy ngầm mà không phát tiếng. Đo trên xe 29/12: TikTok đã đóng vẫn ăn 120 tới 170% CPU,
 * trong khi GPU chỉ bận 24%, nên giật là do CPU chứ không do DPI hay tần số quét.
 */
final class Smooth {
    /** Từ mức này trở lên là app không hiện, không có dịch vụ nền trước (nhạc, dẫn đường). */
    private static final int IDLE = 300;
    static final long EVERY_MS = 30000;
    /** App dẫn đường nhắc bằng giọng, lúc im lặng cũng không được dừng. */
    private static final String MAPS = " vn.vietmap.live com.waze ";
    private Set<String> before = new TreeSet<String>();

    /** App rảnh ở cả hai lần xem liền nhau mới dừng, để không tắt nhạc lúc đổi bài. */
    static Set<String> stale(Set<String> before, Map<String, Integer> importance, Set<String> playing) {
        Set<String> out = idle(importance, playing);
        out.retainAll(before);
        return out;
    }

    static Set<String> idle(Map<String, Integer> importance, Set<String> playing) {
        Set<String> out = new TreeSet<String>();
        for (Map.Entry<String, Integer> e : importance.entrySet()) if (e.getValue() >= IDLE && !playing.contains(e.getKey())) out.add(e.getKey());
        return out;
    }

    /** Google giữ lại vì nhận giọng nói, giọng đọc và CH Play cần. */
    static boolean spared(String pkg, String needed) {
        return pkg.startsWith("com.google.") || pkg.startsWith("com.android.") || pkg.startsWith("app.revanced.") || MAPS.contains(" " + pkg + " ") || needed.contains(pkg);
    }

    /** Tên các app vừa dừng, null nếu không có. */
    String run(Context c) {
        try {
            String needed = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service") + " "
                + Settings.Secure.getString(c.getContentResolver(), "tts_default_synth") + " "
                + Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            Map<Integer, String> added = new HashMap<Integer, String>();
            for (ApplicationInfo a : Apps.added(c)) if (!spared(a.packageName, needed)) added.put(a.uid, a.packageName);
            Map<String, Integer> importance = new HashMap<String, Integer>();
            Set<String> playing = new TreeSet<String>();
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            for (ActivityManager.RunningAppProcessInfo p : am.getRunningAppProcesses()) {
                String pkg = added.get(p.uid);
                if (pkg == null) continue;
                Integer now = importance.get(pkg);
                importance.put(pkg, now == null ? p.importance : Math.min(now, p.importance));
            }
            AudioManager audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            for (Object o : (List<?>) AudioManager.class.getMethod("getActivePlaybackConfigurations").invoke(audio)) {
                String pkg = added.get((Integer) o.getClass().getMethod("getClientUid").invoke(o));
                if (pkg != null) playing.add(pkg);
            }
            // Nhạc đang tạm dừng (cuộc gọi, mở cửa, bấm dừng) thì còn phát tiếp được.
            android.media.session.MediaSessionManager media = (android.media.session.MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            for (android.media.session.MediaController m : media.getActiveSessions((android.content.ComponentName) null)) {
                android.media.session.PlaybackState s = m.getPlaybackState();
                if (s != null && s.getState() != android.media.session.PlaybackState.STATE_NONE && s.getState() != android.media.session.PlaybackState.STATE_STOPPED) playing.add(m.getPackageName());
            }
            Set<String> stop = stale(before, importance, playing);
            before = idle(importance, playing);
            StringBuilder told = new StringBuilder();
            for (String pkg : stop) if (Apps.stop(c, pkg) == null) told.append(told.length() > 0 ? ", " : "").append(pkg);
            return told.length() > 0 ? told.toString() : null;
        } catch (Exception e) {
            // Không biết app nào đang phát thì không dừng app nào.
            android.util.Log.w("HueEx2", "Không xem được app chạy ngầm", e);
            before.clear();
            return null;
        }
    }
}
