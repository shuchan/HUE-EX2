package com.thuattn.ex2;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.MediaController;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity {
    private static final long PERIOD_MS = 2000;

    private final SignalLog log = new SignalLog(3000);
    private final TextView[] values = new TextView[8];
    private final TextView[] notes = new TextView[8];
    private TextView status;
    private TextView rawText;
    private static final String[] TABS = {"Trang chủ", "Lái xe", "Âm thanh", "Giọng nói", "Ứng dụng", "Màn hình", "Cài đặt"};
    /** Trang đầu tiên của mỗi nhóm trong menu dọc bên trái. */
    private static final int[] FIRST = {0, 1, 6, 8, 10, 14, 17};
    private static final int DRIVE = 1, EQ = 6, MUSIC = 7, CARPLAY = 10, APPS = 11, RAW = 20;
    private static final String[][] SUBS = {{}, {"Chế độ lái", "Điều hòa", "Cửa và kính", "Camera", "Ghi hình"}, {"Bộ chỉnh âm", "Nhạc và âm lượng"}, {"Nút vô lăng", "Giọng đọc"}, {"CarPlay", "Hai app", "Quản lý app", "Kho app"}, {"Giao diện", "Widget", "Thanh trên, dưới"}, {"Cập nhật", "Bảo trì", "Giới thiệu", "Tín hiệu"}};
    private static final String[] TAB_ICONS = {"m_home", "m_car", "m_sound", "m_speech", "m_apps", "m_screen", "m_settings"};
    private final Button[] tabs = new Button[TABS.length];
    private Pager pager;
    private SoundPage sound;
    private final List<FormPage> forms = new ArrayList<FormPage>();
    private static final int[] VENTS = {1, 3, 2, 6, 4};
    private static final String[] VENT_NAMES = {"Mặt", "Mặt chân", "Chân", "Chân kính", "Kính lái"};
    private static final Commands.Kind[] SIDES = {Commands.Kind.WINDOW_FL, Commands.Kind.WINDOW_FR, Commands.Kind.WINDOW_RL, Commands.Kind.WINDOW_RR};
    private static final String[] SIDE_NAMES = {"Trước trái", "Trước phải", "Sau trái", "Sau phải"};
    private final List<Button[]> copies = new ArrayList<Button[]>();
    private Button ambient, linger;
    private SeekBar light;
    private TextView lightLevel;
    /** Số nửa giờ, theo thứ tự trong hộp chọn. */
    private static final int[] LINGERS = {0, 1, 2, 4, 6, 8, 12, 16};
    private final Button[] vents = new Button[5];
    private final Button[] sides = new Button[8];
    private final TextView[] sideLevels = new TextView[4];
    private Button openAll, autoHold, wireless, defrostFront, defrostRear;
    private Ui.Bar bar;
    private CarView carView;
    private WheelStore wheel;
    private SoundStore sounds;
    /** Chỉ dùng trên worker. */
    private CarSound carSound;
    private volatile String volume = "";
    private String backupResult = "";
    private Voice voice;
    private Orb orb;
    /** Màn hình đang sống, để nút mic vô lăng điều khiển được cài đặt. Chỉ dùng trên luồng giao diện. */
    static MainActivity live;
    /** Câu nói từ vô lăng chờ app mở xong. Biến tĩnh trong app, không nhận từ Intent để app khác không gửi được. */
    static String pendingSay;
    static long pendingSayAt;
    private boolean speak;
    private Look look;
    /** Trang cần mở lại sau khi dựng lại giao diện. */
    private static int reopen;
    static volatile boolean visible;
    private volatile Integer avas;
    private String savedVoices = "";
    static final String HEARD = "cau-noi";
    /** Nút vô lăng vừa đổi EQ khi trang Âm thanh có thể đang mở. */
    static volatile boolean soundChanged;
    private VoiceIntent pending;
    private long pendingUntil;
    private HandlerThread thread;
    private Handler worker;
    private CarSource source;
    private Commands commands;
    /** Nút gốc ẩn, phím tắt Trang chủ làm theo nó. */
    private Button carWifi;
    private Button power, ac, recirc, tempDown, tempUp, fanDown, fanUp;
    private final Button[] drive = new Button[3];
    private final Button[] regen = new Button[3];
    private TextView temp, fan, result;
    private Snapshot last;
    private Button hood, trunk, vent, closeAll, leave, pairOpen, pairPick, pairClose;
    private Memory memory;
    private boolean busy;
    private int ticks;
    /** Chỉ dùng trên worker. */
    private Map<Signals, Reading> lastRead;
    private volatile boolean active;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;
            final Map<Signals, Reading> data = shown == RAW ? source.readAll() : source.readSome(lastRead, ticks);
            lastRead = data;
            log.record(stamp("HH:mm:ss"), data);
            final String state = source.status();
            final String table = shown == RAW ? log.table() : "";
            if (shown == APPS) pairActive = SplitWindows.active(getApplicationContext(), memory);
            if (shown == CARPLAY) {
                Phone.State p = Phone.look(getApplicationContext());
                carplay = !p.connected ? "Chưa thấy CarPlay hay Android Auto đang dùng"
                    : (p.detail.contains(Phone.AUTO) && !p.detail.contains(Phone.CARPLAY) ? "Android Auto" : "CarPlay") + " đang dùng";
            }
            avas = carSound.avas();
            int[] loud = carSound.volume();
            volume = loud == null ? "Chưa đọc được âm lượng của xe" : "Âm lượng nhạc hiện tại: " + loud[0] * 100 / loud[1] + "%";
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (active) show(new Snapshot(data), state, table);
                }
            });
            if (++ticks % 15 == 0) autoSave();
            worker.removeCallbacks(this);
            if (active) worker.postDelayed(this, PERIOD_MS);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Ui.theme(this);
        look = new Look(this);
        source = new CarSource(getApplicationContext());
        commands = new Commands(source, 120);
        memory = new Memory(this);
        updater = new Updater(this);
        wheel = new WheelStore(this);
        sounds = new SoundStore(this);
        carSound = new CarSound(getApplicationContext());
        BackgroundService.sync(this, memory);
        thread = new HandlerThread("car-read");
        thread.start();
        worker = new Handler(thread.getLooper());
        setContentView(build());
        registerReceiver(installed, new android.content.IntentFilter(Updater.DONE));
        live = this;
        EarlyEnd.extra = new EarlyEnd.Known() {
            @Override public boolean knows(String s) { return live != null && live.sayable(s) >= 0; }
            @Override public boolean grows(String s) { return live != null && VoiceMatch.grows(s, live.sayNames); }
        };
        // Mở được app khi đang ở chế độ xưởng tức là chủ xe (biểu tượng đã ẩn): tự thoát chế độ xưởng.
        if (Workshop.on(this)) {
            Workshop.exit(this);
            set(result, "Đã tắt chế độ xưởng");
        }
        take(getIntent());
        final File before = Keep.fromBefore(this);
        if (before != null) askRestore(before);
        if (reopen > 0) {
            final int page = reopen;
            reopen = 0;
            pager.post(new Runnable() {
                @Override public void run() { pager.open(page); }
            });
        }
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        visible = true;
        QuickBar.appChanged();
        if (pendingSay != null) {
            String s = pendingSay;
            pendingSay = null;
            if (android.os.SystemClock.elapsedRealtime() - pendingSayAt < 10000) {
                String a = voiceSetting(s);
                if (a == null) google(s);
                else if (a.length() > 0) answer(a);
            }
        }
        sound.visible(pager.page() == EQ);
        worker.removeCallbacks(tick);
        worker.post(tick);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (Ui.stale(this)) rebuild();
    }

    private void rebuild() {
        Ui.theme(this);
        reopen = pager.page();
        recreate();
        BackgroundService.sync(this, memory);
    }

    @Override protected void onPause() {
        if (triedSide) SideCamera.get(this).hide();
        triedSide = false;
        active = false;
        visible = false;
        QuickBar.appChanged();
        sound.visible(false);
        if (voice != null) voice.stop();
        worker.removeCallbacks(tick);
        worker.post(new Runnable() {
            @Override public void run() { Keep.save(getApplicationContext(), true); }
        });
        super.onPause();
    }

    @Override protected void onDestroy() {
        unregisterReceiver(installed);
        if (live == this) {
            live = null;
            EarlyEnd.extra = null;
        }
        if (orb != null) orb.hide();
        sound.destroy();
        if (voice != null) voice.close();
        worker.post(new Runnable() {
            @Override public void run() {
                source.close();
                carSound.close();
            }
        });
        thread.quitSafely();
        super.onDestroy();
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(dp(16), dp(12), dp(24), dp(12));

        // Màn hình rộng mà thấp: menu dọc bên trái để dành chiều cao cho nội dung.
        LinearLayout rail = column();
        LinearLayout menu = column();
        menu.setBackground(Ui.shape(this, Ui.CARD, Ui.CARD_RADIUS));
        menu.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < tabs.length; i++) {
            final int n = i;
            tabs[i] = Ui.button(this, TABS[i]);
            tabs[i].setSingleLine();
            tabs[i].setTextSize(18);
            Drawable d = Ui.icon(this, TAB_ICONS[i], Ui.MUTED);
            d.setBounds(0, 0, dp(30), dp(30));
            tabs[i].setCompoundDrawables(null, d, null, null);
            tabs[i].setPadding(dp(4), dp(14), dp(4), dp(10));
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pager.open(FIRST[n]); }
            });
            menu.addView(tabs[i], new LinearLayout.LayoutParams(-1, 0, 1));
        }
        rail.addView(menu, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tools = new LinearLayout(this);
        tools.setPadding(0, dp(12), 0, 0);
        View find = Ui.round(this, "search", "Tìm chức năng", Ui.CARD, Ui.TEXT);
        find.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { search(); }
        });
        View mic = Ui.round(this, "m_mic", "Nói", Ui.ACCENT, Ui.ON);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { listen(); }
        });
        for (View v : new View[]{find, mic}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(72), dp(72));
            if (v == mic) p.leftMargin = dp(8);
            tools.addView(v, p);
        }
        rail.addView(tools);
        root.addView(rail, new LinearLayout.LayoutParams(dp(152), -1));

        LinearLayout content = column();
        content.setPadding(dp(16), 0, 0, 0);
        root.addView(content, new LinearLayout.LayoutParams(0, -1, 1));

        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(12), 0, dp(12), 0);
        status = text("Đang kết nối xe", 20, Ui.MUTED, false);
        status.setSingleLine();
        line.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        result = text("", 22, Ui.MARK, true);
        result.setSingleLine();
        line.addView(result);
        content.addView(line, new LinearLayout.LayoutParams(-1, dp(40)));

        pager = new Pager(this, new Pager.Listener() {
            @Override public void page(int n) { showTab(n); }
        });
        sound = new SoundPage(this, new Runnable() {
            @Override public void run() { pager.open(MUSIC); }
        });
        // Trang chủ dựng sau vì nút của nó nối với nút ở các trang khác.
        View drivePage = drivePage();
        FormPage climate = form(1, 1);
        climateRows(climate);
        FormPage doors = form(1, 2);
        doorRows(doors);
        View cameraPage = cameraPage();
        View appsPage = appsPage();
        pager.add(homePage());
        pager.add(drivePage);
        pager.add(climate.view);
        pager.add(doors.view);
        pager.add(cameraPage);
        pager.add(recordPage());
        pager.add(sound.view);
        pager.add(musicPage());
        pager.add(wheelPage());
        pager.add(speechPage());
        pager.add(carPlayPage());
        pager.add(appsPage);
        pager.add(managePage());
        pager.add(shopPage());
        pager.add(lookPage());
        pager.add(widgetPage());
        pager.add(barPage());
        pager.add(updatePage());
        pager.add(maintenancePage());
        pager.add(aboutPage());
        pager.add(rawPage());
        showTab(0);
        content.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private FormPage form(final int tab, int sub) {
        FormPage f = new FormPage(this, TABS[tab], SUBS[tab], sub, new FormPage.Menu() {
            @Override public void open(int n) { pager.open(FIRST[tab] + n); }
        });
        f.page = FIRST[tab] + sub;
        forms.add(f);
        return f;
    }

    /** Công tắc cho một việc chạy nền: lưu lựa chọn rồi báo cho dịch vụ nền. */
    private abstract class Setting implements FormPage.Flag {
        abstract void save(boolean v);

        @Override public final void set(boolean v) {
            save(v);
            BackgroundService.sync(MainActivity.this, memory);
        }
    }

    private static FormPage.Label label(final String s) {
        return new FormPage.Label() {
            @Override public String get() { return s; }
        };
    }

    /** Chỉ trang đang xem: nhãn của trang có thể gọi PackageManager hoặc đọc file. */
    private void refreshForms() {
        View now = pager.getChildAt(pager.page());
        for (FormPage f : forms) if (f.view == now) f.refresh();
    }

    /** Rỗng khi xe không cài SapoDrive. */
    private String sapo() {
        return getPackageManager().getLaunchIntentForPackage("com.ex.auto") == null ? "" : SAPO;
    }

    private static final String SAPO = "Nếu SapoDrive đang bật mục này, hãy tắt ở SapoDrive trước để hai app không giành nhau.";
    private static final String NEWS = "Menu chuyển sang hàng dọc bên trái, bỏ vuốt ngang để khỏi đổi trang nhầm. Điều hòa có làm lạnh nhanh, mát dịu, làm nóng nhanh, nghỉ trưa và tự luân phiên hướng gió. Báo khi sạc đủ. Đèn viền theo đèn pha, âm báo khóa xe (thử nghiệm). Thanh trên có giờ to kèm ngày, tên điện thoại đang nối; phần trăm pin đổi màu theo mức.";

    private View homePage() {
        LinearLayout grid = new LinearLayout(this);
        LinearLayout car = panel();
        car.setPadding(dp(24), dp(16), dp(24), dp(16));
        LinearLayout body = new LinearLayout(this);
        body.setGravity(Gravity.CENTER_VERTICAL);
        carView = new CarView(this, new CarView.Listener() {
            @Override public void open(boolean rear) {
                Button b = rear ? trunk : hood;
                if (b.isEnabled()) b.performClick();
                else set(result, last != null && Boolean.TRUE.equals(last.isOpen(rear ? Signals.TRUNK : Signals.HOOD))
                    ? (rear ? "Cốp sau đang mở" : "Cốp trước đang mở") : "Chỉ mở cốp được khi xe đứng yên ở số P");
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1);
        cp.rightMargin = dp(20);
        // Nút cốp tròn lấn ra ngoài hình xe một chút, đừng cắt.
        for (ViewGroup g : new ViewGroup[]{car, body, carView}) g.setClipChildren(false);
        car.setClipToPadding(false);
        body.addView(carView, cp);
        LinearLayout facts = column();
        fact(facts, "Ngoài trời", 4);
        fact(facts, "Ắc quy 12V", 5);
        fact(facts, "Cửa", 6);
        fact(facts, "Kính", 7);
        body.addView(facts, new LinearLayout.LayoutParams(dp(280), -2));
        car.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout open = new LinearLayout(this);
        note(open, 6);
        open.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        note(open, 7);
        car.addView(open);

        LinearLayout modes = panel();
        modes.setPadding(dp(20), dp(8), dp(20), dp(8));
        modes(modes, "Chế độ lái", "sport", drive, new String[]{"eco", "comfort", "sport"});
        modes(modes, "Phanh tái sinh", "regen", regen, new String[]{"regen", "regen", "regen"});
        modes.addView(lightRow(), new LinearLayout.LayoutParams(-1, dp(56)));

        // Hai cột bằng nhau, hai thẻ dưới cao bằng nhau nên các mép thẳng hàng.
        View[][] cards = {{to(driveCard(), DRIVE), modes}, {car, shortcutCard()}};
        for (View[] c : cards) {
            LinearLayout side = column();
            side.addView(c[0], fillDown());
            LinearLayout.LayoutParams p = cell(-1, dp(350));
            p.weight = 0;
            side.addView(c[1], p);
            grid.addView(side, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return grid;
    }

    /** Một dòng tên bên trái, giá trị bên phải. */
    private void fact(LinearLayout list, String name, int i) {
        if (list.getChildCount() > 0) {
            View d = new View(this);
            d.setBackgroundColor(Ui.BUTTON);
            list.addView(d, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        }
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(text(name, 20, Ui.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
        value(c, i, 24);
        list.addView(c, new LinearLayout.LayoutParams(-1, dp(58)));
    }

    private View driveCard() {
        LinearLayout go = panel();
        go.setPadding(dp(28), dp(16), dp(28), dp(12));
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        // Chỉ hiện số đang dùng.
        value(line, 3, 76);
        values[3].setTextColor(Ui.ON);
        values[3].setGravity(Gravity.CENTER);
        values[3].setIncludeFontPadding(false);
        values[3].setBackground(Ui.shape(this, Ui.ACCENT, Ui.RADIUS));
        LinearLayout.LayoutParams gear = new LinearLayout.LayoutParams(dp(104), dp(104));
        values[3].setLayoutParams(gear);
        // Hai khoảng trống bằng nhau: tốc độ nằm giữa số và quãng đường.
        line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        value(line, 2, 96);
        ((Ui.Words) values[2]).unit = true;
        line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout left = column();
        left.setGravity(Gravity.END);
        TextView name = text("Còn đi được", 22, Ui.MUTED, false);
        name.setGravity(Gravity.END);
        left.addView(name, new LinearLayout.LayoutParams(-2, -2));
        value(left, 1, 64);
        ((Ui.Words) values[1]).unit = true;
        // Phải là WRAP_CONTENT: rộng theo khung thì chữ dài ra không được đo lại, số bị cắt.
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(-2, -2);
        end.gravity = Gravity.END;
        values[1].setLayoutParams(end);
        line.addView(left);
        go.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout charge = new LinearLayout(this);
        charge.setGravity(Gravity.CENTER_VERTICAL);
        charge.addView(text("Pin", 20, Ui.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
        value(charge, 0, 26);
        go.addView(charge);
        bar = new Ui.Bar(this);
        go.addView(bar, new LinearLayout.LayoutParams(-1, dp(8)));
        LinearLayout more = new LinearLayout(this);
        more.setPadding(0, dp(8), 0, dp(14));
        note(more, 0);
        more.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        note(more, 1);
        notes[0].setTextSize(18);
        notes[1].setTextSize(18);
        go.addView(more);
        LinearLayout keys = new LinearLayout(this);
        Button shut = tile(copy(keys, "Đóng hết kính", closeAll), "window_up");
        ambient = tile(control(keys, "Đèn viền"), "ambient");
        linger = tile(control(keys, "Chờ khi rời xe"), "linger");
        for (Button b : new Button[]{shut, ambient, linger}) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) b.getLayoutParams();
            p.height = dp(80);
            p.setMargins(b == shut ? 0 : dp(5), 0, b == linger ? 0 : dp(5), 0);
        }
        ambient.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Boolean on = last == null ? null : last.flag(Signals.AMBIENT);
                if (on != null) send(Commands.Kind.AMBIENT, on ? 0 : 1);
            }
        });
        linger.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chooseLinger(); }
        });
        go.addView(keys);
        return go;
    }

    /** Ba lựa chọn liền nhau trong một khung, như nút phân đoạn của iOS. */
    private void modes(LinearLayout card, String title, String icon, Button[] originals, String[] icons) {
        card.addView(heading(title, icon), new LinearLayout.LayoutParams(-1, dp(44)));
        LinearLayout line = new LinearLayout(this);
        line.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS + 2));
        line.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < originals.length; i++) {
            Button b = tile(copy(line, originals[i].getText().toString(), originals[i]), icons[i]);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
            Drawable d = b.getCompoundDrawables()[1];
            d.setBounds(0, 0, dp(26), dp(26));
            b.setCompoundDrawables(null, d, null, null);
            b.setCompoundDrawablePadding(dp(2));
        }
        card.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    /** Một phím tắt Trang chủ: làm theo nút gốc (kể cả bước xác nhận) hoặc chạy việc riêng. */
    private static final class Act {
        final String icon;
        final Button original;
        final Runnable go;

        Act(String icon, Button original, Runnable go) {
            this.icon = icon;
            this.original = original;
            this.go = go;
        }
    }

    private static final String HOME_SLOTS = "phim-tat";
    private static final String HOME_FIRST = "Mở CarPlay\nCarPlay không dây\nMở 2 app\nSấy kính trước\nAuto Hold\nSạc không dây\nTắt màn hình\nKhóa trẻ em\nXem ghi hình";
    private static final int HOME_MAX = 9;

    private Map<String, Act> acts() {
        Map<String, Act> m = new LinkedHashMap<String, Act>();
        m.put("Mở CarPlay", new Act("m_phone", null, new Runnable() {
            @Override public void run() { openCarPlay(); }
        }));
        carWifi = button("CarPlay không dây");
        carWifi.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { wireless(!memory.wireless()); }
        });
        m.put("CarPlay không dây", new Act("hotspot", carWifi, null));
        m.put("Rời xe", new Act("leave", leave, null));
        m.put("Auto Hold", new Act("hold", autoHold, null));
        m.put("Sạc không dây", new Act("charge", wireless, null));
        m.put("A/C", new Act("ac", ac, null));
        m.put("Sấy kính trước", new Act("glass", defrostFront, null));
        m.put("Mở 2 app", new Act("pair", pairOpen, null));
        m.put("Camera 360", new Act("camera", null, new Runnable() {
            @Override public void run() { BackgroundService.camera(MainActivity.this); }
        }));
        m.put("Khóa trẻ em", new Act("lock", null, new Runnable() {
            @Override public void run() { lockScreen(); }
        }));
        m.put("Tắt màn hình", new Act("dark", null, new Runnable() {
            @Override public void run() { ChildLock.dark(MainActivity.this); }
        }));
        m.put("Xem ghi hình", new Act("video", null, new Runnable() {
            @Override public void run() { videos(); }
        }));
        m.put("Làm lạnh nhanh", new Act("ac", null, new Runnable() {
            @Override public void run() { scene("Làm lạnh nhanh", "Đã làm lạnh nhanh: 17 độ, quạt 7", true, 1, 17, 7); }
        }));
        m.put("Mát dịu", new Act("fan", null, new Runnable() {
            @Override public void run() { scene("Mát dịu", "Đã bật mát dịu: 25 độ, quạt 3", true, 1, 25, 3); }
        }));
        m.put("Làm nóng nhanh", new Act("sun", null, new Runnable() {
            @Override public void run() { scene("Làm nóng nhanh", "Đã làm nóng nhanh: 30 độ, quạt 7", false, 3, 30, 7); }
        }));
        m.put("Nghỉ trưa", new Act("dark", null, new Runnable() {
            @Override public void run() {
                scene("Nghỉ trưa", "Nghỉ trưa: 26 độ, quạt 2, tắt màn hình", true, 1, 26, 2);
                ChildLock.dark(MainActivity.this);
            }
        }));
        return m;
    }

    /** Bỏ qua nút của bản cũ không còn nữa (hạ, đóng kính, cốp) để không có ô trống. */
    private List<String> homeSlots(Map<String, Act> acts) {
        List<String> out = new ArrayList<String>();
        for (String id : look.slots(HOME_SLOTS, HOME_FIRST)) if (acts.containsKey(id) || id.startsWith(QuickBar.APP)) out.add(id);
        return out;
    }

    private View lightRow() {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        ImageView sun = new ImageView(this);
        sun.setImageDrawable(Ui.icon(this, "sun", Ui.MUTED));
        line.addView(sun, new LinearLayout.LayoutParams(dp(30), dp(30)));
        light = new SeekBar(this);
        light.setMax(100);
        light.setContentDescription(Lang.t("Độ sáng màn hình"));
        // Thanh gốc của Android chỉ dày 2 px, khó thấy và khó chạm.
        android.graphics.drawable.LayerDrawable track = new android.graphics.drawable.LayerDrawable(new Drawable[]{Ui.shape(this, Ui.BUTTON, 8),
            new android.graphics.drawable.ClipDrawable(Ui.shape(this, Ui.MARK, 8), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        for (int i = 0; i < 2; i++) {
            track.setLayerHeight(i, dp(8));
            track.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        }
        light.setProgressDrawable(track);
        GradientDrawable knob = Ui.shape(this, Ui.TEXT, 12);
        knob.setSize(dp(24), dp(24));
        light.setThumb(knob);
        light.setThumbOffset(dp(12));
        light.setPadding(dp(12), 0, dp(12), 0);
        light.setSplitTrack(false);
        // Kéo thanh trượt thì không lật trang.
        light.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });
        light.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                // Dưới 5% thì gần như không thấy gì để kéo lên lại.
                int v = Math.max(5, p);
                set(lightLevel, v + "%");
                BackgroundService.bright(MainActivity.this, v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        line.addView(light, new LinearLayout.LayoutParams(0, -1, 1));
        lightLevel = text("", 26, Ui.TEXT, true);
        lightLevel.setGravity(Gravity.END);
        line.addView(lightLevel, new LinearLayout.LayoutParams(dp(88), -2));
        showLight();
        return line;
    }

    private void showLight() {
        if (light.isPressed()) return;
        int now = Math.round(android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 2.55f);
        light.setProgress(now);
        set(lightLevel, now + "%");
    }

    private void chooseLinger() {
        final Integer now = last == null ? null : last.linger();
        if (now == null) return;
        String[] names = new String[LINGERS.length];
        int at = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = Snapshot.lingerName(LINGERS[i]);
            if (LINGERS[i] == now) at = i;
        }
        choose("Chờ khi rời xe", names, at, new Choice() {
            @Override public void take(int i) {
                final int v = LINGERS[i];
                if (v == 0) {
                    send(Commands.Kind.LINGER, 0);
                    return;
                }
                askLinger(v);
            }
        });
    }

    private void askLinger(final int v) {
        dialog("Giữ điện " + Snapshot.lingerName(v) + "?", "Xe vẫn bật nguồn sau khi bạn rời và khóa xe, nên tốn pin. Xe tự tắt chế độ này khi pin dưới 20%. "
            + "Không để người hay thú nuôi lại trong xe.", "Bật", new Runnable() {
                @Override public void run() { send(Commands.Kind.LINGER, v); }
            });
    }

    private View shortcutCard() {
        LinearLayout c = panel();
        c.setPadding(dp(15), dp(12), dp(15), dp(12));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(heading("Phím tắt", "car"), new LinearLayout.LayoutParams(0, -2, 1));
        final Map<String, Act> acts = acts();
        Button edit = button("Sửa");
        edit.setTextSize(18);
        paint(edit, false, true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Map<String, String> pool = new LinkedHashMap<String, String>();
                for (String k : acts.keySet()) pool.put(k, k);
                edit("Phím tắt Trang chủ", homeSlots(acts), pool, HOME_MAX, HOME_FIRST, new Saver() {
                    @Override public void save(List<String> now) { look.slots(HOME_SLOTS, now); }
                    @Override public void done() { rebuild(); }
                });
            }
        });
        head.addView(edit, new LinearLayout.LayoutParams(-2, dp(44)));
        c.addView(head);
        List<String> ids = homeSlots(acts);
        LinearLayout line = null;
        // Chỉ đủ hàng cần dùng để nút lấp đầy thẻ.
        for (int i = 0; i < Math.max(3, (ids.size() + 2) / 3 * 3); i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                c.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
            }
            Button b = i < ids.size() ? shortcut(line, ids.get(i), acts) : null;
            if (b == null) {
                line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                continue;
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            p.setMargins(dp(5), dp(4), dp(5), dp(4));
            b.setLayoutParams(p);
        }
        return c;
    }

    /** null nếu app đã gỡ hoặc mã không còn. */
    private Button shortcut(LinearLayout line, String id, Map<String, Act> acts) {
        final Act a = acts.get(id);
        if (a != null && a.original != null) return tile(copy(line, id, a.original), a.icon);
        final String pkg = id.startsWith(QuickBar.APP) ? id.substring(QuickBar.APP.length()) : "";
        if (a == null && getPackageManager().getLaunchIntentForPackage(pkg) == null) return null;
        Button b = control(line, a == null ? appName(pkg) : id);
        b.setSingleLine();
        b.setEllipsize(TextUtils.TruncateAt.END);
        tile(b, a == null ? "pair" : a.icon);
        if (a == null) {
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                d.setBounds(0, 0, dp(38), dp(38));
                // Icon app giữ màu gốc nên đặt ở vị trí khác icon tô màu.
                b.setCompoundDrawables(d, null, null, null);
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
        paint(b, false, true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (a != null) a.go.run();
                else openApp(pkg);
            }
        });
        return b;
    }

    /** Thêm biểu tượng phía trên chữ; paint() tô lại màu theo trạng thái. */
    private Button tile(final Button b, String icon) {
        Drawable d = Ui.icon(this, icon, Ui.TEXT);
        d.setBounds(0, 0, dp(34), dp(34));
        b.setCompoundDrawables(null, d, null, null);
        b.setCompoundDrawablePadding(dp(4));
        b.setTextSize(18);
        b.setSingleLine();
        b.setPadding(dp(4), dp(8), dp(4), dp(4));
        // Nút cao thấp tùy số hàng: giữ biểu tượng và chữ sát nhau ở giữa nút.
        b.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int m, int ol, int ot, int or, int om) {
                final int pad = Math.max(dp(4), (m - t - dp(38) - b.getLineHeight()) / 2 - dp(4));
                if (pad == b.getPaddingTop()) return;
                b.post(new Runnable() {
                    @Override public void run() { b.setPadding(dp(4), pad, dp(4), pad); }
                });
            }
        });
        return b;
    }

    private TextView heading(String s, String icon) {
        TextView t = text(s, 20, Ui.TEXT, true);
        Drawable d = Ui.icon(this, icon, Ui.MUTED);
        d.setBounds(0, 0, dp(26), dp(26));
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(8));
        t.setPadding(dp(5), 0, 0, 0);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private LinearLayout.LayoutParams fill(int w) {
        LinearLayout.LayoutParams p = cell(0, -1);
        p.weight = w;
        return p;
    }

    private LinearLayout.LayoutParams fillDown() { return cell(-1, 0); }

    private interface Saver {
        void save(List<String> now);
        void done();
    }

    private String slotName(String id, Map<String, String> pool) {
        String s = pool.get(id);
        return s != null ? s : id.startsWith(QuickBar.APP) ? "App " + appName(id.substring(QuickBar.APP.length())) : id;
    }

    /** Sửa một danh sách icon: đổi chỗ, xóa, thêm. pool: mã và tên các nút có sẵn; app đã cài thêm được. */
    private void edit(String title, final List<String> now, final Map<String, String> pool, final int max, final String first, final Saver saver) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text(title, 32, Ui.TEXT, true));
        final LinearLayout list = column();
        final Runnable[] fill = new Runnable[1];
        fill[0] = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                for (int i = 0; i < now.size(); i++) {
                    final int n = i;
                    LinearLayout line = new LinearLayout(MainActivity.this);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.addView(text((i + 1) + ".  " + slotName(now.get(i), pool), 24, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 3));
                    change(line, "Lên", i > 0, new Runnable() {
                        @Override public void run() { Collections.swap(now, n, n - 1); }
                    }, saver, now, fill);
                    change(line, "Xuống", i < now.size() - 1, new Runnable() {
                        @Override public void run() { Collections.swap(now, n, n + 1); }
                    }, saver, now, fill);
                    change(line, "Xóa", true, new Runnable() {
                        @Override public void run() { now.remove(n); }
                    }, saver, now, fill);
                    list.addView(line);
                }
            }
        };
        fill[0].run();
        ScrollView s = new ScrollView(this);
        s.addView(list);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout keys = new LinearLayout(this);
        Button add = control(keys, "Thêm");
        paint(add, true, true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (now.size() >= max) dialog("Đã đủ " + max + " nút", "Xóa bớt một nút rồi thêm.", null, null);
                else addSlot(now, pool, saver, fill[0]);
            }
        });
        change(keys, "Về mặc định", true, new Runnable() {
            @Override public void run() {
                now.clear();
                now.addAll(Look.lines(first));
            }
        }, saver, now, fill);
        Button close = control(keys, "Xong");
        paint(close, false, true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        c.addView(keys);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface x) { if (!isDestroyed()) saver.done(); }
        });
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
    }

    private void change(LinearLayout line, String name, boolean usable, final Runnable go, final Saver saver, final List<String> now, final Runnable[] fill) {
        Button b = control(line, name);
        paint(b, false, usable);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                go.run();
                saver.save(now);
                fill[0].run();
            }
        });
    }

    private void addSlot(final List<String> now, Map<String, String> pool, final Saver saver, final Runnable fill) {
        final PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        Map<String, String> all = new LinkedHashMap<String, String>(pool);
        for (ResolveInfo a : apps) {
            if (!a.activityInfo.packageName.equals(getPackageName())) all.put(QuickBar.APP + a.activityInfo.packageName, "App " + a.loadLabel(pm));
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text("Thêm nút", 32, Ui.TEXT, true));
        LinearLayout list = column();
        LinearLayout line = null;
        int n = 0;
        for (final Map.Entry<String, String> e : all.entrySet()) {
            if (now.contains(e.getKey())) continue;
            if (n++ % 3 == 0) {
                line = new LinearLayout(this);
                list.addView(line);
            }
            Button b = control(line, e.getValue());
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            paint(b, false, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    now.add(e.getKey());
                    saver.save(now);
                    fill.run();
                }
            });
        }
        while (line != null && n++ % 3 != 0) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        ScrollView s = new ScrollView(this);
        s.addView(list);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
    }

    private void value(LinearLayout parent, int i, int sp) {
        values[i] = text(Snapshot.NONE, sp, Ui.TEXT, true);
        values[i].setSingleLine();
        parent.addView(values[i]);
    }

    private void note(LinearLayout parent, int i) {
        notes[i] = text("", 20, Ui.MUTED, false);
        notes[i].setSingleLine();
        parent.addView(notes[i]);
    }

    private View to(View v, final int page) {
        if (page > 0) v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { pager.open(page); }
        });
        return v;
    }

    /** Nút trên Trang chủ làm đúng việc của nút gốc, kể cả bước xác nhận, và luôn cùng trạng thái. */
    private Button copy(LinearLayout line, String name, final Button original) {
        Button b = control(line, name);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { original.performClick(); }
        });
        copies.add(new Button[]{b, original});
        return b;
    }

    private void lockScreen() {
        dialog("Khóa màn hình?", "Chặn mọi thao tác chạm, hình vẫn hiện bình thường. Giữ một ngón 3 giây ở bất cứ đâu để mở khóa.", "Khóa", new Runnable() {
            @Override public void run() { ChildLock.lock(MainActivity.this); }
        });
    }

    private View drivePage() {
        LinearLayout extras = new LinearLayout(this);
        autoHold = control(extras, "Auto Hold");
        wireless = control(extras, "Sạc không dây");
        autoHold.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Boolean on = last == null ? null : last.autoHold();
                if (on != null) send(Commands.Kind.AUTO_HOLD, on ? 0 : 1);
            }
        });
        wireless.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Boolean on = last == null ? null : last.wireless();
                if (on != null) send(Commands.Kind.WIRELESS, on ? 0 : 1);
            }
        });
        return safetyRows(form(1, 0)
            .custom(choices("Chế độ lái", Commands.DRIVE_NAMES, drive, Commands.Kind.DRIVE))
            .custom(choices("Phanh tái sinh", Commands.REGEN_NAMES, regen, Commands.Kind.REGEN))
            .toggle("Nhớ chế độ", "Đặt lại chế độ lái và phanh tái sinh mỗi lần bật xe, khi còn ở số P.", new FormPage.Flag() {
                @Override public boolean get() { return memory.on(); }
                @Override public void set(boolean v) { toggleMemory(); }
            })
            .toggle("Hiện số khi chuyển số", "Hiện chữ P, R, N, D lớn trên màn hình trong giây lát.", new Setting() {
                @Override public boolean get() { return memory.gear(); }
                @Override void save(boolean v) { memory.gear(v); }
            })
            .toggle("Báo khi sạc đủ", "Đang sạc, pin tới mức đặt thì đọc nhắc và hiện thẻ để rút sạc. Chỉ báo trên xe, khi màn hình đang thức.", new Setting() {
                @Override public boolean get() { return memory.chargeAlert(); }
                @Override void save(boolean v) { memory.chargeAlert(v); }
            })
            .action("Mức báo rút sạc", "Bấm để đổi: 70, 80, 90 hoặc 100%.", new FormPage.Label() {
                @Override public String get() { return memory.chargeLevel() + "%"; }
            }, new Runnable() {
                @Override public void run() {
                    int[] steps = {70, 80, 90, 100};
                    int next = steps[0];
                    for (int i = 0; i < steps.length; i++) if (steps[i] == memory.chargeLevel()) next = steps[(i + 1) % steps.length];
                    memory.chargeLevel(next);
                    refreshForms();
                }
            }).custom(extras)).view;
    }

    private View recordPage() {
        final Recorder rec = Recorder.get(this);
        return form(1, 4)
            .toggle("Ghi hình", "Ghi liên tục cả bốn camera khi xe bật, cắt thành từng đoạn. Tạm dừng khi vào số R để không giành camera lùi.", new Setting() {
                @Override public boolean get() { return rec.on(); }
                @Override void save(boolean v) { rec.on(v); }
            })
            .action("Lưu vào", "Thẻ nhớ hoặc USB phải cắm sẵn. Rút ra thì dừng ghi, không tự ghi sang chỗ khác.", new FormPage.Label() {
                @Override public String get() { return rec.storeName(); }
            }, new Runnable() {
                @Override public void run() { rec.nextStore(); }
            })
            .action("Độ dài mỗi đoạn", "Đoạn ngắn dễ tìm và giữ đúng lúc cần, đoạn dài ít file hơn. Áp dụng từ lần ghi sau.", new FormPage.Label() {
                @Override public String get() { return rec.minutes() + " phút"; }
            }, new Runnable() {
                @Override public void run() { rec.nextMinutes(); }
            })
            .action("Giới hạn dung lượng", "Đầy thì tự xóa đoạn cũ nhất. Đoạn đã giữ không bị xóa nhưng vẫn tính vào giới hạn.", new FormPage.Label() {
                @Override public String get() { return Recorder.LIMITS_GB[rec.limit()] + " GB"; }
            }, new Runnable() {
                @Override public void run() { rec.nextLimit(); }
            })
            .toggle("Ghi kèm ngày giờ và tốc độ", "Lưu thành file phụ đề .srt cạnh video. Hiện khi xem lại trong app hoặc bằng VLC trên máy tính.", new FormPage.Flag() {
                @Override public boolean get() { return rec.subtitles(); }
                @Override public void set(boolean v) { rec.subtitles(v); }
            })
            .action("Giữ đoạn vừa ghi", "Giữ đoạn vừa xong và đoạn đang ghi, ví dụ sau một va chạm.", label("Giữ"), new Runnable() {
                @Override public void run() { set(result, rec.keep()); }
            })
            .action("Xem lại video", "Sắp theo giờ, mới nhất trước. Chỉ xem khi xe ở số P.", label("Mở"), new Runnable() {
                @Override public void run() { videos(); }
            })
            .note(new FormPage.Label() {
                @Override public String get() {
                    String u = rec.usage();
                    return rec.state() + (u.length() > 0 ? " · " + u : "");
                }
            }).view;
    }

    private void videos() {
        final Recorder rec = Recorder.get(this);
        List<File> all = rec.all();
        if (all.isEmpty()) {
            dialog("Chưa có video", "Bật Ghi hình rồi chạy xe, mỗi đoạn dài " + rec.minutes() + " phút.", null, null);
            return;
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text("Video đã ghi · " + rec.usage(), 32, Ui.TEXT, true));
        LinearLayout list = column();
        SimpleDateFormat in = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("dd/MM/yyyy  HH:mm:ss", Locale.US);
        final Map<File, Button> pictures = new LinkedHashMap<File, Button>();
        for (final File f : all) {
            String when = f.getName();
            try { when = out.format(in.parse(f.getName().replace(".mp4", ""))); } catch (java.text.ParseException ignored) { }
            String tag = rec.isCurrent(f) ? "  · đang ghi" : Recorder.kept(f) ? "  · đã giữ" : "";
            LinearLayout line = new LinearLayout(this);
            Button b = control(line, when + "  ·  " + f.length() / (1024 * 1024) + " MB" + tag);
            b.setSingleLine();
            paint(b, Recorder.kept(f), true);
            // Mỗi ảnh mất vài trăm mili giây để lấy, nên chỉ làm cho các đoạn gần nhất.
            if (pictures.size() < 40 && !rec.isCurrent(f)) pictures.put(f, b);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    video(f);
                }
            });
            list.addView(line);
        }
        pictures(d, pictures);
        ScrollView sc = new ScrollView(this);
        sc.addView(list);
        c.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
    }

    /** Ảnh xem trước hiện dần; dừng khi đóng danh sách. */
    private void pictures(final Dialog d, final Map<File, Button> list) {
        final int w = dp(160), h = dp(67);
        new Thread(new Runnable() {
            @Override public void run() {
                boolean first = true;
                for (final Map.Entry<File, Button> e : list.entrySet()) {
                    if (!first && !d.isShowing()) return;
                    first = false;
                    android.media.MediaMetadataRetriever m = new android.media.MediaMetadataRetriever();
                    try {
                        m.setDataSource(e.getKey().getPath());
                        Bitmap big = m.getFrameAtTime(0);
                        if (big == null) continue;
                        final Drawable p = new android.graphics.drawable.BitmapDrawable(getResources(), Bitmap.createScaledBitmap(big, w, h, true));
                        p.setBounds(0, 0, w, h);
                        runOnUiThread(new Runnable() {
                            @Override public void run() { e.getValue().setCompoundDrawables(p, null, null, null); }
                        });
                    } catch (RuntimeException ignored) {
                        // Đoạn hỏng do mất điện giữa chừng thì không có ảnh.
                    } finally {
                        try { m.release(); } catch (Exception ignored) { }
                    }
                }
            }
        }, "anh-video").start();
    }

    /** Một đoạn: xem, giữ hoặc bỏ giữ, xóa. */
    private void video(final File f) {
        final Recorder rec = Recorder.get(this);
        if (rec.isCurrent(f)) {
            dialog("Đoạn đang ghi", "Chờ đoạn này xong (tối đa " + rec.minutes() + " phút) rồi mở lại.", null, null);
            return;
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        c.addView(text(f.getName(), 32, Ui.TEXT, true));
        LinearLayout line = new LinearLayout(this);
        line.setPadding(0, dp(24), 0, 0);
        Button watch = control(line, "Xem");
        paint(watch, true, true);
        watch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                if (last == null || !last.parked()) set(result, "Chỉ xem video khi xe ở số P");
                else play(f);
            }
        });
        Button keep = control(line, Recorder.kept(f) ? "Bỏ giữ" : "Giữ");
        paint(keep, false, true);
        keep.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                boolean was = Recorder.kept(f);
                set(result, Recorder.toggleKeep(f) ? (was ? "Đã bỏ giữ" : "Đã giữ") + " đoạn này" : "Không đổi được");
            }
        });
        Button del = control(line, "Xóa");
        paint(del, false, true);
        del.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                dialog("Xóa đoạn này?", f.getName(), "Xóa", new Runnable() {
                    @Override public void run() { set(result, Recorder.erase(f) ? "Đã xóa" : "Không xóa được"); }
                });
            }
        });
        Button close = control(line, "Đóng");
        paint(close, false, true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        c.addView(line, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(c, new ViewGroup.LayoutParams(dp(1000), -2));
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
    }

    private void play(File f) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final VideoView v = new VideoView(this);
        MediaController mc = new MediaController(this);
        mc.setAnchorView(v);
        v.setMediaController(mc);
        v.setVideoPath(f.getPath());
        v.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
            @Override public boolean onError(android.media.MediaPlayer m, int what, int extra) {
                d.dismiss();
                set(result, "Không phát được video này");
                return true;
            }
        });
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setBackgroundColor(Color.BLACK);
        box.addView(v, new android.widget.FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        final Map<Integer, String> cues = new java.util.HashMap<Integer, String>();
        try {
            cues.putAll(Recorder.cues(Files.read(Recorder.words(f))));
        } catch (IOException ignored) {
            // Đoạn cũ không có phụ đề.
        }
        final TextView words = text("", 24, Color.WHITE, true);
        words.setPadding(dp(16), dp(8), dp(16), dp(8));
        words.setBackgroundColor(0x99000000);
        box.addView(words, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        final Runnable follow = new Runnable() {
            @Override public void run() {
                String now = cues.get(v.getCurrentPosition() / 1000);
                if (now != null) set(words, now);
                words.postDelayed(this, 500);
            }
        };
        if (!cues.isEmpty()) words.post(follow);
        else words.setVisibility(View.GONE);
        d.setContentView(box);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface x) {
                words.removeCallbacks(follow);
                v.stopPlayback();
            }
        });
        d.show();
        // Khung 1920x800 thu theo chiều ngang màn hình.
        d.getWindow().setLayout(dp(1800), dp(750));
        v.start();
    }

    private View cameraPage() {
        FormPage.Flag turning = new FormPage.Flag() {
            @Override public boolean get() { return memory.turn(); }
            @Override public void set(boolean v) { }
        };
        return form(1, 3)
            .toggle("Camera khi vào số D", "Tự trả lại app trước khi xe chạy trên 15 km/h.", new Setting() {
                @Override public boolean get() { return memory.camera(); }
                @Override void save(boolean v) { memory.camera(v); }
            })
            .toggle("Camera khi bật xi nhan", sapo(), new Setting() {
                @Override public boolean get() { return memory.turn(); }
                @Override void save(boolean v) { memory.turn(v); }
            })
            .toggle("Chỉ khi dưới 30 km/h", "Áp dụng cho camera xi nhan.", new Setting() {
                @Override public boolean get() { return memory.turnSlow(); }
                @Override void save(boolean v) { memory.turnSlow(v); }
            }).only(turning)
            .toggle("Giữ mở thêm 5 giây", "Sau khi tắt xi nhan.", new Setting() {
                @Override public boolean get() { return memory.turnLinger(); }
                @Override void save(boolean v) { memory.turnLinger(v); }
            }).only(turning)
            .toggle("Chỉ hiện camera bên đang rẽ", "Hiện một ô nhỏ bên trái hoặc phải thay vì mở camera 360. Hãy xem thử bên dưới trước.", new Setting() {
                @Override public boolean get() { return memory.turnSide(); }
                @Override void save(boolean v) { memory.turnSide(v); }
            }).only(turning)
            .action("Xem thử camera trái", "", label("Xem"), new Runnable() {
                @Override public void run() { trySide(true); }
            })
            .action("Xem thử camera phải", "", label("Xem"), new Runnable() {
                @Override public void run() { trySide(false); }
            })
            .action("Hình của camera trái", "Bấm để đổi nếu xem thử ra sai hướng.", cell(true), nextCell(true))
            .action("Hình của camera phải", "Bấm để đổi nếu xem thử ra sai hướng.", cell(false), nextCell(false))
            .view;
    }

    private static final int WARN = Color.rgb(224, 96, 80);

    private FormPage safetyRows(FormPage f) {
        return f.note(new FormPage.Label() {
                @Override public String get() { return "Chỉ đổi được khi xe ở số P. Hãy bật lại ngay sau khi hết cần."; }
            })
            .toggle("Phanh khẩn cấp tự động (AEB)", "Tự phanh khi sắp va chạm. Tắt thì xe không tự phanh nữa.", safety(Commands.Kind.AEB, "Tắt phanh khẩn cấp?",
                "Xe sẽ không tự phanh khi sắp va chạm với xe hoặc người phía trước. Bạn phải tự xử lý hoàn toàn."))
            .toggle("Âm báo người đi bộ (AVAS)", "Tiếng phát ra ngoài khi xe chạy chậm để người đi bộ biết.", new FormPage.Flag() {
                @Override public boolean get() { return avas != null && avas > 0; }
                @Override public void set(boolean v) { askAvas(v); }
            })
            .note(new FormPage.Label() {
                @Override public String get() {
                    if (last == null) return "";
                    String s = last.aeb() == null ? "AEB" : "";
                    if (avas == null) s += s.length() > 0 ? ", AVAS" : "AVAS";
                    return s.length() > 0 ? "Chưa đọc được trạng thái: " + s : "";
                }
            });
    }

    private FormPage.Flag safety(final Commands.Kind kind, final String title, final String risk) {
        return new FormPage.Flag() {
            private Boolean now() { return last == null ? null : last.aeb(); }

            @Override public boolean get() { return Boolean.TRUE.equals(now()); }

            @Override public void set(boolean v) {
                if (now() == null) MainActivity.this.set(result, "Chưa đọc được trạng thái, không gửi lệnh");
                else if (!last.parked()) MainActivity.this.set(result, Talk.NOT_PARKED);
                else if (v) send(kind, 1);
                else dialog(title, risk, "Vẫn tắt", MainActivity.this.run(kind, 0));
            }
        };
    }

    private void askAvas(final boolean on) {
        if (avas == null) {
            set(result, "Xe không cho đọc âm báo người đi bộ");
            return;
        }
        if (avas > 0) memory.avasBefore(avas);
        final int mode = on ? Math.max(1, memory.avasBefore()) : 0;
        final Runnable go = new Runnable() {
            @Override public void run() {
                perform("AVAS=" + mode, "Đang gửi lệnh", new Job() {
                    @Override public String run() {
                        if (!commands.parkedNow()) return Talk.NOT_PARKED;
                        boolean ok = carSound.avas(mode);
                        avas = carSound.avas();
                        return ok ? (on ? "Đã bật âm báo người đi bộ" : "Đã tắt âm báo người đi bộ") : "Xe không nhận lệnh";
                    }
                });
            }
        };
        if (on) go.run();
        else dialog("Tắt âm báo người đi bộ?", "Người đi bộ, trẻ em và người khiếm thị sẽ khó biết xe đang tới khi chạy chậm. "
            + "Nơi bạn ở có thể quy định xe điện phải có âm này.", "Vẫn tắt", go);
    }

    private View lookPage() {
        FormPage.Flag lamps = new FormPage.Flag() {
            @Override public boolean get() { return memory.bright(); }
            @Override public void set(boolean v) { }
        };
        return form(5, 0)
            .action("Ngôn ngữ", "Language of this app. Lệnh giọng nói và giọng đọc vẫn là tiếng Việt.", new FormPage.Label() {
                @Override public String get() { return look.english() ? "English" : "Tiếng Việt"; }
            }, new Runnable() {
                @Override public void run() {
                    look.english(!look.english());
                    reload();
                }
            })
            .action("Giao diện", "Theo xe: sáng ban ngày, tối ban đêm nếu xe tự đổi.", new FormPage.Label() {
                @Override public String get() { return Look.THEMES[look.theme()]; }
            }, new Runnable() {
                @Override public void run() {
                    look.nextTheme();
                    if (Ui.stale(MainActivity.this)) rebuild();
                }
            })
            .action("Màu nút", "Màu của nút đang chọn, công tắc và chữ nổi bật. Bấm để đổi.", new FormPage.Label() {
                @Override public String get() { return Look.ACCENTS[look.accent()]; }
            }, new Runnable() {
                @Override public void run() {
                    look.nextAccent();
                    rebuild();
                }
            })
            .toggle("Độ sáng theo đèn pha", "Đổi độ sáng màn hình khi đèn pha bật hoặc tắt. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.bright(); }
                @Override void save(boolean v) { memory.bright(v); }
            })
            .action("Độ sáng ban ngày", "Khi đèn pha tắt. Bấm để đổi và xem thử.", brightLabel(false), brightNext(false)).only(lamps)
            .action("Độ sáng ban đêm", "Khi đèn pha bật. Bấm để đổi và xem thử.", brightLabel(true), brightNext(true)).only(lamps)
            .toggle("Tự bật đèn viền theo đèn pha", "Đèn pha bật (trời tối) thì bật đèn viền, tắt thì tắt. Đèn viền là lệnh xe nên chỉ đổi khi xe ở số P.", new Setting() {
                @Override public boolean get() { return memory.ambientAuto(); }
                @Override void save(boolean v) { memory.ambientAuto(v); }
            })
            .toggle("Đèn viền theo chế độ lái", "Để xe tự đổi đèn viền theo chế độ lái. Mã chưa thử trên xe, có thể không chạy.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.AMBIENT_DRIVE)); }
                @Override public void set(boolean v) { send(Commands.Kind.AMBIENT_DRIVE, v ? 1 : 0); }
            })
            .toggle("Đèn viền theo điều hòa", "Để xe tự đổi đèn viền theo nhiệt độ điều hòa. Mã chưa thử trên xe, có thể không chạy.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.AMBIENT_HVAC)); }
                @Override public void set(boolean v) { send(Commands.Kind.AMBIENT_HVAC, v ? 1 : 0); }
            })
            .action("Tắt màn hình", "Màn hình đen, nhạc vẫn chạy. Chạm để sáng lại; vào số R thì tự sáng.", label("Tắt"), new Runnable() {
                @Override public void run() { ChildLock.dark(MainActivity.this); }
            })
            .action("Hình nền", "Chép ảnh JPG hoặc PNG vào USB hoặc thư mục Download của xe rồi bấm Tìm.", label("Tìm"), new Runnable() {
                @Override public void run() { findWallpapers(); }
            }).view;
    }

    private FormPage.Label brightLabel(final boolean night) {
        return new FormPage.Label() {
            @Override public String get() { return memory.brightness(night) + "%"; }
        };
    }

    private Runnable brightNext(final boolean night) {
        return new Runnable() {
            @Override public void run() {
                memory.nextBrightness(night);
                if (memory.bright()) BackgroundService.bright(MainActivity.this, memory, night);
            }
        };
    }

    private void findWallpapers() {
        find("Đang tìm ảnh", "Không thấy ảnh trong USB hoặc Download", "Chọn ảnh", new Taker() {
            @Override public void take(final File f) {
                dialog("Đổi hình nền?", f.getName(), "Đổi", new Runnable() {
                    @Override public void run() {
                        perform("HÌNH NỀN " + f.getName(), "Đang đổi hình nền", new Job() {
                            @Override public String run() {
                                try {
                                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                                    try {
                                        android.app.WallpaperManager.getInstance(getApplicationContext()).setStream(in);
                                    } finally {
                                        in.close();
                                    }
                                    return "Đã đổi hình nền";
                                } catch (IOException e) {
                                    return "Không đổi được hình nền: " + e.getMessage();
                                }
                            }
                        });
                    }
                });
            }
        }, ".jpg", ".jpeg", ".png");
    }

    /** Áp dụng ngôn ngữ hoặc cài đặt vừa khôi phục: dựng lại cả dịch vụ nền vì thanh và widget đang giữ chữ cũ. */
    private void reload() {
        Lang.load(this);
        stopService(new Intent(this, BackgroundService.class));
        rebuild();
    }

    private View widgetPage() {
        FormPage f = form(5, 1);
        for (final HomeCards.Kind k : HomeCards.Kind.values()) {
            f.toggle("Widget " + k.label.toLowerCase(Locale.ROOT), CARD_ABOUT[k.ordinal()], new Setting() {
                @Override public boolean get() { return look.card(k); }
                @Override void save(boolean v) { look.card(k, v); }
            });
        }
        return f.toggle("Hiện widget trên mọi app", "Tắt: mọi widget chỉ hiện ở màn hình chính của xe, mở app khác là tự ẩn.", new Setting() {
                @Override public boolean get() { return look.everywhere(); }
                @Override void save(boolean v) { look.everywhere(v); }
            })
            .toggle("Widget số và tốc độ", "Hiện số, tốc độ, pin và quãng đường. Chạm để mở HUE-EX2.", new Setting() {
                @Override public boolean get() { return look.widget(); }
                @Override void save(boolean v) { look.widget(v); }
            })
            .action("Cỡ widget", "", new FormPage.Label() {
                @Override public String get() { return Look.SIZE_NAMES[look.size()]; }
            }, new Runnable() {
                @Override public void run() {
                    look.nextSize();
                    BackgroundService.sync(MainActivity.this, memory);
                }
            })
            .toggle("Khóa vị trí widget", "Tránh kéo nhầm khi chạm lúc đang lái.", new Setting() {
                @Override public boolean get() { return look.locked(); }
                @Override void save(boolean v) { look.locked(v); }
            })
            .action("Vị trí", "Kéo widget để dời. Bấm để đưa bốn widget điều khiển về chỗ ban đầu.", label("Về chỗ cũ"), new Runnable() {
                @Override public void run() {
                    look.cardsBack();
                    BackgroundService.sync(MainActivity.this, memory);
                }
            })
            .note(label("Mọi widget tự ẩn khi HUE-EX2 đang mở và khi vào số R.")).view;
    }

    /** Cùng thứ tự với HomeCards.Kind. */
    private static final String[] CARD_ABOUT = {"Nhiệt độ, hướng gió, sấy kính, gió trong.", "Tăng giảm quạt.", "Âm lượng nhạc của xe.", "Tên bài, bài trước, phát hoặc dừng, bài sau."};

    private View barPage() {
        return form(5, 2)
            .toggle("Thanh dưới", "Phủ lên thanh gốc dưới màn hình. Điều hòa, quạt, âm lượng hiện số, bấm mũi tên để chỉnh, bấm vào số nhiệt độ để bật tắt.", barFlag(QuickBar.BOTTOM))
            .action("Icon thanh dưới", "Thêm, xóa, xếp lại. Thêm được cả app đã cài.", label("Sửa"), barEdit(QuickBar.BOTTOM, "Icon thanh dưới"))
            .toggle("Thanh trên", "Phủ lên thanh trạng thái gốc: Wi-Fi, Bluetooth và USB của xe sẽ bị che.", barFlag(QuickBar.TOP))
            .action("Icon thanh trên", "Thêm, xóa, xếp lại.", label("Sửa"), barEdit(QuickBar.TOP, "Icon thanh trên"))
            .info("Cần dùng thanh gốc", "Bấm mũi tên ở đầu thanh để ẩn thanh và dùng thanh gốc; bấm mũi tên nhỏ ở góc để hiện lại. Tắt công tắc ở trên là xe trở về như cũ.")
            .info("Khi vào số R", "Cả hai thanh tự ẩn để không che camera lùi. App chạy toàn màn hình cũng vậy.").view;
    }

    private Setting barFlag(final int which) {
        return new Setting() {
            @Override public boolean get() { return look.bar(which); }
            @Override void save(boolean v) { look.bar(which, v); }
        };
    }

    private Runnable barEdit(final int which, final String title) {
        return new Runnable() {
            @Override public void run() {
                Map<String, String> pool = new LinkedHashMap<String, String>();
                for (QuickBar.Item i : QuickBar.Item.values()) pool.put(i.name(), i.label);
                edit(title, look.icons(which), pool, QuickBar.MAX, QuickBar.DEFAULTS[which], new Saver() {
                    @Override public void save(List<String> now) {
                        look.icons(which, now);
                        BackgroundService.sync(MainActivity.this, memory);
                    }
                    @Override public void done() { }
                });
            }
        };
    }

    private void trySide(final boolean left) {
        if (last == null || !last.parked()) {
            set(result, Talk.NOT_PARKED);
            return;
        }
        final SideCamera cam = SideCamera.get(this);
        triedSide = true;
        cam.show(left, new SideCamera.Result() {
            @Override public void done(boolean picture, String why) {
                set(result, picture ? "Có hình, chạm vào hình để đóng" : "Không xem được: " + why);
                final String told = "Xem thử camera " + (left ? "trái: " : "phải: ") + (picture ? "có hình" : why);
                log.add(stamp("HH:mm:ss") + " " + told);
                // Đọc logcat lâu, không để chặn việc đọc xe.
                new Thread(new Runnable() {
                    @Override public void run() { CameraLog.save(getApplicationContext(), told); }
                }, "camera-log").start();
            }
        });
    }

    private FormPage.Label cell(final boolean left) {
        return new FormPage.Label() {
            @Override public String get() { return "Ô " + SideCamera.CELLS[SideCamera.cell(MainActivity.this, left)]; }
        };
    }

    private Runnable nextCell(final boolean left) {
        return new Runnable() {
            @Override public void run() {
                SideCamera.nextCell(MainActivity.this, left);
                trySide(left);
            }
        };
    }

    private void climateRows(FormPage f) {
        LinearLayout a = new LinearLayout(this);
        power = control(a, "Điều hòa");
        ac = control(a, "A/C");
        recirc = control(a, "Gió trong");
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.addView(text("Nhiệt độ", 26, Ui.TEXT, false), new LinearLayout.LayoutParams(dp(220), -2));
        tempDown = control(b, "−");
        temp = readout(b);
        tempUp = control(b, "+");
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(text("Quạt gió", 26, Ui.TEXT, false), new LinearLayout.LayoutParams(dp(220), -2));
        fanDown = control(c, "−");
        fan = readout(c);
        fanUp = control(c, "+");
        for (Button x : new Button[]{tempDown, tempUp, fanDown, fanUp}) x.setTextSize(34);
        flip(power, Commands.Kind.POWER);
        flip(ac, Commands.Kind.AC);
        flip(recirc, Commands.Kind.RECIRC);
        step(tempDown, Commands.Kind.TEMP, -1);
        step(tempUp, Commands.Kind.TEMP, 1);
        step(fanDown, Commands.Kind.FAN, -1);
        step(fanUp, Commands.Kind.FAN, 1);
        LinearLayout d = new LinearLayout(this);
        for (int i = 0; i < vents.length; i++) {
            vents[i] = control(d, VENT_NAMES[i]);
            vents[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (int n = 0; n < vents.length; n++) if (vents[n] == v) send(Commands.Kind.VENT, VENTS[n]);
                }
            });
        }
        LinearLayout e = new LinearLayout(this);
        defrostFront = control(e, "Sấy kính trước");
        defrostRear = control(e, "Sấy kính sau");
        flip(defrostFront, Commands.Kind.FRONT_DEFROST);
        flip(defrostRear, Commands.Kind.REAR_DEFROST);
        f.custom(a).custom(b).custom(c).custom(d).custom(e)
            .toggle("Lấy gió ngoài khi mở kính", "Đóng hết kính thì trả lại gió trong.", new Setting() {
                @Override public boolean get() { return memory.fresh(); }
                @Override void save(boolean v) { memory.fresh(v); }
            })
            .toggle("Gió trong khi khởi động xe", "Mỗi lần bật xe đều chuyển sang gió trong một lần, sau đó bạn vẫn đổi được.", new Setting() {
                @Override public boolean get() { return memory.recircStart(); }
                @Override void save(boolean v) { memory.recircStart(v); }
            })
            .toggle("Giữ gió trong", "Tự bật lại gió trong khi xe chuyển sang gió ngoài. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.recirc(); }
                @Override void save(boolean v) { memory.recirc(v); }
            })
            .toggle("Tự luân phiên hướng gió", "Khi điều hòa bật, cứ vài phút tự đổi hướng gió: mặt, mặt và chân, chân, cho đỡ bí. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.ventCycle(); }
                @Override void save(boolean v) { memory.ventCycle(v); }
            })
            .toggle("Tự bật điều hòa khi lên xe", "Bật theo mức đã lưu khi mở xe sau ít nhất 10 phút nghỉ. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.airStart(); }
                @Override void save(boolean v) { memory.airStart(v); }
            })
            .action("Mức điều hòa đã lưu", "Chỉnh nhiệt độ, quạt, hướng gió như ý rồi bấm để lưu mức đang dùng.", new FormPage.Label() {
                @Override public String get() { return airText(Memory.ANY); }
            }, new Runnable() {
                @Override public void run() { saveAir(Memory.ANY); }
            })
            .action("Mức khi trời nóng", "Dùng khi ngoài trời từ " + Memory.HOT_FROM + "° trở lên. Bấm để lưu mức đang dùng, bấm lần nữa để xóa.", airLabel(Memory.HOT), airSave(Memory.HOT))
            .action("Mức khi trời lạnh", "Dùng khi ngoài trời từ " + Memory.COLD_TO + "° trở xuống. Bấm để lưu mức đang dùng, bấm lần nữa để xóa.", airLabel(Memory.COLD), airSave(Memory.COLD));
    }

    private String airText(String which) { return memory.airTemp(which) + "° · quạt " + memory.airFan(which); }

    private FormPage.Label airLabel(final String which) {
        return new FormPage.Label() {
            @Override public String get() { return memory.air(which) ? airText(which) : "Chưa lưu"; }
        };
    }

    private Runnable airSave(final String which) {
        return new Runnable() {
            @Override public void run() {
                if (!memory.air(which)) saveAir(which);
                else {
                    memory.airClear(which);
                    set(result, "Đã xóa mức điều hòa");
                }
            }
        };
    }

    private void saveAir(String which) {
        Double t = last == null ? null : last.tempValue();
        Double n = last == null ? null : last.fanValue();
        if (t == null || n == null || n < 1 || !Boolean.TRUE.equals(last.flag(Signals.HVAC_POWER))) {
            set(result, "Bật điều hòa rồi lưu");
            return;
        }
        memory.air(which, (int) Math.round(t), (int) Math.round(n), last.vent() == null ? 0 : last.vent());
        set(result, "Đã lưu mức điều hòa");
    }

    private void doorRows(FormPage f) {
        LinearLayout a = new LinearLayout(this);
        hood = control(a, "Mở cốp trước");
        trunk = control(a, "Mở cốp sau");
        LinearLayout b = new LinearLayout(this);
        openAll = control(b, "Hạ bốn kính");
        vent = control(b, "Hé bốn kính");
        closeAll = control(b, "Đóng bốn kính");
        LinearLayout each = column();
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = row * 2; i < row * 2 + 2; i++) {
                sideLevels[i] = text(SIDE_NAMES[i], 22, Ui.TEXT, false);
                sideLevels[i].setPadding(dp(12), 0, 0, 0);
                line.addView(sideLevels[i], new LinearLayout.LayoutParams(dp(240), -2));
                sides[i * 2] = control(line, "Hạ");
                sides[i * 2 + 1] = control(line, "Đóng");
                window(sides[i * 2], SIDES[i], 100);
                window(sides[i * 2 + 1], SIDES[i], 0);
            }
            each.addView(line);
        }
        LinearLayout c = new LinearLayout(this);
        leave = control(c, "Rời xe: đóng kính, tắt điều hòa, dừng nhạc");
        ask(hood, "Mở cốp trước?", "Cốp trước phải đóng lại bằng tay.", "Mở", run(Commands.Kind.HOOD, 1));
        ask(trunk, "Mở cốp sau?", "Kiểm tra phía sau xe không có người và đủ khoảng trống.", "Mở", run(Commands.Kind.TRUNK, 1));
        window(openAll, Commands.Kind.WINDOWS, 100);
        window(vent, Commands.Kind.WINDOWS, 10);
        window(closeAll, Commands.Kind.WINDOWS, 0);
        ask(leave, "Rời xe?", "Đóng cả bốn kính, tắt điều hòa và dừng nhạc. " + PINCH
            + " Không để người hay thú nuôi lại trong xe. Nút này không khóa cửa.", "Rời xe", new Runnable() {
                @Override public void run() { leaveCar(); }
            });
        f.note(new FormPage.Label() {
            @Override public String get() {
                return last == null ? "" : "Cửa: " + last.doors() + " · Kính: " + last.windows() + " · " + last.trunks();
            }
        }).custom(a).custom(b).custom(each).custom(c)
            .toggle("Mở cửa tự hé kính", "Mở cửa nào thì hé kính cửa đó để đóng cửa nhẹ hơn, đóng cửa xong 2 giây thì tự kéo kính lên. Chỉ khi xe ở số P và đứng yên. Không hỏi xác nhận: cẩn thận tay khi kính kéo lên.", new Setting() {
                @Override public boolean get() { return memory.doorVent(); }
                @Override void save(boolean v) { memory.doorVent(v); }
            })
            .toggle("Âm báo khi khóa xe", "Bật, tắt tiếng bíp khi khóa xe.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.LOCK_SOUND)); }
                @Override public void set(boolean v) { send(Commands.Kind.LOCK_SOUND, v ? 1 : 0); }
            });
    }

    private void window(Button b, final Commands.Kind kind, final int value) {
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askWindow(kind, value); }
        });
    }

    private void askWindow(Commands.Kind kind, int value) {
        String which = "bốn kính";
        for (int i = 0; i < SIDES.length; i++) if (SIDES[i] == kind) which = "kính " + SIDE_NAMES[i].toLowerCase(Locale.ROOT);
        String verb = value == 0 ? "Đóng" : value == 100 ? "Hạ" : "Hé";
        dialog(verb + " " + which + "?", PINCH, verb, run(kind, value));
    }

    private View musicPage() {
        return backupRows(form(2, 1)
            .toggle("Dừng nhạc khi mở cửa", "Chỉ khi xe đứng yên. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.doorPause(); }
                @Override void save(boolean v) { memory.doorPause(v); }
            })
            .toggle("Giới hạn âm lượng lúc khởi động", "Giảm xuống mức dưới đây khi bật xe, không bao giờ tăng. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.cap(); }
                @Override void save(boolean v) { memory.cap(v); }
            })
            .action("Mức tối đa lúc khởi động", "Bấm để đổi, từ 20% tới 60%.", new FormPage.Label() {
                @Override public String get() { return memory.capPercent() + "%"; }
            }, new Runnable() {
                @Override public void run() { memory.nextCapPercent(); }
            }).only(new FormPage.Flag() {
                @Override public boolean get() { return memory.cap(); }
                @Override public void set(boolean v) { }
            })
            .note(new FormPage.Label() {
                @Override public String get() { return volume; }
            })).view;
    }

    private FormPage backupRows(FormPage f) {
        return f
            .action("Sao lưu EQ", "Bản sao cũng tự tạo mỗi khi bạn đổi EQ, và máy tính chép về cùng nhật ký.", label("Sao lưu"), new Runnable() {
                @Override public void run() {
                    backupResult = SoundBackup.save(MainActivity.this, sounds) ? "Đã sao lưu" : "Không ghi được bản sao";
                }
            })
            .action("Khôi phục EQ", "Thay mức đang chỉnh và ba chỗ lưu bằng bản sao gần nhất.", label("Khôi phục"), new Runnable() {
                @Override public void run() { restoreSound(); }
            })
            .note(new FormPage.Label() {
                @Override public String get() {
                    String d = SoundBackup.date(MainActivity.this);
                    return (backupResult.length() > 0 ? backupResult + " · " : "") + (d.length() > 0 ? "Bản sao gần nhất: " + d : "Chưa có bản sao");
                }
            });
    }

    private void restoreSound() {
        String d = SoundBackup.date(this);
        if (d.length() == 0) return;
        dialog("Khôi phục EQ?", "Dùng bản sao ngày " + d + ".", "Khôi phục", new Runnable() {
            @Override public void run() {
                backupResult = SoundBackup.restore(MainActivity.this, sounds);
                BackgroundService.sync(MainActivity.this, memory);
                sound.reload();
                refreshForms();
            }
        });
    }

    private View wheelPage() {
        FormPage f = form(3, 0).toggle("Nút vô lăng điều khiển HUE-EX2", "Bấm, giữ các nút trên vô lăng để gọi việc bên dưới.", new Setting() {
            @Override public boolean get() { return wheel.on(); }
            @Override void save(boolean v) { wheel.on(v); }
        });
        f.action("Nút mic dùng cho", "Tự động: Siri khi có CarPlay hoặc Android Auto, HUE-EX2 khi không có. "
            + "Luôn Siri: app bỏ qua mọi kiểu bấm nút mic. Luôn HUE-EX2: kể cả khi có CarPlay; xe vẫn có thể gọi Siri cùng lúc vì app không chặn được chức năng gốc.", new FormPage.Label() {
                @Override public String get() { return WheelStore.MIC_MODES[wheel.micMode()]; }
            }, new Runnable() {
                @Override public void run() { wheel.micMode((wheel.micMode() + 1) % WheelStore.MIC_MODES.length); }
            });
        WheelTap.Gesture[] kinds = {WheelTap.Gesture.ONE, WheelTap.Gesture.TWO, WheelTap.Gesture.HOLD};
        final String[] names = {"Nút mic: bấm 1 lần", "Nút mic: bấm 2 lần", "Nút mic: giữ 2 giây"};
        String shared = sapo().length() == 0 ? "" : "SapoDrive có thể đang dùng kiểu bấm này; chỉ để một app dùng.";
        for (int i = 0; i < kinds.length; i++) {
            final WheelTap.Gesture g = kinds[i];
            final String name = names[i];
            f.action(name, i == 0 ? "Khi đang nghe lệnh, bấm lần nữa để hủy." : shared, new FormPage.Label() {
                @Override public String get() { return WheelStore.ACTIONS[wheel.action(g)]; }
            }, new Runnable() {
                @Override public void run() {
                    choose(name, WheelStore.ACTIONS, wheel.action(g), new Choice() {
                        @Override public void take(int v) { wheel.action(g, v); }
                    });
                }
            });
        }
        for (final WheelStore.Key k : WheelStore.Key.values()) {
            f.action(k.label, k.volume() ? "Giữ hơn 1 giây. Âm lượng được trả về mức cũ khi thả." : "Giữ hơn 1 giây. Xe vẫn có thể chuyển bài.", new FormPage.Label() {
                @Override public String get() { return WheelStore.ACTIONS[wheel.action(k)]; }
            }, new Runnable() {
                @Override public void run() {
                    choose(k.label, WheelStore.ACTIONS, wheel.action(k), new Choice() {
                        @Override public void take(int v) { wheel.action(k, v); }
                    });
                }
            });
        }
        return f.note(new FormPage.Label() {
            @Override public String get() {
                return (wheel.on() ? WheelMic.status : "Đang tắt") + ". Thả nút ngay khi thấy tính năng chạy: giữ khoảng 15 giây có thể làm màn hình khởi động lại.";
            }
        }).view;
    }

    private interface Choice { void take(int v); }

    private void choose(String title, String[] names, int current, final Choice choice) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        ((GradientDrawable) c.getBackground()).setStroke(dp(2), Ui.BUTTON);
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout line = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                c.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            final int v = i;
            Button b = control(line, names[i]);
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            paint(b, i == current, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    choice.take(v);
                    d.dismiss();
                    refreshForms();
                }
            });
        }
        d.setContentView(c, new ViewGroup.LayoutParams(dp(1300), -2));
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), -2);
    }

    private View speechPage() {
        final Speaker speaker = Speaker.get(this);
        return form(3, 1)
            .toggle("Đọc trả lời", "Đọc kết quả bằng giọng tiếng Việt sau mỗi câu lệnh.", new FormPage.Flag() {
                @Override public boolean get() { return speaker.on(); }
                @Override public void set(boolean v) { speaker.on(v); }
            })
            .toggle("Hỏi Google", "Câu không phải lệnh xe thì gửi tới Google rồi đọc câu trả lời, không mở trang web. Miễn phí, cần Internet.", new Setting() {
                @Override public boolean get() { return memory.google(); }
                @Override void save(boolean v) { memory.google(v); }
            })
            .action("Nghe thử", "Không nghe thấy thì đổi kênh phát bên dưới.", label("Nghe thử"), new Runnable() {
                @Override public void run() { speaker.test(); }
            })
            .action("Kênh phát", "Mỗi kênh có âm lượng riêng trên xe. Bấm để đổi và nghe thử.", new FormPage.Label() {
                @Override public String get() { return speaker.channelName(); }
            }, new Runnable() {
                @Override public void run() { speaker.nextChannel(); }
            })
            .action("Giọng tiếng Việt", "Bấm để đổi sang giọng khác và nghe thử. Giọng chưa tải về xe thì cần Internet để đọc.", new FormPage.Label() {
                @Override public String get() { return speaker.voiceName(); }
            }, new Runnable() {
                @Override public void run() { speaker.nextVoice(); }
            })
            .note(new FormPage.Label() {
                @Override public String get() { return speaker.status(); }
            }).view;
    }

    /** Trạng thái CarPlay, chỉ đọc trên worker khi trang CarPlay đang mở. */
    private volatile String carplay = "";
    private volatile int shown;
    private volatile boolean pairActive;
    private boolean triedSide;
    private Updater updater;

    private View carPlayPage() {
        FormPage f = form(4, 0).note(new FormPage.Label() {
            @Override public String get() { return carplay; }
        });
        for (final String pkg : new String[]{Phone.CARPLAY, Phone.AUTO}) {
            final String n = Phone.name(pkg);
            f.action("Mở " + n, "", label("Mở"), new Runnable() {
                @Override public void run() { openApp(pkg); }
            }).action("Khởi động lại " + n, "Khi màn hình đen, không nối được điện thoại hoặc mất tiếng.", label("Khởi động lại"), new Runnable() {
                @Override public void run() { restartPhone(pkg); }
            });
        }
        return f.toggle("CarPlay không dây", "Thử nghiệm. Bật thì xe phát Hotspot cho iPhone và rời Wi-Fi đang nối. Tắt thì xe tắt Hotspot và bật lại Wi-Fi. Bật sẵn, tự nối mỗi lần bật xe.", new Setting() {
            @Override public boolean get() { return memory.wireless(); }
            @Override void save(boolean v) { wireless(v); }
        })
            .action("Nối Bluetooth cho CarPlay không dây", "Làm trước khi bật: nối Bluetooth iPhone với xe, bật Wi-Fi trên iPhone.", label("Mở Bluetooth"), new Runnable() {
                @Override public void run() { settings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS); }
            })
            .action("Tự mở khi bật xe", "Mở sau khoảng 10 giây, không mở khi đang ở số R.", new FormPage.Label() {
                @Override public String get() { return startName(); }
            }, new Runnable() {
                @Override public void run() { chooseStart(); }
            })
            .view;
    }

    private void settings(String action) {
        try {
            startActivity(Shop.setting(this, action));
        } catch (android.content.ActivityNotFoundException e) {
            set(result, "Không mở được cài đặt gốc của xe");
        }
    }

    private String startName() {
        String s = memory.startApp();
        return s.length() == 0 ? "Tắt" : s.equals(Memory.PAIR) ? "Mở 2 app" : Phone.isProjection(s) ? Phone.name(s) : appName(s);
    }

    private void start(String what) {
        memory.startApp(what);
        BackgroundService.sync(this, memory);
        refreshForms();
    }

    private void chooseStart() {
        final String[] what = {"", Phone.CARPLAY, Phone.AUTO, Memory.PAIR, null};
        int now = 4;
        for (int i = 0; i < 4; i++) if (what[i].equals(memory.startApp())) now = i;
        choose("Tự mở khi bật xe", new String[]{"Tắt", "CarPlay", "Android Auto", "Mở 2 app", "App khác"}, now, new Choice() {
            @Override public void take(int v) {
                if (what[v] != null) start(what[v]);
                else pick("Tự mở khi bật xe", null, new Picked() {
                    @Override public void take(String pkg) { start(pkg); }
                });
            }
        });
    }

    private View updatePage() {
        return form(6, 0)
            .action("Phiên bản đang dùng", "Bấm để xem có gì mới.", label(updater.current()), new Runnable() {
                @Override public void run() { dialog("Có gì mới trong " + updater.current(), NEWS, null, null); }
            })
            .toggle("Tự cập nhật", "Tải bản mới từ GitHub, chỉ cài khi xe ở số P và đứng yên.", new Setting() {
                @Override public boolean get() { return updater.auto(); }
                @Override void save(boolean v) { updater.auto(v); }
            })
            .action("Kiểm tra bản mới", "github.com/" + Updater.REPO, label("Kiểm tra"), new Runnable() {
                @Override public void run() { checkUpdate(); }
            })
            .action("Mạng Wi-Fi", "Chọn mạng và nhập mật khẩu một lần, xe tự nối lại những lần sau.", label("Mở"), new Runnable() {
                @Override public void run() { settings(android.provider.Settings.ACTION_WIFI_SETTINGS); }
            })
            .toggle("Tự bật Wi-Fi khi mở xe", "Để tự cập nhật và kết nối không dây dùng được ngay.", new Setting() {
                @Override public boolean get() { return memory.wifi(); }
                @Override void save(boolean v) { memory.wifi(v); }
            }).view;
    }

    private FormPage installRows(FormPage f) {
        return f
            .action("Cài đủ tính năng", "Kiểm tra app Google, giọng đọc, ADB; rồi cài phần thiếu từ USB hoặc thư mục Download.", label("Kiểm tra"), new Runnable() {
                @Override public void run() { kit(); }
            })
            .action("Cài app từ file APK", "Chép file .apk vào USB hoặc thư mục Download của xe rồi bấm Tìm.", label("Tìm"), new Runnable() {
                @Override public void run() { findApks(); }
            })
            .note(label("Chỉ cài app bạn tin tưởng. App cài thêm có thể làm xe chậm hoặc mất ổn định."));
    }

    private void kit() {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            afterRead = new Runnable() {
                @Override public void run() { kit(); }
            };
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 3);
            return;
        }
        set(result, "Đang kiểm tra");
        worker.post(new Runnable() {
            @Override public void run() {
                Kit.allowMic(getApplicationContext());
                final List<String> missing = Kit.missing(getApplicationContext(), true);
                final List<Kit.Pack> packs = Kit.found(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        set(result, "");
                        kit(missing, packs);
                    }
                });
            }
        });
    }

    private void kit(List<String> missing, final List<Kit.Pack> packs) {
        StringBuilder b = new StringBuilder(lacking(missing)).append("\n\n")
            .append(Lang.t(packs.isEmpty() ? "Không thấy bộ cài mới nào trong USB hoặc Download." : "Có trong USB hoặc Download, bấm Cài để cài hết:"));
        for (Kit.Pack p : packs) b.append("\n• ").append(p.name);
        dialog("Cài đủ tính năng", b.toString(), packs.isEmpty() ? null : "Cài", new Runnable() {
            @Override public void run() {
                perform("CÀI ĐỦ TÍNH NĂNG", "Đang cài, app lớn mất vài phút", new Job() {
                    @Override public String run() { return Kit.install(getApplicationContext(), packs); }
                });
            }
        });
    }

    private static String lacking(List<String> missing) {
        StringBuilder b = new StringBuilder(Lang.t(missing.isEmpty() ? "Xe đã có đủ phần HUE-EX2 cần." : "Còn thiếu:"));
        for (String s : missing) b.append("\n• ").append(Lang.t(s));
        return b.toString();
    }

    /** Lần đầu mở app mà thiếu phần giọng nói thì nhắc một lần. */
    private void tellKit() {
        if (memory.toldKit()) return;
        memory.toldKit(true);
        List<String> missing = Kit.missing(this, false);
        if (missing.isEmpty()) return;
        dialog("Cài đủ tính năng", lacking(missing) + "\n\n" + Lang.t("Chép bộ cài vào USB, cắm vào xe rồi bấm Kiểm tra. Lần sau vào Ứng dụng › Quản lý app."), "Kiểm tra", new Runnable() {
            @Override public void run() { kit(); }
        });
    }

    private interface Taker { void take(File f); }

    /** Việc chờ người dùng cho quyền đọc bộ nhớ. */
    private Runnable afterRead;

    private void findApks() {
        find("Đang tìm file APK", "Không thấy file .apk trong USB hoặc Download", "Chọn file để cài", new Taker() {
            @Override public void take(File f) { askInstall(f); }
        }, ".apk");
    }

    private void find(final String wait, final String none, final String title, final Taker taker, final String... ends) {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            afterRead = new Runnable() {
                @Override public void run() { find(wait, none, title, taker, ends); }
            };
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 3);
            return;
        }
        set(result, wait);
        worker.post(new Runnable() {
            @Override public void run() {
                final List<File> found = Find.files(android.os.Environment.getExternalStorageDirectory(), ends);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (found.isEmpty()) set(result, none);
                        else pickFile(title, found, taker);
                    }
                });
            }
        });
    }

    private void pickFile(String title, List<File> files, final Taker taker) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout list = column();
        for (final File f : files) {
            LinearLayout line = new LinearLayout(this);
            Button b = control(line, f.getName() + "  ·  " + f.getParent());
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            paint(b, false, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    taker.take(f);
                }
            });
            list.addView(line);
        }
        ScrollView s = new ScrollView(this);
        s.addView(list);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
    }

    private void askInstall(final File f) {
        android.content.pm.PackageInfo info = getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
        if (info == null) {
            set(result, "File không phải APK hợp lệ");
            return;
        }
        info.applicationInfo.sourceDir = f.getPath();
        info.applicationInfo.publicSourceDir = f.getPath();
        String name = info.applicationInfo.loadLabel(getPackageManager()) + (info.versionName == null ? "" : " " + info.versionName);
        dialog("Cài " + name + "?", "Gói: " + info.packageName + "\nFile: " + f.getPath(), "Cài", new Runnable() {
            @Override public void run() {
                perform("CÀI APP " + f.getName(), "Đang cài " + f.getName(), new Job() {
                    @Override public String run() {
                        try {
                            Updater.installFile(getApplicationContext(), f);
                            return "Đã gửi " + f.getName() + " cho hệ thống cài";
                        } catch (IOException e) {
                            return "Không cài được: " + e.getMessage();
                        } catch (RuntimeException e) {
                            return "Không cài được: " + e;
                        }
                    }
                });
            }
        });
    }

    private View managePage() {
        return installRows(form(4, 2)
            .action("App đã cài thêm", "Mở, dừng hoặc gỡ từng app. App gốc của xe không nằm trong danh sách.", label("Xem"), new Runnable() {
                @Override public void run() { manage(); }
            })
            .action("Dừng app chạy ngầm", "Dừng mọi app cài thêm để xe nhẹ hơn. App tự chạy lại khi bạn mở.", label("Dừng hết"), new Runnable() {
                @Override public void run() {
                    dialog("Dừng mọi app cài thêm?", "Nhạc hoặc chỉ đường đang chạy trong các app này sẽ tắt.", "Dừng hết", new Runnable() {
                        @Override public void run() {
                            perform("DỪNG APP", "Đang dừng app", new Job() {
                                @Override public String run() { return Apps.stopAll(getApplicationContext()); }
                            });
                        }
                    });
                }
            })).view;
    }

    private View shopPage() {
        FormPage f = form(4, 3);
        for (String[] app : Shop.APPS) if (app.length > 3) shopRow(f, app);
        f.action("Kho Aurora Store", "Tìm và tải mọi app miễn phí như trên CH Play, tự chọn đúng bản cho xe. App mã nguồn mở, không phải của Google.", new FormPage.Label() {
                @Override public String get() { return Apps.installed(MainActivity.this, Shop.STORE) ? "Mở" : "Cài"; }
            }, new Runnable() {
                @Override public void run() {
                    if (Apps.installed(MainActivity.this, Shop.STORE)) openApp(Shop.STORE);
                    else askShop();
                }
            })
            .note(label("Lần đầu mở kho: bấm Next, Finish rồi Anonymous (không cần tài khoản). Sau đó chọn app bên dưới, bấm Open, Install, rồi Install lần nữa khi máy hỏi."));
        for (String[] app : Shop.APPS) if (app.length == 3) shopRow(f, app);
        return f.view;
    }

    private void shopRow(FormPage f, final String[] app) {
        f.action(app[0], app[1], new FormPage.Label() {
            @Override public String get() { return Apps.installed(MainActivity.this, app[2]) ? "Mở" : "Tải"; }
        }, new Runnable() {
            @Override public void run() {
                if (Apps.installed(MainActivity.this, app[2])) openApp(app[2]);
                else if (app.length > 3) askDirect(app);
                else if (Apps.installed(MainActivity.this, Shop.STORE)) startActivity(Shop.page(app[2]));
                else askShop();
            }
        });
    }

    private void askShop() {
        dialog("Cài kho app?", "Tải Aurora Store (khoảng 10 MB) từ F-Droid. Kho lấy app thẳng từ máy chủ Google Play mà không cần dịch vụ Google. Nên dùng chế độ Anonymous: đăng nhập tài khoản Google vào app ngoài có thể bị Google hạn chế tài khoản.", "Cài", new Runnable() {
            @Override public void run() {
                download("Aurora Store", new Job() {
                    @Override public String run() { return Shop.install(getApplicationContext()); }
                });
            }
        });
    }

    /** App không có trên CH Play: tải thẳng từ nguồn đã ghim chữ ký. */
    private void askDirect(final String[] app) {
        dialog("Cài " + app[0] + "?", Shop.SETTINGS.equals(app[2]) ? "App này có quyền hệ thống. Đổi nhầm mạng, quyền hoặc xóa dữ liệu app gốc có thể làm đầu xe lỗi. Đừng bấm đặt lại về mặc định. Không thích thì gỡ ở Quản lý app." : "Tải thẳng từ trang GitHub chính thức của app. HUE-EX2 kiểm tra chữ ký rồi mới cài.", "Cài", new Runnable() {
            @Override public void run() {
                download(app[0], new Job() {
                    @Override public String run() { return Shop.install(getApplicationContext(), app[2], app[3], app[4]); }
                });
            }
        });
    }

    /** Tải file lớn trên luồng riêng để luồng đọc xe không phải đợi. */
    private void download(final String name, final Job job) {
        set(result, "Đang tải " + name);
        new Thread("kho-app") {
            @Override public void run() {
                final String said = job.run();
                log.add(stamp("HH:mm:ss") + " KHO APP " + name + ": " + said);
                runOnUiThread(new Runnable() {
                    @Override public void run() { MainActivity.set(result, said); }
                });
            }
        }.start();
    }

    private void manage() {
        final List<android.content.pm.ApplicationInfo> all = Apps.added(this);
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = appName(all.get(i).packageName);
        if (names.length == 0) dialog("App đã cài thêm", "Chưa cài thêm app nào.", null, null);
        else choose("App đã cài thêm", names, -1, new Choice() {
            @Override public void take(int v) { manage(all.get(v).packageName); }
        });
    }

    private void manage(final String pkg) {
        final String name = appName(pkg);
        choose(name, new String[]{"Mở", "Dừng", "Gỡ app"}, -1, new Choice() {
            @Override public void take(int v) {
                if (v == 0) openApp(pkg);
                else if (v == 1) {
                    String error = Apps.stop(MainActivity.this, pkg);
                    set(result, error == null ? "Đã dừng " + name : "Không dừng được " + name + ": " + error);
                } else dialog("Gỡ " + name + "?", "Dữ liệu của app này trên xe cũng bị xóa.", "Gỡ app", new Runnable() {
                    @Override public void run() {
                        log.add(stamp("HH:mm:ss") + " GỠ APP " + pkg);
                        Apps.uninstall(getApplicationContext(), pkg);
                    }
                });
            }
        });
    }

    /** Kết quả cài từ PackageInstaller. */
    private final android.content.BroadcastReceiver installed = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            int status = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
            String msg = i.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE);
            boolean gone = i.getBooleanExtra(Apps.REMOVED, false);
            worker.post(new Runnable() {
                @Override public void run() {
                    Kit.allowMic(getApplicationContext());
                    Shop.allow(getApplicationContext());
                }
            });
            set(result, status == android.content.pm.PackageInstaller.STATUS_SUCCESS ? (gone ? "Đã gỡ app" : "Cài xong") : (gone ? "Gỡ" : "Cài") + " không thành công: " + msg);
        }
    };

    private void search() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setHint(Lang.t("Gõ tên chức năng, không cần dấu: camera, eq, kinh, carplay..."));
        box.setTextSize(26);
        box.setTextColor(Ui.TEXT);
        box.setHintTextColor(Ui.MUTED);
        box.setSingleLine();
        c.addView(box, new LinearLayout.LayoutParams(-1, dp(88)));
        final LinearLayout list = column();
        ScrollView s = new ScrollView(this);
        s.addView(list);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        box.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence t, int a, int b, int n) { }
            @Override public void onTextChanged(CharSequence t, int a, int b, int n) { }
            @Override public void afterTextChanged(android.text.Editable e) { results(list, e.toString(), d); }
        });
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
        box.requestFocus();
    }

    private void results(LinearLayout list, String q, final Dialog d) {
        list.removeAllViews();
        int n = 0;
        for (int t = 0; t < TABS.length; t++) {
            int count = Math.max(1, SUBS[t].length);
            for (int k = 0; k < count; k++) {
                String name = SUBS[t].length == 0 ? TABS[t] : TABS[t] + " › " + SUBS[t][k];
                if (!Find.matches(q, name) && !Find.matches(q, Lang.t(name))) continue;
                n++;
                final int page = FIRST[t] + k;
                TextView v = text("Trang " + name, 24, Ui.MARK, false);
                v.setPadding(dp(20), dp(14), dp(20), dp(14));
                v.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS));
                v.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View x) {
                        d.dismiss();
                        pager.open(page);
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
                p.topMargin = dp(8);
                list.addView(v, p);
            }
        }
        for (final FormPage f : forms) {
            for (int i = 0; i < f.items.size() && n < 30; i++) {
                String[] it = f.items.get(i);
                if (!Find.matches(q, it[0] + " " + it[1] + " " + f.section) && !Find.matches(q, Lang.t(it[0]) + " " + Lang.t(it[1]) + " " + Lang.t(f.section))) continue;
                n++;
                final int row = i;
                TextView t = text(it[0] + "\n" + f.section, 24, Ui.TEXT, false);
                t.setPadding(dp(20), dp(14), dp(20), dp(14));
                t.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS));
                t.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        d.dismiss();
                        pager.open(f.page);
                        f.reveal(row);
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
                p.topMargin = dp(8);
                list.addView(t, p);
            }
        }
        if (n == 0 && q.trim().length() > 0) list.addView(text("Không thấy chức năng nào", 24, Ui.MUTED, false));
    }

    private void checkUpdate() {
        set(result, "Đang hỏi GitHub");
        worker.post(new Runnable() {
            @Override public void run() {
                Updater.Release r = null;
                String said;
                try {
                    r = updater.latest();
                    said = r == null ? "Đang dùng bản mới nhất (" + updater.current() + ")" : "Có bản " + r.version;
                } catch (java.io.IOException e) {
                    said = "Không hỏi được GitHub: " + e.getMessage();
                }
                final Updater.Release found = r;
                final String told = said;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        set(result, told);
                        if (found != null) askUpdate(found);
                    }
                });
            }
        });
    }

    private void askUpdate(final Updater.Release r) {
        dialog("Cài bản " + r.version + "?", "App sẽ tải bản mới từ GitHub, tự đóng trong lúc cài rồi chạy lại. Chỉ cài khi xe ở số P và đứng yên.", "Cài", new Runnable() {
            @Override public void run() {
                if (last == null || !last.parked()) {
                    set(result, Talk.NOT_PARKED);
                    return;
                }
                perform("CẬP NHẬT " + r.version, "Đang tải bản " + r.version, new Job() {
                    @Override public String run() { return updater.install(r); }
                });
            }
        });
    }

    private void restartPhone(final String pkg) {
        final String n = Phone.name(pkg);
        dialog("Khởi động lại " + n + "?", n + " sẽ tắt vài giây, nhạc và chỉ đường trên điện thoại tạm ngắt rồi nối lại.", "Khởi động lại", new Runnable() {
            @Override public void run() {
                final boolean reverse = last != null && "R".equals(last.gear());
                perform("KHỞI ĐỘNG LẠI " + n, "Đang khởi động lại " + n, new Job() {
                    @Override public String run() {
                        String told = Phone.restart(getApplicationContext(), pkg, reverse);
                        // App gốc dừng là quên cờ không dây.
                        return Phone.CARPLAY.equals(pkg) && memory.wireless() && !reverse ? WirelessCarPlay.connect(getApplicationContext()) : told;
                    }
                });
            }
        });
    }

    /** Đang bật không dây mà chưa nối thì nối, vì app gốc chỉ hiện câu bảo cắm cáp. */
    private void openCarPlay() {
        if (!memory.wireless()) {
            openApp(Phone.CARPLAY);
            return;
        }
        perform("MỞ CARPLAY", "Đang nối CarPlay không dây", new Job() {
            @Override public String run() {
                String told = Phone.look(getApplicationContext()).connected ? WirelessCarPlay.READY : WirelessCarPlay.connect(getApplicationContext());
                if (WirelessCarPlay.READY.equals(told)) runOnUiThread(new Runnable() {
                    @Override public void run() { openApp(Phone.CARPLAY); }
                });
                return told;
            }
        });
    }

    private void wireless(final boolean v) {
        memory.wireless(v);
        final Job job = new Job() {
            @Override public String run() {
                return v ? WirelessCarPlay.connect(getApplicationContext()) : WirelessCarPlay.off(getApplicationContext());
            }
        };
        if (!busy) {
            perform("CARPLAY KHÔNG DÂY", v ? "Đang bật CarPlay không dây" : "Đang tắt CarPlay không dây", job);
            return;
        }
        // Lần bật trước có thể còn đang chờ iPhone: không bỏ qua lần bấm này, chạy ngay sau đó.
        worker.post(new Runnable() {
            @Override public void run() {
                final String told = job.run();
                runOnUiThread(new Runnable() {
                    @Override public void run() { MainActivity.set(result, told); }
                });
            }
        });
    }

    private void openApp(String pkg) {
        Intent i = Phone.open(this, pkg);
        if (i == null) set(result, Apps.installed(this, pkg) ? "App này chạy ngầm, không có màn hình để mở" : "Xe chưa cài " + appName(pkg));
        else startActivity(i);
    }

    private View appsPage() {
        LinearLayout a = new LinearLayout(this);
        pairOpen = control(a, "Mở 2 app");
        pairPick = control(a, "Chọn 2 app");
        pairClose = control(a, "Thoát 2 app");
        pairOpen.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPair(); }
        });
        pairPick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickPair(); }
        });
        pairClose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                perform("THOÁT 2 APP", "Đang thoát hai app", new Job() {
                    @Override public String run() { return SplitWindows.close(getApplicationContext(), memory); }
                });
            }
        });
        FormPage page = form(4, 1).custom(text("Chạy hai app cạnh nhau", 26, Ui.TEXT, false)).custom(a).note(new FormPage.Label() {
            @Override public String get() {
                return memory.left().length() == 0 ? "Chưa chọn app" : "Trái: " + appName(memory.left()) + " · Phải: " + appName(memory.right());
            }
        }).action("Tỉ lệ chia màn hình", "Bề ngang của app bên trái. Áp dụng từ lần mở sau.", new FormPage.Label() {
            @Override public String get() { return memory.split() + "%"; }
        }, new Runnable() {
            @Override public void run() { memory.nextSplit(); }
        });
        for (int i = 0; i < Memory.PAIRS; i++) {
            final int n = i;
            page.action("Cặp app " + (i + 1), "", new FormPage.Label() {
                @Override public String get() {
                    String[] p = memory.saved(n);
                    return p == null ? "Lưu cặp đang chọn" : appName(p[0]) + " | " + appName(p[1]);
                }
            }, new Runnable() {
                @Override public void run() { savedPair(n); }
            });
        }
        return page.action("Khóa màn hình cho trẻ em", "Chặn chạm nhưng hình vẫn hiện, kể cả camera lùi. Giữ 3 giây để mở.", label("Khóa"), new Runnable() {
            @Override public void run() { lockScreen(); }
        }).view;
    }

    private void savedPair(final int n) {
        final String[] p = memory.saved(n);
        if (p == null) {
            if (memory.left().length() == 0) pickPair();
            else memory.saved(n, memory.left(), memory.right());
            return;
        }
        choose("Cặp app " + (n + 1), new String[]{"Mở", "Xóa"}, -1, new Choice() {
            @Override public void take(int v) {
                if (v == 1) memory.forget(n);
                else {
                    memory.pair(p[0], p[1]);
                    openPair();
                }
            }
        });
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg + " (đã gỡ)";
        }
    }

    /** Từng cặp tiêu đề, nội dung. */
    private void read(String title, String... parts) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.length; i += 2) {
            b.append(i > 0 ? "\n\n" : "").append(Lang.t(parts[i]).toUpperCase(Locale.ROOT)).append('\n').append(Lang.t(parts[i + 1]));
        }
        // Đã dịch từng phần ở trên; để String thì bị dịch lần nữa.
        dialog(title, new android.text.SpannableString(b), null, null);
    }

    /** res/raw/features.txt: dòng bắt đầu bằng # là nhóm, * là tính năng app khác thu phí, - là còn lại. */
    private void features() {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(getResources().openRawResource(
                getResources().getIdentifier(Lang.english ? "features_en" : "features", "raw", getPackageName())), "UTF-8"));
            try {
                for (String s = r.readLine(); s != null; s = r.readLine()) {
                    int from = b.length();
                    boolean group = s.startsWith("#");
                    b.append(group ? (from == 0 ? "" : "\n") : "• ").append(s, 2, s.length());
                    if (!s.startsWith("-")) b.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), from, b.length(), 0);
                    if (group) b.setSpan(new android.text.style.ForegroundColorSpan(Ui.MARK), from, b.length(), 0);
                    b.append('\n');
                }
            } finally {
                r.close();
            }
        } catch (IOException e) {
            b.append(e.getMessage());
        }
        dialog("Tất cả tính năng", b, null, null);
    }

    private void privacy() {
        read("Riêng tư",
            "Không thu thập dữ liệu", "HUE-EX2 không thu thập, không bán và không gửi dữ liệu xe hay thông tin của bạn cho bất kỳ ai, kể cả tác giả. Không quảng cáo, không theo dõi, không cần tài khoản.",
            "Mọi thứ nằm trên xe", "Cài đặt, bản sao lưu và nhật ký chỉ lưu trong bộ nhớ đầu xe và USB bạn cắm. Gỡ app là xóa hết.",
            "Kết nối mạng", "App hỏi GitHub xem có bản mới không (tắt được ở Cài đặt › Cập nhật). Khi bạn bấm cài kho app, app tải Aurora Store từ F-Droid; các app ở đầu danh sách tải từ GitHub. Không gửi đi dữ liệu xe hay dữ liệu người dùng. Aurora Store là app riêng, có chính sách riêng.",
            "Giọng nói", "Câu bạn nói do dịch vụ nhận giọng nói có sẵn trên đầu xe chuyển thành chữ, theo chính sách của nhà cung cấp dịch vụ đó. HUE-EX2 không ghi âm, chỉ ghi chữ của lệnh vào nhật ký trên xe.",
            "Mã nguồn công khai", "Ai cũng kiểm tra được tại github.com/shuchan/HUE-EX2.");
    }

    private void donate() {
        ImageView qr = new ImageView(this);
        qr.setImageResource(getResources().getIdentifier("donate_qr", "drawable", getPackageName()));
        qr.setAdjustViewBounds(true);
        LinearLayout c = panel();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        c.addView(text("MB Bank · Tran Ngoc Thuat", 30, Ui.TEXT, true));
        c.addView(text("Số tài khoản: 9699666666", 24, Ui.MUTED, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(560));
        p.topMargin = dp(20);
        c.addView(qr, p);
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        d.show();
        d.getWindow().setLayout(dp(900), -2);
    }

    private void zalo() {
        ImageView qr = new ImageView(this);
        qr.setImageResource(getResources().getIdentifier("zalo_qr", "drawable", getPackageName()));
        qr.setAdjustViewBounds(true);
        LinearLayout c = panel();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        c.addView(text("Quét mã Zalo để báo lỗi hoặc hỏi về app", 26, Ui.TEXT, true));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(620));
        p.topMargin = dp(20);
        c.addView(qr, p);
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        d.show();
        d.getWindow().setLayout(dp(760), -2);
    }

    private View maintenancePage() {
        return form(6, 1)
            .action("Chế độ xưởng", "Trước khi đưa xe đi bảo dưỡng: ẩn biểu tượng HUE-EX2, dừng mọi việc chạy nền, lớp nổi, ghi hình và trả EQ gốc cho xe. Cài đặt của bạn vẫn được giữ.", label("Kích hoạt"), new Runnable() {
                @Override public void run() {
                    dialog("Bật chế độ xưởng?", "App sẽ ẩn và đóng lại. Để thoát: chạm nhanh 5 lần vào góc dưới bên trái màn hình, ngay trên vòng tròn về màn hình chính. Mọi cài đặt sẽ chạy lại như cũ.", "Kích hoạt", new Runnable() {
                        @Override public void run() {
                            Workshop.enter(MainActivity.this);
                            finish();
                        }
                    });
                }
            })
            .action("Sao lưu cài đặt ra USB", "Làm trước khi khôi phục xuất xưởng. Sau đó app tự cập nhật bản sao mỗi khi bạn rời app.", label("Sao lưu"), new Runnable() {
                @Override public void run() {
                    perform("SAO LƯU CÀI ĐẶT", "Đang sao lưu", new Job() {
                        @Override public String run() { return Keep.save(getApplicationContext(), false); }
                    });
                }
            })
            .action("Khôi phục cài đặt", "Lấy lại mọi cài đặt của HUE-EX2 từ bản sao mới nhất trên USB hoặc trong máy.", label("Khôi phục"), new Runnable() {
                @Override public void run() {
                    File f = Keep.newest(MainActivity.this);
                    if (f == null) set(result, "Chưa có bản sao nào");
                    else askRestore(f);
                }
            })
            .info("Cách thoát chế độ xưởng", "Chạm nhanh 5 lần trong 3 giây vào góc dưới bên trái màn hình, ngay trên vòng tròn về màn hình chính. Hoặc từ máy tính: adb shell am start -n com.thuattn.ex2/.MainActivity")
            .info("Những gì không đổi", "App không đổi phần mềm gốc nên không có gì cần khôi phục thêm. Chế độ lái, AEB, AVAS mà bạn đã chỉnh vẫn giữ nguyên như trong cài đặt gốc của xe.").view;
    }

    private void askRestore(File f) {
        dialog("Khôi phục cài đặt?", "Dùng bản sao ngày " + Keep.date(f) + ". Cài đặt hiện tại của HUE-EX2 sẽ bị thay.", "Khôi phục", new Runnable() {
            @Override public void run() {
                String said = Keep.restore(getApplicationContext());
                log.add(stamp("HH:mm:ss") + " " + said);
                if (said.startsWith("Đã")) reload();
                else set(result, said);
            }
        });
    }

    private View aboutPage() {
        return form(6, 2)
            .action("Tất cả tính năng", "Danh sách đầy đủ. Chữ đậm là tính năng mà app khác cho EX2 thu phí.", label("Xem"), new Runnable() {
                @Override public void run() { features(); }
            })
            .action("Nhật ký", "Lưu dữ liệu xe và các lệnh đã gửi để tìm lỗi.", label("Lưu nhật ký"), new Runnable() {
                @Override public void run() { saveLog(); }
            })
            .action("Dev", "App miễn phí. Nếu bạn phải trả tiền để có app, bạn đã bị lừa. Bản chính thức chỉ có tại github.com/shuchan/HUE-EX2.", label("Thuat Ice Tea (Shuchan)"), new Runnable() {
                @Override public void run() { }
            })
            .action("Lưu ý khi dùng", "Xe đã thử, trách nhiệm, giới hạn an toàn, cách gỡ khi không hợp với xe.", label("Xem"), new Runnable() {
                @Override public void run() {
                    read("Lưu ý khi dùng",
                        "Xe đã thử", "App được viết và thử nghiệm trên Geely EX2 Max, đầu xe IHU629G, phần mềm 1121. Xe đời khác hoặc phần mềm khác có thể dùng tín hiệu khác, nên một số mục có thể không chạy hoặc chạy chưa đúng.",
                        "Trách nhiệm khi dùng", "Đây là app miễn phí, không chính thức, không liên quan tới Geely hay đại lý. Bạn tự quyết định và tự chịu trách nhiệm với mọi cài đặt, mọi lệnh gửi tới xe. Khi xe đang chạy, hãy tập trung lái và hạn chế thao tác trên màn hình.",
                        "Giới hạn an toàn có sẵn", "Trừ điều hòa, sạc không dây và âm lượng, mọi lệnh chỉ gửi khi xe ở số P và đứng yên. Cốp, kính và rời xe luôn hỏi xác nhận. Khi vào số R, app không che camera lùi.",
                        "Nếu không tương thích với xe của bạn", "App không sửa phần mềm gốc của xe. Gặp lỗi: tắt mục đó trong app, hoặc gỡ app là xe trở lại như cũ. Những gì app đã đổi trên xe (chế độ lái, AEB, AVAS, EQ…) vẫn chỉnh lại được trong cài đặt gốc của xe. Cách cuối cùng: khôi phục cài đặt gốc của đầu xe.");
                }
            })
            .action("Riêng tư", "App không thu thập và không gửi đi dữ liệu nào của xe hay của bạn.", label("Xem"), new Runnable() {
                @Override public void run() { privacy(); }
            })
            .action("Ủng hộ tác giả", "App miễn phí. Nếu thấy hữu ích, bạn có thể mời tác giả ly cà phê.", label("Mã QR"), new Runnable() {
                @Override public void run() { donate(); }
            })
            .action("Liên hệ tác giả", "Quét mã Zalo để báo lỗi hoặc hỏi về app.", label("Zalo"), new Runnable() {
                @Override public void run() { zalo(); }
            })
            .info("Báo lỗi, góp ý", "Nhắn Zalo ở trên, hoặc bấm Lưu nhật ký rồi gửi kèm mô tả lỗi tại github.com/shuchan/HUE-EX2/issues.").view;
    }

    static final int VERSION = 49;

    /** Mỗi phiên bản tự chụp các trang một lần vào thư mục nhật ký, để kiểm tra giao diện mà không cần chạm màn hình xe. */
    private void shoot() {
        if (memory.shot() == VERSION || pager.getWidth() == 0) return;
        memory.shot(VERSION);
        for (int i = 0; i < pager.getChildCount(); i++) {
            View v = pager.getChildAt(i);
            final Bitmap b = Bitmap.createBitmap(v.getWidth() / 2, v.getHeight() / 2, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(Ui.BG);
            c.scale(0.5f, 0.5f);
            v.draw(c);
            final File f = new File(logDir(), "trang-" + (i + 10) + ".png");
            worker.post(new Runnable() {
                @Override public void run() {
                    try {
                        FileOutputStream o = new FileOutputStream(f);
                        try {
                            b.compress(Bitmap.CompressFormat.PNG, 100, o);
                        } finally {
                            o.close();
                            b.recycle();
                        }
                    } catch (IOException e) {
                        log.add(stamp("HH:mm:ss") + " Không lưu được ảnh trang: " + e.getMessage());
                    }
                }
            });
        }
    }

    private View rawPage() {
        LinearLayout c = column();
        LinearLayout line = new LinearLayout(this);
        TextView hint = text("Giá trị thô từ xe, dùng khi cần tìm lỗi", 22, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(hint, new LinearLayout.LayoutParams(0, -1, 1));
        c.addView(line);
        ScrollView scroll = new ScrollView(this);
        rawText = text("", 20, Ui.TEXT, false);
        // Tên tín hiệu giữ tiếng Việt: dịch cả bảng mỗi giây thì tốn máy.
        ((Ui.Words) rawText).name = true;
        rawText.setTypeface(Typeface.MONOSPACE);
        scroll.addView(rawText);
        c.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private void showTab(int n) {
        for (int i = 0; i < tabs.length; i++) {
            boolean on = n >= FIRST[i] && (i + 1 == FIRST.length || n < FIRST[i + 1]);
            tabs[i].setTextColor(on ? Ui.TEXT : Ui.MUTED);
            tabs[i].getCompoundDrawables()[1].setTint(on ? Ui.MARK : Ui.MUTED);
            ((GradientDrawable) tabs[i].getBackground()).setColor(on ? Ui.BUTTON : Ui.CARD);
        }
        sound.visible(n == EQ && active);
        shown = n;
        // Không chờ lượt đọc xe sau, nếu không công tắc hiện sai tới 2 giây.
        refreshForms();
    }

    @Override public void onBackPressed() {
        if (pager.page() > 0) pager.open(0);
        else super.onBackPressed();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 3) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED && afterRead != null) afterRead.run();
            else set(result, "Chưa có quyền đọc bộ nhớ");
        } else if (code != 2) sound.permission(r);
        else if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) listen();
        else set(result, "Chưa có quyền micro");
    }

    private void listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            dialog("Dùng giọng nói?", "HUE-EX2 chỉ nghe sau khi bạn bấm Nói. Âm thanh được gửi tới dịch vụ giọng nói của Google "
                + "để chuyển thành chữ, nên cần Internet. HUE-EX2 không lưu âm thanh.", "Đồng ý", new Runnable() {
                    @Override public void run() { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 2); }
                });
            return;
        }
        if (voice == null) voice = new Voice(getApplicationContext());
        if (orb == null) orb = new Orb(this);
        if (voice.listening()) {
            // Bấm lần nữa khi đang nghe thì hủy.
            voice.stop();
            orb.hide();
            return;
        }
        collectSayable();
        orb.show(Orb.LISTEN, "Đang nghe...", 0);
        voice.listen(new Voice.Listener() {
            @Override public void partial(String s) { orb.show(Orb.LISTEN, s, 0); }
            @Override public void level(float rms) { orb.level(rms); }
            @Override public void failed(String why) {
                set(result, why);
                orb.show(Orb.FAIL, why, 2500);
            }
            @Override public void heard(String s) {
                set(result, s);
                orb.show(Orb.THINK, s, 0);
                log.add(stamp("HH:mm:ss") + " NÓI: " + s + " [" + voice.timing() + "]");
                obey(s, VoiceIntent.parse(s));
            }
        });
    }

    private void obey(String heard, VoiceIntent v) {
        if (v.type == VoiceIntent.Type.UNKNOWN || v.type == VoiceIntent.Type.MUSIC) {
            String app = Apps.open(this, heard, true);
            if (app != null) {
                answer(app);
                return;
            }
        }
        if (v.type == VoiceIntent.Type.UNKNOWN || strongSetting(heard)) {
            String a = voiceSetting(heard);
            if (a != null) {
                if (a.length() > 0) answer(a);
                return;
            }
        }
        Talk.obey(heard, v, last, new Talk.Host() {
            @Override public void send(Commands.Kind k, int value) {
                speak = true;
                MainActivity.this.send(k, value);
            }
            @Override public void confirm(VoiceIntent v) { MainActivity.this.confirm(v); }
            @Override public String eq(boolean on) { return sound.power(on); }
            @Override public String preset(int i) { return sound.preset(i); }
            @Override public void camera() { BackgroundService.camera(MainActivity.this); }
            @Override public Player player() { return Player.now(MainActivity.this); }
            @Override public String bright(int percent, boolean step) { return BackgroundService.bright(MainActivity.this, percent, step); }
            @Override public String volume(int delta) {
                CarSound c = new CarSound(getApplicationContext());
                try {
                    return c.step(delta);
                } finally {
                    c.close();
                }
            }
            @Override public void answer(String s) { MainActivity.this.answer(s); }
            @Override public void ask(String s) { google(s); }
        });
    }

    private void google(String s) {
        AskGoogle.ask(getApplicationContext(), s, new AskGoogle.Said() {
            @Override public void answer(final String a) {
                runOnUiThread(new Runnable() {
                    @Override public void run() { if (!isDestroyed()) MainActivity.this.answer(a); }
                });
            }
        });
    }

    private void confirm(VoiceIntent v) {
        if (v.type == VoiceIntent.Type.LEAVE) confirmAloud(leave, "Bạn xác nhận rời xe trên màn hình");
        else if (v.kind == Commands.Kind.HOOD) confirmAloud(hood, "Bạn xác nhận mở cốp trước trên màn hình");
        else if (v.kind == Commands.Kind.TRUNK) confirmAloud(trunk, "Bạn xác nhận mở cốp sau trên màn hình");
        else if (busy || last == null || !last.parked()) answer(Talk.NOT_PARKED);
        else {
            answer("Bạn xác nhận trên màn hình");
            if (v.kind == Commands.Kind.LINGER) askLinger(v.value);
            else askWindow(v.kind, v.value);
        }
    }

    /** Câu nói từ nút vô lăng cần xác nhận. Chỉ mở hộp thoại, không bao giờ gửi lệnh ngay, vì app khác cũng gọi được màn hình này. */
    private void take(Intent i) {
        String s = i == null ? null : i.getStringExtra(HEARD);
        if (s == null) return;
        i.removeExtra(HEARD);
        VoiceIntent v = VoiceIntent.parse(s);
        if (!Talk.needsConfirm(v)) return;
        pending = v;
        pendingUntil = android.os.SystemClock.elapsedRealtime() + 10000;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        // Dữ liệu cũ có thể đã lạc hậu; chờ lần đọc kế tiếp rồi mới hỏi.
        take(i);
    }

    private void confirmAloud(Button b, String prompt) {
        if (!b.isEnabled()) {
            answer(Talk.NOT_PARKED);
            return;
        }
        answer(prompt);
        b.performClick();
    }

    private void answer(String s) {
        set(result, s);
        if (orb == null) orb = new Orb(this);
        orb.show(s.startsWith("Chưa") || s.startsWith("Không") || s.startsWith("Lỗi") ? Orb.FAIL : Orb.DONE, s, Orb.time(s));
        if (voice == null) voice = new Voice(getApplicationContext());
        voice.say(s);
    }

    /** Một thứ điều khiển được bằng giọng nói: dòng cài đặt, trang, hoặc nút. */
    private static final class Said {
        final String name;
        final int page;
        final FormPage form;
        final int row;
        final Button button;

        Said(String name, int page, FormPage form, int row, Button button) {
            this.name = name;
            this.page = page;
            this.form = form;
            this.row = row;
            this.button = button;
        }
    }

    private final List<Said> said = new ArrayList<Said>();
    private final List<String> sayNames = new ArrayList<String>();

    /** Dựng lại mỗi lần bắt đầu nghe, vì chữ trên nút có thể đổi. Dòng cài đặt đứng trước nên thắng khi bằng điểm. */
    private void collectSayable() {
        said.clear();
        for (FormPage f : forms) {
            for (int i = 0; i < f.items.size(); i++) said.add(new Said(f.items.get(i)[0], f.page, f, i, null));
        }
        for (int t = 0; t < TABS.length; t++) {
            said.add(new Said(TABS[t], FIRST[t], null, 0, null));
            for (int k = 0; k < SUBS[t].length; k++) said.add(new Said(SUBS[t][k], FIRST[t] + k, null, 0, null));
        }
        for (int p = 0; p < pager.getChildCount(); p++) buttons(pager.getChildAt(p), p);
        sayNames.clear();
        for (Said w : said) sayNames.add(w.name);
        // Lần đầu bỏ dấu mọi tên mất hơn 1 giây, nên làm trước ở luồng khác.
        final String[] names = sayNames.toArray(new String[0]);
        worker.post(new Runnable() {
            @Override public void run() { for (String s : names) VoiceIntent.plain(s); }
        });
    }

    private void buttons(View v, int page) {
        if (v instanceof Button) {
            String t = (v instanceof Ui.Press ? ((Ui.Press) v).raw : ((Button) v).getText().toString()).trim();
            if (t.length() >= 2 && t.length() <= 40) said.add(new Said(t, page, null, 0, (Button) v));
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) buttons(g.getChildAt(i), page);
        }
    }

    int sayable(String heard) {
        if (sayNames.isEmpty()) collectSayable();
        return VoiceMatch.best(heard, sayNames);
    }

    boolean strongSetting(String heard) {
        int i = sayable(heard);
        return i >= 0 && said.get(i).form != null && VoiceMatch.strong(heard, said.get(i).name);
    }

    private static String lower(String s) {
        return s.length() > 1 && Character.isUpperCase(s.charAt(1)) ? s : s.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + s.substring(1);
    }

    private void front() {
        // Khi lùi không đưa gì đè lên camera lùi.
        if (!visible && !BackgroundService.reversing) startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /**
     * Làm theo câu nói nếu nó là tên một cài đặt, trang hay nút. null nếu không khớp gì;
     * chuỗi rỗng nếu câu trả lời đến sau (lệnh gửi xe). Nút đi qua đúng đường bấm tay nên vẫn có xác nhận và kiểm tra số P.
     */
    String voiceSetting(String heard) {
        int i = sayable(heard);
        if (i < 0) return null;
        Said w = said.get(i);
        int verb = VoiceMatch.verb(heard);
        Object h = w.form == null ? null : w.form.handles.get(w.row);
        if (h instanceof FormPage.Flag) {
            FormPage.Flag f = (FormPage.Flag) h;
            if (verb == VoiceMatch.NONE) {
                front();
                pager.open(w.page);
                w.form.reveal(w.row);
                return w.name + (f.get() ? " đang bật" : " đang tắt");
            }
            boolean on = verb == VoiceMatch.ON;
            if (f.get() == on) return w.name + (on ? " đã bật sẵn" : " đã tắt sẵn");
            String before = result.getText().toString();
            speak = true;
            f.set(on);
            refreshForms();
            if (f.get() == on) {
                speak = false;
                return (on ? "Đã bật " : "Đã tắt ") + lower(w.name);
            }
            if (busy) return "";
            speak = false;
            // Có hộp thoại xác nhận hoặc lý do không làm được: đưa màn hình lên cho người lái thấy.
            front();
            pager.open(w.page);
            String now = result.getText().toString();
            return now.length() > 0 && !now.equals(before) ? now : "Bạn xác nhận trên màn hình";
        }
        front();
        pager.open(w.page);
        if (w.form != null) w.form.reveal(w.row);
        if (h instanceof Runnable) {
            ((Runnable) h).run();
            return "Đã chọn " + lower(w.name);
        }
        if (w.button != null) {
            if (!w.button.isEnabled()) return w.name + " chưa dùng được lúc này";
            speak = true;
            w.button.performClick();
            if (busy) return "";
            speak = false;
            return "Đã bấm " + lower(w.name);
        }
        return "Đã mở " + w.name;
    }

    private LinearLayout panel() {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(24), dp(8), dp(24), dp(8));
        c.setBackground(Ui.shape(this, Ui.CARD, Ui.CARD_RADIUS));
        return c;
    }

    private static final String PINCH = "Kiểm tra không có tay, đầu, trẻ em hay thú nuôi ở cửa kính.";

    private Runnable run(final Commands.Kind kind, final int value) {
        return new Runnable() {
            @Override public void run() { send(kind, value); }
        };
    }

    private void ask(Button b, final String title, final String message, final String yes, final Runnable go) {
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dialog(title, message, yes, go);
            }
        });
    }

    private void toggleMemory() {
        if (memory.on()) {
            memory.stop();
            BackgroundService.sync(this, memory);
            set(result, "Đã tắt nhớ chế độ");
            refreshControls();
            return;
        }
        if (last == null) return;
        final int d = Commands.indexOf(Commands.DRIVE_NAMES, last.driveMode());
        final int r = Commands.indexOf(Commands.REGEN_NAMES, last.regen());
        if (d == 0 || r == 0) {
            set(result, "Chưa đọc được chế độ hiện tại");
            return;
        }
        dialog("Nhớ " + last.driveMode() + " và phanh tái sinh " + last.regen() + "?",
            "Mỗi lần bật xe, HUE-EX2 đặt lại hai chế độ này khi xe còn ở số P. "
                + sapo(),
            "Bật nhớ", new Runnable() {
                @Override public void run() {
                    memory.start(d, r);
                    BackgroundService.sync(MainActivity.this, memory);
                    set(result, "Đã bật nhớ chế độ");
                    refreshControls();
                }
            });
    }

    /** Hộp thoại tự vẽ vì giao diện mặc định trên xe chữ chìm và nút quá nhỏ. yes = null thì chỉ có nút Đóng. */
    private void dialog(String title, CharSequence message, String yes, final Runnable go) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        ((GradientDrawable) c.getBackground()).setStroke(dp(2), Ui.BUTTON);
        c.addView(text(title, 34, Ui.TEXT, true));
        TextView m = text("", 26, Ui.TEXT, false);
        m.setText(message);
        m.setPadding(0, dp(16), 0, dp(24));
        // Chữ dài thì cuộn, nút luôn nằm trong màn hình.
        ScrollView box = new ScrollView(this);
        box.addView(m);
        c.addView(box, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout line = new LinearLayout(this);
        Button no = control(line, yes == null ? "Đóng" : "Hủy");
        paint(no, false, true);
        no.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        if (yes != null) {
            Button ok = control(line, yes);
            paint(ok, true, true);
            ok.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    go.run();
                }
            });
        }
        c.addView(line, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(c, new ViewGroup.LayoutParams(dp(900), -2));
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(900), -2);
    }

    private void openPair() {
        final String l = memory.left();
        final String r = memory.right();
        if (l.length() == 0 || r.length() == 0) {
            pickPair();
            return;
        }
        if (!SplitWindows.enabled(this)) {
            dialog("Bật chế độ hai app?", "HUE-EX2 bật cửa sổ tự do trong cài đặt Android của xe. "
                + "Thay đổi chỉ có tác dụng sau khi màn hình khởi động lại.", "Bật", new Runnable() {
                    @Override public void run() { enableSplit(); }
                });
            return;
        }
        if (memory.splitBoot() == SplitWindows.bootCount(this)) {
            dialog("Cần khởi động lại màn hình", RESTART, null, null);
            return;
        }
        perform("MỞ 2 APP " + l + " | " + r, "Đang mở hai app", new Job() {
            @Override public String run() { return SplitWindows.open(getApplicationContext(), l, r, memory.split()); }
        });
    }

    /** Không khởi động lại bằng lệnh: dự án drive_assist ghi nhận loa nổ tiếng lớn khi app gọi reboot. */
    private static final String RESTART = "Vặn nhỏ âm lượng, để xe ở số P, rồi giữ nút bên trái nút micro trên vô lăng "
        + "khoảng 15 giây tới khi màn hình tắt và lên lại. Loa có thể phát tiếng bụp khi khởi động.";

    private void enableSplit() {
        SplitWindows.enable(this);
        memory.splitBoot(SplitWindows.bootCount(this));
        set(result, "Đã bật, cần khởi động lại màn hình");
        dialog("Đã bật chế độ hai app", RESTART, null, null);
    }

    private interface Picked { void take(String pkg); }

    private void pickPair() {
        pick("Chọn app bên trái", null, new Picked() {
            @Override public void take(final String left) {
                pick("Chọn app bên phải", left, new Picked() {
                    @Override public void take(String right) {
                        memory.pair(left, right);
                        set(result, "Đã lưu hai app");
                        refreshControls();
                    }
                });
            }
        });
    }

    /** skip: app không hiện trong danh sách, null là hiện hết. */
    private void pick(String title, final String skip, final Picked picked) {
        final PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout list = column();
        LinearLayout line = null;
        int n = 0;
        for (final ResolveInfo a : apps) {
            final String pkg = a.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || pkg.equals(skip)) continue;
            if (n++ % 3 == 0) {
                line = new LinearLayout(this);
                list.addView(line);
            }
            Button b = control(line, a.loadLabel(pm).toString());
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            paint(b, false, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    picked.take(pkg);
                }
            });
        }
        while (line != null && n++ % 3 != 0) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        ScrollView s = new ScrollView(this);
        s.addView(list);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
    }

    private void leaveCar() {
        perform("RỜI XE", "Đang chuẩn bị rời xe", new Job() {
            @Override public String run() {
                String w = commands.send(Commands.Kind.WINDOWS, 0);
                if (w.startsWith("Chưa gửi")) return w;
                String a = commands.send(Commands.Kind.POWER, 0);
                Habits.pause(getApplicationContext());
                boolean ok = w.equals(Commands.DONE) && a.equals(Commands.DONE);
                final String open = new Snapshot(source.readAll()).stillOpen();
                if (open.length() > 0) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (active) dialog("Còn mở: " + open, "Đóng lại rồi khóa xe trước khi đi.", null, null);
                        }
                    });
                }
                return (ok ? "Kính đã đóng, điều hòa đã tắt" : "Kính: " + w + " · Điều hòa: " + a)
                    + (open.length() > 0 ? " · CÒN MỞ: " + open : "");
            }
        });
    }

    private interface Job {
        String run();
    }

    private View choices(String title, String[] names, Button[] out, final Commands.Kind kind) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(text(title, 26, Ui.TEXT, false), new LinearLayout.LayoutParams(dp(220), -2));
        for (int i = 0; i < names.length; i++) {
            final int value = i + 1;
            out[i] = control(line, names[i]);
            out[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { send(kind, value); }
            });
        }
        return line;
    }

    private void flip(Button b, final Commands.Kind kind) {
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Boolean on = last == null ? null : last.flag(kind.check);
                if (on != null) send(kind, on ? 0 : 1);
            }
        });
    }

    private void step(Button b, final Commands.Kind kind, final int delta) {
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (last == null) return;
                Double now = kind == Commands.Kind.TEMP ? last.tempValue() : last.fanValue();
                if (now == null) return;
                int next = (int) Math.round(now) + delta;
                if (Commands.valid(kind, next)) send(kind, next);
            }
        });
    }

    /** Cảnh điều hòa một chạm: bật nguồn, A/C, hướng gió, nhiệt độ và quạt trong một lượt. Dùng được cả khi xe chạy. */
    private void scene(final String name, final String done, final boolean ac, final int vent, final int temp, final int fan) {
        perform("CANH " + name, name + "…", new Job() {
            @Override public String run() {
                commands.send(Commands.Kind.POWER, 1);
                commands.send(Commands.Kind.AC, ac ? 1 : 0);
                commands.send(Commands.Kind.VENT, vent);
                commands.send(Commands.Kind.TEMP, temp);
                String last = commands.send(Commands.Kind.FAN, fan);
                return Commands.DONE.equals(last) ? done : last;
            }
        });
    }

    private void send(final Commands.Kind kind, final int value) {
        final boolean aloud = speak;
        perform("LỆNH " + kind + "=" + value, "Đang gửi lệnh", new Job() {
            @Override public String run() {
                final String answer = commands.send(kind, value);
                // Trả lời ngay, không chờ đọc lại toàn bộ tín hiệu và ghi nhật ký.
                if (aloud) runOnUiThread(new Runnable() {
                    @Override public void run() { answer(Talk.reply(kind, value, answer)); }
                });
                if (answer.equals(Commands.DONE)) {
                    if (kind == Commands.Kind.DRIVE) memory.drive(value);
                    if (kind == Commands.Kind.REGEN) memory.regen(value);
                }
                return answer;
            }
        });
    }

    private void perform(final String name, String waiting, final Job job) {
        if (busy) {
            speak = false;
            return;
        }
        // Lệnh xe tự trả lời ngay trong send(); việc khác trả lời khi xong.
        final boolean aloud = speak && !name.startsWith("LỆNH ");
        busy = true;
        set(result, waiting);
        refreshControls();
        worker.post(new Runnable() {
            @Override public void run() {
                String said;
                try {
                    said = job.run();
                } catch (RuntimeException e) {
                    said = "Lỗi: " + e;
                }
                final String answer = said;
                log.add(stamp("HH:mm:ss") + " " + name + ": " + answer);
                runOnUiThread(new Runnable() {
                    @Override public void run() { MainActivity.set(result, answer); }
                });
                final Map<Signals, Reading> data = source.readSome(lastRead, ticks);
                lastRead = data;
                log.record(stamp("HH:mm:ss"), data);
                final String state = source.status();
                final String table = log.table();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        set(result, answer);
                        speak = false;
                        if (aloud) answer(answer);
                        if (active) show(new Snapshot(data), state, table);
                    }
                });
            }
        });
    }

    private void refreshControls() {
        if (last == null) return;
        boolean ready = !busy && last.parked();
        boolean on = Boolean.TRUE.equals(last.flag(Signals.HVAC_POWER));
        paint(power, last.flag(Signals.HVAC_POWER), !busy);
        paint(ac, last.flag(Signals.HVAC_AC), !busy && on);
        paint(recirc, last.flag(Signals.HVAC_RECIRC), !busy && on);
        boolean t = !busy && on && last.tempValue() != null;
        boolean f = !busy && on && last.fanValue() != null;
        paint(hood, last.isOpen(Signals.HOOD), ready && Boolean.FALSE.equals(last.isOpen(Signals.HOOD)));
        paint(trunk, last.isOpen(Signals.TRUNK), ready && Boolean.FALSE.equals(last.isOpen(Signals.TRUNK)));
        paint(vent, false, ready);
        paint(closeAll, false, ready);
        paint(leave, false, ready);
        paint(pairOpen, false, !busy);
        paint(pairPick, false, !busy);
        paint(pairClose, false, !busy && pairActive);
        paint(tempDown, false, t);
        paint(tempUp, false, t);
        paint(fanDown, false, f);
        paint(fanUp, false, f);
        set(temp, last.setpoint());
        set(fan, last.fan());
        for (int i = 0; i < 3; i++) {
            paint(drive[i], Commands.DRIVE_NAMES[i].equals(last.driveMode()), ready && !Snapshot.NONE.equals(last.driveMode()));
            paint(regen[i], Commands.REGEN_NAMES[i].equals(last.regen()), ready && !Snapshot.NONE.equals(last.regen()));
        }
        paint(openAll, false, ready);
        for (int i = 0; i < SIDES.length; i++) {
            Double level = last.windowValue(SIDES[i].check);
            paint(sides[i * 2], false, ready && level != null);
            paint(sides[i * 2 + 1], false, ready && level != null);
            set(sideLevels[i], SIDE_NAMES[i] + (level == null ? " --" : " " + Math.round(level) + "%"));
        }
        for (int i = 0; i < VENTS.length; i++) {
            paint(vents[i], last.vent() != null && last.vent() == VENTS[i], !busy && on && last.vent() != null);
        }
        paint(defrostFront, last.flag(Signals.DEFROST_FRONT), !busy);
        paint(defrostRear, last.flag(Signals.DEFROST_REAR), !busy);
        paint(autoHold, last.autoHold(), ready);
        paint(wireless, last.wireless(), !busy);
        paint(carWifi, memory.wireless(), !busy);
        paint(ambient, last.flag(Signals.AMBIENT), ready);
        paint(linger, last.linger() == null ? null : Boolean.valueOf(last.linger() != 0), ready);
        set(linger, last.linger() == null || last.linger() == 0 ? "Chờ khi rời xe" : "Chờ khi rời xe: " + Snapshot.lingerName(last.linger()));
        showLight();
        bar.percent(last.socValue());
        carView.show(last, hood.isEnabled(), trunk.isEnabled());
        for (Button[] c : copies) paint(c[0], Boolean.valueOf(Boolean.TRUE.equals(c[1].getTag())), c[1].isEnabled());
        refreshForms();
    }

    private void paint(Button b, Boolean on, boolean enabled) {
        boolean lit = Boolean.TRUE.equals(on);
        boolean usable = enabled && on != null;
        // Lần đầu tag còn null nên luôn vẽ.
        if (Boolean.valueOf(lit).equals(b.getTag()) && b.isEnabled() == usable) return;
        b.setTag(lit);
        b.setEnabled(enabled && on != null);
        b.setAlpha(b.isEnabled() ? 1f : 0.5f);
        b.setTextColor(lit ? Ui.ON : Ui.TEXT);
        Drawable icon = b.getCompoundDrawables()[1];
        if (icon != null) icon.setTint(lit ? Ui.ON : Ui.TEXT);
        Ui.fill(b, lit);
    }

    private Button control(LinearLayout line, String s) {
        Button b = button(s);
        b.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(88), 1);
        p.setMargins(dp(5), dp(6), dp(5), dp(6));
        line.addView(b, p);
        return b;
    }

    private TextView readout(LinearLayout line) { return readout(line, 260); }

    private TextView readout(LinearLayout line, int width) {
        TextView t = text(Snapshot.NONE, 38, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        line.addView(t, new LinearLayout.LayoutParams(dp(width), -2));
        return t;
    }

    private void show(Snapshot s, String state, String table) {
        last = s;
        String off = s.safetyOff();
        status.setTextColor(off.length() > 0 ? WARN : Ui.MUTED);
        if (off.length() > 0) set(status, "ĐANG TẮT " + off + ". Bật lại ở Lái xe › Chế độ lái");
        else set(status, s.parked() ? state : state + " · Chế độ lái, cốp và kính chỉ dùng khi xe ở số P và đứng yên");
        String[] v = {s.soc(), s.range(), s.speed(), s.gear(),
            s.outside(), s.auxBattery(), s.doors(), s.windows()};
        String[] n = {s.plug(), "Đã đi " + s.odometer(), "", "", "", "", s.trunks(), s.openWindows()};
        for (int i = 0; i < v.length; i++) {
            // Số hiện bằng dải P R N D nên không có ô chữ riêng.
            if (values[i] != null) set(values[i], v[i]);
            if (notes[i] != null) set(notes[i], n[i]);
        }
        if (values[0] != null) values[0].setTextColor(Ui.soc(s.socValue()));
        refreshControls();
        if (soundChanged) {
            soundChanged = false;
            sound.reload();
        }
        if (pending != null) {
            VoiceIntent asked = pending;
            pending = null;
            if (android.os.SystemClock.elapsedRealtime() < pendingUntil) {
                if (voice == null) voice = new Voice(getApplicationContext());
                confirm(asked);
            }
        }
        if (pager.page() == RAW) set(rawText, table);
        shoot();
        tellKit();
    }

    private static void set(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    private void saveLog() {
        final File f = new File(logDir(), "ex2-" + stamp("yyyyMMdd-HHmmss") + ".txt");
        worker.post(new Runnable() {
            @Override public void run() {
                String msg;
                try {
                    write(f);
                    save(new File(logDir(), "am-thanh.txt"), AudioProbe.run(getApplicationContext()));
                    msg = "Đã lưu: " + f.getAbsolutePath();
                } catch (IOException e) {
                    msg = "Không lưu được: " + e.getMessage();
                }
                final String shown = msg;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!isDestroyed()) dialog("Nhật ký", shown, null, null);
                    }
                });
            }
        });
    }

    /** Ghi đè một file duy nhất để không phải bấm lưu và không đầy bộ nhớ. */
    private void autoSave() {
        try {
            write(new File(logDir(), "tu-dong.txt"));
        } catch (IOException e) {
            log.add(stamp("HH:mm:ss") + " Không tự lưu được: " + e.getMessage());
        }
        String voices = Speaker.get(this).report() + carSound.channels(1, 12, 16);
        if (voices.equals(savedVoices)) return;
        savedVoices = voices;
        try {
            save(new File(logDir(), "giong-doc.txt"), voices);
        } catch (IOException e) {
            log.add(stamp("HH:mm:ss") + " Không lưu được thông tin giọng đọc: " + e.getMessage());
        }
    }

    private File logDir() {
        File dir = getExternalFilesDir(null);
        return dir != null ? dir : getFilesDir();
    }

    private void write(File f) throws IOException {
        String head = "HUE-EX2 0.22.3\n" + stamp("yyyy-MM-dd HH:mm:ss")
            + "\nModel: " + Build.MODEL + "\nBản phần mềm: " + Build.DISPLAY
            + "\nFingerprint: " + Build.FINGERPRINT + "\nAndroid: " + Build.VERSION.RELEASE
            + "\nKết nối: " + source.status();
        save(f, log.report(head));
    }

    private static void save(File f, String text) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(text.getBytes("UTF-8"));
        } finally {
            o.close();
        }
    }

    private static String stamp(String p) { return new SimpleDateFormat(p, Locale.US).format(new Date()); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams cell(int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, 1);
        p.setMargins(dp(6), dp(6), dp(6), dp(6));
        return p;
    }

    private TextView text(String s, int sp, int color, boolean bold) { return Ui.text(this, s, sp, color, bold); }

    /** Nút chính, nền màu nhấn. */
    private Button button(String s) {
        Button b = Ui.button(this, s);
        b.setTextColor(Ui.ON);
        Ui.fill(b, true);
        b.setPadding(dp(24), 0, dp(24), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(72));
        p.leftMargin = dp(12);
        b.setLayoutParams(p);
        return b;
    }
}
