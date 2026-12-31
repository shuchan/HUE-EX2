package com.thuattn.ex2;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Một trang cài đặt: cột trái là các mục cùng nhóm, bên phải là từng dòng tùy chọn. */
final class FormPage {
    interface Flag {
        boolean get();
        void set(boolean v);
    }

    interface Label { String get(); }

    interface Menu { void open(int sub); }

    final LinearLayout view;
    private final Context context;
    private final LinearLayout body;
    private final List<Runnable> updates = new ArrayList<Runnable>();
    private boolean first = true;
    /** Trang của form trong Pager, để Tìm chức năng mở đúng chỗ. */
    int page;
    final String section;
    /** Tên và mô tả từng dòng, cùng thứ tự với rows. */
    final List<String[]> items = new ArrayList<String[]>();
    private final List<View> rows = new ArrayList<View>();
    /** Cùng thứ tự với items: Flag của công tắc, Runnable của nút, để điều khiển bằng giọng nói. */
    final List<Object> handles = new ArrayList<Object>();
    private ScrollView scroll;

    FormPage(Context c, String section, String[] subs, int current, final Menu menu) {
        context = c;
        this.section = section0(section, subs, current);
        view = new LinearLayout(c);
        LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(dp(8), dp(12), dp(20), 0);
        TextView title = Ui.text(c, section, 34, Ui.TEXT, true);
        title.setPadding(dp(14), 0, 0, dp(20));
        left.addView(title);
        for (int i = 0; i < subs.length; i++) {
            final int n = i;
            TextView t = Ui.text(c, subs[i], 22, Ui.TEXT, false);
            if (i == current) Ui.medium(t);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(14), 0, dp(12), 0);
            t.setCompoundDrawables(badge(subs[i]), null, null, null);
            t.setCompoundDrawablePadding(dp(16));
            t.setSingleLine();
            if (i == current) t.setBackground(Ui.shape(c, Ui.BUTTON, Ui.RADIUS));
            Ui.press(c, t, Ui.RADIUS);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { menu.open(n); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(72));
            p.bottomMargin = dp(6);
            left.addView(t, p);
        }
        if (subs.length > 0) view.addView(left, new LinearLayout.LayoutParams(dp(340), -1));
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        boolean bare = subs.length == 0;
        body.setPadding(bare ? 0 : dp(36), dp(12), bare ? 0 : dp(36), dp(12));
        scroll = new ScrollView(c);
        if (!bare) scroll.setBackground(Ui.shape(c, Ui.PANEL, Ui.CARD_RADIUS));
        scroll.addView(body);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(0, dp(6), dp(6), dp(6));
        view.addView(scroll, p);
    }

    private static final int GREEN = 0xFF30A14E, BLUE = 0xFF0A7AFF, ORANGE = 0xFFE8850C, RED = 0xFFE5383B, PURPLE = 0xFF9B51E0,
        PINK = 0xFFE0377A, TEAL = 0xFF1C93A8, GRAY = 0xFF77777C;
    /** Tên mục, biểu tượng, màu ô. */
    private static final Object[][] BADGES = {
        {"Chế độ lái", "m_drive", BLUE}, {"Điều hòa", "m_climate", TEAL}, {"Cửa và kính", "m_door", ORANGE}, {"Camera", "m_camera", GRAY},
        {"Ghi hình", "m_video", RED}, {"Bộ chỉnh âm", "m_eq", PURPLE}, {"Nhạc và âm lượng", "m_music", PINK},
        {"Nút vô lăng", "m_wheel", GRAY}, {"Giọng đọc", "m_speech", ORANGE}, {"CarPlay", "m_phone", GREEN},
        {"Hai app", "m_pair", BLUE}, {"Quản lý app", "m_manage", GRAY}, {"Kho app", "m_apps", GREEN}, {"Giao diện", "m_look", PINK}, {"Widget", "m_widget", BLUE},
        {"Thanh trên, dưới", "m_bars", TEAL}, {"Độ sáng và đèn viền", "sun", ORANGE}, {"Chung", "m_settings", BLUE}, {"Bảo trì, báo lỗi", "m_service", ORANGE},
        {"Giới thiệu", "m_info", GRAY}, {"Tín hiệu", "m_signal", PURPLE},
    };

    private android.graphics.drawable.Drawable badge(String sub) {
        for (Object[] b : BADGES) if (b[0].equals(sub)) return Ui.badge(context, (String) b[1], (Integer) b[2], 42);
        return null;
    }

    private int dp(int v) { return Ui.dp(context, v); }

    private static String section0(String section, String[] subs, int current) {
        return subs.length > current ? section + " › " + subs[current] : section;
    }

    /** Cuộn tới dòng thứ i và nháy nền để người dùng thấy. Gọi sau khi trang đã mở. */
    void reveal(int i) {
        if (i < 0 || i >= rows.size()) return;
        final View v = rows.get(i);
        scroll.post(new Runnable() {
            @Override public void run() {
                scroll.smoothScrollTo(0, Math.max(0, v.getTop() - dp(24)));
                v.setBackground(Ui.shape(context, Ui.BUTTON, Ui.RADIUS));
                v.postDelayed(new Runnable() {
                    @Override public void run() { v.setBackground(null); }
                }, 1500);
            }
        });
    }

    private void divider() {
        if (!first) {
            View d = new View(context);
            d.setBackgroundColor(Ui.BUTTON);
            body.addView(d, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        }
        first = false;
    }

    private LinearLayout row(String title, String about) {
        divider();
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(98));
        line.setPadding(0, dp(12), 0, dp(12));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(context, title, 25, Ui.TEXT, false));
        if (about.length() > 0) words.addView(Ui.text(context, about, 19, Ui.MUTED, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.rightMargin = dp(32);
        line.addView(words, p);
        body.addView(line);
        items.add(new String[]{title, about});
        rows.add(line);
        handles.add(null);
        return line;
    }

    /** Dòng vừa thêm chỉ hiện khi mục chính đang bật, cho menu ngắn. */
    FormPage only(final Flag on) {
        final View v = rows.get(rows.size() - 1);
        final View line = body.getChildAt(body.indexOfChild(v) - 1);
        updates.add(new Runnable() {
            @Override public void run() {
                int show = on.get() ? View.VISIBLE : View.GONE;
                v.setVisibility(show);
                line.setVisibility(show);
            }
        });
        return this;
    }

    /** Dòng chỉ để đọc, vẫn tìm được bằng nút Tìm và giọng nói. */
    FormPage info(String title, String about) {
        row(title, about);
        return this;
    }

    FormPage toggle(String title, String about, final Flag f) {
        LinearLayout line = row(title, about);
        handles.set(handles.size() - 1, f);
        final Ui.Toggle t = new Ui.Toggle(context);
        line.addView(t, new LinearLayout.LayoutParams(dp(92), dp(54)));
        line.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                f.set(!f.get());
                refresh();
            }
        });
        updates.add(new Runnable() {
            @Override public void run() { t.on(f.get()); }
        });
        return this;
    }

    FormPage action(String title, String about, final Label label, final Runnable go) {
        final Button b = Ui.button(context, label.get());
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                go.run();
                refresh();
            }
        });
        row(title, about).addView(b, new LinearLayout.LayoutParams(-2, dp(68)));
        handles.set(handles.size() - 1, new Runnable() {
            @Override public void run() { b.performClick(); }
        });
        updates.add(new Runnable() {
            @Override public void run() { set(b, label.get()); }
        });
        return this;
    }

    /** Nút hiện lựa chọn đang dùng, bấm là làm việc của chính nó. */
    <T extends Label & Runnable> FormPage action(String title, String about, T both) { return action(title, about, both, both); }

    interface Picture {
        /** null khi chưa có hình. */
        android.graphics.drawable.Drawable get();
    }

    interface Shade {
        /** Màu nền nút, 0 là màu thường. */
        int get();
    }

    /** Thêm hình bên trái, một dòng chữ tự cập nhật và màu nút cho dòng vừa thêm. */
    FormPage detail(final Picture picture, final Label label, final Shade shade) {
        LinearLayout line = (LinearLayout) rows.get(rows.size() - 1);
        final TextView t = Ui.text(context, "", 19, Ui.MARK, false);
        final Button b = (Button) line.getChildAt(line.getChildCount() - 1);
        ((LinearLayout) line.getChildAt(0)).addView(t);
        final android.widget.ImageView v = new android.widget.ImageView(context);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(68), dp(68));
        p.rightMargin = dp(24);
        line.addView(v, 0, p);
        updates.add(new Runnable() {
            @Override public void run() {
                int color = shade.get();
                b.setBackground(Ui.shape(context, color == 0 ? Ui.BUTTON : color, Ui.RADIUS));
                b.setTextColor(color == 0 ? Ui.TEXT : android.graphics.Color.WHITE);
                if (v.getDrawable() == null) v.setImageDrawable(picture.get());
                String s = label.get();
                set(t, s);
                t.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
        });
        return this;
    }

    /** Dòng chữ tự cập nhật, chỉ để đọc. */
    FormPage note(final Label label) {
        divider();
        final TextView t = Ui.text(context, "", 22, Ui.MARK, false);
        t.setPadding(0, dp(16), 0, dp(16));
        body.addView(t);
        updates.add(new Runnable() {
            @Override public void run() {
                String s = label.get();
                set(t, s);
                t.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
        });
        return this;
    }

    FormPage custom(View v) {
        divider();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(14), 0, dp(14));
        body.addView(v, p);
        return this;
    }

    private static void set(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    void refresh() {
        for (Runnable r : updates) r.run();
    }
}
