package com.thuattn.ex2;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Ghi và đọc file sao lưu EQ. */
final class SoundBackup {
    private SoundBackup() { }

    static boolean save(Context c, SoundStore s) {
        Sound[] slots = new Sound[SoundStore.SLOTS];
        for (int i = 0; i < slots.length; i++) slots[i] = s.slot(i);
        try {
            Files.write(new File(Files.dir(c), Backup.FILE), Backup.write(s.current(), slots, s.route()));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static File file(Context c) {
        File f = new File(Files.dir(c), Backup.INCOMING);
        return f.exists() ? f : new File(Files.dir(c), Backup.FILE);
    }

    /** Ngày của bản sao sẽ dùng khi khôi phục; rỗng nếu chưa có. */
    static String date(Context c) {
        File f = file(c);
        return f.exists() ? new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date(f.lastModified())) : "";
    }

    static String restore(Context c, SoundStore sounds) {
        File f = file(c);
        String text;
        try {
            text = Files.read(f);
        } catch (IOException e) {
            return "Chưa có bản sao nào";
        }
        Map<String, Sound> m = Backup.read(text);
        if (m == null) return "Bản sao bị hỏng, chưa đổi gì";
        sounds.current(m.get("now"));
        sounds.route(Backup.route(text));
        for (int i = 0; i < SoundStore.SLOTS; i++) {
            if (m.containsKey("slot" + i)) sounds.slot(i, m.get("slot" + i));
        }
        if (f.getName().equals(Backup.INCOMING)) f.delete();
        return "Đã khôi phục EQ";
    }
}
