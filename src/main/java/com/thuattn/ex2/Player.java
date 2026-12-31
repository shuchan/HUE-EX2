package com.thuattn.ex2;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import java.util.List;

/** Bài đang phát và nút điều khiển, lấy từ app nhạc đang chạy trên xe. */
final class Player {
    final String title;
    final boolean playing;
    private final MediaController controller;
    /** Trình phát gốc của xe: nhạc USB, Bluetooth, radio. */
    private final boolean own;

    private Player(MediaController c, String title, boolean playing) { this(c, false, title, playing); }

    private Player(MediaController c, boolean own, String title, boolean playing) {
        controller = c;
        this.own = own;
        this.title = title;
        this.playing = playing;
    }

    static final int PAUSED = 1, PLAYING = 3;

    /** Đang phát hơn đang tải, đang tải hơn tạm dừng, tạm dừng hơn app chỉ mở phiên cho có. */
    static int rank(int state) {
        switch (state) {
            case PlaybackState.STATE_PLAYING: return PLAYING;
            case PlaybackState.STATE_BUFFERING: case PlaybackState.STATE_CONNECTING: case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS: case PlaybackState.STATE_FAST_FORWARDING: case PlaybackState.STATE_REWINDING: return 2;
            case PlaybackState.STATE_PAUSED: return PAUSED;
            default: return 0;
        }
    }

    static Player now(Context c) {
        MediaController best = null;
        int top = -1;
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> all = m.getActiveSessions((ComponentName) null);
            for (MediaController x : all) {
                PlaybackState s = x.getPlaybackState();
                int r = rank(s == null ? PlaybackState.STATE_NONE : s.getState());
                if (r > top) {
                    best = x;
                    top = r;
                }
            }
        } catch (RuntimeException e) {
            return new Player(null, "Không đọc được nhạc", false);
        }
        boolean playing = top == PLAYING;
        if (!playing) {
            CarMusic m = CarMusic.now(c);
            if (m != null && (m.playing || top < PAUSED)) return new Player(null, true, m.title, m.playing);
        }
        if (best == null) return new Player(null, "Chưa có nhạc", false);
        String t = null;
        String a = null;
        try {
            MediaMetadata d = best.getMetadata();
            t = d == null ? null : d.getString(MediaMetadata.METADATA_KEY_TITLE);
            a = d == null ? null : d.getString(MediaMetadata.METADATA_KEY_ARTIST);
        } catch (RuntimeException e) {
            // App nhạc gửi dữ liệu lạ thì chỉ mất tên bài.
        }
        if (t == null || t.length() == 0) return new Player(best, playing ? "Đang phát" : "Đang dừng", playing);
        return new Player(best, a == null || a.length() == 0 ? t : t + " · " + a, playing);
    }

    boolean usable() { return own || controller != null; }
    /** Gói của app đang giữ nhạc, rỗng nếu không có. */
    String app() { return controller != null ? controller.getPackageName() : ""; }
    void next() { if (own) CarMusic.press(CarMusic.NEXT); else if (usable()) controller.getTransportControls().skipToNext(); }
    void previous() { if (own) CarMusic.press(CarMusic.PREVIOUS); else if (usable()) controller.getTransportControls().skipToPrevious(); }

    void toggle() { play(!playing); }

    void play(boolean on) {
        if (!usable()) return;
        if (own) CarMusic.press(on ? CarMusic.PLAY : CarMusic.PAUSE);
        else if (on) controller.getTransportControls().play();
        else controller.getTransportControls().pause();
    }

    /** Đang phát từ app cài thêm. Hệ thống của xe không chuyển nút bài trước, bài sau cho các app này. */
    boolean fromAdded(Context c) {
        if (controller == null) return false;
        PlaybackState s = controller.getPlaybackState();
        int now = s == null ? PlaybackState.STATE_NONE : s.getState();
        // Đang tải hay đang chuyển bài cũng tính là đang phát.
        if (now == PlaybackState.STATE_NONE || now == PlaybackState.STATE_STOPPED || now == PlaybackState.STATE_PAUSED || now == PlaybackState.STATE_ERROR) return false;
        try {
            return (c.getPackageManager().getApplicationInfo(controller.getPackageName(), 0).flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
