package com.thuattn.ex2;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.EnumMap;
import java.util.Map;

/**
 * Các nút trên vô lăng. Nút mic: bấm 1 lần, 2 lần, giữ. Bốn nút âm lượng và chuyển bài: chỉ thêm việc khi giữ,
 * vì chức năng gốc vẫn do xe làm và app không chặn được. Khi CarPlay hoặc Android Auto đang dùng thì nhường nút cho điện thoại.
 * Nút tới qua tín hiệu xe 0x41020500 (1 = nhấn, 4 = giữ, 2 = thả); nếu xe không gửi thì dùng broadcast ECARX
 * (tên theo EX2ToolsIV, MIT). Trạng thái chỉ đổi trên luồng giao diện, việc với xe chạy ở worker.
 */
final class WheelMic {
    interface Logger { void note(String s); void write(String file, String text); void camera(); String quick(QuickBar.Item i); }

    static volatile String status = "Đang tắt";
    private static final int KEY = 0x41020500;
    private static final String ECARX = "ecarx.intent.action.ECARX_KEY_RVOICEASSIST_EVENT";
    private static final String ECARX_TYPE = "ecarx.extra.ECARX_KEY_ACTION_TYPE";
    private static final long CHECK_MS = 5000;
    private static final Object HOLD = new Object();

    private final Context context;
    private final Handler worker;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Commands commands;
    private final CarSource source;
    private final CarSource keys;
    private final CarSource four;
    private final CarSound sound;
    private final Map<WheelStore.Key, HoldKey> holds = new EnumMap<WheelStore.Key, HoldKey>(WheelStore.Key.class);
    private final Logger logger;
    private final WheelStore store;
    private final Memory memory;
    private final SoundStore sounds;
    private final WheelTap tap = new WheelTap();
    private final Voice voice;
    private final Bubble bubble;
    private final Orb orb;
    private final SignalLog seen = new SignalLog(150);
    private boolean running;
    private boolean fromCar;
    // Chỉ dùng trên worker.
    private boolean listening;
    private boolean fourListening;
    private String fourError = "";
    /** Mức nhạc lúc bắt đầu nhấn, để trả lại sau khi giữ nút âm lượng. */
    private int[] volume;
    private int misses;
    private String lastError = "";
    private String lastPhone = "";

    WheelMic(Context context, Handler worker, CarSource source, Commands commands, Logger logger) {
        this.context = context;
        this.worker = worker;
        this.source = source;
        this.commands = commands;
        this.logger = logger;
        keys = new CarSource(context);
        four = new CarSource(context);
        sound = new CarSound(context);
        for (WheelStore.Key k : WheelStore.Key.values()) holds.put(k, new HoldKey());
        store = new WheelStore(context);
        memory = new Memory(context);
        sounds = new SoundStore(context);
        voice = new Voice(context);
        bubble = new Bubble(context);
        orb = new Orb(context);
    }

    private final CarSource.Listener onKey = new CarSource.Listener() {
        @Override public void changed(final Object value) {
            ui.post(new Runnable() {
                @Override public void run() { key(value); }
            });
        }
    };

    private final CarSource.Keys onFour = new CarSource.Keys() {
        @Override public void changed(final int id, final Object value) {
            ui.post(new Runnable() {
                @Override public void run() { four(WheelStore.Key.of(id), value); }
            });
        }
    };

    private final BroadcastReceiver ecarx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int type = i.getIntExtra(ECARX_TYPE, -1);
            seen("broadcast loại " + type);
            if (!fromCar && type == 0) act(WheelTap.Gesture.ONE);
        }
    };

    /** Lúc vừa bấm nút mic, 0 nếu đã xử lý. Chỉ dùng trên luồng giao diện. */
    private long micAt;
    /** Đã chặn nút mic gọi Siri; null khi chưa gửi lần nào từ lúc nối điện thoại. */
    private volatile Boolean siriOff;

    /** Dự phòng khi chưa chặn được: nút mic vừa làm Siri bật lên thì tắt Siri. */
    private final BroadcastReceiver siri = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!"siri_active".equals(i.getStringExtra("notification")) || store.micMode() != WheelStore.MIC_APP) return;
            if (micAt == 0 || SystemClock.uptimeMillis() - micAt > 1500) return;
            micAt = 0;
            side(new Runnable() {
                @Override public void run() {
                    String error = WirelessCarPlay.closeSiri(context);
                    seen("Siri bật theo nút mic: " + (error == null ? "đã tắt" : error));
                }
            });
        }
    };

    private void siriKey(final boolean off) {
        siriOff = off;
        side(new Runnable() {
            @Override public void run() {
                String error = WirelessCarPlay.siriKey(context, !off);
                seen((off ? "Chặn" : "Trả lại") + " nút mic gọi Siri: " + (error == null ? "xong" : error));
                // Lần kiểm tra sau thử lại.
                if (error != null) siriOff = null;
            }
        });
    }

    private final Runnable settle = new Runnable() {
        @Override public void run() { act(tap.settle(SystemClock.uptimeMillis())); }
    };

    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (!listening) {
                String error = keys.listen(KEY, onKey);
                listening = error == null;
                misses = 0;
                String now = listening ? "Đã nghe nút trên vô lăng" : "Chưa nghe được nút: " + error;
                if (!now.equals(lastError)) logger.note(now);
                lastError = now;
            } else {
                // Dịch vụ xe khởi động lại thì phải đăng ký lại.
                misses = keys.read(Signals.GEAR).ok || keys.read(Signals.SPEED_PANEL).ok ? 0 : misses + 1;
                if (misses >= 3) {
                    closeKeys();
                }
            }
            if (!fourListening) {
                for (HoldKey h : holds.values()) h.expectReplay();
                String error = four.listen(WheelStore.Key.ids(), onFour);
                fourListening = error == null;
                String now = fourListening ? "Đã nghe 4 nút âm lượng và chuyển bài" : "Chưa nghe được 4 nút: " + error;
                if (!now.equals(fourError)) logger.note(now);
                fourError = now;
            }
            Phone.State p = Phone.look(context);
            int mode = store.micMode();
            status = mode == WheelStore.MIC_PHONE ? "Nút mic dành cho Siri" : mode == WheelStore.MIC_APP && listening ? "Nút mic luôn gọi HUE-EX2"
                : p.connected ? "CarPlay hoặc Android Auto đang dùng: nút mic nhường cho điện thoại"
                : listening ? "Không có CarPlay: nút mic gọi HUE-EX2" : "Chưa nghe được nút trên vô lăng";
            boolean off = p.connected && mode == WheelStore.MIC_APP;
            if (!p.connected) siriOff = null;
            else if (siriOff == null || siriOff != off) siriKey(off);
            if (!p.detail.equals(lastPhone)) {
                lastPhone = p.detail;
                seen((p.connected ? "ĐANG NỐI " : "KHÔNG NỐI ") + p.detail);
            }
            worker.postDelayed(this, CHECK_MS);
        }
    };

    /** Gọi trên luồng giao diện. */
    void sync() {
        boolean want = store.on();
        if (want == running) return;
        running = want;
        if (!want) {
            stop();
            return;
        }
        IntentFilter f = new IntentFilter(ECARX);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        // Chỉ nhận từ app hệ thống, để app khác không tự bật micro.
        context.registerReceiver(ecarx, f, Manifest.permission.WRITE_SECURE_SETTINGS, null);
        context.registerReceiver(siri, new IntentFilter("com.njda.carplay.broadcast"), Manifest.permission.WRITE_SECURE_SETTINGS, null);
        worker.post(check);
    }

    /** Đầu xe vừa thức dậy: kết nối cũ có thể đã chết. Gọi trên worker. */
    void wake() {
        closeKeys();
        ui.post(new Runnable() {
            @Override public void run() { resetHolds(); }
        });
    }

    /** Gọi trên worker. */
    private void closeKeys() {
        keys.close();
        four.close();
        sound.close();
        listening = false;
        fourListening = false;
        volume = null;
    }

    private void resetHolds() {
        ui.removeCallbacksAndMessages(HOLD);
        for (HoldKey h : holds.values()) h.release();
    }

    private void stop() {
        context.unregisterReceiver(ecarx);
        context.unregisterReceiver(siri);
        if (Boolean.TRUE.equals(siriOff)) siriKey(false);
        ui.removeCallbacks(settle);
        tap.reset();
        resetHolds();
        fromCar = false;
        voice.close();
        bubble.hide();
        orb.hide();
        worker.removeCallbacks(check);
        worker.post(new Runnable() {
            @Override public void run() {
                worker.removeCallbacks(check);
                closeKeys();
                status = "Đang tắt";
            }
        });
    }

    void close() {
        if (running) stop();
        running = false;
    }

    private void key(Object value) {
        if (!running || !(value instanceof Integer)) return;
        int v = (Integer) value;
        seen("nút=" + v);
        long now = SystemClock.uptimeMillis();
        if (v == 1) {
            fromCar = true;
            micAt = now;
            tap.press(now);
        } else if (v == 4) {
            act(tap.held());
        } else if (v == 2) {
            act(tap.release(now));
            ui.removeCallbacks(settle);
            ui.postDelayed(settle, WheelTap.SETTLE_MS + 20);
        }
    }

    /** Giữ một trong 4 nút. Bấm nhanh thì không làm gì thêm. */
    private WheelStore.Key pressed;

    /** Bấm ngắn bài trước, bài sau: xe chỉ gửi cho trình phát của xe, SmartTube không nhận được. */
    private void skip(boolean next) {
        Player p = Player.now(context);
        if (!p.fromAdded(context)) return;
        if (next) p.next();
        else p.previous();
        seen(next ? "chuyển bài sau" : "về bài trước");
    }

    private void four(final WheelStore.Key k, Object value) {
        if (!running || k == null || !(value instanceof Integer)) return;
        int v = (Integer) value;
        seen(k + "=" + v);
        final HoldKey h = holds.get(k);
        // Lúc vừa đăng ký, xe gửi lại giá trị cũ của nút, có khi chậm vài giây; "nhấn" khi đó không phải là đang nhấn.
        if (h.replayed()) return;
        if (v == 1) {
            pressed = k;
            if (store.action(k) == WheelStore.NOTHING || !h.press(SystemClock.uptimeMillis())) return;
            if (k.volume()) worker.post(new Runnable() {
                @Override public void run() { volume = sound.volume(); }
            });
            ui.postAtTime(new Runnable() {
                @Override public void run() { held(k, h, false); }
            }, HOLD, SystemClock.uptimeMillis() + HoldKey.HOLD_MS + 20);
        } else if (v == 4) {
            held(k, h, true);
        } else {
            ui.removeCallbacksAndMessages(HOLD);
            // Giữ nút âm lượng có thể làm xe chỉnh âm lượng liên tục: trả về mức lúc bắt đầu nhấn.
            boolean fired = h.release();
            if (fired && k.volume()) worker.postDelayed(new Runnable() {
                @Override public void run() { restoreVolume(); }
            }, 300);
            if (!fired && pressed == k && (k == WheelStore.Key.NEXT || k == WheelStore.Key.PREVIOUS)) skip(k == WheelStore.Key.NEXT);
            pressed = null;
        }
    }

    private void held(WheelStore.Key k, HoldKey h, boolean carSays) {
        if (!running || !h.held(SystemClock.uptimeMillis(), carSays)) return;
        act(k.label, store.action(k), null);
    }

    /** Gọi trên worker. */
    private void restoreVolume() {
        int[] now = sound.volume();
        if (volume != null && now != null && now[0] != volume[0]) {
            seen("âm lượng " + now[0] + ", trả về " + volume[0] + (sound.volume(volume[0]) ? "" : " không được"));
        }
        volume = null;
    }

    private void seen(final String s) {
        worker.post(new Runnable() {
            @Override public void run() {
                seen.add(BackgroundService.now() + " " + s);
                logger.write("vo-lang.txt", seen.events());
            }
        });
    }

    private void act(WheelTap.Gesture g) {
        if (!running || g == WheelTap.Gesture.NONE) return;
        act(g.name(), store.action(g), g);
    }

    /** mic: kiểu bấm nút mic, null nếu là 4 nút kia. */
    private void act(String from, final int action, WheelTap.Gesture mic) {
        if (action == WheelStore.NOTHING) return;
        int mode = store.micMode();
        if (WheelStore.yields(mode, mic, action, Phone.look(context).connected)) {
            seen(from + ": nhường cho điện thoại (" + WheelStore.MIC_MODES[mode] + ")");
            return;
        }
        seen(from + ": " + WheelStore.ACTIONS[action]);
        if (!WheelStore.covers(action)) {
            work(action);
            return;
        }
        worker.post(new Runnable() {
            @Override public void run() {
                // Đang lùi thì màn hình là của camera lùi.
                Map<Signals, Reading> m = new EnumMap<Signals, Reading>(Signals.class);
                for (Signals s : new Signals[]{Signals.GEAR, Signals.GEAR_ALT}) m.put(s, source.read(s));
                if ("R".equals(new Snapshot(m).gear())) {
                    seen("đang lùi, bỏ qua");
                    return;
                }
                ui.post(new Runnable() {
                    @Override public void run() { if (running) work(action); }
                });
            }
        });
    }

    private void work(int action) {
        switch (action) {
            case WheelStore.LISTEN: listen(); return;
            case WheelStore.OPEN: open(null); return;
            case WheelStore.CAMERA: logger.camera(); return;
            case WheelStore.PAIR: pair(); return;
            case WheelStore.CLIMATE: quick(QuickBar.Item.CLIMATE); return;
            case WheelStore.RECIRC: quick(QuickBar.Item.RECIRC); return;
            case WheelStore.DEFROST: defrost(); return;
            case WheelStore.PLAY: play(); return;
            case WheelStore.EQ: eq(); return;
            case WheelStore.HOME:
                context.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            case WheelStore.LOCK: ChildLock.lock(context); return;
            case WheelStore.DARK: ChildLock.dark(context); return;
            case WheelStore.KEEP: say(Recorder.get(context).keep()); return;
            default: return;
        }
    }

    private void open(String heard) {
        Intent i = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (heard != null) i.putExtra(MainActivity.HEARD, heard);
        context.startActivity(i);
    }

    private void pair() {
        String why = SplitWindows.blocked(context, memory);
        if (why != null) {
            say(why);
            return;
        }
        // Mở hai app mất hơn 2 giây: không chạy trên luồng theo dõi số R.
        side(new Runnable() {
            @Override public void run() { logger.note("Hai app (vô lăng): " + SplitWindows.open(context, memory.left(), memory.right(), memory.split())); }
        });
    }

    private void quick(final QuickBar.Item i) {
        worker.post(new Runnable() {
            @Override public void run() {
                String answer = logger.quick(i);
                logger.note("Vô lăng " + i.label + ": " + answer);
                say(answer);
            }
        });
    }

    private void defrost() {
        worker.post(new Runnable() {
            @Override public void run() {
                Boolean on = new Snapshot(java.util.Collections.singletonMap(Signals.DEFROST_FRONT, source.read(Signals.DEFROST_FRONT))).flag(Signals.DEFROST_FRONT);
                if (on == null) say("Chưa đọc được sấy kính");
                else command(Commands.Kind.FRONT_DEFROST, on ? 0 : 1);
            }
        });
    }

    private void play() {
        Player p = Player.now(context);
        if (!p.usable()) {
            say("Chưa có nhạc");
            return;
        }
        p.toggle();
        bubble.show(p.playing ? "Đã dừng nhạc" : "Đang phát nhạc", 2000);
    }

    private void eq() {
        boolean on = !sounds.on();
        sounds.on(on);
        MainActivity.soundChanged = true;
        BackgroundService.sync(context, memory);
        say(on ? "Đã bật EQ" : "Đã tắt EQ");
    }

    /** Bấm lần nữa khi đang nghe thì hủy. */
    void listen() {
        if (voice.listening()) {
            voice.stop();
            orb.hide();
            return;
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            bubble.show("Mở HUE-EX2, bấm Nói và cho phép dùng micro trước", 5000);
            return;
        }
        orb.show(Orb.LISTEN, "Đang nghe...", 0);
        voice.listen(new Voice.Listener() {
            @Override public void partial(String s) { orb.show(Orb.LISTEN, s, 0); }
            @Override public void level(float rms) { orb.level(rms); }
            @Override public void failed(String why) { orb.show(Orb.FAIL, why, 3000); }
            @Override public void heard(String said) {
                final String s = VoiceGuess.answer(said);
                orb.show(Orb.THINK, s, 60000);
                worker.post(new Runnable() {
                    @Override public void run() { obey(s); }
                });
            }
        });
    }

    private void obey(final String heard) {
        logger.note("NÓI (vô lăng): " + heard + " [" + voice.timing() + "]");
        final VoiceIntent intent = VoiceIntent.parse(heard);
        if (intent.type == VoiceIntent.Type.SONG) {
            Songs.play(context, Songs.wanted(heard), new AskGoogle.Said() {
                @Override public void answer(String a) { say(a); }
            });
            return;
        }
        if (Apps.pair(context, heard, intent, new AskGoogle.Said() {
            @Override public void answer(String a) {
                logger.note("Hai app (giọng nói): " + a);
                say(a);
            }
        })) return;
        if (intent.type == VoiceIntent.Type.UNKNOWN || intent.type == VoiceIntent.Type.MUSIC) {
            String app = Apps.open(context, heard, true);
            if (app != null) {
                say(app);
                return;
            }
        }
        if (intent.type == VoiceIntent.Type.UNKNOWN || intent.type == VoiceIntent.Type.CAMERA || intent.type == VoiceIntent.Type.COMMAND) {
            // Tên cài đặt, trang hay nút của app: màn hình chính làm, vì chỉ nó giữ các công tắc.
            ui.post(new Runnable() {
                @Override public void run() { setting(heard, intent); }
            });
            return;
        }
        talk(heard, intent);
    }

    /** Gọi trên worker. */
    private void talk(final String heard, final VoiceIntent intent) {
        // Lệnh trực tiếp không cần đọc hết tín hiệu xe trước.
        boolean direct = intent.type == VoiceIntent.Type.COMMAND && !Talk.needsConfirm(intent);
        final Snapshot car = new Snapshot(direct ? new EnumMap<Signals, Reading>(Signals.class) : source.readAll());
        Talk.obey(heard, intent, car, new Talk.Host() {
            @Override public void send(Commands.Kind k, int v) { command(k, v); }
            @Override public void confirm(VoiceIntent v) {
                if (!car.parked()) {
                    say(Talk.NOT_PARKED);
                    return;
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        orb.hide();
                        open(heard);
                    }
                });
            }
            @Override public String eq(boolean on) {
                sounds.on(on);
                sync();
                return on ? "Đã bật EQ" : "Đã tắt EQ";
            }
            @Override public String preset(int i) {
                sounds.current(Sound.preset(i));
                sync();
                return "Đã chọn " + Sound.PRESETS[i];
            }
            private void sync() {
                MainActivity.soundChanged = true;
                BackgroundService.sync(context, memory);
            }
            @Override public Player player() { return Player.now(context); }
            @Override public String bright(int percent, boolean step) { return BackgroundService.bright(context, percent, step); }
            @Override public void camera() { BackgroundService.camera(context); }
            @Override public String volume(int delta) {
                CarSound c = new CarSound(context);
                try {
                    return c.step(delta);
                } finally {
                    c.close();
                }
            }
            @Override public void answer(String s) { say(s); }
            @Override public void wonder(final String phrase) {
                logger.note("HỎI LẠI: " + phrase);
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!running || voice.listening()) return;
                        String q = VoiceGuess.ask(phrase);
                        orb.ask(q, new Runnable() {
                            @Override public void run() {
                                worker.post(new Runnable() {
                                    @Override public void run() { obey(VoiceGuess.answer("đúng")); }
                                });
                            }
                        });
                        voice.say(q);
                    }
                });
            }
            @Override public void ask(String s) {
                AskGoogle.ask(context, s, new AskGoogle.Said() {
                    @Override public void answer(String a) { say(a); }
                });
            }
        });
    }

    /** Trên luồng giao diện. Không khớp cài đặt nào thì quay lại đường lệnh xe như cũ. */
    private void setting(final String heard, final VoiceIntent intent) {
        MainActivity a = MainActivity.live;
        boolean mine = intent.type == VoiceIntent.Type.UNKNOWN;
        if (a != null && (mine || a.strongSetting(heard))) {
            String r = a.voiceSetting(heard);
            if (r != null) {
                if (r.length() > 0) say(r);
                else orb.hide();
                return;
            }
        }
        // Câu hỏi thường thì trả lời luôn, không cần mở app.
        if (mine && a == null && !BackgroundService.reversing && VoiceMatch.verb(heard) != VoiceMatch.NONE) {
            // Màn hình chính chưa chạy: mở nó rồi để nó làm theo câu nói.
            MainActivity.pendingSay = heard;
            MainActivity.pendingSayAt = android.os.SystemClock.elapsedRealtime();
            orb.hide();
            context.startActivity(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        worker.post(new Runnable() {
            @Override public void run() { talk(heard, intent); }
        });
    }

    private static void side(Runnable r) { new Thread(r, "vo-lang").start(); }

    /** Gọi trên worker. */
    private void command(final Commands.Kind k, final int v) {
        if (!k.slow()) {
            command(commands, k, v);
            return;
        }
        // Kính chờ tới 12 giây mới xong: chạy trên luồng riêng, không thì vào số R lúc đó các lớp nổi vẫn che camera lùi.
        side(new Runnable() {
            @Override public void run() {
                CarSource own = new CarSource(context);
                try {
                    command(new Commands(own, 120), k, v);
                } finally {
                    own.close();
                }
            }
        });
    }

    private void command(Commands to, Commands.Kind k, int v) {
        String answer = to.send(k, v);
        if (answer.equals(Commands.DONE)) memory.chosen(k, v);
        logger.note("LỆNH (vô lăng) " + k + "=" + v + ": " + answer);
        say(Talk.reply(k, v, answer));
    }

    private void say(final String s) {
        ui.post(new Runnable() {
            @Override public void run() {
                // Câu trả lời cũ tới lúc đang nghe câu mới: nói ra là micro nghe nhầm.
                if (!running || voice.listening()) return;
                orb.show(s.startsWith("Chưa") || s.startsWith("Không") || s.startsWith("Lỗi") ? Orb.FAIL : Orb.DONE, s, Orb.time(s));
                voice.say(s);
            }
        });
    }
}
