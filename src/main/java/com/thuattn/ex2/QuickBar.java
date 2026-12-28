package com.thuattn.ex2;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Thanh trên và thanh dưới của HUE-EX2, phủ đúng lên hai thanh gốc của xe. Không sửa hệ thống: tắt là thanh gốc hiện lại.
 * Cửa sổ loại NAVIGATION_BAR_PANEL nằm trên thanh gốc, cần chữ ký platform (INTERNAL_SYSTEM_WINDOW, STATUS_BAR_SERVICE).
 * Gọi trên luồng giao diện.
 */
final class QuickBar {
    enum Item {
        HOME("Màn hình chính", "home"), BACK("Quay lại", "back"), OPEN("HUE-EX2", "car"),
        TEMP("Nhiệt độ", "temp"), FAN("Quạt gió", "fan"), VOLUME("Âm lượng", "volume"),
        CLIMATE("Bật tắt điều hòa", "ac"), FACE("Gió mặt", "face"), FACE_FEET("Gió mặt và chân", "face_feet"),
        FEET("Gió chân", "feet"), FEET_GLASS("Gió chân và kính", "feet_glass"),
        RECIRC("Gió trong", "recirc"), GLASS("Sấy kính trước", "glass"), REAR("Sấy kính sau", "rear"),
        PAIR("Mở 2 app", "pair"), CAMERA("Camera 360", "camera"), TALK("Nói", "mic"), LOCK("Khóa trẻ em", "lock"), DARK("Tắt màn hình", "dark"),
        CLOCK("Giờ", "clock"), OUTSIDE("Nhiệt độ ngoài trời", "temp"), AUX("Ắc quy 12V", "battery"),
        SOC("Pin", "battery"), RANGE("Quãng đường còn lại", "route"), IP("IP Wi-Fi", "wifi");

        final String label;
        final String icon;

        Item(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }

        boolean stepper() { return this == TEMP || this == FAN || this == VOLUME; }

        /** Chỉ hiện chữ, bấm không làm gì. */
        boolean info() { return ordinal() >= CLOCK.ordinal(); }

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
        "HOME\nOPEN\nTEMP\nFAN\nVOLUME\nFACE\nFACE_FEET\nRECIRC\nGLASS\nPAIR\nCAMERA\nTALK",
        "CLOCK\nIP\nOUTSIDE\nAUX\nSOC\nRANGE\nBACK\nTALK"};
    /** WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL, bị ẩn trong SDK. */
    static final int PANEL = 2024;
    private static final int OVERLAY = 2038;
    /** Chiều cao thanh gốc đo từ ảnh chụp trên xe 1121, dùng khi hệ thống không trả lời. */
    private static final int[] HEIGHTS = {112, 72};
    private static final long LIFT_MS = 10000;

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
    private final boolean[] lifted = new boolean[2];
    private final boolean[] immersive = new boolean[2];
    private final List<Cell> cells = new ArrayList<Cell>();
    private boolean reversing;

    QuickBar(Context c, Listener listener) {
        context = c;
        look = new Look(c);
        this.listener = listener;
        windows = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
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
            if (bars[i] != null) bars[i].setVisibility(reversing || ChildLock.isDark() || lifted[i] || immersive[i] ? View.GONE : View.VISIBLE);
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

    private void show(final int which, int height) {
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBackgroundColor(Ui.BG);
        line.setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 8), 0);
        for (String id : look.icons(which)) {
            Item i = Item.of(id);
            if (i != null) add(line, i, height);
            else if (id.startsWith(APP)) app(line, id.substring(APP.length()), height);
        }
        // Luôn có, không xóa được: đường lui về thanh gốc để dùng các nút HUE-EX2 không có.
        View stock = icon(line, Ui.icon(context, "down", Ui.MUTED), height, 0.6f);
        stock.setContentDescription(Lang.t("Hiện thanh gốc"));
        stock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                lifted[which] = true;
                apply();
                ui.postDelayed(new Runnable() {
                    @Override public void run() {
                        lifted[which] = false;
                        apply();
                    }
                }, LIFT_MS);
            }
        });
        // Video hay bản đồ toàn màn hình ẩn thanh gốc thì thanh này cũng ẩn.
        line.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            @Override public void onSystemUiVisibilityChange(int v) {
                immersive[which] = (v & (which == TOP ? View.SYSTEM_UI_FLAG_FULLSCREEN : View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)) != 0;
                apply();
            }
        });
        for (int type : new int[]{PANEL, OVERLAY}) {
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, height, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | (type == PANEL ? WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS : 0),
                PixelFormat.OPAQUE);
            p.gravity = which == TOP ? Gravity.TOP : Gravity.BOTTOM;
            p.setTitle("HUE-EX2 thanh " + (which == TOP ? "trên" : "dưới"));
            try {
                windows.addView(line, p);
                bars[which] = line;
                return;
            } catch (RuntimeException e) {
                // Đầu xe không cho đè thanh gốc: đặt sát bên cạnh thanh gốc.
                Log.w("HueEx2", "Không đặt được thanh loại " + type, e);
            }
        }
    }

    private void add(LinearLayout line, Item i, int height) {
        if (!i.stepper() && !i.info()) {
            ImageView v = icon(line, Ui.icon(context, i.icon, Ui.TEXT), height, 1);
            v.setContentDescription(Lang.t(i.label));
            Ui.press(context, v, 28);
            v.setOnClickListener(tap(i, 0));
            cells.add(new Cell(i, v, null));
            return;
        }
        LinearLayout group = new LinearLayout(context);
        if (i.stepper()) arrow(group, "left", i, -1, height);
        LinearLayout middle = new LinearLayout(context);
        middle.setGravity(Gravity.CENTER);
        ImageView v = new ImageView(context);
        v.setImageDrawable(Ui.icon(context, i.icon, i.info() ? Ui.MUTED : Ui.MARK));
        int size = height * 2 / 5;
        if (i != Item.CLOCK) middle.addView(v, new LinearLayout.LayoutParams(size, size));
        TextView t = Ui.text(context, Snapshot.NONE, 0, Ui.TEXT, true);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, height * (i.stepper() ? 0.32f : 0.36f));
        t.setSingleLine();
        t.setPadding(Ui.dp(context, 4), 0, 0, 0);
        middle.addView(t);
        // Bấm vào số nhiệt độ là bật hoặc tắt điều hòa.
        if (i == Item.TEMP) middle.setOnClickListener(tap(i, 0));
        group.addView(middle, new LinearLayout.LayoutParams(0, -1, 1));
        if (i.stepper()) arrow(group, "right", i, 1, height);
        line.addView(group, new LinearLayout.LayoutParams(0, -1, i.stepper() ? 2.3f : i == Item.IP ? 2f : 1.5f));
        cells.add(new Cell(i, v, t));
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
                String v = c.item == Item.IP ? ip() : value(c.item, s, on, volume);
                // Chưa nối Wi-Fi thì nhường chỗ cho các ô khác.
                if (c.item == Item.IP) ((View) c.text.getParent().getParent()).setVisibility(v.length() == 0 ? View.GONE : View.VISIBLE);
                if (!v.contentEquals(c.text.getText())) c.text.setText(v);
                continue;
            }
            boolean lit = lit(c.item, s, on);
            if (Boolean.valueOf(lit).equals(c.icon.getTag())) continue;
            c.icon.setTag(lit);
            c.icon.setImageDrawable(Ui.icon(context, c.item.icon, lit ? Ui.MARK : Ui.TEXT));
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

    @SuppressWarnings("deprecation")
    private String ip() {
        try {
            android.net.wifi.WifiInfo w = ((android.net.wifi.WifiManager) context.getSystemService(Context.WIFI_SERVICE)).getConnectionInfo();
            return w == null ? "" : ip(w.getIpAddress());
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** WifiInfo xếp byte thấp trước; 0 là chưa nối. */
    static String ip(int v) {
        return v == 0 ? "" : (v & 255) + "." + (v >> 8 & 255) + "." + (v >> 16 & 255) + "." + (v >>> 24);
    }

    static boolean lit(Item i, Snapshot s, boolean on) {
        switch (i) {
            case CLIMATE: return on;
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
        }
    }
}
