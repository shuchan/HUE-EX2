package com.thuattn.ex2;

import android.content.Context;
import android.graphics.PixelFormat;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Thẻ điều khiển nổi trên màn hình chính của xe: điều hòa, nhạc, chế độ lái, đồng hồ, pin... Kéo để dời.
 * Ẩn khi vào số R và khi HUE-EX2 đang mở. Gọi trên luồng giao diện.
 */
final class HomeCards {
    enum Kind {
        CLIMATE("Điều hòa", 580, 150), FAN("Tốc độ gió", 1230, 150), VOLUME("Âm lượng", 1230, 290), MUSIC("Phát nhạc", 580, 370),
        CLOCK("Đồng hồ", 1230, 430), WEATHER("Nhiệt độ ngoài trời", 1230, 590), BATTERY("Pin và quãng đường", 1230, 710), LIGHT("Độ sáng", 1230, 830),
        DRIVE("Chế độ lái", 580, 530), REGEN("Phanh tái sinh", 580, 640), WINDOW("Kính", 580, 750), KEYS("Nút nhanh", 580, 860);

        final String label;
        /** Chỗ mặc định, nằm trong vùng trống của màn hình chính 1920x1080. */
        final int x, y;

        Kind(String label, int x, int y) {
            this.label = label;
            this.x = x;
            this.y = y;
        }
    }

    interface Listener {
        void tap(QuickBar.Item i, int delta);
        /** -1 bài trước, 0 phát hoặc dừng, 1 bài sau. */
        void music(int which);
        void send(Commands.Kind k, int value);
        /** Độ sáng màn hình, tính bằng phần trăm. */
        void light(int delta);
    }

    private static final int OVERLAY = 2038;
    private static final float[] SCALE = {0.8f, 1f, 1.25f};
    private static final QuickBar.Item[] AIR = {QuickBar.Item.CLIMATE, QuickBar.Item.FACE, QuickBar.Item.FACE_FEET, QuickBar.Item.FEET,
        QuickBar.Item.FEET_GLASS, QuickBar.Item.GLASS, QuickBar.Item.REAR, QuickBar.Item.RECIRC};

    private final Context context;
    private final Look look;
    private final Listener listener;
    private final WindowManager windows;
    private final List<View> cards = new ArrayList<View>();
    private final Map<QuickBar.Item, TextView> numbers = new EnumMap<QuickBar.Item, TextView>(QuickBar.Item.class);
    private final Map<QuickBar.Item, ImageView> icons = new EnumMap<QuickBar.Item, ImageView>(QuickBar.Item.class);
    private static final QuickBar.Item[] QUICK = {QuickBar.Item.CAMERA, QuickBar.Item.PAIR, QuickBar.Item.TALK, QuickBar.Item.APPS, QuickBar.Item.DARK, QuickBar.Item.LOCK};
    /** Ba ô chọn của chế độ lái và phanh tái sinh. */
    private final Map<Kind, TextView[]> choices = new EnumMap<Kind, TextView[]>(Kind.class);
    private TextView song, date, light;
    private ImageView play;
    private boolean shown;
    private float scale = 1;

    HomeCards(Context c, Listener listener) {
        context = c;
        look = new Look(c);
        this.listener = listener;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    private String built;

    void sync() {
        String now = look.stamp("the-", "size");
        if (now.equals(built)) return;
        hide();
        built = now;
        scale = SCALE[look.size()];
        for (Kind k : Kind.values()) if (look.card(k)) add(k);
    }

    private int dp(int v) { return Ui.dp(context, v * scale); }

    private void add(final Kind k) {
        final WindowManager.LayoutParams p = new WindowManager.LayoutParams(-2, -2, OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = look.cardX(k);
        p.y = look.cardY(k);
        p.setTitle("HUE-EX2 " + k.label);
        Drag card = new Drag(context, windows, p) {
            @Override void dropped() { look.cardPlace(k, p.x, p.y); }
            @Override boolean locked() { return look.locked(); }
        };
        LinearLayout c = new LinearLayout(context);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12), dp(10), dp(12), dp(10));
        switch (k) {
            case CLIMATE:
                stepper(c, QuickBar.Item.TEMP, 72 * AIR.length);
                LinearLayout line = new LinearLayout(context);
                for (final QuickBar.Item i : AIR) {
                    ImageView v = key(line, i.icon, i.label, 72, new Runnable() {
                        @Override public void run() { listener.tap(i, 0); }
                    });
                    icons.put(i, v);
                }
                c.addView(line);
                break;
            case FAN: stepper(c, QuickBar.Item.FAN, 380); break;
            case VOLUME: stepper(c, QuickBar.Item.VOLUME, 380); break;
            case MUSIC: music(c); break;
            case CLOCK:
                TextView time = words(Snapshot.NONE, 76, Ui.TEXT);
                time.setIncludeFontPadding(false);
                time.setGravity(Gravity.CENTER);
                numbers.put(QuickBar.Item.CLOCK, time);
                c.addView(time, new LinearLayout.LayoutParams(dp(380), -2));
                date = words("", 24, Ui.TEXT);
                date.setGravity(Gravity.CENTER);
                c.addView(date, new LinearLayout.LayoutParams(-1, -2));
                break;
            case WEATHER: facts(c, QuickBar.Item.OUTSIDE); break;
            case BATTERY: facts(c, QuickBar.Item.SOC, QuickBar.Item.RANGE); break;
            case LIGHT:
                LinearLayout dim = new LinearLayout(context);
                dim.setGravity(Gravity.CENTER_VERTICAL);
                lightKey(dim, "left", "Độ sáng giảm", -10);
                LinearLayout sun = new LinearLayout(context);
                sun.setGravity(Gravity.CENTER);
                light = fact(sun, "sun");
                dim.addView(sun, new LinearLayout.LayoutParams(0, -1, 1));
                lightKey(dim, "right", "Độ sáng tăng", 10);
                c.addView(dim, new LinearLayout.LayoutParams(dp(380), dp(84)));
                break;
            case DRIVE: choose(c, k, Commands.Kind.DRIVE, Commands.DRIVE_NAMES); break;
            case REGEN: choose(c, k, Commands.Kind.REGEN, Commands.REGEN_NAMES); break;
            case WINDOW:
                LinearLayout glass = new LinearLayout(context);
                String[] does = {"Đóng hết", "Hé kính", "Mở hết"};
                int[] to = {0, 10, 100};
                for (int n = 0; n < 3; n++) {
                    final int v = to[n];
                    pill(glass, does[n], new Runnable() {
                        @Override public void run() { listener.send(Commands.Kind.WINDOWS, v); }
                    });
                }
                c.addView(glass);
                break;
            default:
                LinearLayout quick = new LinearLayout(context);
                for (final QuickBar.Item i : QUICK) {
                    key(quick, i.icon, i.label, 12 * AIR.length, new Runnable() {
                        @Override public void run() { listener.tap(i, 0); }
                    }).getDrawable().setTint(Ui.hue(i.icon));
                }
                c.addView(quick);
                break;
        }
        card.addView(c);
        card.setBackground(Ui.glass(context, look.clear()));
        card.setVisibility(shown ? View.VISIBLE : View.GONE);
        try {
            windows.addView(card, p);
            cards.add(card);
        } catch (RuntimeException e) {
            android.util.Log.w("HueEx2", "Không hiện được thẻ " + k, e);
        }
    }

    private TextView words(String s, int size, int color) {
        TextView t = Ui.text(context, s, Math.round(size * scale), color, true);
        t.setSingleLine();
        Ui.shadow(t);
        return t;
    }

    /** Biểu tượng và số, chỉ để xem. */
    private TextView fact(LinearLayout line, String icon) {
        ImageView v = new ImageView(context);
        v.setImageDrawable(Ui.icon(context, icon, Ui.hue(icon)));
        line.addView(v, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = words(Snapshot.NONE, 34, Ui.TEXT);
        t.setPadding(dp(8), 0, 0, 0);
        line.addView(t);
        return t;
    }

    private void facts(LinearLayout card, QuickBar.Item... items) {
        LinearLayout line = new LinearLayout(context);
        for (QuickBar.Item i : items) {
            LinearLayout one = new LinearLayout(context);
            one.setGravity(Gravity.CENTER);
            numbers.put(i, fact(one, i == QuickBar.Item.OUTSIDE ? "weather" : i.icon));
            line.addView(one, new LinearLayout.LayoutParams(0, -1, 1));
        }
        card.addView(line, new LinearLayout.LayoutParams(dp(380), dp(84)));
    }

    private void lightKey(LinearLayout line, String icon, String name, final int delta) {
        key(line, icon, name, 88, new Runnable() {
            @Override public void run() {
                listener.light(delta);
                showLight();
            }
        });
    }

    private void showLight() {
        int raw = android.provider.Settings.System.getInt(context.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128);
        light.setText(Math.round(raw / 2.55f) + "%");
    }

    private TextView pill(LinearLayout line, String name, final Runnable go) {
        TextView t = words(name, 26, Ui.TEXT);
        t.setGravity(Gravity.CENTER);
        Ui.press(context, t, Ui.RADIUS);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { go.run(); }
        });
        line.addView(t, new LinearLayout.LayoutParams(dp(24 * AIR.length), dp(76)));
        return t;
    }

    private void choose(LinearLayout card, Kind k, final Commands.Kind send, String[] names) {
        LinearLayout line = new LinearLayout(context);
        TextView[] all = new TextView[names.length];
        for (int n = 0; n < names.length; n++) {
            final int value = n + 1;
            all[n] = pill(line, names[n], new Runnable() {
                @Override public void run() { listener.send(send, value); }
            });
        }
        choices.put(k, all);
        card.addView(line);
    }

    /** Các mã xe chỉ cần đọc khi có widget dùng tới. */
    static List<Signals> signals(Look look) {
        List<Signals> out = new ArrayList<Signals>();
        if (look.card(Kind.DRIVE)) {
            out.add(Signals.DRIVE_MODE);
            out.add(Signals.DRIVE_MODE_ALT);
        }
        if (look.card(Kind.REGEN)) out.add(Signals.REGEN);
        return out;
    }

    private void stepper(LinearLayout card, final QuickBar.Item i, int width) {
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        arrow(line, "left", i, -1);
        LinearLayout middle = new LinearLayout(context);
        middle.setGravity(Gravity.CENTER);
        ImageView v = new ImageView(context);
        v.setImageDrawable(Ui.icon(context, i.icon, Ui.hue(i.icon)));
        middle.addView(v, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = words(Snapshot.NONE, 38, Ui.TEXT);
        t.setPadding(dp(8), 0, 0, 0);
        middle.addView(t);
        line.addView(middle, new LinearLayout.LayoutParams(0, -1, 1));
        arrow(line, "right", i, 1);
        numbers.put(i, t);
        card.addView(line, new LinearLayout.LayoutParams(dp(width), dp(84)));
    }

    private void arrow(LinearLayout line, String icon, final QuickBar.Item i, final int delta) {
        key(line, icon, i.label + (delta < 0 ? " giảm" : " tăng"), 88, new Runnable() {
            @Override public void run() { listener.tap(i, delta); }
        });
    }

    private void music(LinearLayout card) {
        song = words("", 22, Ui.TEXT);
        ((Ui.Words) song).name = true;
        song.setEllipsize(TextUtils.TruncateAt.END);
        song.setGravity(Gravity.CENTER);
        card.addView(song, new LinearLayout.LayoutParams(dp(72 * AIR.length), -2));
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER);
        String[] names = {"Bài trước", "Phát hoặc dừng", "Bài sau"};
        String[] pictures = {"prev", "play", "next"};
        for (int n = 0; n < 3; n++) {
            final int which = n - 1;
            ImageView v = key(line, pictures[n], names[n], 120, new Runnable() {
                @Override public void run() { listener.music(which); }
            });
            if (n == 1) play = v;
        }
        card.addView(line);
    }

    private ImageView key(LinearLayout line, String icon, String name, int width, final Runnable go) {
        ImageView v = new ImageView(context);
        v.setImageDrawable(Ui.icon(context, icon, Ui.TEXT));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setPadding(0, dp(16), 0, dp(16));
        v.setContentDescription(Lang.t(name));
        Ui.press(context, v, Ui.RADIUS);
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { go.run(); }
        });
        line.addView(v, new LinearLayout.LayoutParams(dp(width), dp(76)));
        return v;
    }

    void visible(boolean v) {
        shown = v;
        for (View c : cards) c.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    void update(Snapshot s, int[] volume, Player player) {
        boolean on = Boolean.TRUE.equals(s.flag(Signals.HVAC_POWER));
        for (Map.Entry<QuickBar.Item, TextView> e : numbers.entrySet()) {
            String v = QuickBar.value(e.getKey(), s, on, volume);
            if (!v.contentEquals(e.getValue().getText())) e.getValue().setText(v);
        }
        for (Map.Entry<QuickBar.Item, ImageView> e : icons.entrySet()) {
            boolean lit = !e.getKey().state() || QuickBar.lit(e.getKey(), s, on);
            if (Boolean.valueOf(lit).equals(e.getValue().getTag())) continue;
            e.getValue().setTag(lit);
            e.getValue().setImageDrawable(Ui.icon(context, e.getKey().icon(lit), lit ? Ui.hue(e.getKey().icon) : Ui.MUTED));
        }
        for (Map.Entry<Kind, TextView[]> e : choices.entrySet()) {
            boolean drive = e.getKey() == Kind.DRIVE;
            String now = drive ? s.driveMode() : s.regen();
            String[] names = drive ? Commands.DRIVE_NAMES : Commands.REGEN_NAMES;
            for (int n = 0; n < names.length; n++) e.getValue()[n].setTextColor(names[n].equals(now) ? Ui.MARK : Ui.TEXT);
        }
        if (date != null) {
            String day = QuickBar.viDate(new java.util.Date());
            if (!day.contentEquals(date.getText())) date.setText(day);
        }
        if (light != null) showLight();
        if (song == null) return;
        if (!player.title.contentEquals(song.getText())) song.setText(player.title);
        play.getDrawable().setTint(player.playing ? Ui.MARK : Ui.TEXT);
    }

    void hide() {
        built = null;
        for (View c : cards) windows.removeView(c);
        cards.clear();
        numbers.clear();
        icons.clear();
        choices.clear();
        song = date = light = null;
        play = null;
    }

    /** Khung kéo được: chạm là bấm nút bên trong, kéo quá 16 dp mới dời cả thẻ. */
    private abstract static class Drag extends FrameLayout {
        private final WindowManager windows;
        private final WindowManager.LayoutParams place;
        private float x, y;
        private int startX, startY;
        private boolean moved;

        Drag(Context c, WindowManager windows, WindowManager.LayoutParams place) {
            super(c);
            this.windows = windows;
            this.place = place;
        }

        abstract void dropped();
        abstract boolean locked();

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                x = e.getRawX();
                y = e.getRawY();
                startX = place.x;
                startY = place.y;
                moved = false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !locked()) {
                moved |= Math.hypot(e.getRawX() - x, e.getRawY() - y) > Ui.dp(getContext(), 16);
            }
            return moved;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !locked()) {
                moved |= Math.hypot(e.getRawX() - x, e.getRawY() - y) > Ui.dp(getContext(), 16);
                if (moved) {
                    // Giữ thẻ nằm trong màn hình để luôn kéo lại được.
                    android.util.DisplayMetrics d = getResources().getDisplayMetrics();
                    place.x = Math.max(0, Math.min(d.widthPixels - getWidth(), startX + Math.round(e.getRawX() - x)));
                    place.y = Math.max(0, Math.min(d.heightPixels - getHeight(), startY + Math.round(e.getRawY() - y)));
                    windows.updateViewLayout(this, place);
                }
            } else if (moved && (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)) {
                moved = false;
                dropped();
            }
            return true;
        }
    }
}
