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
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
    /** Trang đầu tiên của mỗi nhóm; vuốt ngang đi lần lượt qua mọi trang. */
    private static final int[] FIRST = {0, 1, 5, 8, 10, 13, 16};
    private static final int DRIVE = 1, EQ = 5, MUSIC = 6, CARPLAY = 10, APPS = 11, RAW = 21;
    private static final String[][] SUBS = {{}, {"Chế độ lái", "Camera", "Ghi hình", "An toàn"}, {"Bộ chỉnh âm", "Nhạc và âm lượng", "Sao lưu"}, {"Nút vô lăng", "Giọng đọc"}, {"CarPlay", "Hai app", "Cài app"}, {"Giao diện", "Widget nổi", "Thanh trên, dưới"}, {"Cập nhật", "Bảo trì", "Riêng tư", "Ủng hộ", "Giới thiệu", "Tín hiệu"}};
    private final Button[] tabs = new Button[TABS.length];
    private Pager pager;
    private SoundPage sound;
    private final List<FormPage> forms = new ArrayList<FormPage>();
    private static final String[] GEARS = {"P", "R", "N", "D"};
    private static final int[] VENTS = {1, 3, 2, 6, 4};
    private static final String[] VENT_NAMES = {"Mặt", "Mặt chân", "Chân", "Chân kính", "Kính lái"};
    private static final Commands.Kind[] SIDES = {Commands.Kind.WINDOW_FL, Commands.Kind.WINDOW_FR, Commands.Kind.WINDOW_RL, Commands.Kind.WINDOW_RR};
    private static final String[] SIDE_NAMES = {"Trước trái", "Trước phải", "Sau trái", "Sau phải"};
    private final List<Button[]> copies = new ArrayList<Button[]>();
    private final TextView[] gears = new TextView[4];
    private final Button[] vents = new Button[5];
    private final Button[] media = new Button[3];
    private final Button[] sides = new Button[8];
    private final TextView[] sideLevels = new TextView[4];
    private Button openAll, autoHold, wireless, defrostFront, defrostRear;
    private TextView homeTemp, homeFan, homeVolume, song;
    private Ui.Bar bar;
    private CarTop carTop;
    private Scale tempScale, fanScale, volumeScale;
    private volatile int[] loudness;
    private Player player;
    private WheelStore wheel;
    private SoundStore sounds;
    /** Chỉ dùng trên worker. */
    private CarSound carSound;
    private volatile String volume = "";
    private volatile String volumeLevel = Snapshot.NONE;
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
    private Button power, ac, recirc, tempDown, tempUp, fanDown, fanUp;
    private final Button[] drive = new Button[3];
    private final Button[] regen = new Button[3];
    private TextView temp, fan, result;
    private Snapshot last;
    private Button hood, trunk, vent, closeAll, leave, pairOpen, pairPick, pairClose;
    private Memory memory;
    private boolean busy;
    private int ticks;
    private volatile boolean active;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active) return;
            final Map<Signals, Reading> data = source.readAll();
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
            loudness = loud;
            volumeLevel = loud == null ? Snapshot.NONE : String.valueOf(loud[0]);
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
        if (reopen > 0) {
            final int page = reopen;
            reopen = 0;
            pager.post(new Runnable() {
                @Override public void run() { pager.open(page); }
            });
        }
        worker.post(new Runnable() {
            @Override public void run() {
                String text = "HUE-EX2 0.18.0 " + stamp("yyyy-MM-dd HH:mm:ss") + "\n" + AudioProbe.run(getApplicationContext());
                try {
                    save(new File(logDir(), "am-thanh.txt"), text);
                } catch (IOException e) {
                    log.add(stamp("HH:mm:ss") + " Không lưu được kết quả dò âm thanh: " + e.getMessage());
                }
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        visible = true;
        if (pendingSay != null) {
            String s = pendingSay;
            pendingSay = null;
            if (android.os.SystemClock.elapsedRealtime() - pendingSayAt < 10000) {
                String a = voiceSetting(s);
                if (a == null) answer("Chưa hiểu: " + s);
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
        sound.visible(false);
        if (voice != null) voice.stop();
        worker.removeCallbacks(tick);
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
        LinearLayout root = column();
        root.setBackgroundColor(Ui.BG);
        root.setPadding(dp(24), dp(12), dp(24), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < tabs.length; i++) {
            final int n = i;
            tabs[i] = Ui.button(this, TABS[i]);
            tabs[i].setPadding(dp(4), 0, dp(4), 0);
            tabs[i].setSingleLine();
            tabs[i].setStateListAnimator(null);
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pager.open(FIRST[n]); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(72), 1);
            p.rightMargin = dp(6);
            top.addView(tabs[i], p);
        }
        Button find = button("Tìm");
        paint(find, false, true);
        find.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { search(); }
        });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, dp(72));
        fp.rightMargin = dp(6);
        top.addView(find, fp);
        Button mic = button("Nói");
        paint(mic, true, true);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { listen(); }
        });
        top.addView(mic);
        root.addView(top);

        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(dp(12), 0, dp(12), 0);
        status = text("Đang kết nối xe", 20, Ui.MUTED, false);
        status.setSingleLine();
        line.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        result = text("", 22, Ui.ACCENT, true);
        result.setSingleLine();
        line.addView(result);
        root.addView(line, new LinearLayout.LayoutParams(-1, dp(44)));

        pager = new Pager(this, new Pager.Listener() {
            @Override public void page(int n) { showTab(n); }
        });
        sound = new SoundPage(this, new Runnable() {
            @Override public void run() { pager.open(MUSIC); }
        });
        // Trang chủ dựng sau vì nút của nó nối với nút ở các trang khác.
        View drivePage = drivePage();
        View cameraPage = cameraPage();
        View appsPage = appsPage();
        pager.add(homePage());
        pager.add(drivePage);
        pager.add(cameraPage);
        pager.add(recordPage());
        pager.add(safetyPage());
        pager.add(sound.view);
        pager.add(musicPage());
        pager.add(backupPage());
        pager.add(wheelPage());
        pager.add(speechPage());
        pager.add(carPlayPage());
        pager.add(appsPage);
        pager.add(installPage());
        pager.add(lookPage());
        pager.add(widgetPage());
        pager.add(barPage());
        pager.add(updatePage());
        pager.add(maintenancePage());
        pager.add(privacyPage());
        pager.add(donatePage());
        pager.add(aboutPage());
        pager.add(rawPage());
        showTab(0);
        root.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));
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

    private static final String SAPO = "Nếu SapoDrive đang bật mục này, hãy tắt ở SapoDrive trước để hai app không giành nhau.";
    private static final String NEWS = "Trang chủ mới: hình xe báo cửa, kính, cốp đang mở; thước kéo nhiệt độ, quạt, âm lượng; phím tắt tự thêm, xóa, xếp. Màn hình › Thanh trên, dưới: thay hai thanh gốc của xe bằng thanh của HUE-EX2, tự chọn icon và app, điều hòa hiện số. Trang chủ gồm luôn điều hòa, cửa và cốp. Mở cửa tự hé kính. Ghi hình chọn đoạn 1, 2, 3 hoặc 5 phút. Bỏ hồ sơ người lái. Trang chủ có nút cốp trước và cốp sau. Điều hòa, Cửa và cốp chuyển vào Trang chủ (bấm ô trên Trang chủ để mở chi tiết). Cài đặt › Bảo trì: chế độ xưởng ẩn app trước khi đi bảo dưỡng, chạm 5 lần góc dưới trái để hiện lại. Lái xe › Ghi hình: ghi cả bốn camera vào bộ nhớ trong, thẻ nhớ hoặc USB, giới hạn 10 tới 40 GB, tự xóa đoạn cũ, giữ đoạn quan trọng, xem lại khi ở số P. Menu gọn lại: tab Ứng dụng gom CarPlay, Hai app, Cài app; Cài đặt thêm Riêng tư (cam kết không thu thập dữ liệu) và Ủng hộ (mã QR). Nút mic vô lăng chọn được Siri, HUE-EX2 hoặc tự động. Đổi màu nút ở Màn hình › Giao diện: xanh lá, xanh dương, hồng, tím, cam. Giọng nói: điều khiển được mọi cài đặt, trang và nút bằng tên của nó (vd. bật tự cập nhật, mở trang camera); vòng sáng giữa màn hình khi nghe; chốt câu và làm ngay nhanh hơn. Nút Tìm trên cùng: gõ tên chức năng không cần dấu để tới thẳng mục đó. "
        + "Ứng dụng › Cài app: cài file APK từ USB hoặc thư mục Download. Cài đặt › Cập nhật: tự cập nhật từ GitHub khi xe ở số P. "
        + "Trang CarPlay có Android Auto và nút khởi động lại.";

    private View homePage() {
        FormPage f = form(0, 0);
        // Lưới dùng nút của phần điều hòa và cửa nên dựng sau, nhưng nằm trên cùng.
        LinearLayout holder = column();
        f.custom(holder);
        f.custom(text("Điều hòa", 30, Ui.TEXT, true));
        climateRows(f);
        f.custom(text("Cửa và cốp", 30, Ui.TEXT, true));
        doorRows(f);
        holder.addView(homeGrid(), new LinearLayout.LayoutParams(-1, dp(715)));
        return f.view;
    }

    private View homeGrid() {
        LinearLayout grid = column();
        LinearLayout top = new LinearLayout(this);
        top.addView(to(driveCard(), DRIVE), fill(5));
        LinearLayout car = panel();
        car.setOrientation(LinearLayout.HORIZONTAL);
        carTop = new CarTop(this);
        car.addView(carTop, new LinearLayout.LayoutParams(0, -1, 3));
        LinearLayout words = column();
        words.addView(text("Cửa", 18, Ui.MUTED, false));
        value(words, 6, 26);
        words.addView(text("Kính", 18, Ui.MUTED, false));
        value(words, 7, 26);
        note(words, 6);
        notes[6].setSingleLine(false);
        notes[6].setTextSize(18);
        car.addView(words, new LinearLayout.LayoutParams(0, -2, 2));
        top.addView(car, fill(7));
        top.addView(pairCard("Ngoài trời", 4, "Ắc quy 12V", 5, 0), fill(3));
        grid.addView(top, new LinearLayout.LayoutParams(-1, dp(195)));

        LinearLayout body = new LinearLayout(this);
        LinearLayout left = column();
        left.addView(climateCard(), fillDown());
        LinearLayout sounds = new LinearLayout(this);
        sounds.addView(volumeCard(), fill(1));
        sounds.addView(musicCard(), fill(1));
        left.addView(sounds, new LinearLayout.LayoutParams(-1, dp(166)));
        body.addView(left, new LinearLayout.LayoutParams(0, -1, 4));
        LinearLayout right = column();
        LinearLayout modes = new LinearLayout(this);
        modes.addView(modeCard("Chế độ lái", "sport", drive, new String[]{"eco", "comfort", "sport"}), fill(1));
        modes.addView(modeCard("Tái sinh", "regen", regen, new String[]{"regen", "regen", "regen"}), fill(1));
        right.addView(modes, new LinearLayout.LayoutParams(-1, dp(166)));
        right.addView(shortcutCard(), fillDown());
        body.addView(right, new LinearLayout.LayoutParams(0, -1, 3));
        grid.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        return grid;
    }

    private View driveCard() {
        LinearLayout go = panel();
        LinearLayout first = new LinearLayout(this);
        first.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout strip = new LinearLayout(this);
        strip.setBackground(Ui.shape(this, Ui.BG, 10));
        for (int i = 0; i < GEARS.length; i++) {
            gears[i] = text(GEARS[i], 24, Ui.MUTED, true);
            gears[i].setGravity(Gravity.CENTER);
            gears[i].setBackground(Ui.shape(this, Ui.BG, 10));
            strip.addView(gears[i], new LinearLayout.LayoutParams(0, dp(46), 1));
        }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -2, 1);
        sp.rightMargin = dp(20);
        first.addView(strip, sp);
        value(first, 2, 38);
        go.addView(first);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        value(line, 1, 38);
        line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        value(line, 0, 26);
        values[0].setTextColor(Ui.ACCENT);
        go.addView(line);
        bar = new Ui.Bar(this);
        go.addView(bar, new LinearLayout.LayoutParams(-1, dp(10)));
        LinearLayout more = new LinearLayout(this);
        note(more, 0);
        more.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        note(more, 1);
        notes[0].setTextSize(17);
        notes[1].setTextSize(17);
        go.addView(more);
        return go;
    }

    private View climateCard() {
        LinearLayout climate = panel();
        climate.addView(heading("Điều hòa", "ac"));
        LinearLayout line = new LinearLayout(this);
        LinearLayout heat = column();
        LinearLayout a = new LinearLayout(this);
        a.setGravity(Gravity.CENTER_VERTICAL);
        copy(a, "−", tempDown).setTextSize(34);
        homeTemp = readout(a, 200);
        homeTemp.setTextSize(44);
        copy(a, "+", tempUp).setTextSize(34);
        heat.addView(a);
        tempScale = new Scale(this, Scale.HEAT, 17, 32, 3, new Scale.Listener() {
            @Override public void pick(int v) { send(Commands.Kind.TEMP, v); }
        });
        heat.addView(tempScale, new LinearLayout.LayoutParams(-1, dp(54)));
        LinearLayout air = column();
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        copy(b, "−", fanDown).setTextSize(34);
        homeFan = readout(b, 200);
        homeFan.setTextSize(44);
        copy(b, "+", fanUp).setTextSize(34);
        air.addView(b);
        fanScale = new Scale(this, Scale.STEPS, 1, 8, 1, new Scale.Listener() {
            @Override public void pick(int v) { send(Commands.Kind.FAN, v); }
        });
        air.addView(fanScale, new LinearLayout.LayoutParams(-1, dp(54)));
        line.addView(heat, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, -2, 1);
        ap.leftMargin = dp(28);
        line.addView(air, ap);
        climate.addView(line);
        LinearLayout c = new LinearLayout(this);
        tile(copy(c, "Bật tắt", power), "power");
        String[] icons = {"face", "face_feet", "feet", "feet_glass", "glass"};
        for (int i = 0; i < vents.length; i++) tile(copy(c, VENT_NAMES[i], vents[i]), icons[i]);
        tile(copy(c, "Kính sau", defrostRear), "rear");
        tile(copy(c, "Gió trong", recirc), "recirc");
        climate.addView(c);
        return climate;
    }

    private View modeCard(String title, String icon, Button[] originals, String[] icons) {
        LinearLayout c = panel();
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.addView(heading(title, icon));
        LinearLayout line = new LinearLayout(this);
        for (int i = 0; i < originals.length; i++) tile(copy(line, originals[i].getText().toString(), originals[i]), icons[i]);
        c.addView(line);
        return c;
    }

    private View volumeCard() {
        LinearLayout c = panel();
        LinearLayout loud = new LinearLayout(this);
        loud.setGravity(Gravity.CENTER_VERTICAL);
        loud.addView(heading("Âm lượng", "volume"), new LinearLayout.LayoutParams(dp(170), -2));
        volumeButton(loud, "−", -2);
        homeVolume = readout(loud, 80);
        volumeButton(loud, "+", 2);
        c.addView(loud);
        volumeScale = new Scale(this, Scale.PLAIN, 0, 1, 0, new Scale.Listener() {
            @Override public void pick(final int v) {
                worker.post(new Runnable() {
                    @Override public void run() {
                        carSound.volume(v);
                        showVolume();
                    }
                });
            }
        });
        c.addView(volumeScale, new LinearLayout.LayoutParams(-1, dp(30)));
        return c;
    }

    /** Gọi trên worker. */
    private void showVolume() {
        final int[] now = carSound.volume();
        loudness = now;
        volumeLevel = now == null ? Snapshot.NONE : String.valueOf(now[0]);
        runOnUiThread(new Runnable() {
            @Override public void run() {
                set(homeVolume, volumeLevel);
                volumeScale.show(now == null ? null : Integer.valueOf(now[0]), now == null ? 1 : now[1]);
            }
        });
    }

    private View musicCard() {
        LinearLayout music = panel();
        song = heading("", "play");
        song.setSingleLine();
        song.setEllipsize(TextUtils.TruncateAt.END);
        music.addView(song);
        LinearLayout keys = new LinearLayout(this);
        String[] names = {"Bài trước", "Phát", "Bài sau"};
        String[] icons = {"prev", "play", "next"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            media[i] = tile(control(keys, names[i]), icons[i]);
            media[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (player == null) return;
                    if (n == 0) player.previous();
                    else if (n == 1) player.toggle();
                    else player.next();
                    pager.postDelayed(new Runnable() {
                        @Override public void run() { showPlayer(); }
                    }, 600);
                }
            });
        }
        music.addView(keys);
        return music;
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
    private static final String HOME_FIRST = "Hạ 4 kính\nĐóng kính\nRời xe\nAuto Hold\nSạc không dây\nCamera 360\nCốp trước\nCốp sau\nMở 2 app";
    private static final int HOME_MAX = 9;

    private Map<String, Act> acts() {
        Map<String, Act> m = new LinkedHashMap<String, Act>();
        m.put("Hạ 4 kính", new Act("window", openAll, null));
        m.put("Hé 4 kính", new Act("gap", vent, null));
        m.put("Đóng kính", new Act("window_up", closeAll, null));
        m.put("Cốp trước", new Act("hood", hood, null));
        m.put("Cốp sau", new Act("trunk", trunk, null));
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
        m.put("Xem ghi hình", new Act("video", null, new Runnable() {
            @Override public void run() { videos(); }
        }));
        return m;
    }

    private View shortcutCard() {
        LinearLayout c = panel();
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(heading("Phím tắt", "car"), new LinearLayout.LayoutParams(0, -2, 1));
        final Map<String, Act> acts = acts();
        Button edit = button("Sửa phím tắt");
        edit.setTextSize(18);
        paint(edit, false, true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Map<String, String> pool = new LinkedHashMap<String, String>();
                for (String k : acts.keySet()) pool.put(k, k);
                edit("Phím tắt Trang chủ", look.slots(HOME_SLOTS, HOME_FIRST), pool, HOME_MAX, HOME_FIRST, new Saver() {
                    @Override public void save(List<String> now) { look.slots(HOME_SLOTS, now); }
                    @Override public void done() { rebuild(); }
                });
            }
        });
        head.addView(edit, new LinearLayout.LayoutParams(-2, dp(48)));
        c.addView(head);
        List<String> ids = look.slots(HOME_SLOTS, HOME_FIRST);
        LinearLayout line = null;
        for (int i = 0; i < HOME_MAX; i++) {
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
    private Button tile(Button b, String icon) {
        Drawable d = Ui.icon(this, icon, Ui.TEXT);
        d.setBounds(0, 0, dp(34), dp(34));
        b.setCompoundDrawables(null, d, null, null);
        b.setCompoundDrawablePadding(0);
        b.setTextSize(17);
        b.setSingleLine();
        b.setPadding(dp(4), dp(8), dp(4), dp(4));
        return b;
    }

    private TextView heading(String s, String icon) {
        TextView t = text(s, 20, Ui.TEXT, true);
        Drawable d = Ui.icon(this, icon, Ui.MUTED);
        d.setBounds(0, 0, dp(26), dp(26));
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(8));
        t.setPadding(dp(5), 0, 0, 0);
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

    private View pairCard(String t1, int i1, String t2, int i2, int page) {
        LinearLayout c = panel();
        c.addView(text(t1, 20, Ui.MUTED, false));
        value(c, i1, 32);
        TextView second = text(t2, 20, Ui.MUTED, false);
        second.setPadding(0, dp(8), 0, 0);
        c.addView(second);
        value(c, i2, 32);
        return to(c, page);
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

    private void volumeButton(LinearLayout line, String name, final int delta) {
        Button b = control(line, name);
        b.setTextSize(34);
        paint(b, false, true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                worker.post(new Runnable() {
                    @Override public void run() {
                        carSound.step(delta);
                        showVolume();
                    }
                });
            }
        });
    }

    private void showPlayer() {
        player = Player.now(this);
        set(song, player.title);
        set(media[1], player.playing ? "Dừng" : "Phát");
        for (Button b : media) paint(b, false, player.usable());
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
        return form(1, 0)
            .custom(choices("Chế độ lái", Commands.DRIVE_NAMES, drive, Commands.Kind.DRIVE))
            .custom(choices("Phanh tái sinh", Commands.REGEN_NAMES, regen, Commands.Kind.REGEN))
            .toggle("Nhớ chế độ", "Đặt lại chế độ lái và phanh tái sinh mỗi lần bật xe, khi còn ở số P.", new FormPage.Flag() {
                @Override public boolean get() { return memory.on(); }
                @Override public void set(boolean v) { toggleMemory(); }
            })
            .toggle("Hiện số khi chuyển số", "Hiện chữ P, R, N, D lớn trên màn hình trong giây lát.", new Setting() {
                @Override public boolean get() { return memory.gear(); }
                @Override void save(boolean v) { memory.gear(v); }
            }).custom(extras).view;
    }

    private View recordPage() {
        final Recorder rec = Recorder.get(this);
        return form(1, 2)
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
        for (final File f : all) {
            String when = f.getName();
            try { when = out.format(in.parse(f.getName().replace(".mp4", ""))); } catch (java.text.ParseException ignored) { }
            String tag = rec.isCurrent(f) ? "  · đang ghi" : Recorder.kept(f) ? "  · đã giữ" : "";
            LinearLayout line = new LinearLayout(this);
            Button b = control(line, when + "  ·  " + f.length() / (1024 * 1024) + " MB" + tag);
            b.setSingleLine();
            paint(b, Recorder.kept(f), true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    video(f);
                }
            });
            list.addView(line);
        }
        ScrollView sc = new ScrollView(this);
        sc.addView(list);
        c.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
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
                    @Override public void run() { set(result, f.delete() ? "Đã xóa" : "Không xóa được"); }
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
        d.setContentView(box);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface x) { v.stopPlayback(); }
        });
        d.show();
        // Khung 1920x800 thu theo chiều ngang màn hình.
        d.getWindow().setLayout(dp(1800), dp(750));
        v.start();
    }

    private View cameraPage() {
        return form(1, 1)
            .toggle("Camera khi vào số D", "Tự trả lại app trước khi xe chạy trên 15 km/h.", new Setting() {
                @Override public boolean get() { return memory.camera(); }
                @Override void save(boolean v) { memory.camera(v); }
            })
            .toggle("Camera khi bật xi nhan", SAPO, new Setting() {
                @Override public boolean get() { return memory.turn(); }
                @Override void save(boolean v) { memory.turn(v); }
            })
            .toggle("Chỉ khi dưới 30 km/h", "Áp dụng cho camera xi nhan.", new Setting() {
                @Override public boolean get() { return memory.turnSlow(); }
                @Override void save(boolean v) { memory.turnSlow(v); }
            })
            .toggle("Giữ mở thêm 5 giây", "Sau khi tắt xi nhan.", new Setting() {
                @Override public boolean get() { return memory.turnLinger(); }
                @Override void save(boolean v) { memory.turnLinger(v); }
            })
            .toggle("Chỉ hiện camera bên đang rẽ", "Hiện một ô nhỏ bên trái hoặc phải thay vì mở camera 360. Hãy xem thử bên dưới trước.", new Setting() {
                @Override public boolean get() { return memory.turnSide(); }
                @Override void save(boolean v) { memory.turnSide(v); }
            })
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

    private View safetyPage() {
        return form(1, 3)
            .note(new FormPage.Label() {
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
            }).view;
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
        return form(5, 0)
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
            }).view;
    }

    private View widgetPage() {
        return form(5, 1)
            .toggle("Widget nổi", "Hiện số, tốc độ, pin và quãng đường trên mọi app. Kéo để dời, chạm để mở HUE-EX2.", new Setting() {
                @Override public boolean get() { return look.widget(); }
                @Override void save(boolean v) { look.widget(v); }
            })
            .action("Cỡ chữ", "", new FormPage.Label() {
                @Override public String get() { return Look.SIZE_NAMES[look.size()]; }
            }, new Runnable() {
                @Override public void run() {
                    look.nextSize();
                    BackgroundService.sync(MainActivity.this, memory);
                }
            })
            .note(label("Widget tự ẩn khi HUE-EX2 đang mở.")).view;
    }

    private View barPage() {
        return form(5, 2)
            .toggle("Thanh dưới", "Phủ lên thanh gốc dưới màn hình. Điều hòa, quạt, âm lượng hiện số, bấm mũi tên để chỉnh, bấm vào số nhiệt độ để bật tắt.", barFlag(QuickBar.BOTTOM))
            .action("Icon thanh dưới", "Thêm, xóa, xếp lại. Thêm được cả app đã cài.", label("Sửa"), barEdit(QuickBar.BOTTOM, "Icon thanh dưới"))
            .toggle("Thanh trên", "Phủ lên thanh trạng thái gốc: Wi-Fi, Bluetooth và USB của xe sẽ bị che.", barFlag(QuickBar.TOP))
            .action("Icon thanh trên", "Thêm, xóa, xếp lại.", label("Sửa"), barEdit(QuickBar.TOP, "Icon thanh trên"))
            .info("Cần dùng thanh gốc", "Bấm mũi tên xuống ở cuối thanh: thanh gốc hiện lại 10 giây. Tắt công tắc ở trên là xe trở về như cũ.")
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
            .toggle("Giữ gió trong", "Tự bật lại gió trong khi xe chuyển sang gió ngoài. " + SAPO, new Setting() {
                @Override public boolean get() { return memory.recirc(); }
                @Override void save(boolean v) { memory.recirc(v); }
            });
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
        return form(2, 1)
            .toggle("Dừng nhạc khi mở cửa", "Chỉ khi xe đứng yên. " + SAPO, new Setting() {
                @Override public boolean get() { return memory.doorPause(); }
                @Override void save(boolean v) { memory.doorPause(v); }
            })
            .toggle("Giới hạn âm lượng lúc khởi động", "Giảm xuống mức dưới đây khi bật xe, không bao giờ tăng. " + SAPO, new Setting() {
                @Override public boolean get() { return memory.cap(); }
                @Override void save(boolean v) { memory.cap(v); }
            })
            .action("Mức tối đa lúc khởi động", "Bấm để đổi, từ 20% tới 60%.", new FormPage.Label() {
                @Override public String get() { return memory.capPercent() + "%"; }
            }, new Runnable() {
                @Override public void run() { memory.nextCapPercent(); }
            })
            .note(new FormPage.Label() {
                @Override public String get() { return volume; }
            }).view;
    }

    private View backupPage() {
        return form(2, 2)
            .action("Sao lưu ngay", "Bản sao cũng tự tạo mỗi khi bạn đổi EQ, và máy tính chép về cùng nhật ký.", label("Sao lưu"), new Runnable() {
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
            }).view;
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
        String shared = "SapoDrive có thể đang dùng kiểu bấm này; chỉ để một app dùng.";
        for (int i = 0; i < kinds.length; i++) {
            final WheelTap.Gesture g = kinds[i];
            final String name = names[i];
            f.action(name, i == 0 ? "Khi đang nghe lệnh, bấm lần nữa để hủy." : shared, new FormPage.Label() {
                @Override public String get() { return WheelStore.ACTIONS[wheel.action(g)]; }
            }, new Runnable() {
                @Override public void run() {
                    choose(name, wheel.action(g), new Choice() {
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
                    choose(k.label, wheel.action(k), new Choice() {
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

    private void choose(String title, int current, final Choice choice) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        ((GradientDrawable) c.getBackground()).setStroke(dp(2), Ui.BUTTON);
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout line = null;
        for (int i = 0; i < WheelStore.ACTIONS.length; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                c.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            final int v = i;
            Button b = control(line, WheelStore.ACTIONS[i]);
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
            .action("Nghe thử", "Không nghe thấy thì đổi kênh phát bên dưới.", label("Nghe thử"), new Runnable() {
                @Override public void run() { speaker.test(); }
            })
            .action("Kênh phát", "Mỗi kênh có âm lượng riêng trên xe. Bấm để đổi và nghe thử.", new FormPage.Label() {
                @Override public String get() { return speaker.channelName(); }
            }, new Runnable() {
                @Override public void run() { speaker.nextChannel(); }
            })
            .action("Giọng tiếng Việt", "Mở màn hình của Google để tải giọng, dùng được cả khi không có mạng.", label("Cài giọng"), new Runnable() {
                @Override public void run() {
                    String e = speaker.install();
                    if (e != null) MainActivity.this.set(result, e);
                }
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
        return f.action("Tự mở khi bật xe", "Mở sau khoảng 10 giây, không mở khi đang ở số R.", new FormPage.Label() {
            @Override public String get() { return memory.startApp().length() == 0 ? "Tắt" : Phone.name(memory.startApp()); }
        }, new Runnable() {
            @Override public void run() {
                String now = memory.startApp();
                memory.startApp(now.length() == 0 ? Phone.CARPLAY : Phone.CARPLAY.equals(now) ? Phone.AUTO : "");
                BackgroundService.sync(MainActivity.this, memory);
                refreshForms();
            }
        })
            .action("Bộ chỉnh âm cho nhạc CarPlay", "EQ chỉ chỉnh được nhạc phát qua app chiếu điện thoại, không chỉnh được Bluetooth.", label("Mở"), new Runnable() {
                @Override public void run() { pager.open(EQ); }
            })
            .action("Nút mic trên vô lăng", "Chọn nút mic dùng cho Siri, cho HUE-EX2, hay tự động theo CarPlay.", label("Cài đặt"), new Runnable() {
                @Override public void run() { pager.open(FIRST[3]); }
            })
            .action("Chạy cạnh app khác", "Chọn CarPlay hoặc Android Auto là một trong hai app.", label("Hai app"), new Runnable() {
                @Override public void run() { pager.open(APPS); }
            }).view;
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
            }).view;
    }

    private View installPage() {
        return form(4, 2)
            .action("Cài app từ file APK", "Chép file .apk vào USB hoặc thư mục Download của xe rồi bấm Tìm.", label("Tìm"), new Runnable() {
                @Override public void run() { findApks(); }
            })
            .note(label("Chỉ cài app bạn tin tưởng. App cài thêm có thể làm xe chậm hoặc mất ổn định.")).view;
    }

    private void findApks() {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 3);
            return;
        }
        set(result, "Đang tìm file APK");
        worker.post(new Runnable() {
            @Override public void run() {
                final List<File> found = Find.apks(android.os.Environment.getExternalStorageDirectory());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (found.isEmpty()) set(result, "Không thấy file .apk trong USB hoặc Download");
                        else pickApk(found);
                    }
                });
            }
        });
    }

    private void pickApk(List<File> files) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text("Chọn file để cài", 32, Ui.TEXT, true));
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
                    askInstall(f);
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

    /** Kết quả cài từ PackageInstaller. */
    private final android.content.BroadcastReceiver installed = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            int status = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
            String msg = i.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE);
            set(result, status == android.content.pm.PackageInstaller.STATUS_SUCCESS ? "Cài xong" : "Cài không thành công: " + msg);
        }
    };

    private void search() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setHint("Gõ tên chức năng, không cần dấu: camera, eq, kinh, carplay...");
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
                if (!Find.matches(q, name)) continue;
                n++;
                final int page = FIRST[t] + k;
                TextView v = text("Trang " + name, 24, Ui.ACCENT, false);
                v.setPadding(dp(20), dp(14), dp(20), dp(14));
                v.setBackground(Ui.shape(this, Ui.BUTTON, 12));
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
                if (!Find.matches(q, it[0] + " " + it[1] + " " + f.section)) continue;
                n++;
                final int row = i;
                TextView t = text(it[0] + "\n" + f.section, 24, Ui.TEXT, false);
                t.setPadding(dp(20), dp(14), dp(20), dp(14));
                t.setBackground(Ui.shape(this, Ui.BUTTON, 12));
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
                    @Override public String run() { return Phone.restart(getApplicationContext(), pkg, reverse); }
                });
            }
        });
    }

    private void openApp(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) set(result, "Xe chưa cài " + appName(pkg));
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
            @Override public void onClick(View v) { pick("Chọn app bên trái", null); }
        });
        pairClose.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                perform("THOÁT 2 APP", "Đang thoát hai app", new Job() {
                    @Override public String run() { return SplitWindows.close(getApplicationContext(), memory); }
                });
            }
        });
        return form(4, 1).custom(text("Chạy hai app cạnh nhau", 26, Ui.TEXT, false)).custom(a).note(new FormPage.Label() {
            @Override public String get() {
                return memory.left().length() == 0 ? "Chưa chọn app" : "Trái: " + appName(memory.left()) + " · Phải: " + appName(memory.right());
            }
        }).action("Khóa màn hình cho trẻ em", "Chặn chạm nhưng hình vẫn hiện, kể cả camera lùi. Giữ 3 giây để mở.", label("Khóa"), new Runnable() {
            @Override public void run() { lockScreen(); }
        }).view;
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg + " (đã gỡ)";
        }
    }

    private View privacyPage() {
        return form(6, 2)
            .info("Không thu thập dữ liệu", "HUE-EX2 không thu thập, không bán và không gửi dữ liệu xe hay thông tin của bạn cho bất kỳ ai, kể cả tác giả. Không quảng cáo, không theo dõi, không cần tài khoản.")
            .info("Mọi thứ nằm trên xe", "Cài đặt, sao lưu EQ và nhật ký chỉ lưu trong bộ nhớ đầu xe. Gỡ app là xóa hết.")
            .info("Kết nối mạng duy nhất", "App chỉ hỏi GitHub xem có bản mới không (tắt được ở Cài đặt › Cập nhật). Không gửi đi dữ liệu xe hay dữ liệu người dùng.")
            .info("Giọng nói", "Câu bạn nói do dịch vụ nhận giọng nói có sẵn trên đầu xe chuyển thành chữ, theo chính sách của nhà cung cấp dịch vụ đó. HUE-EX2 không ghi âm, chỉ ghi chữ của lệnh vào nhật ký trên xe.")
            .info("Mã nguồn công khai", "Ai cũng kiểm tra được tại github.com/shuchan/HUE-EX2.").view;
    }

    private View donatePage() {
        ImageView qr = new ImageView(this);
        qr.setImageResource(getResources().getIdentifier("donate_qr", "drawable", getPackageName()));
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setAdjustViewBounds(true);
        qr.setMaxHeight(dp(560));
        return form(6, 3)
            .info("Ủng hộ tác giả", "App miễn phí. Nếu thấy hữu ích, bạn có thể mời tác giả ly cà phê bằng cách quét mã QR dưới đây.")
            .info("MB Bank · Tran Ngoc Thuat", "Số tài khoản: 9699666666")
            .custom(qr).view;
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
            .info("Cách thoát chế độ xưởng", "Chạm nhanh 5 lần trong 3 giây vào góc dưới bên trái màn hình, ngay trên vòng tròn về màn hình chính. Hoặc từ máy tính: adb shell am start -n com.thuattn.ex2/.MainActivity")
            .info("Những gì không đổi", "App không đổi phần mềm gốc nên không có gì cần khôi phục thêm. Chế độ lái, AEB, AVAS mà bạn đã chỉnh vẫn giữ nguyên như trong cài đặt gốc của xe.").view;
    }

    private View aboutPage() {
        return form(6, 4)
            .action("Phiên bản", "Bấm để xem có gì mới.", label("0.18.0"), new Runnable() {
                @Override public void run() { dialog("Có gì mới trong 0.17.0", NEWS, null, null); }
            })
            .action("Nhật ký", "Lưu dữ liệu xe và các lệnh đã gửi để tìm lỗi.", label("Lưu nhật ký"), new Runnable() {
                @Override public void run() { saveLog(); }
            })
            .action("Tín hiệu xe", "Giá trị thô đọc từ xe.", label("Xem"), new Runnable() {
                @Override public void run() { pager.open(RAW); }
            })
            .action("Dev", "App miễn phí, viết cho xe của vợ, không thương mại hóa.", label("Thuat IT"), new Runnable() {
                @Override public void run() { }
            })
            .info("Xe đã thử", "App được viết và thử nghiệm trên Geely EX2 Max, đầu xe IHU629G, phần mềm 1121. Xe đời khác hoặc phần mềm khác có thể dùng tín hiệu khác, nên một số mục có thể không chạy hoặc chạy chưa đúng.")
            .info("Trách nhiệm khi dùng", "Đây là app miễn phí, không chính thức, không liên quan tới Geely hay đại lý. Bạn tự quyết định và tự chịu trách nhiệm với mọi cài đặt, mọi lệnh gửi tới xe. Khi xe đang chạy, hãy tập trung lái và hạn chế thao tác trên màn hình.")
            .info("Giới hạn an toàn có sẵn", "Trừ điều hòa, sạc không dây và âm lượng, mọi lệnh chỉ gửi khi xe ở số P và đứng yên. Cốp, kính và rời xe luôn hỏi xác nhận. Khi vào số R, app không che camera lùi.")
            .info("Nếu không tương thích với xe của bạn", "App không sửa phần mềm gốc của xe. Gặp lỗi: tắt mục đó trong app, hoặc gỡ app là xe trở lại như cũ. Những gì app đã đổi trên xe (chế độ lái, AEB, AVAS, EQ…) vẫn chỉnh lại được trong cài đặt gốc của xe. Cách cuối cùng: khôi phục cài đặt gốc của đầu xe.")
            .info("Báo lỗi, góp ý", "Bấm Lưu nhật ký ở trên rồi gửi kèm mô tả lỗi tại github.com/shuchan/HUE-EX2/issues.").view;
    }

    static final int VERSION = 36;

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
        rawText.setTypeface(Typeface.MONOSPACE);
        scroll.addView(rawText);
        c.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private void showTab(int n) {
        for (int i = 0; i < tabs.length; i++) {
            boolean on = n >= FIRST[i] && (i + 1 == FIRST.length || n < FIRST[i + 1]);
            tabs[i].setTextColor(on ? Ui.BG : Ui.MUTED);
            ((GradientDrawable) tabs[i].getBackground()).setColor(on ? Ui.ACCENT : Ui.BG);
        }
        sound.visible(n == EQ && active);
        shown = n;
    }

    @Override public void onBackPressed() {
        if (pager.page() > 0) pager.open(0);
        else super.onBackPressed();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 3) {
            if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) findApks();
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
            @Override public String volume(int delta) {
                CarSound c = new CarSound(getApplicationContext());
                try {
                    return c.step(delta);
                } finally {
                    c.close();
                }
            }
            @Override public void answer(String s) { MainActivity.this.answer(s); }
        });
    }

    private void confirm(VoiceIntent v) {
        if (v.type == VoiceIntent.Type.LEAVE) confirmAloud(leave, "Bạn xác nhận rời xe trên màn hình");
        else if (v.kind == Commands.Kind.HOOD) confirmAloud(hood, "Bạn xác nhận mở cốp trước trên màn hình");
        else if (v.kind == Commands.Kind.TRUNK) confirmAloud(trunk, "Bạn xác nhận mở cốp sau trên màn hình");
        else if (busy || last == null || !last.parked()) answer(Talk.NOT_PARKED);
        else {
            answer("Bạn xác nhận trên màn hình");
            askWindow(v.kind, v.value);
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
        orb.show(s.startsWith("Chưa") || s.startsWith("Không") || s.startsWith("Lỗi") ? Orb.FAIL : Orb.DONE, s, 2500);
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
    }

    private void buttons(View v, int page) {
        if (v instanceof Button) {
            String t = ((Button) v).getText().toString().trim();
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
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Ui.CARD);
        shape.setCornerRadius(dp(16));
        c.setBackground(shape);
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
                + "Hãy tắt mục nhớ chế độ trong SapoDrive trước, để hai app không ghi đè nhau.",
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
    private void dialog(String title, String message, String yes, final Runnable go) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        ((GradientDrawable) c.getBackground()).setStroke(dp(2), Ui.BUTTON);
        c.addView(text(title, 34, Ui.TEXT, true));
        TextView m = text(message, 26, Ui.TEXT, false);
        m.setPadding(0, dp(16), 0, dp(24));
        c.addView(m);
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
            pick("Chọn app bên trái", null);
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
            @Override public String run() { return SplitWindows.open(getApplicationContext(), l, r); }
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

    /** left = null: đang chọn bên trái; ngược lại chọn bên phải. */
    private void pick(String title, final String left) {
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
            if (pkg.equals(getPackageName()) || pkg.equals(left)) continue;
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
                    if (left == null) {
                        pick("Chọn app bên phải", pkg);
                    } else {
                        memory.pair(left, pkg);
                        set(result, "Đã lưu hai app");
                        refreshControls();
                    }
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
                final Map<Signals, Reading> data = source.readAll();
                log.record(stamp("HH:mm:ss"), data);
                autoSave();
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
        for (int i = 0; i < GEARS.length; i++) {
            boolean here = GEARS[i].equals(last.gear());
            gears[i].setTextColor(here ? Ui.BG : Ui.MUTED);
            ((GradientDrawable) gears[i].getBackground()).setColor(here ? Ui.ACCENT : Ui.BG);
        }
        bar.percent(last.socValue());
        set(homeTemp, on ? last.setpoint() : "Tắt");
        set(homeFan, last.fan());
        set(homeVolume, volumeLevel);
        int[] loud = loudness;
        volumeScale.show(loud == null ? null : Integer.valueOf(loud[0]), loud == null ? 1 : loud[1]);
        tempScale.show(on && last.tempValue() != null ? Integer.valueOf((int) Math.round(last.tempValue())) : null, 32);
        fanScale.show(on && last.fanValue() != null ? Integer.valueOf((int) Math.round(last.fanValue())) : null, 8);
        carTop.show(last);
        if (pager.page() == 0) showPlayer();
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
        b.setTextColor(lit ? Ui.BG : Ui.TEXT);
        Drawable icon = b.getCompoundDrawables()[1];
        if (icon != null) icon.setTint(lit ? Ui.BG : Ui.TEXT);
        ((GradientDrawable) b.getBackground()).setColor(lit ? Ui.ACCENT : Ui.BUTTON);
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
        if (off.length() > 0) set(status, "ĐANG TẮT " + off + ". Bật lại ở Lái xe, An toàn");
        else set(status, s.parked() ? state : state + " · Chế độ lái, cốp và kính chỉ dùng khi xe ở số P và đứng yên");
        String[] v = {s.soc(), s.range(), s.speed(), s.gear(),
            s.outside(), s.auxBattery(), s.doors(), s.windows()};
        String[] n = {s.plug(), "Đã đi " + s.odometer(), "", "", "", "", s.trunks(), s.openWindows()};
        for (int i = 0; i < v.length; i++) {
            // Số hiện bằng dải P R N D nên không có ô chữ riêng.
            if (values[i] != null) set(values[i], v[i]);
            if (notes[i] != null) set(notes[i], n[i]);
        }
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
        String head = "HUE-EX2 0.18.0\n" + stamp("yyyy-MM-dd HH:mm:ss")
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

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(Ui.BG);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Ui.ACCENT);
        shape.setCornerRadius(dp(12));
        b.setBackground(shape);
        b.setPadding(dp(24), 0, dp(24), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(76));
        p.leftMargin = dp(12);
        b.setLayoutParams(p);
        return b;
    }
}
