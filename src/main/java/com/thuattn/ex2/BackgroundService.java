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
    /** Việc do người dùng vừa bấm: không xếp hàng sau mạng, vì CarPlay không dây giữ luồng mạng tới 35 giây. */
    private HandlerThread tapThread;
    private Handler taps;
    private CarSource tapSource;

    private final Runnable equalize = new Runnable() {
        @Override public void run() {
            if (!sounds.on()) {
                engine.stop();
                carEq.stop(true);
                // Xe chưa nhận mức gốc thì trả lại lần nữa.
                if (sounds.before() != null) worker.postDelayed(this, 10000);
                return;
            }
            if (sounds.useCar()) {
                engine.stop();
                carEq.update(sounds.current());
            } else if (sounds.route() == Route.AUTO) {
                carEq.update(sounds.current());
                engine.update(sounds.current(), Route.AUTO);
                if (!engine.attached()) SoundEngine.status = carEq.state;
            } else {
                carEq.stop(true);
                engine.update(sounds.current(), sounds.route());
            }
            // Đọc bảng của AudioFlinger đúng lúc hiệu ứng đang đổi làm audioserver sập (tombstone 00:03 29/12): chỉ đọc khi thật cần.
            if (engine.attached() || sounds.meter()) engine.report(false);
            worker.postDelayed(this, engine.fading() ? SoundEngine.FADE_MS : 1500);
        }
    };

    private final Runnable restore = new Runnable() {
        @Override public void run() {
            if (!memory.restores()) return;
            boolean ready = commands.parkedNow();
            if (ready) {
                offAgain();
                for (Commands.Kind k : Memory.KEPT) commands.keep(k, memory.kept(k), log, now());
                if (memory.on()) ready = commands.restore(memory.drive(), memory.regen(), log, now());
            }
            boolean time = SystemClock.elapsedRealtime() <= deadline;
            if (!ready && time) {
                worker.postDelayed(this, 3000);
                return;
            }
            note(ready ? "Đã kiểm tra chế độ đã nhớ" : "Hết thời gian chờ, không đổi chế độ");
            // Màn hình sáng từ lúc mở cửa, xe về mặc định sau đó khi mở máy: kiểm lại vài lần, không lặp mãi để không giành với nút gốc.
            if (ready && time && restorePasses < RECHECK_MS.length) worker.postDelayed(this, RECHECK_MS[restorePasses++]);
        }
    };
    private static final int[] RECHECK_MS = {15000, 30000, 60000};
    private int restorePasses;

    /** Tắt lại AEB, AVAS mà người dùng đã tắt, và báo lên màn hình để ai lái cũng biết. */
    private void offAgain() {
        String off = memory.aebOff() && commands.aebOffAgain(log, now()) ? "AEB" : "";
        if (memory.avasOff()) {
            Integer mode = carSound.avas();
            if (mode != null && mode > 0) {
                boolean ok = carSound.avas(0);
                note("NHỚ AVAS=0: " + (ok ? "đã tắt" : "xe không nhận"));
                if (ok) off += off.length() > 0 ? ", AVAS" : "AVAS";
            }
        }
        if (off.length() == 0) return;
        final String said = Lang.t("Đã tắt như bạn chọn: ") + off;
        ui.post(new Runnable() {
            @Override public void run() { quickBubble.show(said, 6000); }
        });
    }

    /** Xe có thể bật lại AEB, AVAS muộn hơn các lần kiểm của restore: ở số P thì kiểm tiếp mỗi 10 giây. */
    private static final int OFF_TRIES = 10;
    private int offTries;
    private long offLook;

    private void keepOff(Snapshot s, long now) {
        if (!s.parked() || now - offLook < 10000 || offTries >= OFF_TRIES) return;
        offLook = now;
        boolean aeb = memory.aebOff() && Boolean.TRUE.equals(commands.on(Commands.Kind.AEB));
        Integer avas = memory.avasOff() ? carSound.avas() : null;
        if (!aeb && (avas == null || avas == 0)) return;
        // Xe không chịu thì thôi, không giành nhau với xe mãi.
        offTries++;
        note("Xe bật lại " + (aeb ? "AEB" : "AVAS") + ", tắt lần " + offTries);
        offAgain();
    }

    private final Runnable watch = new Runnable() {
        @Override public void run() {
            if (!memory.aebOff() && !memory.avasOff() && !memory.watching() && !ChildLock.isDark() && !look.widget() && !look.cards() && !barred() && !memory.chargeAlert() && !memory.ambientAuto() && !memory.ventCycle() && !Recorder.get(BackgroundService.this).on()) return;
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
            // Đọc hụt không phải là đã rút sạc.
            if (s.plug().equals("Chưa cắm sạc")) chargeAlerted = false;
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
            if (look.cards()) for (Signals s : HomeCards.signals(look)) m.put(s, source.read(s));
            for (Signals s : bar.needs()) if (!m.containsKey(s)) m.put(s, source.read(s));
            final Snapshot s = new Snapshot(m);
            final int[] volume = carSound.volume();
            bar.ask(s);
            ui.post(new Runnable() {
                @Override public void run() {
                    bar.update(s, volume);
                    if (look.cards()) cards.update(s, volume, Player.now(BackgroundService.this));
                }
            });
            worker.postDelayed(this, 1500);
        }
    };

    private Trip trip;
    private int carplayTries;
    /** Lần sáng màn hình này là vừa lên xe, không phải tắt một lát. */
    private volatile boolean boarded;
    private Updater updater;
    private String holdWhen;
    /** Bản mới đã tìm thấy, chờ xe về số P. Chỉ dùng trên luồng network. */
    private Updater.Release waiting;
    private boolean prepared;

    /** Chạy trên luồng network để mạng chậm không làm trễ việc theo dõi số R. */
    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!updater.auto()) return;
            long now = SystemClock.elapsedRealtime();
            // Người dùng vừa chọn ở lại ver 1 trong lúc ver 2 đang chờ cài.
            if (waiting != null && Updater.two(waiting.version) && !updater.follow()) waiting = null;
            if (waiting == null) {
                if (!updater.due(now)) return;
                try {
                    waiting = updater.latest();
                    updater.checked(now);
                } catch (java.io.IOException e) {
                    note("Kiểm tra bản mới: " + e.getMessage());
                    // Hay gặp lúc xe đang phát Hotspot cho CarPlay nên chưa có mạng.
                    network.postDelayed(this, 15 * 60000);
                    return;
                }
                if (waiting == null) {
                    network.postDelayed(this, 6 * 3600000L + 60000);
                    return;
                }
                prepared = false;
            }
            // Tải trước, có thể mất vài phút; ngay trước khi cài mới xem xe có đang đỗ và đang im tiếng không.
            if (!prepared) {
                String bad;
                try {
                    bad = updater.prepare(waiting);
                } catch (java.io.IOException e) {
                    // Rớt mạng giữa chừng: giữ bản đã tìm thấy, lát nữa tải lại.
                    note("Không cập nhật được: " + e.getMessage());
                    network.postDelayed(this, 15 * 60000);
                    return;
                }
                if (bad != null) {
                    note(bad);
                    waiting = null;
                    network.postDelayed(this, 6 * 3600000L + 60000);
                    return;
                }
                prepared = true;
            }
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals s : new Signals[]{Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL}) m.put(s, netSource.read(s));
            if (!new Snapshot(m).parked() || Player.now(BackgroundService.this).playing) {
                note("Có bản " + waiting.version + ", chờ xe ở số P và tắt nhạc để cài");
                network.postDelayed(this, 5 * 60000);
                return;
            }
            // Tải mất vài phút, người dùng có thể vừa tắt.
            if (!updater.auto() || Updater.two(waiting.version) && !updater.follow()) {
                waiting = null;
                return;
            }
            note(updater.commit(waiting));
            waiting = null;
        }
    };

    /** Báo lỗi ẩn danh, mỗi ngày tối đa một lần, chỉ khi người dùng đã bật. */
    private final Runnable report = new Runnable() {
        @Override public void run() {
            if (!Report.due()) return;
            try {
                Report.send(Report.build(netSource.readAll(), ""));
                note("Đã gửi báo lỗi ẩn danh");
            } catch (java.io.IOException e) {
                note("Gửi báo lỗi: " + e.getMessage());
            }
        }
    };

    /** Đếm số xe đang dùng, mỗi ngày một lần. Máy ảo, điện thoại không có dịch vụ xe thì không đếm. */
    private final Runnable usage = new Runnable() {
        @Override public void run() {
            try {
                Class.forName("android.car.Car");
                if (Report.count()) note("Đã gửi lượt đếm hôm nay");
                network.postDelayed(this, 3600000);
            } catch (java.io.IOException e) {
                network.postDelayed(this, 10 * 60000);
            } catch (ClassNotFoundException e) {
                note("Không phải đầu xe, không đếm");
            }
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
                if (++carplayTries < 40) worker.postDelayed(this, 3000);
                return;
            }
            List<Tasks.Task> t = Tasks.list(BackgroundService.this);
            String top = t.isEmpty() ? "" : t.get(0).pkg;
            if (top.equals(CAMERA) || !t.isEmpty() && Phone.screen(t.get(0)) != null) return;
            // App nối đang hiện hộp thoại nối CarPlay: chờ xong rồi mới quyết định mở gì.
            if (top.equals(Phone.ADAPTER) && ++carplayTries < 40) {
                worker.postDelayed(this, 3000);
                return;
            }
            if (pkg.equals(Memory.PAIR)) {
                // Mở hai app mất vài giây, không để chặn việc theo dõi số R.
                network.post(new Runnable() {
                    @Override public void run() { note("Bật xe, mở hai app: " + quickWork(QuickBar.Item.PAIR, 0)); }
                });
                return;
            }
            // Chưa có iPhone mà mở thì app gốc chỉ báo lỗi, bảo cắm cáp; nối không dây xong thì CarPlay tự hiện đè lên.
            boolean alone = pkg.equals(Phone.CARPLAY) && !Phone.look(BackgroundService.this).connected && !Phone.cable(BackgroundService.this);
            // Màn hình chỉ tắt một lát mà đang xem app khác thì không chen vào.
            if (!boarded && !MainActivity.visible && !Tasks.home(BackgroundService.this)) return;
            if (alone || pkg.equals(Memory.OWN)) {
                if (MainActivity.visible) return;
                startActivity(new Intent(BackgroundService.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                note("Bật xe, mở HUE-EX2");
                bootLog(BackgroundService.this, "Mở HUE-EX2");
                return;
            }
            Intent i = Phone.open(BackgroundService.this, pkg);
            if (i == null) return;
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            note("Bật xe, mở " + pkg);
            bootLog(BackgroundService.this, "Mở " + pkg);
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
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                offAt = SystemClock.elapsedRealtime();
                memory.slept(offAt, SplitWindows.bootCount(BackgroundService.this));
            }
            else turnedOn();
        }
    };

    /** Đầu xe thường ngủ chứ không tắt hẳn, nên lên xe lại sau khi nghỉ cũng tính là một lần bật xe. */
    private void turnedOn() {
        if (!quiet && offAt > 0 && !memory.autoStart() && !MainActivity.visible && arrived(offAt, SystemClock.elapsedRealtime())) {
            // Chạy lại từ đầu, lần này chỉ lo mạng: tắt dịch vụ là dọn sạch thanh, widget và các việc đang theo dõi.
            memory.quiet(true);
            again = true;
            stopSelf();
        } else schedule();
    }

    private boolean quiet, again;

    /** Dịch vụ xe ghi 0 khi tắt nguồn, 1 khi bật. */
    private static final String POWER = "set_back_light";
    private volatile boolean powerOff;
    private long scheduledAt;

    private boolean powered() { return android.provider.Settings.System.getInt(getContentResolver(), POWER, 1) != 0; }

    /**
     * Tắt xe rồi bật lại trong khoảng 5 phút thì đầu xe chưa ngủ: Android không báo SCREEN_OFF, SCREEN_ON,
     * nhưng dịch vụ xe vẫn tắt đèn nền, Wi-Fi, Bluetooth và Hotspot. Đã đối chiếu nhật ký xe 30/12/2026.
     */
    private final android.database.ContentObserver power = new android.database.ContentObserver(new Handler()) {
        @Override public void onChange(boolean self) {
            long now = SystemClock.elapsedRealtime();
            if (!powered()) {
                if (powerOff) return;
                powerOff = true;
                offAt = now;
                memory.slept(offAt, SplitWindows.bootCount(BackgroundService.this));
                worker.removeCallbacks(carplayStart);
                WirelessCarPlay.cancel();
                network.removeCallbacks(rejoin);
                network.removeCallbacks(wireless);
                network.removeCallbacks(radio);
                network.removeCallbacks(seek);
                bootLog(BackgroundService.this, "Xe tắt nguồn");
                if (!quiet && LockSound.chosen(BackgroundService.this, LockSound.OFF)) worker.post(lockSound);
            } else if (powerOff && now - scheduledAt > 20000) {
                // Vừa thức từ giấc ngủ thì SCREEN_ON đã lo, không làm lại.
                bootLog(BackgroundService.this, "Xe bật nguồn");
                turnedOn();
            }
        }
    };

    /** Chưa tìm được tín hiệu khóa cửa chạy thật trên xe, nên lấy lúc xe tắt nguồn. Không phát khi xe còn ở số khác P. */
    private final Runnable lockSound = new Runnable() {
        @Override public void run() {
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals x : new Signals[]{Signals.GEAR, Signals.GEAR_ALT, Signals.SPEED_PANEL}) m.put(x, source.read(x));
            Snapshot s = new Snapshot(m);
            if (!s.parked() && !Snapshot.NONE.equals(s.gear())) return;
            new Thread("khoa-xe") {
                @Override public void run() {
                    String told = LockSound.play(BackgroundService.this, LockSound.OFF);
                    BackgroundService.this.note(told);
                    bootLog(BackgroundService.this, told);
                }
            }.start();
        }
    };

    private long greetedAt;
    private final Runnable greet = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            // Máy vừa khởi động thì có thể báo bật xe hai lần liền.
            if (powerOff || reversing || greetedAt > 0 && now - greetedAt < 60000) return;
            greetedAt = now;
            new Thread("chao") {
                @Override public void run() { bootLog(BackgroundService.this, "Lời chào: " + LockSound.play(BackgroundService.this, LockSound.START)); }
            }.start();
        }
    };

    /** Wi-Fi hoặc Hotspot vừa đổi: người dùng tự vào Wi-Fi thì thôi nối CarPlay không dây. */
    private final BroadcastReceiver net = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            WirelessCarPlay.look(c);
            if (isInitialStickyBroadcast() || !android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION.equals(i.getAction())) return;
            network.removeCallbacks(rejoin);
            // Xe tắt nguồn cũng tắt Wi-Fi, chờ xem có phải vậy không.
            if (i.getIntExtra(android.net.wifi.WifiManager.EXTRA_WIFI_STATE, -1) == android.net.wifi.WifiManager.WIFI_STATE_DISABLED) network.postDelayed(rejoin, 3000);
        }
    };

    /** Người dùng tắt Wi-Fi khi đã chọn CarPlay: phát Hotspot và nối lại, kể cả khi trước đó họ tự vào Wi-Fi. */
    private final Runnable rejoin = new Runnable() {
        @Override public void run() {
            android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            // Phát Hotspot cũng làm Wi-Fi tắt: lúc đó đã đang nối rồi.
            if (!memory.wireless() || powerOff || !powered() || w.isWifiEnabled() || WirelessCarPlay.hotspotBusy(BackgroundService.this)) return;
            bootLog(BackgroundService.this, "Wi-Fi tắt, phát Hotspot để nối CarPlay");
            WirelessCarPlay.cancel();
            wirelessTries = 0;
            wirelessTold = "";
            wirelessUntil = SystemClock.elapsedRealtime() + 600000;
            network.removeCallbacks(wireless);
            network.post(wireless);
        }
    };

    /** Xe đang ở số R: không vẽ gì đè lên camera lùi. */
    static volatile boolean reversing;

    private static final String CALL = "goi-iphone";

    /** Dịch vụ nền giữ CarPlay không dây: chưa nối được iPhone thì gọi tiếp 10 phút, đã nối mà rớt thì nối lại, người dùng không phải bấm lại. Trả lại đúng câu đã nhận. */
    static String keepCalling(Context c, String told) {
        if (WirelessCarPlay.NO_PHONE.equals(told) || WirelessCarPlay.TRYING.equals(told) || WirelessCarPlay.READY.equals(told)) start(c, new Intent(c, BackgroundService.class).putExtra(CALL, true));
        return told;
    }

    /** Gọi từ giao diện: người dùng đang dùng app nên chạy đủ mọi việc. */
    static void sync(Context c, Memory m) {
        m.quiet(false);
        start(c);
    }

    static void start(Context c) { start(c, new Intent(c, BackgroundService.class)); }

    private static void start(Context c, Intent i) {
        if (Workshop.on(c)) {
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

    @Override protected void attachBaseContext(android.content.Context c) { super.attachBaseContext(Dpi.fixed(c)); }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, notification());
        Apps.renewKeep(getApplicationContext());
        memory = new Memory(this);
        quiet = memory.quiet();
        source = new CarSource(getApplicationContext());
        doors = new CarSource(getApplicationContext());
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
        tapSource = new CarSource(getApplicationContext());
        tapThread = new HandlerThread("cham");
        tapThread.start();
        taps = new Handler(tapThread.getLooper());
        Ui.theme(this);
        look = new Look(this);
        widget = new FloatWidget(getApplicationContext());
        trip = new Trip(this);
        look.addNew();
        cards = new HomeCards(getApplicationContext(), new HomeCards.Listener() {
            @Override public void tap(QuickBar.Item i, int delta) { quick(i, delta); }
            @Override public void music(int which) { skip(which); }
            @Override public void light(int delta) { bright(BackgroundService.this, delta, true); }
            @Override public void send(final Commands.Kind k, final int value) {
                // Kính chờ tới 12 giây mới xong: không chạy trên luồng theo dõi số R.
                taps.post(new Runnable() {
                    @Override public void run() {
                        final String told = new Commands(tapSource, 120).send(k, value);
                        note("Widget " + k + "=" + value + ": " + told);
                        worker.post(barData);
                        if (Commands.DONE.equals(told)) memory.chosen(k, value);
                        else ui.post(new Runnable() {
                            @Override public void run() { quickBubble.show(told, 2500); }
                        });
                    }
                });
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
        IntentFilter radios = new IntentFilter(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION);
        radios.addAction("android.net.wifi.WIFI_AP_STATE_CHANGED");
        registerReceiver(net, radios);
        getContentResolver().registerContentObserver(android.provider.Settings.System.getUriFor(POWER), false, power);
        // Hệ thống có thể tắt tiến trình lúc xe ngủ rồi chạy lại: lấy lại mốc tắt màn hình để lần sáng tới vẫn tính là bật xe.
        powerOff = !powered();
        offAt = memory.sleptAt(SplitWindows.bootCount(this));
        if (offAt == 0 && !awake()) offAt = SystemClock.elapsedRealtime();
        getPackageManager().getPackageInstaller().registerSessionCallback(installs, ui);
        network.post(approve);
        Tasks.watch(new Tasks.Watcher() {
            @Override public void created(int id) { }
            @Override public void front(int id) {
                if (quiet) return;
                worker.removeCallbacks(BackgroundService.this.screen);
                worker.post(BackgroundService.this.screen);
            }
        });
        schedule();
    }

    /** Màn hình xác nhận cài app của xe không hiện cho Aurora Store: app tải xong rồi đứng mãi. Duyệt thay, vì người dùng đã bấm Install trong kho. */
    private final Runnable approve = new Runnable() {
        @Override public void run() {
            network.removeCallbacks(this);
            if (Shop.approve(BackgroundService.this)) network.postDelayed(this, 2000);
        }
    };
    private final android.content.pm.PackageInstaller.SessionCallback installs = new android.content.pm.PackageInstaller.SessionCallback() {
        @Override public void onCreated(int id) { network.post(approve); }
        @Override public void onBadgingChanged(int id) { }
        @Override public void onActiveChanged(int id, boolean active) { }
        @Override public void onProgressChanged(int id, float progress) { }
        @Override public void onFinished(int id, boolean ok) {
            if (!ok) return;
            network.post(battery);
            // App Google cài từ kho Aurora không đi qua màn hình cài của app nên cấp micro ở đây.
            network.post(new Runnable() {
                @Override public void run() { Kit.allowMic(BackgroundService.this); }
            });
        }
    };
    private final Smooth smooth = new Smooth();
    private final Runnable tidy = new Runnable() {
        @Override public void run() {
            network.removeCallbacks(this);
            if (!memory.smooth()) return;
            String told = smooth.run(BackgroundService.this);
            if (told != null) note("Dừng app chạy ngầm: " + told);
            network.postDelayed(this, Smooth.EVERY_MS);
        }
    };
    private final Runnable battery = new Runnable() {
        @Override public void run() { BatteryLink.start(BackgroundService.this); }
    };

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && i.getBooleanExtra(CALL, false)) {
            wirelessTries = 0;
            wirelessUntil = SystemClock.elapsedRealtime() + 600000;
            network.removeCallbacks(wireless);
            network.postDelayed(wireless, 5000);
        }
        if (memory.quiet()) return START_STICKY;
        if (quiet) {
            quiet = false;
            // Mở app giữa đường thì không tính là vừa lên xe.
            scheduleCar(boarded && SystemClock.elapsedRealtime() - scheduledAt < 180000);
        }
        network.removeCallbacks(tidy);
        network.postDelayed(tidy, Smooth.EVERY_MS);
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

    private volatile boolean openingPhone;

    /** Lúc màn hình tắt gần nhất; 0 là chưa tắt lần nào từ khi dịch vụ chạy. */
    private long offAt;

    private boolean awake() { return ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isInteractive() && powered(); }

    /**
     * Có phải một lần bật xe không, hay dịch vụ chỉ chạy lại giữa đường (cập nhật, lỗi).
     * seen: lần khởi động máy đã xử lý, -1 là chưa ghi lần nào.
     */
    static boolean woke(long offAt, long now, boolean awake, int boot, int seen) {
        return now < 180000 || seen != -1 && seen != boot || offAt > 0 && awake;
    }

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

    private boolean openWindow() {
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals s : DoorVent.WINDOWS) m.put(s, source.read(s));
        return new Snapshot(m).windows().startsWith("Mở");
    }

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
            // Kính đang mở thì "Lấy gió ngoài khi mở kính" lo.
            if (!on && !(memory.fresh() && openWindow())) note("Bật xe, lấy gió trong: " + commands.send(Commands.Kind.RECIRC, 1));
            if (++recircPasses < 2) worker.postDelayed(this, 12000);
        }
    };

    private int radioPasses;
    /** Bật Bluetooth mỗi lần bật xe, dù ưu tiên cách nào. Kiểm lại vì xe có thể tắt nó trong lúc khởi động. */
    private final Runnable radio = new Runnable() {
        @Override public void run() {
            // CarPlay không dây đang chạy thì app gốc cố ý tắt Bluetooth.
            if (!WirelessCarPlay.running()) WirelessCarPlay.bluetoothOn();
            // Lệnh bật Wi-Fi lúc xe còn đang khởi động có thể bị xe tắt lại.
            if (!memory.wireless()) wifiOn();
            // Chọn CarPlay không dây thì connect tự lo: bật lại giữa lúc iPhone đang nối sẽ làm hỏng lần nối đó.
            if (!memory.wireless() && ++radioPasses < 4) network.postDelayed(this, 15000);
        }
    };

    private int wirelessTries;
    private long wirelessUntil, seekUntil;

    /** Dò lại Wi-Fi đã lưu (thường là điện thoại phát, bật chậm hơn xe) mỗi 15 giây trong 10 phút đầu. */
    private final Runnable seek = new Runnable() {
        @Override public void run() {
            try {
                if (!memory.wireless() && WirelessCarPlay.seekWifi(BackgroundService.this) && SystemClock.elapsedRealtime() < seekUntil) network.postDelayed(this, 15000);
            } catch (RuntimeException e) {
                note("Không dò được Wi-Fi: " + e);
            }
        }
    };

    private String wirelessTold = "";
    private boolean wirelessLive;

    /** Khi CarPlay không dây đang bật: nối ngay lúc bật xe, gọi tiếp trong 10 phút, nối xong thì canh, rớt là nối lại. Hết giờ thì Hotspot tự tắt, xe về Wi-Fi. */
    private final Runnable wireless = new Runnable() {
        @Override public void run() {
            if (!memory.wireless() || WirelessCarPlay.yielded() || powerOff) return;
            // Đang chạy rồi, kể cả qua cáp: gửi lại cờ hay phát Hotspot có thể làm nó ngắt.
            Phone.State phone = Phone.look(BackgroundService.this);
            boolean live = WirelessCarPlay.running();
            if (wirelessLive != live) bootLog(BackgroundService.this, live ? "CarPlay: đang chạy" : "CarPlay: RỚT, Hotspot " + (WirelessCarPlay.hotspot(BackgroundService.this) ? "còn phát" : "đã tắt") + ", " + phone.detail);
            wirelessLive = live;
            String told = phone.connected ? WirelessCarPlay.READY : WirelessCarPlay.connect(BackgroundService.this);
            // Người dùng tắt, tự vào Wi-Fi, hoặc xe tắt trong lúc đang thử.
            if (!memory.wireless() || powerOff || WirelessCarPlay.STOPPED.equals(told)) return;
            if (!told.equals(wirelessTold)) {
                wirelessTold = told;
                note("CarPlay không dây: " + told);
                bootLog(BackgroundService.this, "CarPlay không dây: " + told);
            }
            long now = SystemClock.elapsedRealtime();
            network.removeCallbacks(this);
            if (WirelessCarPlay.READY.equals(told)) {
                wirelessTries = 0;
                wirelessUntil = now + 600000;
                network.postDelayed(this, 15000);
                return;
            }
            boolean waiting = WirelessCarPlay.NO_PHONE.equals(told) || WirelessCarPlay.TRYING.equals(told);
            // Máy không trả lời thì gọi máy khác ngay; lỗi của xe thì chỉ thử vài lần.
            if (waiting ? now < wirelessUntil : ++wirelessTries < 4) network.postDelayed(this, WirelessCarPlay.TRYING.equals(told) ? 1000 : waiting ? 3000 : 10000);
        }
    };

    @SuppressWarnings("deprecation")
    private void wifiOn() {
        android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (w.isWifiEnabled() || WirelessCarPlay.hotspotBusy(this)) return;
        try {
            note("Tự bật Wi-Fi: " + (w.setWifiEnabled(true) ? "đã bật" : "xe không cho"));
        } catch (SecurityException e) {
            // Hotspot vừa bật sau lần kiểm tra trên: Android đòi quyền NETWORK_STACK để tự tắt nó, app không có nên từng sập.
            note("Tự bật Wi-Fi: Hotspot đang phát");
        }
    }

    private void schedule() {
        // Đèn nền còn tắt thì lần này chưa phải bật xe, để dành cho lúc xe bật nguồn.
        powerOff = !powered();
        if (!powerOff) scheduledAt = SystemClock.elapsedRealtime();
        if (!memory.wireless()) wifiOn();
        if (!quiet) scheduleCar(arrived(offAt, SystemClock.elapsedRealtime()));
        worker.removeCallbacks(carplayStart);
        // Dịch vụ vừa chạy lại giữa đường (cập nhật, lỗi) thì không phải là bật xe: không mở app đè lên hay cắt Wi-Fi.
        int boot = SplitWindows.bootCount(this);
        boolean awake = awake(), woke = woke(offAt, SystemClock.elapsedRealtime(), awake, boot, memory.bootSeen());
        bootLog(this, (woke ? "Bật xe" : "Chạy lại giữa đường") + ", máy đã chạy " + SystemClock.elapsedRealtime() / 1000 + " giây, màn hình " + (awake ? "sáng" : "tắt")
            + ", mốc tắt " + offAt / 1000 + ", ưu tiên " + (memory.wireless() ? "CarPlay không dây" : "Wi-Fi") + ", tự mở " + memory.startApp());
        memory.bootSeen(boot);
        if (awake) memory.slept(0, boot);
        boarded = arrived(offAt, SystemClock.elapsedRealtime());
        if (woke && memory.autoStart()) worker.postDelayed(carplayStart, 10000);
        worker.removeCallbacks(greet);
        // Chờ hệ thống âm thanh của xe chạy xong.
        if (woke && !quiet && LockSound.chosen(this, LockSound.START)) worker.postDelayed(greet, 4000);
        network.removeCallbacks(wireless);
        // Lần bật xe mới: lại theo cách nối đã chọn.
        if (woke) WirelessCarPlay.woke();
        wirelessTries = 0;
        wirelessTold = "";
        wirelessUntil = seekUntil = SystemClock.elapsedRealtime() + 600000;
        network.removeCallbacks(seek);
        network.postDelayed(seek, 15000);
        radioPasses = 0;
        network.removeCallbacks(radio);
        if (woke) network.post(radio);
        if (woke && memory.wireless()) network.postDelayed(wireless, 1000);
        network.removeCallbacks(battery);
        network.postDelayed(battery, 5000);
        network.removeCallbacks(usage);
        network.postDelayed(usage, 60000);
    }

    /** Việc của xe và của app, chờ tới khi app được mở nếu "Khởi động cùng xe" đang tắt. */
    private void scheduleCar(boolean arrived) {
        worker.removeCallbacks(airStart);
        if (memory.airStart() && arrived) worker.postDelayed(airStart, 5000);
        if (arrived) new Trip(this).begin();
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
                sideOff();
                sideFails = 0;
                habits.reset();
                doorVent.wake(SystemClock.elapsedRealtime());
                doors.close();
                doorListening = false;
                doorTries = 0;
                lights = null;
                ambientWant = null;
                capTries = 0;
                carplayTries = 0;
                wheel.wake();
                carEq.stop(false);
                carSound.close();
            }
        });
        restorePasses = 0;
        offTries = 0;
        worker.removeCallbacks(restore);
        worker.post(restore);
        worker.removeCallbacks(cap);
        worker.post(cap);
        worker.removeCallbacks(watch);
        worker.post(watch);
        // Chờ Wi-Fi hoặc 4G nối lại sau khi xe thức.
        network.removeCallbacks(update);
        network.postDelayed(update, 60000);
        network.removeCallbacks(report);
        network.postDelayed(report, 90000);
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
        boolean on = lampsOn(r.value, java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
        if (ambientWant != null && memory.ambientAuto() && commands.parkedNow()) {
            note("Đèn viền theo đèn pha " + (ambientWant ? "bật" : "tắt") + ": " + commands.send(Commands.Kind.AMBIENT, ambientWant ? 1 : 0));
            ambientWant = null;
        }
        if (lights != null && lights == on) return;
        lights = on;
        if (memory.bright()) {
            bright(this, memory, on);
            note("Đèn pha " + (on ? "bật" : "tắt") + ", độ sáng " + memory.brightness(on) + "%");
        }
        // Đèn viền là lệnh xe, chỉ gửi được ở số P: đang chạy thì nhớ lại, về P mới gửi.
        ambientWant = on;
        lightTurns = 0;
    }

    /** Đèn viền cần đổi theo đèn pha mà chưa gửi; null là không có gì chờ. */
    private Boolean ambientWant;

    /**
     * Xe chỉ cho biết vị trí công tắc, không cho biết đèn đang sáng.
     * shortcut: công tắc ở "tự động" (256) thì coi 18 giờ tới 6 giờ là đèn sáng; tìm được tín hiệu đèn sáng thật thì thay.
     */
    static boolean lampsOn(double knob, int hour) { return knob == 256 ? hour >= 18 || hour < 6 : knob != 0; }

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

    /** App vừa đổi hoặc tới lượt kiểm tra: ẩn hiện thẻ và đổi nút HUE-EX2 / màn hình chính. */
    private final Runnable screen = new Runnable() {
        @Override public void run() {
            final boolean home = Tasks.home(BackgroundService.this);
            final boolean show = widgets(reversing);
            java.util.List<Tasks.Task> tasks = Tasks.list(BackgroundService.this);
            final boolean projection = !tasks.isEmpty() && Phone.screen(tasks.get(0)) != null;
            ui.post(new Runnable() {
                @Override public void run() {
                    bar.front(home, projection);
                    if (look.cards()) cards.visible(show);
                }
            });
        }
    };

    private void step() {
        Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
        for (Signals s : new Signals[]{Signals.GEAR, Signals.SPEED_PANEL}) m.put(s, source.read(s));
        if (Snapshot.NONE.equals(new Snapshot(m).gear())) m.put(Signals.GEAR_ALT, source.read(Signals.GEAR_ALT));
        if (memory.turn()) m.put(Signals.TURN_LEVER, source.read(Signals.TURN_LEVER));
        if (memory.recirc() || memory.fresh()) for (Signals s : new Signals[]{Signals.HVAC_POWER, Signals.HVAC_RECIRC}) m.put(s, source.read(s));
        // Khung của xe tốn CPU cho mỗi lần đọc; mở cửa trễ thêm chưa tới 1 giây không sao.
        if (memory.doorPause() && rounds++ % 3 == 0) for (Signals s : new Signals[]{Signals.DOOR_FL, Signals.DOOR_FR, Signals.DOOR_RL, Signals.DOOR_RR}) m.put(s, source.read(s));
        if (memory.fresh()) for (Signals s : new Signals[]{Signals.WIN_FL, Signals.WIN_FR, Signals.WIN_RL, Signals.WIN_RR}) m.put(s, source.read(s));
        if (memory.doorVent()) {
            for (Signals s : DoorVent.signals()) m.put(s, source.read(s));
            // Xe báo ngay khi cửa đổi; vòng đọc này chỉ là dự phòng.
            if (!doorListening && doorTries++ % 20 == 0) {
                doorListening = doors.listen(Signals.DOOR_FL.id, new CarSource.Listener() {
                    @Override public void changed(Object value) {
                        worker.removeCallbacks(doorNow);
                        worker.postAtFrontOfQueue(doorNow);
                    }
                }) == null;
                if (doorListening) note("Đã nghe cửa mở, đóng");
            }
        }
        if (trip.fresh()) for (Signals s : new Signals[]{Signals.ODO, Signals.SOC}) m.put(s, source.read(s));
        Snapshot s = new Snapshot(m);
        trip.look(s, System.currentTimeMillis());
        if (memory.chargeAlert()) watchCharge();
        if (memory.ventCycle() && SystemClock.elapsedRealtime() - ventAt > memory.ventMinutes() * 60000L) {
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
        // Auto Hold: lúc đỗ xe báo tạm khóa (status 1); ghi lại theo số và lúc lăn bánh để biết khi nào xe cho đổi.
        String when = s.gear() + (s.kmh() != null && s.kmh() > 0 ? " đang chạy" : " đứng yên");
        if (!when.equals(holdWhen)) {
            holdWhen = when;
            note("Auto Hold ở số " + when + ": " + source.read(Signals.AUTO_HOLD).raw);
        }
        if (memory.bright() || memory.ambientAuto()) brightness();
        // Một lần đọc hụt giữa lúc lùi không phải là đã rời số R.
        final boolean reverse = Snapshot.NONE.equals(s.gear()) ? reversing : "R".equals(s.gear());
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
        if (reverse != reversing) ui.post(new Runnable() {
            @Override public void run() { bar.reversing(reverse); }
        });
        reversing = reverse;
        screen.run();
        if (reverse) {
            // Khi lùi, màn hình là của camera lùi: không trả lại app cũ đè lên.
            // Gỡ cả ô camera mở từ màn hình xem thử, không chỉ ô của dịch vụ.
            sideOpen = false;
            ui.post(new Runnable() {
                @Override public void run() {
                    side.hide();
                    Orb.hideAll();
                    quickBubble.hide();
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
        if (memory.aebOff() || memory.avasOff()) keepOff(s, now);
        if (!memory.turn()) sideOff();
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
        if (memory.doorVent()) doorVent.run(s, commands, doorLog, now);
    }

    private CarSource doors;
    private boolean doorListening;
    private int doorTries;
    private final DoorVent.Logger doorLog = new DoorVent.Logger() {
        @Override public void note(String x) { BackgroundService.this.note(x); }
    };
    /** Cửa vừa đổi: chỉ đọc đúng những gì cần để hé hoặc kéo kính ngay. */
    private final Runnable doorNow = new Runnable() {
        @Override public void run() {
            if (!memory.doorVent()) return;
            Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
            for (Signals s : new Signals[]{Signals.GEAR, Signals.SPEED_PANEL}) m.put(s, source.read(s));
            if (Snapshot.NONE.equals(new Snapshot(m).gear())) m.put(Signals.GEAR_ALT, source.read(Signals.GEAR_ALT));
            for (Signals s : DoorVent.signals()) m.put(s, source.read(s));
            doorVent.run(new Snapshot(m), commands, doorLog, SystemClock.elapsedRealtime());
        }
    };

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
                                if (!picture) network.post(new Runnable() {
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

    /** -1 bài trước, 1 bài sau, 0 phát hoặc dừng. */
    private void skip(int which) {
        Player now = Player.now(this);
        if (which < 0) now.previous();
        else if (which > 0) now.next();
        else now.toggle();
        worker.postDelayed(barData, 600);
    }

    /** Phím trên thanh trên và thanh dưới. Gọi trên luồng giao diện. */
    private void quick(final QuickBar.Item tapped, final int delta) {
        final QuickBar.Item i = tapped == QuickBar.Item.OPEN ? bar.target() : tapped;
        switch (i) {
            case CAMERA: camera(this); return;
            case OPEN:
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            case HOME: startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return;
            case APPS:
                try {
                    startActivity(new Intent("android.intent.action.ALL_APPS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (android.content.ActivityNotFoundException e) {
                    quickBubble.show("Xe không có màn hình danh sách ứng dụng", 2500);
                }
                return;
            case BLUETOOTH: details(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS); return;
            case WIFI: details(android.provider.Settings.ACTION_WIFI_SETTINGS); return;
            case HOTSPOT: details("com.flyme.auto.intent.action.ACTION_HOTSPOT_SETTINGS"); return;
            case LOCK: ChildLock.lock(this); return;
            case DARK: ChildLock.dark(this); return;
            case TALK: wheel.listen(); return;
            case PREV: skip(-1); return;
            case PLAY: skip(0); return;
            case NEXT: skip(1); return;
            case CARPLAY:
                if (openingPhone) return;
                openingPhone = true;
                quickBubble.show("Đang mở CarPlay", 2500);
                // Có thể phải khởi động lại CarPlay, hơn một phút: không giữ luồng nào khác.
                new Thread("mo-carplay") {
                    @Override public void run() {
                        String told;
                        try {
                            told = keepCalling(getApplicationContext(), WirelessCarPlay.open(getApplicationContext()));
                        } catch (RuntimeException e) {
                            told = "Lỗi: " + e;
                        }
                        openingPhone = false;
                        BackgroundService.this.note("Mở CarPlay: " + told);
                        final String said = told;
                        if (!WirelessCarPlay.READY.equals(said)) ui.post(new Runnable() {
                            @Override public void run() { quickBubble.show(said, 5000); }
                        });
                    }
                }.start();
                return;
            default: break;
        }
        // Mở app và phím quay lại có thể chờ lâu nên không chạy trên luồng theo dõi số R.
        (i == QuickBar.Item.PAIR || i == QuickBar.Item.BACK || i == QuickBar.Item.GLASS_UP ? taps : worker).post(new Runnable() {
            @Override public void run() {
                final String answer = quickWork(i, delta);
                note("Thanh nhanh " + i.label + ": " + answer);
                worker.post(barData);
                if (answer.length() > 0) ui.post(new Runnable() {
                    @Override public void run() { if (!Commands.DONE.equals(answer)) quickBubble.show(answer, 2500); }
                });
            }
        });
    }

    /** Gửi rồi nhớ lựa chọn cho lần bật xe sau. */
    private String press(Commands.Kind k, int v) {
        String answer = commands.send(k, v);
        if (Commands.DONE.equals(answer)) memory.chosen(k, v);
        return Talk.reply(k, v, answer);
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
        if (i == QuickBar.Item.GLASS_UP) return Talk.reply(Commands.Kind.WINDOWS, 0, new Commands(tapSource, 120).send(Commands.Kind.WINDOWS, 0));
        if (i == QuickBar.Item.LIGHT) {
            bright(this, delta * 10, true);
            return "";
        }
        if (i == QuickBar.Item.DRIVE || i == QuickBar.Item.REGEN) {
            boolean drive = i == QuickBar.Item.DRIVE;
            Snapshot s = new Snapshot(java.util.Collections.singletonMap(drive ? Signals.DRIVE_MODE : Signals.REGEN, source.read(drive ? Signals.DRIVE_MODE : Signals.REGEN)));
            int at = drive ? Commands.indexOf(Commands.DRIVE_NAMES, s.driveMode()) : Commands.indexOf(Commands.REGEN_NAMES, s.regen());
            return press(drive ? Commands.Kind.DRIVE : Commands.Kind.REGEN, at % 3 + 1);
        }
        Commands.Kind own = QuickBar.toggle(i);
        if (own != null) {
            Boolean now = commands.on(own);
            return now == null && own != Commands.Kind.AUTO_HOLD ? "Chưa đọc được trạng thái, không gửi lệnh" : press(own, Boolean.TRUE.equals(now) ? 0 : 1);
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
        if (reversing) return;
        try {
            c.startActivity(new Intent().setClassName(CAMERA, CAMERA + ".MainAvmActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            android.util.Log.w("HueEx2", "Xe không có camera 360", e);
        }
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

    /** Nhật ký các lần khởi động, giữ qua các lần dịch vụ chạy lại (chay-nen.txt thì ghi đè). */
    static void bootLog(Context c, String s) {
        File dir = c.getExternalFilesDir(null);
        if (dir == null) return;
        File f = new File(dir, "khoi-dong.txt");
        try {
            FileOutputStream o = new FileOutputStream(f, f.length() < 50000);
            try {
                o.write((now() + " " + s + "\n").getBytes("UTF-8"));
            } finally {
                o.close();
            }
        } catch (java.io.IOException e) {
            Log.w("HueEx2", "Không lưu được nhật ký khởi động", e);
        }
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
        unregisterReceiver(net);
        getContentResolver().unregisterContentObserver(power);
        getPackageManager().getPackageInstaller().unregisterSessionCallback(installs);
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
        taps.post(new Runnable() {
            @Override public void run() { tapSource.close(); }
        });
        tapThread.quitSafely();
        netThread.quitSafely();
        worker.post(new Runnable() {
            @Override public void run() {
                source.close();
                doors.close();
                engine.stop();
                carEq.stop(!sounds.on() || Workshop.on(BackgroundService.this));
                carSound.close();
            }
        });
        thread.quitSafely();
        if (again) start(getApplicationContext());
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
