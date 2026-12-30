package com.thuattn.ex2;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Âm thanh riêng khi khóa xe: phát một file của người dùng lúc xe tắt nguồn, ra loa ngoài (kênh của âm báo người đi bộ)
 * hoặc loa trong xe. Tự giải mã thay cho MediaPlayer, lý do như ở Film. Mọi hàm chạy trên luồng nền.
 */
final class LockSound {
    static final String[] ENDS = {".mp3", ".m4a", ".wav", ".ogg", ".aac", ".flac"};
    static final int SECONDS = 10;
    private static final long MAX_BYTES = 30L * 1024 * 1024;
    /** Kênh loa ngoài trong bảng âm thanh của xe. */
    private static final String OUTSIDE = "bus6_avas_out";

    private LockSound() { }

    private static File own(Context c) { return new File(c.getFilesDir(), "khoa-xe"); }

    static boolean chosen(Context c) { return own(c).exists(); }

    static void clear(Context c) { own(c).delete(); }

    /** Chép vào trong app để rút USB vẫn còn. Trả về câu trả lời. */
    static String choose(Context c, File f) {
        if (f.length() > MAX_BYTES) return "File quá lớn, chọn file dưới 30 MB";
        File fresh = new File(c.getFilesDir(), "khoa-xe.moi");
        try {
            Pcm p = decode(f, 1);
            if (p.data.length == 0) return "Không đọc được âm thanh trong file này";
            InputStream in = new FileInputStream(f);
            try {
                OutputStream out = new FileOutputStream(fresh);
                try {
                    byte[] b = new byte[65536];
                    for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
        } catch (Exception e) {
            Log.w("HueEx2", "Không dùng được " + f.getName(), e);
            fresh.delete();
            return "Không đọc được âm thanh trong file này";
        }
        if (!fresh.renameTo(own(c))) return "Không lưu được file";
        new Memory(c).lockName(f.getName());
        return "Đã chọn " + f.getName();
    }

    private static final class Pcm {
        byte[] data;
        int rate, channels;
    }

    private static Pcm decode(File f, int seconds) throws IOException {
        MediaExtractor x = new MediaExtractor();
        MediaCodec codec = null;
        try {
            x.setDataSource(f.getPath());
            MediaFormat format = null;
            for (int i = 0; format == null && i < x.getTrackCount(); i++) {
                MediaFormat m = x.getTrackFormat(i);
                if (!m.getString(MediaFormat.KEY_MIME).startsWith("audio/")) continue;
                x.selectTrack(i);
                format = m;
            }
            if (format == null) throw new IOException("không có tiếng");
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            Pcm p = new Pcm();
            p.rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            p.channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean fed = false;
            // File hỏng có thể làm bộ giải mã không trả gì: không đợi mãi.
            long until = SystemClock.elapsedRealtime() + 8000;
            while (SystemClock.elapsedRealtime() < until && all.size() < (long) seconds * p.rate * p.channels * 2) {
                int in = fed ? -1 : codec.dequeueInputBuffer(0);
                if (in >= 0) {
                    int n = x.readSampleData(codec.getInputBuffer(in), 0);
                    fed = n < 0;
                    codec.queueInputBuffer(in, 0, Math.max(0, n), fed ? 0 : x.getSampleTime(), fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    if (!fed) x.advance();
                }
                int out = codec.dequeueOutputBuffer(info, 10000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    p.rate = codec.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    p.channels = codec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
                if (out < 0) continue;
                byte[] b = new byte[info.size];
                codec.getOutputBuffer(out).get(b);
                all.write(b, 0, b.length);
                codec.releaseOutputBuffer(out, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            p.data = all.toByteArray();
            return p;
        } catch (IllegalStateException e) {
            throw new IOException(e);
        } finally {
            if (codec != null) codec.release();
            x.release();
        }
    }

    private static AudioDeviceInfo outside(Context c) {
        for (AudioDeviceInfo d : ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            try {
                // getAddress có từ API 28.
                if (OUTSIDE.equals(AudioDeviceInfo.class.getMethod("getAddress").invoke(d))) return d;
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    /** Phát tới hết hoặc SECONDS giây. Trả về câu trả lời. */
    static synchronized String play(Context c) {
        if (!chosen(c)) return "Chưa chọn âm thanh khóa xe";
        AudioDeviceInfo out = null;
        if (new Memory(c).lockOutside() && (out = outside(c)) == null) return "Xe không có kênh loa ngoài cho app";
        AudioTrack t = null;
        try {
            Pcm p = decode(own(c), SECONDS);
            if (p.data.length == 0) return "Không đọc được âm thanh trong file này";
            AudioFormat f = new AudioFormat.Builder().setSampleRate(p.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(p.channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO).build();
            t = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                f, p.rate * p.channels * 2, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
            if (out != null && !t.setPreferredDevice(out)) return "Xe không cho phát ra loa ngoài";
            t.play();
            int size = Math.min(p.data.length, SECONDS * p.rate * p.channels * 2);
            for (int i = 0, n; i < size; i += n) if ((n = t.write(p.data, i, Math.min(16384, size - i))) <= 0) return "Xe không phát được âm thanh";
            // stop chỉ thôi nhận thêm, phần đã ghi vẫn phát hết; đợi rồi mới nhả.
            t.stop();
            SystemClock.sleep(1200);
            return "Đã phát âm thanh khóa xe";
        } catch (IOException e) {
            Log.w("HueEx2", "Không phát được âm thanh khóa xe", e);
            return "Không đọc được âm thanh trong file này";
        } catch (RuntimeException e) {
            Log.w("HueEx2", "Không phát được âm thanh khóa xe", e);
            return "Xe không phát được âm thanh";
        } finally {
            if (t != null) t.release();
        }
    }
}
