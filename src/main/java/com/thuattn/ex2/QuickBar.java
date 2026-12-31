package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.EnumSet;
import java.util.EnumMap;
import java.util.Collections;
import java.util.Locale;

/**
 * Thanh trên và thanh dưới của HUE-EX2, phủ đúng lên hai thanh gốc của xe. Không sửa hệ thống: tắt là thanh gốc hiện lại.
 * Cửa sổ loại NAVIGATION_BAR_PANEL nằm trên thanh gốc, cần chữ ký platform (INTERNAL_SYSTEM_WINDOW, STATUS_BAR_SERVICE).
 * Gọi trên luồng giao diện.
 */
final class QuickBar {
    enum Item {
        HOME("Màn hình chính", "home"), BACK("Quay lại", "back"), OPEN("HUE-EX2", "car"), APPS("Tất cả ứng dụng", "grid"),
        TEMP("Nhiệt độ", "temp"), FAN("Quạt gió", "fan"), VOLUME("Âm lượng", "volume"),
        CLIMATE("Bật tắt điều hòa", "ac"), FACE("Gió mặt", "face"), FACE_FEET("Gió mặt và chân", "face_feet"),
        FEET("Gió chân", "feet"), FEET_GLASS("Gió chân và kính", "feet_glass"),
        RECIRC("Gió trong", "recirc"), GLASS("Sấy kính trước", "glass"), REAR("Sấy kính sau", "rear"),
        PAIR("Mở 2 app", "pair"), CAMERA("Camera 360", "camera"), GLASS_UP("Đóng hết kính", "window_up"), DRIVE("Đổi chế độ lái", "sport"), REGEN("Đổi phanh tái sinh", "regen"),
        CHARGE("Sạc không dây", "charge"), HOLD("Auto Hold", "hold"), LAMP("Đèn viền", "ambient"), LIGHT("Độ sáng", "sun"),
        PREV("Bài trước", "prev"), PLAY("Phát, dừng nhạc", "play"), NEXT("Bài sau", "next"), CARPLAY("Mở CarPlay", "m_phone"), TALK("Nói", "mic"), LOCK("Khóa trẻ em", "lock"), DARK("Tắt màn hình", "dark"),
        BLUETOOTH("Bluetooth", "bluetooth"), HOTSPOT("Hotspot CarPlay", "hotspot"), WIFI("Wi-Fi", "wifi"),
        CLOCK("Giờ", "clock"), OUTSIDE("Nhiệt độ ngoài trời", "temp"), AUX("Ắc quy 12V", "battery"),
        SOC("Pin", "battery"), RANGE("Quãng đường còn lại", "route"),
        CPU("CPU đang bận", "cpu"), RAM("RAM đã dùng", "ram"), HEAT("Nhiệt độ CPU", "temp"), TRIP("Quãng đường chuyến này", "route"), USED("Pin đã dùng", "battery"), IP("IP Wi-Fi", "wifi");

        final String label;
        final String icon;

        Item(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }

        boolean stepper() { return this == TEMP || this == FAN || this == VOLUME || this == LIGHT; }

        boolean radio() { return this == WIFI || this == BLUETOOTH || this == HOTSPOT; }

        /** Có bật và tắt; widget tô xám khi đang tắt. */
        boolean state() { return radio() || this == RECIRC || this == GLASS || this == REAR || this == CLIMATE || vent(this) != 0; }

        /** Chỉ hiện chữ, bấm không làm gì. */
        boolean info() { return ordinal() >= CLOCK.ordinal(); }

        /** Như app điều hòa gốc: gió trong là mũi tên vòng trong xe, gió ngoài là mũi tên đi vào xe. */
        String icon(boolean lit) { return this == RECIRC && !lit ? "fresh" : icon; }

        static Item of(String name) {
            for (Item i : values()) if (i.name().equals(name)) return i;
            return null;
        }
    }

    interface Listener {
        /** delta: -1, 1 khi bấm mũi tên; 0 khi bấm vào chính nút. */
        void tap(Item i, int delta);
    }

    static final int BOTTOM = 0, TOP = 1, MAX = 14;
    static final String APP = "app:";
    static final String[] DEFAULTS = {
        "OPEN\nAPPS\nCAMERA\nTEMP\nFAN\nVOLUME\nRECIRC\nPAIR",
        "CLOCK\nOUTSIDE\nSOC\nRANGE\nAUX\nBLUETOOTH\nHOTSPOT\nCPU\nRAM\nWIFI\nIP"};
    /** WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL, bị ẩn trong SDK. */
    static final int PANEL = 2024;
    private static final int OVERLAY = 2038;
    /** Chiều cao thanh gốc đo từ ảnh chụp trên xe 1121, dùng khi hệ thống không trả lời. */
    private static final int[] HEIGHTS = {112, 72};

    private static final class Cell {
        final Item item;
        final ImageView icon;
        final TextView text;

        Cell(Item item, ImageView icon, TextView text) {
            this.item = item;
            this.icon = icon;
            this.text = text;
        }
    }

    private final Context context;
    private final Look look;
    private final Listener listener;
    private final WindowManager windows;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final View[] bars = new View[2];
    /** Mũi tên nhỏ còn lại khi thanh đang ẩn, chạm để hiện lại. */
    private final View[] handles = new View[2];
    private static QuickBar live;
    private final boolean[] lifted = new boolean[2];
    private final boolean[] immersive = new boolean[2];
    private final List<Cell> cells = new ArrayList<Cell>();
    private boolean reversing;

    QuickBar(Context c, Listener listener) {
        context = c;
        look = new Look(c);
        this.listener = listener;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        live = this;
    }

    /** HUE-EX2 vừa hiện hoặc vừa khuất: đổi hình nút mở app ngay, không chờ vòng đọc xe. */
    static void appChanged() {
        if (live != null) live.openIcons();
    }

    private void openIcons() {
        for (Cell c : cells) if (c.item == Item.OPEN) openIcon(c.icon);
    }

    /** Màn hình chính của xe, hoặc CarPlay, Android Auto đang ở trên cùng. */
    private boolean atHome, projecting;
    /** CarPlay đang nối, có dây hay không dây. */
    private volatile boolean carPlay;

    void front(boolean home, boolean projection) {
        if (home == atHome && projection == projecting) return;
        atHome = home;
        projecting = projection;
        openIcons();
    }

    Item target() { return target(MainActivity.visible, atHome, projecting, carPlay); }

    /** Nút ngôi nhà: đang ở HUE-EX2 mà CarPlay đã nối thì mở CarPlay; ở màn hình chính hoặc CarPlay thì mở HUE-EX2; còn lại là về màn hình chính. */
    static Item target(boolean own, boolean home, boolean projecting, boolean carPlay) {
        if (own) return carPlay ? Item.CARPLAY : Item.HOME;
        return home || projecting ? Item.OPEN : Item.HOME;
    }

    /** Hiện lại thanh đang ẩn bằng mũi tên. */
    static void unhide() {
        if (live == null) return;
        live.lifted[0] = live.lifted[1] = false;
        live.apply();
    }

    private void openIcon(ImageView v) {
        Item to = target();
        if (to == v.getTag()) return;
        v.setTag(to);
        v.setImageDrawable(to == Item.OPEN ? context.getApplicationInfo().loadIcon(context.getPackageManager()) : Ui.icon(context, to.icon, Ui.TEXT));
        v.setContentDescription(Lang.t(to == Item.OPEN ? "Mở HUE-EX2" : to.label));
    }

    /** Hình đang hiện được dựng từ lựa chọn nào; dựng lại khi không đổi thì hai thanh nháy. */
    private String built;

    void sync() {
        Rect insets = insets();
        String now = look.stamp("thanh-", "icon-") + insets.toShortString();
        for (int i = 0; i < 2; i++) for (String id : look.icons(i)) {
            if (id.startsWith(APP)) now += context.getPackageManager().getLaunchIntentForPackage(id.substring(APP.length())) != null;
        }
        if (now.equals(built)) {
            apply();
            return;
        }
        hide();
        built = now;
        for (int i = 0; i < 2; i++) if (look.bar(i)) show(i, i == TOP ? insets.top : insets.bottom);
        apply();
    }

    /** Khi lùi phải nhường toàn bộ màn hình cho camera. */
    void reversing(boolean v) {
        if (v == reversing) return;
        reversing = v;
        apply();
    }

    private void apply() {
        for (int i = 0; i < 2; i++) {
            boolean covered = reversing || ChildLock.isDark() || immersive[i];
            if (bars[i] != null) bars[i].setVisibility(covered || lifted[i] ? View.GONE : View.VISIBLE);
            if (handles[i] != null) handles[i].setVisibility(covered || !lifted[i] ? View.GONE : View.VISIBLE);
        }
    }

    private Rect insets() {
        Rect r = new Rect();
        try {
            Object wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
            wm.getClass().getMethod("getStableInsets", int.class, Rect.class).invoke(wm, 0, r);
        } catch (Throwable t) {
            Log.w("HueEx2", "Không đọc được chiều cao thanh gốc", t);
        }
        if (r.bottom <= 0) r.bottom = HEIGHTS[BOTTOM];
        if (r.top <= 0) r.top = HEIGHTS[TOP];
        return r;
    }

    /** Đang dựng thanh trên: giờ thật to, mọi thứ khác nhỏ lại. */
    private boolean small;

    private void show(final int which, int height) {
        small = which == TOP;
        LinearLayout line = which == TOP ? new Pull(context) : new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBackgroundColor(Ui.BG);
        line.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 16), 0);
        // Luôn có, không xóa được: đường lui về thanh gốc để dùng các nút HUE-EX2 không có.
        ImageView hide = icon(line, Ui.icon(context, "down", Ui.MUTED), height, 0.6f);
        if (which == TOP) hide.setRotation(180);
        hide.setContentDescription(Lang.t("Ẩn thanh, hiện thanh gốc"));
        hide.setOnClickListener(lift(which, true));
        for (String id : look.icons(which)) {
            Item i = Item.of(id);
            if (i != null) add(line, i, height);
            else if (id.startsWith(APP)) app(line, id.substring(APP.length()), height);
        }
        // Video hay bản đồ toàn màn hình ẩn thanh gốc thì thanh này cũng ẩn.
        line.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            @Override public void onSystemUiVisibilityChange(int v) {
                immersive[which] = (v & (which == TOP ? View.SYSTEM_UI_FLAG_FULLSCREEN : View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)) != 0;
                apply();
            }
        });
        if (place(line, which, -1, height, 0, "thanh ")) bars[which] = line;
        ImageView back = new ImageView(context);
        back.setImageDrawable(Ui.icon(context, "down", Ui.TEXT));
        if (which == BOTTOM) back.setRotation(180);
        back.setAlpha(0.7f);
        back.setBackground(Ui.shape(context, Ui.CARD, Ui.RADIUS));
        back.setContentDescription(Lang.t("Hiện lại thanh HUE-EX2"));
        back.setOnClickListener(lift(which, false));
        back.setVisibility(View.GONE);
        // Nằm sát ngoài thanh gốc để không che nút nào của nó.
        if (place(back, which, Ui.dp(context, 88), Ui.dp(context, 48), height, "mũi tên ")) handles[which] = back;
    }

    /** Thanh trên phủ kín chỗ vuốt của xe: nhận ra cái vuốt xuống rồi vuốt lại y như vậy trên thanh gốc, để bảng của xe mở ra. */
    private final class Pull extends LinearLayout {
        private float x, y;

        Pull(Context c) { super(c); }

        private boolean down(MotionEvent e) { return e.getY() - y > getHeight() / 3f && e.getY() - y > Math.abs(e.getX() - x); }

        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                x = e.getX();
                y = e.getY();
            }
            return e.getActionMasked() == MotionEvent.ACTION_MOVE && down(e);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && down(e)) pull(this, x);
            return true;
        }
    }

    private void pull(final View bar, final float x) {
        final WindowManager.LayoutParams p = (WindowManager.LayoutParams) bar.getLayoutParams();
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        windows.updateViewLayout(bar, p);
        new Thread("vuot-xuong") {
            @Override public void run() {
                boolean ok = true;
                try {
                    // Chờ cửa sổ nhận cờ mới, không thì cái vuốt lại rơi vào chính thanh này.
                    sleep(100);
                    long start = SystemClock.uptimeMillis();
                    for (int i = 0; i <= 15; i++) {
                        inject(start, i == 0 ? MotionEvent.ACTION_DOWN : i == 15 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE, x, 4 + i * 40);
                        sleep(12);
                    }
                } catch (Exception e) {
                    Log.w("HueEx2", "Không vuốt được thanh gốc", e);
                    ok = false;
                }
                final boolean done = ok;
                ui.post(new Runnable() {
                    @Override public void run() {
                        p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                        if (bars[TOP] != bar) return;
                        windows.updateViewLayout(bar, p);
                        // Không vuốt hộ được thì nhường chỗ cho thanh gốc như bấm mũi tên.
                        if (!done) lift(TOP, true).onClick(bar);
                    }
                });
            }
        }.start();
    }

    private static void inject(long start, int action, float x, float y) throws Exception {
        MotionEvent e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        Class<?> im = Class.forName("android.hardware.input.InputManager");
        im.getMethod("injectInputEvent", InputEvent.class, int.class).invoke(im.getMethod("getInstance").invoke(null), e, 0);
        e.recycle();
    }

    private View.OnClickListener lift(final int which, final boolean up) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                // Không có mũi tên để hiện lại thì không ẩn.
                lifted[which] = up && handles[which] != null;
                apply();
            }
        };
    }

    /** offset: khoảng cách tới mép màn hình. */
    private boolean place(View v, int which, int width, int height, int offset, String title) {
        for (int type : new int[]{PANEL, OVERLAY}) {
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, height, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | (type == PANEL ? WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS : 0),
                offset == 0 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT);
            p.gravity = (which == TOP ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START;
            p.y = offset;
            p.setTitle("HUE-EX2 " + title + (which == TOP ? "trên" : "dưới"));
            try {
                windows.addView(v, p);
                return true;
            } catch (RuntimeException e) {
                // Đầu xe không cho đè thanh gốc: đặt sát bên cạnh thanh gốc.
                Log.w("HueEx2", "Không đặt được thanh loại " + type, e);
            }
        }
        return false;
    }

    private void add(LinearLayout line, Item i, int height) {
        if (!i.stepper() && !i.info()) {
            ImageView v = icon(line, Ui.icon(context, i.icon, Ui.TEXT), height, 1);
            v.setContentDescription(Lang.t(i.label));
            Ui.press(context, v, 28);
            v.setOnClickListener(tap(i, 0));
            cells.add(new Cell(i, v, null));
            if (i == Item.OPEN) openIcon(v);
            return;
        }
        LinearLayout group = new LinearLayout(context);
        if (i.stepper()) arrow(group, "left", i, -1, height);
        LinearLayout middle = new LinearLayout(context);
        middle.setGravity(Gravity.CENTER);
        ImageView v = new ImageView(context);
        v.setImageDrawable(Ui.icon(context, i.icon, i.info() ? Ui.MUTED : Ui.MARK));
        int size = Math.round(height * (small ? 0.28f : 0.4f));
        // Giờ và nhiệt độ ngoài trời ở thanh trên: chữ to, dòng nhỏ ngay bên dưới.
        boolean two = i == Item.CLOCK || small && i == Item.OUTSIDE;
        if (two && i == Item.OUTSIDE) {
            size = height / 2;
            v.setImageDrawable(Ui.icon(context, "weather", Ui.TEXT));
        }
        if (i != Item.CLOCK) middle.addView(v, new LinearLayout.LayoutParams(size, size));
        TextView t = Ui.text(context, Snapshot.NONE, 0, Ui.TEXT, true);
        if (two) {
            group.setPadding(Ui.dp(context, 8), 0, Ui.dp(context, 16), 0);
            group.addView(middle, new LinearLayout.LayoutParams(-2, -1));
            line.addView(group, new LinearLayout.LayoutParams(-2, -1));
            stack(middle, t, i, height);
            cells.add(new Cell(i, v, t));
            return;
        }
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * (small ? 0.29f : i.stepper() ? 0.32f : i == Item.IP ? 0.3f : 0.42f));
        t.setSingleLine();
        if (i == Item.IP) t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(context, 4), 0, 0, 0);
        middle.addView(t);
        // Bấm vào số nhiệt độ là bật hoặc tắt điều hòa.
        if (i == Item.TEMP) middle.setOnClickListener(tap(i, 0));
        group.addView(middle, new LinearLayout.LayoutParams(0, -1, 1));
        if (i.stepper()) arrow(group, "right", i, 1, height);
        line.addView(group, new LinearLayout.LayoutParams(0, -1, i.stepper() ? 2.3f : i == Item.IP ? 2f : 1.5f));
        cells.add(new Cell(i, v, t));
    }

    /** Chữ to ở trên, dòng nhỏ ở dưới; dòng nhỏ của giờ là thứ ngày tháng, rộng gần bằng giờ. */
    private void stack(LinearLayout middle, TextView big, Item i, int height) {
        boolean clock = i == Item.CLOCK;
        TextView under = Ui.text(context, clock ? viDate(new Date()) : "Ngoài trời", 0, clock ? Ui.TEXT : Ui.MUTED, clock);
        float[] sizes = {clock ? 0.64f : 0.4f, clock ? 0.235f : 0.22f};
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        TextView[] both = {big, under};
        for (int n = 0; n < 2; n++) {
            both[n].setTextSize(TypedValue.COMPLEX_UNIT_PX, height * sizes[n]);
            both[n].setIncludeFontPadding(false);
            both[n].setSingleLine();
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            // Phông chừa chỗ trống dưới chữ số: kéo dòng dưới lên cho sát.
            if (n == 1) p.topMargin = -Math.round(height * sizes[0] * 0.17f);
            column.addView(both[n], p);
        }
        if (clock) big.setTag(under);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        if (!clock) p.leftMargin = Ui.dp(context, 12);
        middle.addView(column, p);
    }

    private void arrow(LinearLayout group, String name, Item i, int delta, int height) {
        ImageView v = new ImageView(context);
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        v.setImageDrawable(Ui.icon(context, name, Ui.TEXT));
        v.setContentDescription(Lang.t(i.label + (delta < 0 ? " giảm" : " tăng")));
        Ui.press(context, v, 28);
        v.setOnClickListener(tap(i, delta));
        group.addView(v, new LinearLayout.LayoutParams(Math.max(Ui.dp(context, 56), height / 2), -1));
    }

    private void app(LinearLayout line, String pkg, int height) {
        final Intent go = context.getPackageManager().getLaunchIntentForPackage(pkg);
        if (go == null) return;
        try {
            ImageView v = icon(line, context.getPackageManager().getApplicationIcon(pkg), height, 1);
            v.setContentDescription(pkg);
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { context.startActivity(go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            });
        } catch (PackageManager.NameNotFoundException e) {
            Log.w("HueEx2", "App vừa bị gỡ: " + pkg);
        }
    }

    private ImageView icon(LinearLayout line, Drawable d, int height, float weight) {
        ImageView v = new ImageView(context);
        v.setImageDrawable(d);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = height * 27 / 100;
        v.setPadding(0, pad, 0, pad);
        line.addView(v, new LinearLayout.LayoutParams(0, -1, weight));
        return v;
    }

    private View.OnClickListener tap(final Item i, final int delta) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { listener.tap(i, delta); }
        };
    }

    /** volume: {mức, tối đa} hoặc null. */
    void update(Snapshot s, int[] volume) {
        boolean on = Boolean.TRUE.equals(s.flag(Signals.HVAC_POWER));
        for (Cell c : cells) {
            if (c.text != null) {
                if (c.item == Item.CLOCK) {
                    Date now = new Date();
                    TextView date = (TextView) c.text.getTag();
                    String time = new SimpleDateFormat("HH:mm", Locale.US).format(now), day = viDate(now);
                    if (!time.contentEquals(c.text.getText())) c.text.setText(time);
                    if (!day.contentEquals(date.getText())) date.setText(day);
                    continue;
                }
                String v = extra.containsKey(c.item) ? extra.get(c.item) : value(c.item, s, on, volume);
                // Chưa nối Wi-Fi hay điện thoại thì nhường chỗ cho các ô khác.
                if (c.item == Item.IP) ((View) c.text.getParent().getParent()).setVisibility(v.length() == 0 ? View.GONE : View.VISIBLE);
                if (!v.contentEquals(c.text.getText())) c.text.setText(v);
                continue;
            }
            if (c.item == Item.OPEN) {
                openIcon(c.icon);
                continue;
            }
            String pic = pic(c.item, s);
            if (pic != null) {
                if (pic.equals(c.icon.getTag())) continue;
                c.icon.setTag(pic);
                c.icon.setImageDrawable(Ui.icon(context, pic, Ui.TEXT));
                continue;
            }
            boolean lit = c.item.radio() ? radioOn(context, c.item) : lit(c.item, s, on);
            if (Boolean.valueOf(lit).equals(c.icon.getTag())) continue;
            c.icon.setTag(lit);
            c.icon.setImageDrawable(Ui.icon(context, c.item.icon(lit), lit ? Ui.MARK : Ui.TEXT));
        }
    }

    static String value(Item i, Snapshot s, boolean on, int[] volume) {
        switch (i) {
            case TEMP: return on ? s.setpoint().replace("°C", "°") : s.flag(Signals.HVAC_POWER) == null ? Snapshot.NONE : "OFF";
            case FAN: return s.fan();
            case VOLUME: return volume == null ? Snapshot.NONE : String.valueOf(volume[0]);
            case CLOCK: return new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
            case OUTSIDE: return s.outside();
            case AUX: return s.auxBattery();
            case SOC: return s.soc();
            case RANGE: return s.range();
            default: return "";
        }
    }

    /** Calendar.DAY_OF_WEEK: 1 = Chủ nhật. */
    private static final String[] WEEKDAYS = {"CN", "T2", "T3", "T4", "T5", "T6", "T7"};

    static String viDate(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(d);
    }

    /** Có điện thoại nối Bluetooth (CarPlay, Android Auto hay nhạc) thì hiện tên nó thay cho IP. */
    /** Chữ không lấy từ tín hiệu xe. */
    private volatile Map<Item, String> extra = new EnumMap<Item, String>(Item.class);
    private volatile boolean playing;

    /** Hình của nút đổi theo trạng thái; null nếu nút chỉ sáng hoặc tắt. */
    private String pic(Item i, Snapshot s) {
        if (i == Item.PLAY) return playing ? "pause" : "play";
        if (i != Item.DRIVE) return null;
        String m = s.driveMode();
        return m.equals("Eco") ? "eco" : m.equals("Comfort") ? "comfort" : "sport";
    }

    /** Các ô đang có trên hai thanh. */
    private Set<Item> shown() {
        Set<Item> all = EnumSet.noneOf(Item.class);
        for (int i = 0; i < 2; i++) if (look.bar(i)) for (String id : look.icons(i)) if (Item.of(id) != null) all.add(Item.of(id));
        return all;
    }

    /** Tín hiệu xe cần đọc thêm; mỗi lần đọc đều tốn CPU nên chỉ đọc cho ô đang có. */
    Set<Signals> needs() {
        Set<Signals> all = EnumSet.noneOf(Signals.class);
        for (Item i : shown()) {
            if (i == Item.TRIP || i == Item.USED) Collections.addAll(all, Signals.ODO, Signals.SOC);
            if (i == Item.DRIVE) all.add(Signals.DRIVE_MODE);
            Commands.Kind k = toggle(i);
            if (k != null) all.add(k.check);
        }
        return all;
    }

    static Commands.Kind toggle(Item i) {
        return i == Item.CHARGE ? Commands.Kind.WIRELESS : i == Item.HOLD ? Commands.Kind.AUTO_HOLD : i == Item.LAMP ? Commands.Kind.AMBIENT : null;
    }

    /** Hỏi hệ thống có thể chậm: gọi trên luồng nền. */
    void ask(Snapshot s) {
        carPlay = Phone.carPlay(context);
        Map<Item, String> m = new EnumMap<Item, String>(Item.class);
        for (Item i : shown()) {
            switch (i) {
                case IP:
                    String name = btName();
                    // CarPlay không dây chạy là app gốc tắt Bluetooth, nên lấy tên đã nhớ.
                    Memory known = new Memory(context);
                    if (name != null) known.phoneName(name);
                    else if (known.phoneName().length() > 0 && Phone.look(context).connected) name = known.phoneName();
                    m.put(i, name != null ? name : ip());
                    break;
                case CPU: m.put(i, Load.cpu(context)); break;
                case RAM: m.put(i, Load.ram(context)); break;
                case HEAT: m.put(i, Load.heat(context)); break;
                case LIGHT: m.put(i, Math.round(android.provider.Settings.System.getInt(context.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 2.55f) + "%"); break;
                case TRIP: m.put(i, new Trip(context).text(s)[0]); break;
                case USED: m.put(i, new Trip(context).text(s)[2]); break;
                case PLAY: playing = Player.now(context).playing; break;
                default: break;
            }
        }
        extra = m;
    }

    @SuppressWarnings("MissingPermission")
    private String btName() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null || !a.isEnabled()) return null;
            for (BluetoothDevice d : a.getBondedDevices()) {
                if (Boolean.TRUE.equals(BluetoothDevice.class.getMethod("isConnected").invoke(d))) {
                    String n = d.getName();
                    if (n != null && n.length() > 0) return n;
                }
            }
        } catch (Throwable t) {
            Log.w("HueEx2", "Không đọc được tên điện thoại Bluetooth", t);
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private String ip() {
        try {
            android.net.wifi.WifiInfo w = ((android.net.wifi.WifiManager) context.getSystemService(Context.WIFI_SERVICE)).getConnectionInfo();
            return w == null ? "" : ip(w.getIpAddress());
        } catch (RuntimeException e) {
            return "";
        }
    }

    static boolean radioOn(Context c, Item i) {
        if (i == Item.HOTSPOT) return WirelessCarPlay.hotspot(c);
        if (i == Item.WIFI) return ((android.net.wifi.WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).isWifiEnabled();
        android.bluetooth.BluetoothAdapter b = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        return b != null && b.isEnabled();
    }

    /** WifiInfo xếp byte thấp trước; 0 là chưa nối. */
    static String ip(int v) {
        return v == 0 ? "" : (v & 255) + "." + (v >> 8 & 255) + "." + (v >> 16 & 255) + "." + (v >>> 24);
    }

    static boolean lit(Item i, Snapshot s, boolean on) {
        switch (i) {
            case CLIMATE: return on;
            case CHARGE: return Boolean.TRUE.equals(s.wireless());
            case HOLD: return Boolean.TRUE.equals(s.autoHold());
            case LAMP: return Boolean.TRUE.equals(s.flag(Signals.AMBIENT));
            case RECIRC: return Boolean.TRUE.equals(s.flag(Signals.HVAC_RECIRC));
            case GLASS: return Boolean.TRUE.equals(s.flag(Signals.DEFROST_FRONT));
            case REAR: return Boolean.TRUE.equals(s.flag(Signals.DEFROST_REAR));
            default: return on && vent(i) != 0 && s.vent() != null && s.vent() == vent(i);
        }
    }

    /** Giá trị hướng gió gửi cho xe; 0 nếu nút không phải hướng gió. */
    static int vent(Item i) {
        switch (i) {
            case FACE: return 1;
            case FEET: return 2;
            case FACE_FEET: return 3;
            case FEET_GLASS: return 6;
            default: return 0;
        }
    }

    void hide() {
        built = null;
        ui.removeCallbacksAndMessages(null);
        cells.clear();
        for (int i = 0; i < 2; i++) {
            lifted[i] = false;
            if (bars[i] != null) windows.removeView(bars[i]);
            bars[i] = null;
            if (handles[i] != null) windows.removeView(handles[i]);
            handles[i] = null;
        }
    }
}
