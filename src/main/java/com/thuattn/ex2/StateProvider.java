package com.thuattn.ex2;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import java.util.EnumMap;
import java.util.Map;

/** Cho máy tính hỏi qua adb xem xe có đang đỗ không trước khi cài bản mới, và trao khung nhận hình cho phần hỗ trợ camera. */
public final class StateProvider extends ContentProvider {
    private CarSource source;

    @Override public boolean onCreate() {
        source = new CarSource(getContext());
        return true;
    }

    @Override public synchronized Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals x : new Signals[]{Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL}) m.put(x, source.read(x));
        // Đóng để lần hỏi sau không dùng kết nối cũ.
        source.close();
        MatrixCursor c = new MatrixCursor(new String[]{"parked"});
        c.addRow(new Object[]{new Snapshot(m).parked() ? 1 : 0});
        return c;
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        // Hệ thống không kiểm tra quyền của call như với query.
        if (Binder.getCallingUid() != 0) throw new SecurityException("chỉ dành cho root");
        return CameraLink.FRAME.equals(method) ? CameraLink.give() : null;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
