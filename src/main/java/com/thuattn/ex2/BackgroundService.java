package com.thuattn.ex2;

import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chỉ chạy khi bật "Nhớ chế độ", "Camera khi vào D", EQ hoặc nút mic trên vô lăng.
 * Nhớ chế độ: đặt lại đúng một lần sau khi đầu xe khởi động hoặc thức dậy, trong 2 phút đầu, chỉ khi còn ở P.
 */
public final class BackgroundService extends Service {
    private static final long WINDOW_MS = 120000;
    private static final String CAMERA = "com.ecarx.parking";
    private final SignalLog log = new SignalLog(200);
    private final DriveTrigger trigger = new DriveTrigger();
    private HandlerThread thread;
    private Handler worker;
    private CarSource source;
    private Commands commands;
    private Memory memory;
    private long deadline;
    private int misses;
    private SoundStore sounds;
    private SoundEngine engine;
    private CarEq carEq;
    private CarSound carSound;
    private CarSource netSource;
    private WheelMic wheel;
    private Habits habits;
    private final Handler ui = new Handler(android.os.Looper.getMainLooper());
    private Bubble gearBubble;
    private FloatWidget widget;
    private HomeCards cards;
    private QuickBar bar;
    private Look look;
    private SideCamera side;
    private final DoorVent doorVent = new DoorVent();
    private int turns;
    private final Map<Signals, Reading> slow = new EnumMap<Signals, Reading>(Signals.class);
    private String gear;
    private Bubble quickBubble;
    private final TurnTrigger turn = new TurnTrigger();
    private int capTries;

    private HandlerThread netThread;
    private Handler network;

    private final Runnable equalize = new Runnable() {
        @Override public void run() {
            if (testing) {
                engine.stop();
                carEq.stop(true);
                return;
            }
            if (!sounds.on()) {
                engine.stop();
                carEq.stop(true);
                return;
            }
            if (sounds.useCar()) {
                engine.stop();
                carEq.update(sounds.current());
            } else {
                carEq.stop(true);
                engine.update(sounds.current(), sounds.route());
            }
            engine.report(false);
            worker.postDelayed(this, 1500);
        }
    };

    private final Runnable restore = new Runnable() {
        @Override public void run() {
            if (!memory.on()) return;
            boolean done = commands.restore(memory.drive(), memory.regen(), log, now());
            if (!done && SystemClock.elapsedRealtime() <= deadline) {
                worker.postDelayed(this, 3000);
                return;
            }
            note(done ? "Đã kiểm tra chế độ đã nhớ" : "Hết thời gian chờ, không đổi chế độ");
        }
    };

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!memory.watching() && !ChildLock.isDark() && !look.widget() && !look.cards() && !barred() && !memory.chargeAlert() && !memory.ambientAuto() && !memory.ventCycle() && !Recorder.get(BackgroundService.this).on()) return;
            try {
                step();
            } catch (RuntimeException e) {
                note("Lỗi theo dõi xe: " + e);
            }
            worker.postDelayed(this, memory.turn() ? 350 : 700);
        }
    };

    private int chargeTurns;
    private boolean chargeAlerted;
    private long ventAt;
    private int ventIndex;
    private final Map<Signals, Reading> chargeSlow = new EnumMap<Signals, Reading>(Signals.class);

    /** Đang sạc, pin tới mức đặt thì đọc nhắc và hiện thẻ để rút sạc, một lần mỗi phiên sạc. Pin đổi chậm nên đọc thưa. */
    private void watchCharge() {
        if (chargeTurns++ % 10 != 0) return;
        chargeSlow.put(Signals.SOC, source.read(Signals.SOC));
        chargeSlow.put(Signals.PLUG_FUNC, source.read(Signals.PLUG_FUNC));
        Snapshot s = new Snapshot(chargeSlow);
        if (!s.plug().startsWith("Đang cắm sạc")) {
            chargeAlerted = false;
            return;
        }
        Double soc = s.socValue();
        if (soc == null || chargeAlerted || soc < memory.chargeLevel()) return;
        chargeAlerted = true;
        final String msg = "Pin đã sạc " + soc.intValue() + " phần trăm, nên rút sạc";
        note(msg);
        ui.post(new Runnable() {
            @Override public void run() {
                quickBubble.show(msg, 6000);
                Speaker.get(BackgroundService.this).say(msg);
            }
        });
    }

    private static final Signals[] BAR_SIGNALS = {Signals.HVAC_POWER, Signals.HVAC_TEMP_C, Signals.HVAC_FAN, Signals.HVAC_RECIRC,
        Signals.HVAC_VENT, Signals.DEFROST_FRONT, Signals.DEFROST_REAR, Signals.TEMP_OUT, Signals.AUX_BATTERY, Signals.SOC, Signals.RANGE};

    private boolean barred() { return look.bar(QuickBar.BOTTOM) || look.bar(QuickBar.TOP); }

    /** Số trên thanh trên và thanh dưới. */
    private final Runnable barData = new Runnable() {
        @Override public void run() {
            worker.removeCallbacks(this);
            if (!barred() && !look.cards()) return;
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals s : BAR_SIGNALS) m.put(s, source.read(s));
            final Snapshot s = new Snapshot(m);
            final int[] volume = carSound.volume();
            ui.post(new Runnable() {
                @Override public void run() {
                    bar.update(s, volume);
                    if (look.cards()) cards.update(s, volume, Player.now(BackgroundService.this));
                }
            });
            worker.postDelayed(this, 1500);
        }
    };

    private int carplayTries;
    private Updater updater;
    /** Bản mới đã tìm thấy, chờ xe về số P. Chỉ dùng trên luồng network. */
    private Updater.Release waiting;

    /** Chạy trên luồng network để mạng chậm không làm trễ việc theo dõi số R. */
    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!updater.auto()) return;
            long now = SystemClock.elapsedRealtime();
            if (waiting == null) {
                if (!updater.due(now)) return;
                try {
                    waiting = updater.latest();
                    updater.checked(now);
                } catch (java.io.IOException e) {
                    note("Kiểm tra bản mới: " + e.getMessage());
                    return;
                }
                if (waiting == null) return;
            }
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals s : new Signals[]{Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL}) m.put(s, netSource.read(s));
            if (!new Snapshot(m).parked()) {
                note("Có bản " + waiting.version + ", chờ xe về số P để cài");
                network.postDelayed(this, 5 * 60000);
                return;
            }
            String said = updater.install(waiting);
            note(said);
            waiting = null;
        }
    };

    /** Mở app đã chọn một lần sau khi bật xe; chờ tới khi đọc được số và không ở R, không đè camera. */
    private final Runnable carplayStart = new Runnable() {
        @Override public void run() {
            String pkg = memory.startApp();
            if (pkg.length() == 0) return;
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            m.put(Signals.GEAR, source.read(Signals.GEAR));
            m.put(Signals.GEAR_ALT, source.read(Signals.GEAR_ALT));
            String g = new Snapshot(m).gear();
            if (Snapshot.NONE.equals(g) || "R".equals(g)) {
                if (++carplayTries < 10) worker.postDelayed(this, 3000);
                return;
            }
            List<Tasks.Task> t = Tasks.list(BackgroundService.this);
            String top = t.isEmpty() ? "" : t.get(0).pkg;
            if (top.equals(CAMERA) || Phone.isProjection(top)) return;
            if (pkg.equals(Memory.PAIR)) {
                // Mở hai app mất vài giây, không để chặn việc theo dõi số R.
                network.post(new Runnable() {
                    @Override public void run() { note("Bật xe, mở hai app: " + quickWork(QuickBar.Item.PAIR, 0)); }
                });
                return;
            }
            if (pkg.equals(Phone.CARPLAY) && memory.wireless() && !Phone.look(BackgroundService.this).connected) {
                // App gốc chỉ biết bảo cắm cáp; nối không dây xong thì CarPlay tự hiện.
                note("Bật xe: chờ CarPlay không dây");
                return;
            }
            Intent i = Phone.open(BackgroundService.this, pkg);
            if (i == null) return;
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            note("Bật xe, mở " + pkg);
        }
    };

    private final Runnable cap = new Runnable() {
        @Override public void run() {
            // Màn hình bật lại giữa đường thì không đụng vào âm lượng.
            // Lúc mới khởi động có thể chưa đọc được số, nên thử lại trong 30 giây đầu.
            if (!memory.cap()) return;
            boolean done = commands.parkedNow() && Habits.cap(carSound, memory.capPercent(), capLog);
            // Xe có thể đặt lại âm lượng sau vài giây, nên kiểm tra thêm hai lần kể cả khi đã xong.
            if (++capTries < (done ? 3 : 10)) worker.postDelayed(this, 3000);
        }
    };

    private final Habits.Logger capLog = new Habits.Logger() {
        @Override public void note(final String s) {
            BackgroundService.this.note(s);
            ui.post(new Runnable() {
                @Override public void run() { quickBubble.show(s, 3000); }
            });
        }
    };

    private final Habits.Logger habitLog = new Habits.Logger() {
        @Override public void note(String s) { BackgroundService.this.note(s); }
    };

    private final BroadcastReceiver wake = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) offAt = SystemClock.elapsedRealtime();
            else schedule();
        }
    };

    /** Khi đang dò, dịch vụ nhường âm thanh cho SoundTest. */
    static volatile boolean testing;
    /** Xe đang ở số R: không vẽ gì đè lên camera lùi. */
    static volatile boolean reversing;

    static void sync(Context c, Memory m) {
        Intent i = new Intent(c, BackgroundService.class);
        Look k = new Look(c);
        if (Workshop.on(c)) {
            c.stopService(i);
            return;
        }
        if (!ChildLock.isDark() && !m.wifi() && !m.wireless() && !m.recircStart() && !m.airStart() && !k.widget() && !k.cards() && !k.bar(QuickBar.BOTTOM) && !k.bar(QuickBar.TOP) && !m.on() && !m.watching() && !m.cap() && !new SoundStore(c).on() && !new WheelStore(c).on() && m.startApp().length() == 0 && !new Updater(c).auto() && !m.chargeAlert() && !m.ambientAuto() && !m.ventCycle() && !Recorder.get(c).on()) {
            c.stopService(i);
            return;
        }
        try {
            // startForegroundService có từ API 26, android.jar dùng để build là API 23.
            Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
        } catch (Throwable t) {
            Log.w("HueEx2", "Không khởi động được dịch vụ nền", t);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, notification());
        memory = new Memory(this);
        source = new CarSource(getApplicationContext());
        commands = new Commands(source, 120);
        sounds = new SoundStore(this);
        SoundEngine.Logger logger = new SoundEngine.Logger() {
            @Override public void note(String s) { BackgroundService.this.note(s); }
            @Override public void detail(String s) { write("am-thanh-chi-tiet.txt", now() + "\n" + s); }
        };
        engine = new SoundEngine(getApplicationContext(), logger);
        carSound = new CarSound(getApplicationContext());
        carEq = new CarEq(carSound, sounds, logger);
        thread = new HandlerThread("background");
        thread.start();
        worker = new Handler(thread.getLooper());
        updater = new Updater(this);
        netSource = new CarSource(getApplicationContext());
        // Mạng chậm không được làm trễ việc theo dõi số và camera.
        netThread = new HandlerThread("mang");
        netThread.start();
        network = new Handler(netThread.getLooper());
        Ui.theme(this);
        look = new Look(this);
        widget = new FloatWidget(getApplicationContext());
        look.addNew();
        cards = new HomeCards(getApplicationContext(), new HomeCards.Listener() {
            @Override public void tap(QuickBar.Item i, int delta) { quick(i, delta); }
            @Override public void music(int which) {
                Player now = Player.now(BackgroundService.this);
                if (which < 0) now.previous();
                else if (which > 0) now.next();
                else now.toggle();
                worker.postDelayed(barData, 600);
            }
        });
        side = SideCamera.get(this);
        bar = new QuickBar(getApplicationContext(), new QuickBar.Listener() {
            @Override public void tap(QuickBar.Item i, int delta) { quick(i, delta); }
        });
        gearBubble = new Bubble(getApplicationContext()).size(96);
        quickBubble = new Bubble(getApplicationContext());
        habits = new Habits(getApplicationContext(), memory, commands, habitLog);
        wheel = new WheelMic(getApplicationContext(), worker, source, commands, new WheelMic.Logger() {
            @Override public void note(String s) { BackgroundService.this.note(s); }
            @Override public void write(String f, String s) { BackgroundService.this.write(f, s); }
            @Override public String quick(QuickBar.Item i) { return quickWork(i, 0); }
            @Override public void camera() {
                worker.post(new Runnable() {
                    @Override public void run() { wheelCamera(); }
                });
            }
        });
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screen.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(wake, screen);
        schedule();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        worker.removeCallbacks(watch);
        worker.post(watch);
        worker.removeCallbacks(equalize);
        worker.post(equalize);
        wheel.sync();
        widget.sync();
        cards.sync();
        bar.sync();
        worker.post(barData);
        return START_STICKY;
    }

    /** Lúc màn hình tắt gần nhất; 0 là chưa tắt lần nào từ khi dịch vụ chạy. */
    private long offAt;

    /** Vừa lên xe: máy mới khởi động dưới 3 phút, hoặc màn hình đã tắt ít nhất 10 phút. Dịch vụ tự chạy lại giữa chừng thì không tính. */
    static boolean arrived(long offAt, long now) { return offAt == 0 ? now < 180000 : now - offAt >= 600000; }

    private final Runnable airStart = new Runnable() {
        @Override public void run() {
            Boolean on = new Snapshot(java.util.Collections.singletonMap(Signals.HVAC_POWER, source.read(Signals.HVAC_POWER))).flag(Signals.HVAC_POWER);
            if (on == null) {
                if (SystemClock.elapsedRealtime() <= deadline) worker.postDelayed(this, 3000);
                return;
            }
            // Người lái đã tự bật thì không đổi mức của họ.
            if (on) return;
            String told = commands.send(Commands.Kind.POWER, 1);
            if (Commands.DONE.equals(told)) {
                String level = Memory.airFor(new Snapshot(java.util.Collections.singletonMap(Signals.TEMP_OUT, source.read(Signals.TEMP_OUT))).outsideValue());
                if (!memory.air(level)) level = Memory.ANY;
                commands.send(Commands.Kind.TEMP, memory.airTemp(level));
                commands.send(Commands.Kind.FAN, memory.airFan(level));
                if (memory.airVent(level) != 0) commands.send(Commands.Kind.VENT, memory.airVent(level));
            }
            note("Tự bật điều hòa khi lên xe: " + told);
        }
    };

    private int recircPasses;
    /** Kiểm hai lượt vì xe có thể tự đổi lại gió ngoài trong lúc khởi động. */
    private final Runnable recircStart = new Runnable() {
        @Override public void run() {
            if (!memory.recircStart() || SystemClock.elapsedRealtime() > deadline) return;
            Boolean on = new Snapshot(java.util.Collections.singletonMap(Signals.HVAC_RECIRC, source.read(Signals.HVAC_RECIRC))).flag(Signals.HVAC_RECIRC);
            if (on == null) {
                worker.postDelayed(this, 3000);
                return;
            }
            if (!on) note("Bật xe, lấy gió trong: " + commands.send(Commands.Kind.RECIRC, 1));
            if (++recircPasses < 2) worker.postDelayed(this, 12000);
        }
    };

    private int wirelessTries;
    /** iPhone thường nối Bluetooth sau khi xe bật vài chục giây, nên thử trong 2 phút. */
    private final Runnable wireless = new Runnable() {
        @Override public void run() {
            if (!memory.wireless()) return;
            String told = WirelessCarPlay.connect(BackgroundService.this);
            if (WirelessCarPlay.TRYING.equals(told) || WirelessCarPlay.READY.equals(told) || ++wirelessTries >= 12) note("CarPlay không dây: " + told);
            else network.postDelayed(this, 10000);
        }
    };

    @SuppressWarnings("deprecation")
    private void wifiOn() {
        android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (!w.isWifiEnabled() && !WirelessCarPlay.hotspot(this)) note("Tự bật Wi-Fi: " + (w.setWifiEnabled(true) ? "đã bật" : "xe không cho"));
    }

    private void schedule() {
        if (memory.wifi()) wifiOn();
        worker.removeCallbacks(airStart);
        if (memory.airStart() && arrived(offAt, SystemClock.elapsedRealtime())) worker.postDelayed(airStart, 5000);
        deadline = SystemClock.elapsedRealtime() + WINDOW_MS;
        worker.removeCallbacks(recircStart);
        recircPasses = 0;
        // Sau airStart để không tranh lệnh.
        worker.postDelayed(recircStart, 6000);
        worker.post(new Runnable() {
            @Override public void run() {
                // Kết nối cũ có thể đã chết khi đầu xe ngủ.
                source.close();
                trigger.reset();
                turn.reset();
                sideFails = 0;
                habits.reset();
                doorVent.reset();
                lights = null;
                capTries = 0;
                carplayTries = 0;
                wheel.wake();
                carEq.stop(false);
                carSound.close();
            }
        });
        worker.removeCallbacks(restore);
        worker.post(restore);
        worker.removeCallbacks(cap);
        worker.post(cap);
        worker.removeCallbacks(watch);
        worker.post(watch);
        worker.removeCallbacks(carplayStart);
        worker.postDelayed(carplayStart, 10000);
        network.removeCallbacks(wireless);
        wirelessTries = 0;
        network.postDelayed(wireless, 10000);
        // Chờ Wi-Fi hoặc 4G nối lại sau khi xe thức.
        network.removeCallbacks(update);
        network.postDelayed(update, 60000);
    }

    /** Đèn pha ở lần đọc trước; null thì đặt lại độ sáng ở lần đọc tới. */
    private Boolean lights;
    private int lightTurns;
    private int rounds;

    /** Chỉ đổi khi đèn pha bật hoặc tắt, nên người lái vẫn chỉnh tay được ở giữa. */
    private void brightness() {
        if (lightTurns++ % 3 != 0) return;
        Reading r = source.read(Signals.HEADLIGHTS);
        if (!r.ok) return;
        boolean on = r.value == 1;
        if (lights != null && lights == on) return;
        lights = on;
        if (memory.bright()) {
            bright(this, memory, on);
            note("Đèn pha " + (on ? "bật" : "tắt") + ", độ sáng " + memory.brightness(on) + "%");
        }
        // Đèn viền là lệnh xe: chỉ gửi được khi ở số P, nên chỉ đổi khi đỗ (vd lúc bật xe lúc tối).
        if (memory.ambientAuto()) note("Đèn viền theo đèn pha " + (on ? "bật" : "tắt") + ": " + commands.send(Commands.Kind.AMBIENT, on ? 1 : 0));
    }

    static void bright(Context c, Memory m, boolean night) { bright(c, m.brightness(night)); }

    static void bright(Context c, int percent) {
        android.provider.Settings.System.putInt(c.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 255 * percent / 100);
    }

    /** Chỉnh bằng giọng nói. Dưới 5% thì gần như không thấy gì. */
    static String bright(Context c, int percent, boolean step) {
        if (step) percent += Math.round(android.provider.Settings.System.getInt(c.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 2.55f);
        percent = Math.max(5, Math.min(100, percent));
        bright(c, percent);
        return "Độ sáng " + percent + " phần trăm";
    }

    /** Mọi widget chỉ hiện ở màn hình chính, trừ khi người dùng chọn hiện trên mọi app. */
    private boolean widgets(boolean reverse) {
        return !reverse && !MainActivity.visible && (look.everywhere() || Tasks.home(this));
    }

    private void step() {
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals s : new Signals[]{Signals.GEAR, Signals.SPEED_PANEL}) m.put(s, source.read(s));
        if (Snapshot.NONE.equals(new Snapshot(m).gear())) m.put(Signals.GEAR_ALT, source.read(Signals.GEAR_ALT));
        if (memory.turn()) m.put(Signals.TURN_LEVER, source.read(Signals.TURN_LEVER));
        if (memory.recirc() || memory.fresh()) for (Signals s : new Signals[]{Signals.HVAC_POWER, Signals.HVAC_RECIRC}) m.put(s, source.read(s));
        // Khung của xe tốn CPU cho mỗi lần đọc; mở cửa trễ thêm chưa tới 1 giây không sao.
        if (memory.doorPause() && rounds++ % 3 == 0) for (Signals s : new Signals[]{Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR}) m.put(s, source.read(s));
        if (memory.fresh()) for (Signals s : new Signals[]{Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR}) m.put(s, source.read(s));
        if (memory.doorVent()) for (Signals s : DoorVent.signals()) m.put(s, source.read(s));
        Snapshot s = new Snapshot(m);
        if (memory.chargeAlert()) watchCharge();
        if (memory.ventCycle() && SystemClock.elapsedRealtime() - ventAt > 180000) {
            ventAt = SystemClock.elapsedRealtime();
            Map<Signals, Reading> air = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals x : new Signals[]{Signals.HVAC_POWER, Signals.HVAC_VENT, Signals.DEFROST_FRONT}) air.put(x, source.read(x));
            Snapshot a = new Snapshot(air);
            // Không đổi khi gió đang thổi kính lái (4, 6) hoặc đang sấy kính: người lái cần kính trong.
            if (Boolean.TRUE.equals(a.flag(Signals.HVAC_POWER)) && !Boolean.TRUE.equals(a.flag(Signals.DEFROST_FRONT))
                && a.vent() != null && a.vent() <= 3) {
                int[] seq = {1, 3, 2};
                commands.send(Commands.Kind.VENT, seq[ventIndex++ % seq.length]);
            }
        }
        if (memory.gear()) showGear(s.gear());
        if (memory.bright() || memory.ambientAuto()) brightness();
        final boolean reverse = "R".equals(s.gear());
        if (look.widget()) {
            // Pin đổi chậm nên không cần đọc mỗi vòng.
            if (turns++ % 10 == 0) for (Signals x : new Signals[]{Signals.SOC, Signals.RANGE}) slow.put(x, source.read(x));
            Map<Signals, Reading> w = new EnumMap<Signals, Reading>(m);
            w.putAll(slow);
            final Snapshot shown = new Snapshot(w);
            final boolean show = widgets(reverse);
            ui.post(new Runnable() {
                @Override public void run() { widget.update(shown, !show); }
            });
        }
        if (look.cards()) {
            final boolean show = widgets(reverse);
            ui.post(new Runnable() {
                @Override public void run() { cards.visible(show); }
            });
        }
        if (reverse != reversing) ui.post(new Runnable() {
            @Override public void run() { bar.reversing(reverse); }
        });
        reversing = reverse;
        if (reverse) {
            // Khi lùi, màn hình là của camera lùi: không trả lại app cũ đè lên.
            // Gỡ cả ô camera mở từ màn hình xem thử, không chỉ ô của dịch vụ.
            sideOpen = false;
            ui.post(new Runnable() {
                @Override public void run() {
                    side.hide();
                    Orb.hideAll();
                    ChildLock.light(BackgroundService.this);
                }
            });
            turn.reset();
        }
        // Sau khi đã gỡ mọi lớp nổi: dừng ghi có thể mất vài giây nếu USB chậm.
        Recorder.get(this).tick(reverse, s.kmh());
        misses = s.kmh() == null ? misses + 1 : 0;
        if (misses >= 5) {
            source.close();
            trigger.reset();
            misses = 0;
        }
        if (memory.camera()) {
            DriveTrigger.Action a = trigger.update(s.gear(), s.kmh());
            if (a == DriveTrigger.Action.OPEN) openCamera("Vào D");
            if (a == DriveTrigger.Action.CLOSE) {
                boolean stay = memory.turn() && !memory.turnSide() && !memory.turnSlow() && Boolean.TRUE.equals(s.isOpen(Signals.TURN_LEVER)) && cameraOnTop();
                if (stay) turn.adopt();
                else closeCamera("Trên 15 km/h");
            }
        }
        long now = SystemClock.elapsedRealtime();
        if (memory.turn() && !reverse) {
            DriveTrigger.Action a = turn.update(s.isOpen(Signals.TURN_LEVER),
                s.kmh(), memory.turnSlow(), memory.turnLinger(), now);
            // Camera đã mở sẵn vì lý do khác thì để nguyên cho bên đó đóng.
            if (a == DriveTrigger.Action.OPEN) {
                if (cameraOnTop()) turn.reset();
                else if (memory.turnSide() && sideFails < 1) sideOn(Integer.valueOf(1).equals(s.turn()));
                else openCamera("Bật xi nhan");
            }
            // Chuyển thẳng từ trái sang phải khi hình cũ còn mở.
            Integer to = s.turn();
            if (a == DriveTrigger.Action.NONE && sideOpen && to != null && to != 0 && (to == 1) != sideLeft) sideOn(to == 1);
            if (a == DriveTrigger.Action.CLOSE) {
                if (sideOpen) sideOff();
                else closeCamera("Tắt xi nhan");
            }
        }
        habits.step(s, now);
        if (memory.doorVent()) doorVent.run(s, commands, new DoorVent.Logger() {
            @Override public void note(String x) { BackgroundService.this.note(x); }
        }, now);
    }

    /** Không hiện ở lần đọc đầu tiên, chỉ khi số thật sự đổi. */
    private void showGear(final String now) {
        if (Snapshot.NONE.equals(now) || now.equals(gear)) return;
        boolean first = gear == null;
        gear = now;
        if (first) return;
        ui.post(new Runnable() {
            @Override public void run() { gearBubble.show(now, 1500); }
        });
    }

    private volatile boolean sideOpen;
    private boolean sideLeft;
    /**
     * Bộ xử lý camera dùng chung với camera lùi và có thể treo khi bị nối lại nhiều lần, nên hỏng một lần là thôi,
     * chuyển sang camera 360 cho tới lần bật màn hình sau.
     */
    private int sideFails;

    /** Không lấy được hình thì mở camera 360 gốc thay thế. */
    private void sideOn(final boolean left) {
        sideOpen = true;
        sideLeft = left;
        ui.post(new Runnable() {
            @Override public void run() {
                side.show(left, new SideCamera.Result() {
                    @Override public void done(final boolean picture, final String why) {
                        worker.post(new Runnable() {
                            @Override public void run() {
                                String told = "Camera " + (left ? "trái" : "phải") + (picture ? ": có hình" : ": " + why);
                                note(told);
                                // Đọc logcat mất vài giây, không để chặn vòng theo dõi số R.
                                network.post(new Runnable() {
                                    @Override public void run() { CameraLog.save(BackgroundService.this, told); }
                                });
                                sideFails = picture ? 0 : sideFails + 1;
                                if (picture || !sideOpen || left != sideLeft) return;
                                sideOpen = false;
                                openCamera("Thay camera bên");
                            }
                        });
                    }
                });
            }
        });
    }

    private void sideOff() {
        if (!sideOpen) return;
        sideOpen = false;
        ui.post(new Runnable() {
            @Override public void run() { side.hide(); }
        });
    }

    /** Phím trên thanh trên và thanh dưới. Gọi trên luồng giao diện. */
    private void quick(final QuickBar.Item i, final int delta) {
        switch (i) {
            case CAMERA: camera(this); return;
            case OPEN:
                if (!MainActivity.visible) {
                    startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                }
                // Đang mở thì nút này là thoát về màn hình chính.
            case HOME: startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return;
            case BLUETOOTH: details(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS); return;
            case WIFI: details(android.provider.Settings.ACTION_WIFI_SETTINGS); return;
            case HOTSPOT: details("com.flyme.auto.intent.action.ACTION_HOTSPOT_SETTINGS"); return;
            case LOCK: ChildLock.lock(this); return;
            case DARK: ChildLock.dark(this); return;
            case TALK: wheel.listen(); return;
            default: break;
        }
        // Mở app và phím quay lại có thể chờ lâu nên không chạy trên luồng theo dõi số R.
        (i == QuickBar.Item.PAIR || i == QuickBar.Item.BACK ? network : worker).post(new Runnable() {
            @Override public void run() {
                final String answer = quickWork(i, delta);
                note("Thanh nhanh " + i.label + ": " + answer);
                worker.post(barData);
                if (answer.length() > 0) ui.post(new Runnable() {
                    @Override public void run() { quickBubble.show(answer, 2500); }
                });
            }
        });
    }

    private String quickWork(QuickBar.Item i, int delta) {
        if (i == QuickBar.Item.VOLUME) return carSound.step(delta);
        if (i == QuickBar.Item.BACK) {
            try {
                new Instrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                return "";
            } catch (RuntimeException e) {
                return "Xe không cho gửi phím quay lại";
            }
        }
        if (i == QuickBar.Item.PAIR) {
            String why = SplitWindows.blocked(this, memory);
            return why != null ? why : SplitWindows.open(getApplicationContext(), memory.left(), memory.right(), memory.split());
        }
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals x : BAR_SIGNALS) m.put(x, source.read(x));
        Snapshot s = new Snapshot(m);
        int vent = QuickBar.vent(i);
        if (vent != 0 || i.stepper() && delta != 0) {
            if (!Boolean.TRUE.equals(s.flag(Signals.HVAC_POWER))) return "Điều hòa đang tắt";
            if (vent != 0) return commands.send(Commands.Kind.VENT, vent).equals(Commands.DONE) ? i.label : "Xe không đổi hướng gió";
            Commands.Kind k = i == QuickBar.Item.TEMP ? Commands.Kind.TEMP : Commands.Kind.FAN;
            Double now = i == QuickBar.Item.TEMP ? s.tempValue() : s.fanValue();
            if (now == null) return "Chưa đọc được điều hòa";
            int to = (int) Math.round(now) + delta;
            return Commands.valid(k, to) ? Talk.reply(k, to, commands.send(k, to)) : "Không chỉnh thêm được";
        }
        Commands.Kind k = i == QuickBar.Item.RECIRC ? Commands.Kind.RECIRC : i == QuickBar.Item.GLASS ? Commands.Kind.FRONT_DEFROST
            : i == QuickBar.Item.REAR ? Commands.Kind.REAR_DEFROST : Commands.Kind.POWER;
        Boolean on = s.flag(k.check);
        if (on == null) return "Chưa đọc được điều hòa";
        return Talk.reply(k, on ? 0 : 1, commands.send(k, on ? 0 : 1));
    }

    /** Bảng chi tiết kết nối có sẵn của xe. */
    private void details(String action) {
        try {
            startActivity(Shop.setting(this, action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            quickBubble.show("Xe không có bảng này", 2500);
        }
    }

    static void camera(Context c) {
        c.startActivity(new Intent().setClassName(CAMERA, CAMERA + ".MainAvmActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Bấm lần nữa thì đóng camera và về app trước đó. */
    private void wheelCamera() {
        if (cameraOnTop()) closeCamera("Nút vô lăng");
        else openCamera("Nút vô lăng");
    }

    /** Camera 360 do evsapp vẽ đè lên màn hình, không phải cửa sổ app, nên chỉ biết qua tín hiệu của xe. */
    private boolean cameraOnTop() { return commands.cameraShown(); }

    private void openCamera(String why) {
        camera(this);
        note(why + ", mở camera");
    }

    /** Ở số R thì hình là của camera lùi, không được đóng. App bên dưới không đổi nên đóng xong là thấy lại ngay. */
    private void closeCamera(String why) {
        if (reversing || !cameraOnTop()) return;
        note(why + ", đóng camera" + (commands.closeCamera() ? "" : ": xe không đóng"));
    }

    private Notification notification() {
        Notification.Builder b = new Notification.Builder(this);
        try {
            Class<?> ch = Class.forName("android.app.NotificationChannel");
            Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                .newInstance("nho", "Chạy nền", 1);
            NotificationManager.class.getMethod("createNotificationChannel", ch)
                .invoke(getSystemService(NOTIFICATION_SERVICE), channel);
            b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, "nho");
        } catch (Throwable t) {
            Log.w("HueEx2", "Không tạo được kênh thông báo", t);
        }
        return b.setSmallIcon(android.R.drawable.ic_menu_save).setContentTitle(Lang.t("HUE-EX2 đang chạy nền")).build();
    }

    static String now() { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()); }

    private void note(String s) {
        log.add(now() + " " + s);
        write("chay-nen.txt", log.events());
    }

    private void write(String name, String text) {
        File dir = getExternalFilesDir(null);
        if (dir == null) return;
        try {
            FileOutputStream o = new FileOutputStream(new File(dir, name));
            try {
                o.write(text.getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (java.io.IOException e) {
            Log.w("HueEx2", "Không lưu được nhật ký nền", e);
        }
    }

    @Override public void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        unregisterReceiver(wake);
        worker.removeCallbacksAndMessages(null);
        wheel.close();
        gearBubble.hide();
        widget.hide();
        cards.hide();
        bar.hide();
        side.hide();
        network.removeCallbacksAndMessages(null);
        network.post(new Runnable() {
            @Override public void run() { netSource.close(); }
        });
        netThread.quitSafely();
        worker.post(new Runnable() {
            @Override public void run() {
                source.close();
                engine.stop();
                carEq.stop(!sounds.on() || Workshop.on(BackgroundService.this));
                carSound.close();
            }
        });
        thread.quitSafely();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
