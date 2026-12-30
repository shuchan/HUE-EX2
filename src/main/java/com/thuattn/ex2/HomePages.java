package com.thuattn.ex2;

import java.util.ArrayList;
import java.util.List;

/** Các trang vuốt được trong bốn ô của Trang chủ. Mỗi trang chỉ nằm ở một ô. */
final class HomePages {
    static final String[] CARDS = {"Ô trên trái", "Ô trên phải", "Ô dưới trái", "Ô dưới phải"};
    static final String DRIVE = "Lái xe", MUSIC = "Nhạc đang phát", CAR = "Hình xe", TRIP = "Chuyến đi này", CAMERA = "Camera quanh xe",
        MODES = "Chế độ lái", AIR = "Điều hòa", LAMP = "Đèn viền và độ sáng", KEYS = "Phím tắt", KEYS2 = "Phím tắt 2", APPS = "Ứng dụng",
        GLASS = "Kính và cốp", CLOCK = "Đồng hồ";
    static final String[] ALL = {DRIVE, MUSIC, CAR, TRIP, CAMERA, MODES, AIR, LAMP, KEYS, KEYS2, APPS, GLASS, CLOCK};
    static final String[] FIRST = {DRIVE + "\n" + MUSIC, CAR + "\n" + TRIP + "\n" + CAMERA, MODES + "\n" + AIR + "\n" + LAMP, KEYS + "\n" + KEYS2};
    /** Trang hợp với từng ô, đứng đầu danh sách thêm. */
    static final String[] FITS = {DRIVE + "\n" + MUSIC + "\n" + CLOCK + "\n" + TRIP, CAR + "\n" + TRIP + "\n" + CAMERA + "\n" + GLASS,
        MODES + "\n" + AIR + "\n" + LAMP + "\n" + GLASS, KEYS + "\n" + KEYS2 + "\n" + APPS + "\n" + MUSIC};

    private HomePages() { }

    /** Bỏ trang lạ và trang trùng, ô nào trống thì cho lại một trang. */
    static List<List<String>> resolve(List<List<String>> saved) {
        List<String> left = new ArrayList<String>();
        for (String s : ALL) left.add(s);
        List<List<String>> out = new ArrayList<List<String>>();
        for (List<String> card : saved) {
            List<String> one = new ArrayList<String>();
            for (String s : card) if (left.remove(s)) one.add(s);
            out.add(one);
        }
        for (int i = 0; i < out.size(); i++) {
            if (!out.get(i).isEmpty()) continue;
            String pick = null;
            for (String s : Look.lines(FIRST[i])) if (pick == null && left.contains(s)) pick = s;
            if (pick == null && !left.isEmpty()) pick = left.get(0);
            if (pick == null) {
                List<String> longest = out.get(0);
                for (List<String> o : out) if (o.size() > longest.size()) longest = o;
                pick = longest.remove(longest.size() - 1);
            }
            left.remove(pick);
            out.get(i).add(pick);
        }
        return out;
    }
}
