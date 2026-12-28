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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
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
    private static final String[] TABS = {"Trang chủ", "Lái xe", "Điều hòa", "Cửa và cốp", "Âm thanh", "Giọng nói", "CarPlay", "Màn hình", "Cài đặt"};
    /** Trang đầu tiên của mỗi nhóm; vuốt ngang đi lần lượt qua mọi trang. */
    private static final int[] FIRST = {0, 1, 4, 5, 6, 9, 11, 12, 16};
    private static final int DRIVE = 1, CLIMATE = 4, DOORS = 5, EQ = 6, MUSIC = 7, CARPLAY = 11, RAW = 18;
    private static final String[][] SUBS = {{}, {"Chế độ lái", "Camera", "An toàn"}, {}, {}, {"Bộ chỉnh âm", "Nhạc và âm lượng", "Sao lưu"}, {"Nút vô lăng", "Giọng đọc"}, {}, {"Hai app", "Giao diện", "Widget nổi", "Thanh dưới"}, {"Giới thiệu", "Người lái", "Tín hiệu"}};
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
    private Player player;
    private WheelStore wheel;
    private SoundStore sounds;
    /** Chỉ dùng trên worker. */
    private CarSound carSound;
    private volatile String volume = "";
    private volatile String volumeLevel = Snapshot.NONE;
    private String backupResult = "";
    private Voice voice;
    private boolean speak;
    private Look look;
    private Profiles profiles;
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
            if (shown == FIRST[7]) pairActive = SplitWindows.active(getApplicationContext(), memory);
            if (shown == CARPLAY) {
                Phone.State p = Phone.look(getApplicationContext());
                carplay = !p.connected ? "Chưa thấy CarPlay hay Android Auto đang dùng"
                    : (p.detail.contains(Phone.AUTO) && !p.detail.contains(Phone.CARPLAY) ? "Android Auto" : "CarPlay") + " đang dùng";
            }
            avas = carSound.avas();
            int[] loud = carSound.volume();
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
        profiles = new Profiles(this);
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
                String text = "HUE-EX2 0.13.3 " + stamp("yyyy-MM-dd HH:mm:ss") + "\n" + AudioProbe.run(getApplicationContext());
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
        sound.visible(pager.page() == EQ);
        worker.removeCallbacks(tick);
        worker.post(tick);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (Ui.wantsLight(this) != Ui.isLight()) rebuild();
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
        View climatePage = climatePage();
        View doorsPage = doorsPage();
        View appsPage = appsPage();
        pager.add(homePage());
        pager.add(drivePage);
        pager.add(cameraPage);
        pager.add(safetyPage());
        pager.add(climatePage);
        pager.add(doorsPage);
        pager.add(sound.view);
        pager.add(musicPage());
        pager.add(backupPage());
        pager.add(wheelPage());
        pager.add(speechPage());
        pager.add(carPlayPage());
        pager.add(appsPage);
        pager.add(lookPage());
        pager.add(widgetPage());
        pager.add(barPage());
        pager.add(aboutPage());
        pager.add(profilePage());
        pager.add(rawPage());
        showTab(0);
        root.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    private FormPage form(final int tab, int sub) {
        FormPage f = new FormPage(this, TABS[tab], SUBS[tab], sub, new FormPage.Menu() {
            @Override public void open(int n) { pager.open(FIRST[tab] + n); }
        });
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
    private static final String NEWS = "Đổi tên thành HUE-EX2, icon mới, thêm mục Dev ở Giới thiệu. Tự cập nhật từ GitHub khi xe ở số P. Trang CarPlay có thêm Android Auto, nút khởi động lại từng app và tự mở khi bật xe. "
        + "Camera bên gọi dịch vụ camera ở luồng riêng, đổi bên không nối lại, luôn tắt khi vào số R. "
        + "Giao diện chỉ làm mới trang đang xem nên nhẹ hơn.";

    private View homePage() {
        LinearLayout grid = column();
        LinearLayout top = new LinearLayout(this);

        LinearLayout go = panel();
        LinearLayout strip = new LinearLayout(this);
        for (int i = 0; i < GEARS.length; i++) {
            gears[i] = text(GEARS[i], 26, Ui.MUTED, true);
            gears[i].setGravity(Gravity.CENTER);
            gears[i].setBackground(Ui.shape(this, Ui.CARD, 10));
            strip.addView(gears[i], new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        go.addView(strip);
        value(go, 2, 52);
        top.addView(to(go, DRIVE), cell(0, -1));

        LinearLayout battery = panel();
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        value(line, 0, 44);
        line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        value(line, 1, 34);
        battery.addView(line);
        bar = new Ui.Bar(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(14));
        bp.setMargins(0, dp(6), 0, dp(6));
        battery.addView(bar, bp);
        LinearLayout more = new LinearLayout(this);
        note(more, 0);
        more.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        note(more, 1);
        battery.addView(more);
        top.addView(battery, cell(0, -1));

        top.addView(pairCard("Ngoài trời", 4, "Ắc quy 12V", 5, 0), cell(0, -1));
        top.addView(pairCard("Cửa", 6, "Kính", 7, DOORS), cell(0, -1));
        grid.addView(top, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout middle = new LinearLayout(this);
        LinearLayout climate = panel();
        LinearLayout a = new LinearLayout(this);
        a.setGravity(Gravity.CENTER_VERTICAL);
        copy(a, "Điều hòa", power);
        copy(a, "−", tempDown).setTextSize(34);
        homeTemp = readout(a, 140);
        copy(a, "+", tempUp).setTextSize(34);
        climate.addView(a);
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        copy(b, "Gió trong", recirc);
        copy(b, "−", fanDown).setTextSize(34);
        homeFan = readout(b, 140);
        copy(b, "+", fanUp).setTextSize(34);
        climate.addView(b);
        LinearLayout c = new LinearLayout(this);
        for (int i = 0; i < vents.length; i++) copy(c, VENT_NAMES[i], vents[i]).setTextSize(20);
        climate.addView(c);
        middle.addView(climate, cell(0, -2));

        LinearLayout right = panel();
        right.addView(copies("Chế độ lái", drive));
        right.addView(copies("Tái sinh", regen));
        LinearLayout loud = new LinearLayout(this);
        loud.setGravity(Gravity.CENTER_VERTICAL);
        loud.addView(text("Âm lượng", 24, Ui.TEXT, false), new LinearLayout.LayoutParams(dp(170), -2));
        volumeButton(loud, "−", -2);
        homeVolume = readout(loud, 160);
        volumeButton(loud, "+", 2);
        right.addView(loud);
        middle.addView(right, cell(0, -2));
        grid.addView(middle, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bottom = new LinearLayout(this);
        LinearLayout music = panel();
        song = text("", 24, Ui.TEXT, false);
        song.setSingleLine();
        song.setEllipsize(TextUtils.TruncateAt.END);
        song.setGravity(Gravity.CENTER);
        music.addView(song, new LinearLayout.LayoutParams(-1, dp(88)));
        LinearLayout keys = new LinearLayout(this);
        String[] names = {"Bài trước", "Phát", "Bài sau"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            media[i] = control(keys, names[i]);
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
        bottom.addView(music, weight(2));
        LinearLayout shortcuts = panel();
        LinearLayout s1 = new LinearLayout(this);
        copy(s1, "Hạ 4 kính", openAll);
        copy(s1, "Đóng kính", closeAll);
        copy(s1, "Cốp sau", trunk);
        copy(s1, "Rời xe", leave);
        shortcuts.addView(s1);
        LinearLayout s2 = new LinearLayout(this);
        copy(s2, "Auto Hold", autoHold);
        shortcut(s2, "Camera 360", new Runnable() {
            @Override public void run() { BackgroundService.camera(MainActivity.this); }
        });
        shortcut(s2, "Khóa trẻ em", new Runnable() {
            @Override public void run() { lockScreen(); }
        });
        copy(s2, "Mở 2 app", pairOpen);
        shortcuts.addView(s2);
        bottom.addView(shortcuts, weight(3));
        grid.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        return grid;
    }

    private LinearLayout.LayoutParams weight(int w) {
        LinearLayout.LayoutParams p = cell(0, -2);
        p.weight = w;
        return p;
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

    private View copies(String title, Button[] originals) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(text(title, 24, Ui.TEXT, false), new LinearLayout.LayoutParams(dp(170), -2));
        for (Button b : originals) copy(line, b.getText().toString(), b);
        return line;
    }

    private void shortcut(LinearLayout line, String name, final Runnable go) {
        Button b = control(line, name);
        paint(b, false, true);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go.run(); }
        });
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
                        final int[] now = carSound.volume();
                        runOnUiThread(new Runnable() {
                            @Override public void run() { set(homeVolume, now == null ? Snapshot.NONE : String.valueOf(now[0])); }
                        });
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
        return form(1, 2)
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
        return form(7, 1)
            .action("Giao diện", "Theo xe: sáng ban ngày, tối ban đêm nếu xe tự đổi.", new FormPage.Label() {
                @Override public String get() { return Look.THEMES[look.theme()]; }
            }, new Runnable() {
                @Override public void run() {
                    look.nextTheme();
                    if (Ui.wantsLight(MainActivity.this) != Ui.isLight()) rebuild();
                }
            }).view;
    }

    private View widgetPage() {
        return form(7, 2)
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
        FormPage f = form(7, 3).toggle("Thanh dưới", "Một tay nắm nằm ngay trên thanh gốc của xe. Chạm để mở phím tắt, tự thu sau 8 giây.", new Setting() {
            @Override public boolean get() { return look.bar(); }
            @Override void save(boolean v) { look.bar(v); }
        });
        for (final QuickBar.Item i : QuickBar.Item.values()) {
            f.toggle(i.label, "", new Setting() {
                @Override public boolean get() { return look.item(i); }
                @Override void save(boolean v) { look.item(i, v); }
            });
        }
        return f.view;
    }

    private View profilePage() {
        FormPage f = form(8, 1).note(new FormPage.Label() {
            @Override public String get() { return "Đang dùng: " + profiles.name(profiles.current()); }
        });
        for (int n = 0; n < Profiles.COUNT; n++) {
            final int i = n;
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(text(profiles.name(i), 26, Ui.TEXT, i == profiles.current()), new LinearLayout.LayoutParams(0, -2, 2));
            Button use = control(line, i == profiles.current() ? "Đang dùng" : "Chuyển sang");
            paint(use, i == profiles.current(), true);
            use.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openProfile(i); }
            });
            Button rename = control(line, "Đổi tên");
            paint(rename, false, true);
            rename.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { renameProfile(i); }
            });
            f.custom(line);
        }
        return f.note(label("Mỗi hồ sơ giữ chế độ lái đã nhớ, EQ, nút vô lăng, giọng đọc, giao diện và các mục tự động.")).view;
    }

    private void openProfile(int i) {
        if (i == profiles.current() || busy) return;
        profiles.open(i);
        if (memory.on()) {
            perform("HỒ SƠ " + (i + 1), "Đang chuyển hồ sơ", new Job() {
                @Override public String run() {
                    return commands.restore(memory.drive(), memory.regen(), log, stamp("HH:mm:ss"))
                        ? "Đã chuyển hồ sơ" : "Đã chuyển hồ sơ, chế độ lái giữ nguyên vì xe chưa ở số P";
                }
            });
        }
        Ui.theme(this);
        rebuild();
    }

    private void renameProfile(final int i) {
        final android.widget.EditText e = new android.widget.EditText(this);
        e.setText(profiles.name(i));
        e.setSingleLine();
        e.setTextSize(30);
        e.setTextColor(Ui.TEXT);
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        c.addView(text("Tên người lái", 32, Ui.TEXT, true));
        c.addView(e, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout line = new LinearLayout(this);
        Button save = control(line, "Lưu");
        paint(save, true, true);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                profiles.name(i, e.getText().toString());
                d.dismiss();
                rebuild();
            }
        });
        c.addView(line);
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(900), -2);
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

    private View climatePage() {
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
        return form(2, 0).custom(a).custom(b).custom(c).custom(d).custom(e)
            .toggle("Lấy gió ngoài khi mở kính", "Đóng hết kính thì trả lại gió trong.", new Setting() {
                @Override public boolean get() { return memory.fresh(); }
                @Override void save(boolean v) { memory.fresh(v); }
            })
            .toggle("Giữ gió trong", "Tự bật lại gió trong khi xe chuyển sang gió ngoài. " + SAPO, new Setting() {
                @Override public boolean get() { return memory.recirc(); }
                @Override void save(boolean v) { memory.recirc(v); }
            }).view;
    }

    private View doorsPage() {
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
        return form(3, 0).note(new FormPage.Label() {
            @Override public String get() {
                return last == null ? "" : "Cửa: " + last.doors() + " · Kính: " + last.windows() + " · " + last.trunks();
            }
        }).custom(a).custom(b).custom(each).custom(c).view;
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
        return form(4, 1)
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
        return form(4, 2)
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
        FormPage f = form(5, 0).toggle("Nút vô lăng điều khiển HUE-EX2", "Nút mic tự nhường cho điện thoại khi dùng CarPlay hoặc Android Auto.", new Setting() {
            @Override public boolean get() { return wheel.on(); }
            @Override void save(boolean v) { wheel.on(v); }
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
        return form(5, 1)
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
        FormPage f = form(6, 0).note(new FormPage.Label() {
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
            .action("Nút mic trên vô lăng", "Khi CarPlay hoặc Android Auto đang dùng, nút mic tự nhường cho điện thoại.", label("Cài đặt"), new Runnable() {
                @Override public void run() { pager.open(FIRST[5]); }
            })
            .action("Chạy cạnh app khác", "Chọn CarPlay hoặc Android Auto là một trong hai app.", label("Hai app"), new Runnable() {
                @Override public void run() { pager.open(FIRST[7]); }
            }).view;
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
        return form(7, 0).custom(text("Chạy hai app cạnh nhau", 26, Ui.TEXT, false)).custom(a).note(new FormPage.Label() {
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

    private View aboutPage() {
        return form(8, 0)
            .action("Phiên bản", "Máy tính tự cài bản mới khi xe ở số P và cùng Wi-Fi.", label("0.13.3"), new Runnable() {
                @Override public void run() { dialog("Có gì mới trong 0.13.3", NEWS, null, null); }
            })
            .action("Nhật ký", "Lưu dữ liệu xe và các lệnh đã gửi để tìm lỗi.", label("Lưu nhật ký"), new Runnable() {
                @Override public void run() { saveLog(); }
            })
            .action("Tín hiệu xe", "Giá trị thô đọc từ xe.", label("Xem"), new Runnable() {
                @Override public void run() { pager.open(RAW); }
            })
            .toggle("Tự cập nhật", "Tải bản mới từ GitHub, chỉ cài khi xe ở số P và đứng yên.", new Setting() {
                @Override public boolean get() { return updater.auto(); }
                @Override void save(boolean v) { updater.auto(v); }
            })
            .action("Kiểm tra bản mới", "github.com/" + Updater.REPO, label("Kiểm tra"), new Runnable() {
                @Override public void run() { checkUpdate(); }
            })
            .action("Dev", "App miễn phí, viết cho xe của vợ, không thương mại hóa.", label("Thuat IT"), new Runnable() {
                @Override public void run() { }
            }).view;
    }

    static final int VERSION = 30;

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
        if (code != 2) sound.permission(r);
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
        set(result, "Đang nghe");
        voice.listen(new Voice.Listener() {
            @Override public void partial(String s) { set(result, s); }
            @Override public void failed(String why) { set(result, why); }
            @Override public void heard(String s) {
                set(result, s);
                log.add(stamp("HH:mm:ss") + " NÓI: " + s + " [" + voice.timing() + "]");
                obey(s, VoiceIntent.parse(s));
            }
        });
    }

    private void obey(String heard, VoiceIntent v) {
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
        if (voice != null) voice.say(s);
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
                    @Override public void run() { if (voice != null) voice.say(Talk.reply(kind, value, answer)); }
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
            ((GradientDrawable) gears[i].getBackground()).setColor(here ? Ui.ACCENT : Ui.CARD);
        }
        bar.percent(last.socValue());
        set(homeTemp, on ? last.setpoint() : "Tắt");
        set(homeFan, last.fan());
        set(homeVolume, volumeLevel);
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
        String head = "HUE-EX2 0.13.3\n" + stamp("yyyy-MM-dd HH:mm:ss")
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
