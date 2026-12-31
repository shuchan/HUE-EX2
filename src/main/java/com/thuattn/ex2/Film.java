package com.thuattn.ex2;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import android.widget.MediaController;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Phát video đã ghi mà không dùng MediaPlayer. systemui của xe để lại hàng chục trình phát không đóng trong mediaserver,
 * lâu ngày hết bộ đệm (binder "no address space", đối chiếu trên xe 30/12/2026) thì MediaPlayer và MediaMetadataRetriever
 * của mọi app đều lỗi -2147483646. Ở đây app tự giải mã nên không đi qua mediaserver. Video của Recorder không có tiếng.
 */
final class Film implements MediaController.MediaPlayerControl {
    interface Failed { void run(); }

    private final File file;
    private final Surface surface;
    private final Failed failed;
    /** Hình nền: phát lại mãi, phóng đầy màn hình rồi cắt phần thừa thay vì kéo méo. */
    private final boolean wallpaper;
    private volatile boolean quit, playing = true, ended;
    /** Mili giây; -1 là không có. */
    private volatile int seek = -1, position, duration;

    Film(File f, Surface s, Failed failed) { this(f, s, failed, false); }

    Film(File f, Surface s, Failed failed, boolean wallpaper) {
        this.wallpaper = wallpaper;
        file = f;
        surface = s;
        this.failed = failed;
        new Thread("xem-video") {
            @Override public void run() {
                try {
                    play();
                } catch (Exception e) {
                    Log.w("HueEx2", "Không phát được " + file.getName(), e);
                    if (!quit) Film.this.failed.run();
                }
            }
        }.start();
    }

    /** Mở đường hình của file. IOException nếu file ghi dở (xe tắt giữa chừng) hoặc không có hình. */
    private static MediaFormat video(MediaExtractor x, File f) throws IOException {
        x.setDataSource(f.getPath());
        for (int i = 0; i < x.getTrackCount(); i++) {
            MediaFormat m = x.getTrackFormat(i);
            if (!m.getString(MediaFormat.KEY_MIME).startsWith("video/")) continue;
            x.selectTrack(i);
            return m;
        }
        throw new IOException("không có hình");
    }

    private void play() throws Exception {
        MediaExtractor x = new MediaExtractor();
        MediaCodec codec = null;
        try {
            MediaFormat format = video(x, file);
            duration = (int) (format.getLong(MediaFormat.KEY_DURATION) / 1000);
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            // Góc xoay nằm sẵn trong format, bộ giải mã tự xoay khi vẽ.
            codec.configure(format, surface, null, 0);
            codec.start();
            if (wallpaper) codec.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            loop(x, codec);
        } finally {
            if (codec != null) codec.release();
            x.release();
        }
    }

    private void loop(MediaExtractor x, MediaCodec codec) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean fed = false, still = false;
        // Giờ máy ứng với giây 0 của video; -1 thì tính lại từ khung kế tiếp.
        long zero = -1;
        while (!quit) {
            int to = seek;
            if (to >= 0) {
                seek = -1;
                x.seekTo(to * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                codec.flush();
                position = to;
                fed = ended = still = false;
                zero = -1;
            }
            // Đang dừng thì vẫn giải mã một khung sau khi tua để thấy hình.
            if (!playing && still || ended) {
                zero = -1;
                SystemClock.sleep(30);
                continue;
            }
            int in = fed ? -1 : codec.dequeueInputBuffer(0);
            if (in >= 0) {
                int n = x.readSampleData(codec.getInputBuffer(in), 0);
                fed = n < 0;
                codec.queueInputBuffer(in, 0, Math.max(0, n), fed ? 0 : x.getSampleTime(), fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                if (!fed) x.advance();
            }
            int out = codec.dequeueOutputBuffer(info, 10000);
            if (out < 0) continue;
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                codec.releaseOutputBuffer(out, false);
                if (wallpaper) {
                    seek = 0;
                    continue;
                }
                playing = false;
                ended = true;
                position = duration;
                continue;
            }
            long at = info.presentationTimeUs / 1000;
            if (zero < 0) zero = SystemClock.elapsedRealtime() - at;
            for (long left; !quit && seek < 0 && (left = zero + at - SystemClock.elapsedRealtime()) > 0; ) SystemClock.sleep(Math.min(left, 50));
            codec.releaseOutputBuffer(out, true);
            if (seek < 0) position = (int) at;
            still = true;
        }
    }

    void close() { quit = true; }

    /** Lỗi nếu đầu xe không phát được file này. */
    static void check(File f) throws IOException {
        MediaExtractor x = new MediaExtractor();
        try {
            MediaCodec.createDecoderByType(video(x, f).getString(MediaFormat.KEY_MIME)).release();
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        } finally {
            x.release();
        }
    }

    /** Ảnh đầu của video, thu nhỏ. Dùng bộ giải mã phần mềm vì chỉ cần một khung và màu ra đúng chuẩn. */
    static Bitmap picture(File f, int w, int h) throws IOException {
        MediaExtractor x = new MediaExtractor();
        MediaCodec codec = null;
        try {
            MediaFormat format = video(x, f);
            int turn = format.containsKey("rotation-degrees") ? format.getInteger("rotation-degrees") : 0;
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            codec = MediaCodec.createByCodecName("OMX.google.h264.decoder");
            codec.configure(format, null, null, 0);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            for (int i = 0; i < 200; i++) {
                int in = codec.dequeueInputBuffer(0);
                if (in >= 0) {
                    int n = x.readSampleData(codec.getInputBuffer(in), 0);
                    codec.queueInputBuffer(in, 0, Math.max(0, n), Math.max(0, x.getSampleTime()), n < 0 ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    x.advance();
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out < 0) continue;
                Image m = codec.getOutputImage(out);
                if (m == null) break;
                try {
                    return small(m, w, h, turn == 180);
                } finally {
                    m.close();
                }
            }
            throw new IOException("không giải mã được");
        } catch (IllegalStateException e) {
            throw new IOException(e);
        } finally {
            if (codec != null) codec.release();
            x.release();
        }
    }

    private static Bitmap small(Image m, int w, int h, boolean upside) {
        Rect r = m.getCropRect();
        Image.Plane[] p = m.getPlanes();
        int[] out = new int[w * h];
        for (int i = 0; i < out.length; i++) {
            int col = r.left + i % w * r.width() / w, row = r.top + i / w * r.height() / h;
            out[upside ? out.length - 1 - i : i] = rgb(at(p[0], col, row), at(p[1], col / 2, row / 2), at(p[2], col / 2, row / 2));
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int at(Image.Plane p, int col, int row) {
        ByteBuffer b = p.getBuffer();
        return b.get(row * p.getRowStride() + col * p.getPixelStride()) & 255;
    }

    /** Đổi màu video (BT.601, dải hẹp) sang màu màn hình. */
    static int rgb(int y, int u, int v) {
        double l = 1.164 * (y - 16);
        return 0xFF000000 | clip(l + 1.596 * (v - 128)) << 16 | clip(l - 0.392 * (u - 128) - 0.813 * (v - 128)) << 8 | clip(l + 2.017 * (u - 128));
    }

    private static int clip(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    @Override public void start() {
        if (ended) seek = 0;
        playing = true;
    }

    @Override public void pause() { playing = false; }
    @Override public int getDuration() { return duration; }
    @Override public int getCurrentPosition() { return seek >= 0 ? seek : position; }
    @Override public void seekTo(int ms) { seek = Math.max(0, Math.min(ms, duration)); }
    @Override public boolean isPlaying() { return playing; }
    @Override public int getBufferPercentage() { return 100; }
    @Override public boolean canPause() { return true; }
    @Override public boolean canSeekBackward() { return true; }
    @Override public boolean canSeekForward() { return true; }
    @Override public int getAudioSessionId() { return 0; }
}
