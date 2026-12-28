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

    private Player(MediaController c, String title, boolean playing) {
        controller = c;
        this.title = title;
        this.playing = playing;
    }

    static Player now(Context c) {
        MediaController best = null;
        boolean playing = false;
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> all = m.getActiveSessions((ComponentName) null);
            for (MediaController x : all) {
                PlaybackState s = x.getPlaybackState();
                boolean p = s != null && s.getState() == PlaybackState.STATE_PLAYING;
                if (best == null || p && !playing) {
                    best = x;
                    playing = p;
                }
            }
        } catch (RuntimeException e) {
            return new Player(null, "Không đọc được nhạc", false);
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

    boolean usable() { return controller != null; }
    void next() { if (usable()) controller.getTransportControls().skipToNext(); }
    void previous() { if (usable()) controller.getTransportControls().skipToPrevious(); }

    void toggle() {
        if (!usable()) return;
        if (playing) controller.getTransportControls().pause();
        else controller.getTransportControls().play();
    }
}
