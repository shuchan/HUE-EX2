package com.thuattn.ex2;

/** Làm theo câu nói. Dùng chung cho nút Nói trên màn hình và nút mic trên vô lăng. */
final class Talk {
    interface Host {
        void send(Commands.Kind kind, int value);
        /** Cốp và rời xe phải bấm xác nhận trên màn hình. Kính thì không (anh Thuật chọn 29/12/2026). */
        void confirm(VoiceIntent v);
        String eq(boolean on);
        String preset(int i);
        void camera();
        String volume(int delta);
        /** Phần trăm; step thì cộng thêm vào mức đang có. */
        String bright(int percent, boolean step);
        Player player();
        void answer(String s);
        /** Không chắc nghe đúng: hỏi lại, người dùng bấm hoặc nói Đúng thì mới làm. */
        void wonder(String phrase);
        /** Câu không phải lệnh xe. */
        void ask(String heard);
    }

    static final String NOT_PARKED = "Chưa làm được. Xe phải ở số P và đứng yên";

    private Talk() { }

    /** Câu trả lời ngắn khi xe đã làm xong; lỗi thì giữ nguyên lý do. */
    static String reply(Commands.Kind k, int v, String answer) {
        if (!answer.equals(Commands.DONE)) return answer;
        switch (k) {
            case POWER: return v == 1 ? "Đã bật điều hòa" : "Đã tắt điều hòa";
            case AC: return v == 1 ? "Đã bật máy lạnh" : "Đã tắt máy lạnh";
            case RECIRC: return v == 1 ? "Đã chuyển gió trong" : "Đã chuyển gió ngoài";
            case FAN: return "Quạt mức " + v;
            case TEMP: return "Đã đặt " + v + " độ";
            case DRIVE: return "Đã chuyển sang " + Commands.DRIVE_NAMES[v - 1];
            case REGEN: return "Phanh tái sinh " + Commands.REGEN_NAMES[v - 1].toLowerCase(java.util.Locale.ROOT);
            case VENT: return "Đã đổi hướng gió";
            case FRONT_DEFROST: return v == 1 ? "Đã bật sấy kính trước" : "Đã tắt sấy kính trước";
            case REAR_DEFROST: return v == 1 ? "Đã bật sấy kính sau" : "Đã tắt sấy kính sau";
            case AUTO_HOLD: return v == 1 ? "Đã bật giữ phanh tự động" : "Đã tắt giữ phanh tự động";
            case WIRELESS: return v == 1 ? "Đã bật sạc không dây" : "Đã tắt sạc không dây";
            case AMBIENT: return v == 1 ? "Đã bật đèn viền" : "Đã tắt đèn viền";
            case AEB: return v == 1 ? "Đã bật phanh khẩn cấp" : "Đã tắt phanh khẩn cấp";
            case WINDOWS: case WINDOW_FL: case WINDOW_FR: case WINDOW_RL: case WINDOW_RR:
                return v == 0 ? "Đã đóng kính" : v == 100 ? "Đã hạ kính" : "Đã hé kính";
            case LINGER: return v == 0 ? "Đã tắt chờ khi rời xe" : "Đã bật chờ khi rời xe " + Snapshot.lingerName(v);
            case LOCK_SOUND: return v == 1 ? "Đã bật âm báo khóa xe" : "Đã tắt âm báo khóa xe";
            case GUIDE_LIGHT: return v > 0 ? "Đã bật đèn dẫn đường" : "Đã tắt đèn dẫn đường";
            case AMBIENT_DRIVE: return v == 1 ? "Đèn viền theo chế độ lái" : "Đã tắt đèn viền theo chế độ lái";
            case AMBIENT_HVAC: return v == 1 ? "Đèn viền theo điều hòa" : "Đã tắt đèn viền theo điều hòa";
            default: return "Xong";
        }
    }

    static boolean needsConfirm(VoiceIntent v) {
        return v.type == VoiceIntent.Type.LEAVE || v.type == VoiceIntent.Type.COMMAND
            && (v.kind == Commands.Kind.HOOD || v.kind == Commands.Kind.TRUNK || v.kind == Commands.Kind.LINGER && v.value > 0);
    }

    static void obey(String heard, VoiceIntent v, Snapshot car, Host h) {
        if (car == null) {
            h.answer("Chưa đọc được dữ liệu xe");
            return;
        }
        if (needsConfirm(v)) {
            h.confirm(v);
            return;
        }
        switch (v.type) {
            case COMMAND: h.send(v.kind, v.value); break;
            case STEP:
                // "nóng quá" khi điều hòa đang tắt: chỉnh số độ không có tác dụng.
                if ((v.kind == Commands.Kind.TEMP ? v.value < 0 : v.value > 0) && Boolean.FALSE.equals(car.flag(Signals.HVAC_POWER))) {
                    h.send(Commands.Kind.POWER, 1);
                    break;
                }
                Double now = v.kind == Commands.Kind.TEMP ? car.tempValue() : car.fanValue();
                int next = now == null ? 0 : (int) Math.round(now) + v.value;
                if (Commands.valid(v.kind, next)) h.send(v.kind, next);
                else h.answer("Không chỉnh thêm được");
                break;
            case EQ: h.answer(h.eq(v.value == 1)); break;
            case PRESET: h.answer(h.preset(v.value)); break;
            case ASK_BATTERY: h.answer("Pin còn " + car.soc().replace("%", " phần trăm") + ", đi được " + car.range()); break;
            case ASK_OUTSIDE: h.answer("Bên ngoài " + car.outside().replace("°C", " độ")); break;
            case ASK_OPEN: h.answer(open(car)); break;
            case CAMERA:
                h.camera();
                h.answer("Đang mở camera");
                break;
            case VOLUME: h.answer(h.volume(v.value)); break;
            case BRIGHT: h.answer(h.bright(v.value, false)); break;
            case BRIGHT_STEP: h.answer(h.bright(v.value, true)); break;
            case MUSIC:
                Player p = h.player();
                if (!p.usable()) {
                    h.answer("Chưa có nhạc để điều khiển");
                } else if (v.value == 1) {
                    p.next();
                    h.answer("Đã chuyển bài");
                } else if (v.value == -1) {
                    p.previous();
                    h.answer("Đã về bài trước");
                } else {
                    // Lúc nghe câu nói nhạc đang tạm ngắt nên không tin được trạng thái: luôn gửi lệnh. Luôn trả lời, không thì vòng sáng đứng mãi.
                    p.play(v.value == 2);
                    h.answer(v.value == 2 ? "Đang phát nhạc" : "Đã dừng nhạc");
                }
                break;
            case UNSUPPORTED: h.answer("Xe không cho đóng cốp bằng lệnh"); break;
            default:
                VoiceGuess.Found f = VoiceGuess.find(heard);
                if (f == null) h.ask(heard);
                else if (f.sure) obey(f.phrase, VoiceIntent.parse(f.phrase), car, h);
                else h.wonder(f.phrase);
                break;
        }
    }

    private static String open(Snapshot car) {
        String open = car.stillOpen();
        String w = car.openWindows();
        if (open.length() == 0 && w.length() == 0) {
            return Snapshot.NONE.equals(car.windows()) || Snapshot.NONE.equals(car.doors())
                ? "Chưa đọc đủ trạng thái cửa" : "Cửa, kính và cốp đã đóng hết";
        }
        return "Còn mở: " + open + (open.length() > 0 && w.length() > 0 ? ", " : "") + (w.length() > 0 ? "kính " + w : "");
    }
}
