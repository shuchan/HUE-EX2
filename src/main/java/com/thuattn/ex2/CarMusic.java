package com.thuattn.ex2;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

/**
 * Trình phát gốc của xe (nhạc USB, Bluetooth, radio). Các app này không mở MediaSession như app thường,
 * chỉ báo bài cho dịch vụ ecarx.xsf.mediacenter, nơi nút vô lăng của xe cũng gửi lệnh tới.
 */
final class CarMusic {
    private static final String PKG = "ecarx.xsf.mediacenter", CONTROL = PKG + ".IMediaCenterWidgetApiSvc", INFO = PKG + ".IMusicPlaybackInfo";
    /** Mã lệnh của dịch vụ. */
    static final int PLAY = 6, PAUSE = 7, NEXT = 8, PREVIOUS = 9;
    private static final int NOW = 2, TITLE = 2, ARTIST = 3, STATUS = 11, PLAYING = 1;
    private static final long RETRY_MS = 30000;
    private static volatile IBinder service;
    private static long asked;

    final String title;
    final boolean playing;

    private CarMusic(String title, boolean playing) {
        this.title = title;
        this.playing = playing;
    }

    private static final ServiceConnection LINK = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) { service = b; }
        @Override public void onServiceDisconnected(ComponentName n) { service = null; }
    };

    /** Bài của trình phát gốc, null nếu không có bài nào hoặc chưa nối được. Lần gọi đầu chỉ bắt đầu nối. */
    static CarMusic now(Context c) {
        IBinder b = service;
        if (b == null) {
            connect(c.getApplicationContext());
            return null;
        }
        Parcel reply = null;
        try {
            reply = call(b, CONTROL, NOW);
            IBinder info = reply.readStrongBinder();
            if (info == null) return null;
            boolean playing = number(info, STATUS) == PLAYING;
            String title = words(info, TITLE), artist = words(info, ARTIST);
            if (title.length() == 0 && !playing) return null;
            return new CarMusic(title.length() == 0 ? "Đang phát" : artist.length() == 0 ? title : title + " · " + artist, playing);
        } catch (RemoteException | RuntimeException e) {
            Log.w("HueEx2", "Không đọc được trình phát của xe", e);
            return null;
        } finally {
            if (reply != null) reply.recycle();
        }
    }

    static void press(int key) {
        IBinder b = service;
        if (b == null) return;
        try {
            call(b, CONTROL, key).recycle();
        } catch (RemoteException | RuntimeException e) {
            Log.w("HueEx2", "Trình phát của xe không nhận lệnh " + key, e);
        }
    }

    private static synchronized void connect(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (asked != 0 && now - asked < RETRY_MS) return;
        asked = now;
        try {
            c.bindService(new Intent("ecarx.xsf.ACTION_MEDIA_CENTER_WIDGET_API_SERVICE").setComponent(new ComponentName(PKG, PKG + ".MediaCenterService")), LINK, Context.BIND_AUTO_CREATE);
        } catch (RuntimeException e) {
            Log.w("HueEx2", "Không nối được trình phát của xe", e);
        }
    }

    /** Người gọi phải recycle. */
    private static Parcel call(IBinder b, String name, int code) throws RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(name);
            if (!b.transact(code, in, out, 0)) throw new RemoteException("không có lệnh " + code);
            out.readException();
            return out;
        } catch (RemoteException | RuntimeException e) {
            out.recycle();
            throw e;
        } finally {
            in.recycle();
        }
    }

    private static int number(IBinder b, int code) throws RemoteException {
        Parcel p = call(b, INFO, code);
        int v = p.readInt();
        p.recycle();
        return v;
    }

    private static String words(IBinder b, int code) throws RemoteException {
        Parcel p = call(b, INFO, code);
        String v = p.readString();
        p.recycle();
        return v == null ? "" : v.trim();
    }
}
