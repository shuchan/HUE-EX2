package com.thuattn.ex2;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

/** Trang Âm thanh trong MainActivity. */
final class SoundPage {

    private interface Change {
        void to(int v);
    }

    private final Handler ui = new Handler();
    private SoundStore store;
    private Memory memory;
    private CarSound car;
    private Sound sound;
    private EqView curve;
    private Button power, bassPoint, compress, meterButton, route;
    private final Button[] presets = new Button[Sound.PRESETS.length];
    private final Button[] slots = new Button[SoundStore.SLOTS];
    private TextView status;
    private SeekBar bass, treble, gain;
    private TextView bassText, trebleText, gainText;
    private ProgressBar meter;
    private Visualizer visualizer;
    private int visualized = -1;
    private SoundTest test;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            String now = store.on() ? SoundEngine.status + " · cách " + Route.NAMES[store.route()] : "Đang tắt";
            if (!now.contentEquals(status.getText())) status.setText(now);
            updateMeter();
            ui.postDelayed(this, 100);
        }
    };

    private final Runnable push = new Runnable() {
        @Override public void run() {
            pending = false;
            store.current(sound);
            BackgroundService.sync(host, memory);
            SoundBackup.save(host, store);
        }
    };

    private final Activity host;
    final View view;
    private final Runnable more;

    /** more: mở các mục âm thanh khác. */
    SoundPage(Activity host, Runnable more) {
        this.host = host;
        this.more = more;
        store = new SoundStore(host);
        memory = new Memory(host);
        car = new CarSound(host.getApplicationContext());
        sound = store.current();
        view = build();
        refresh();
    }

    /** Chỉ đo cột sóng và cập nhật trạng thái khi trang đang hiện. */
    void visible(boolean on) {
        ui.removeCallbacks(tick);
        if (on) {
            ui.post(tick);
        } else {
            releaseMeter();
            if (test != null) test.cancel();
        }
    }

    /** Đọc lại sau khi khôi phục bản sao. */
    void reload() {
        sound = store.current();
        refresh();
    }

    /** Lệnh giọng nói. */
    String power(boolean on) {
        store.current(sound);
        store.on(on);
        BackgroundService.sync(host, memory);
        refresh();
        return on ? "Đã bật EQ" : "Đã tắt EQ";
    }

    String preset(int i) {
        load(Sound.preset(i));
        return "Đã chọn " + Sound.PRESETS[i];
    }

    private boolean pending;

    void destroy() {
        // Lưu thay đổi vừa kéo trước khi trang bị dựng lại.
        ui.removeCallbacks(push);
        if (pending) push.run();
        visible(false);
        car.close();
    }

    /** Khi đang kéo thì gộp các thay đổi lại để không gửi dồn dập. */
    private void changed(boolean finished) {
        ui.removeCallbacks(push);
        pending = true;
        ui.postDelayed(push, finished ? 0 : 150);
        refresh();
    }

    private View build() {
        LinearLayout root = column();
        root.setBackgroundColor(Ui.BG);

        LinearLayout top = row();
        LinearLayout names = column();
        status = text("", 22, Ui.MUTED, false);
        status.setSingleLine();
        names.addView(status);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = dp(16);
        top.addView(names, np);
        add(top, "Mục khác", 170, new View.OnClickListener() {
            @Override public void onClick(View v) { more.run(); }
        });
        route = add(top, "", 200, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startTest();
            }
        });
        meterButton = add(top, "Cột sóng", 200, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleMeter(); }
        });
        compress = add(top, "", 220, new View.OnClickListener() {
            @Override public void onClick(View v) {
                sound.compress = (sound.compress + 1) % 3;
                changed(true);
            }
        });
        bassPoint = add(top, "", 230, new View.OnClickListener() {
            @Override public void onClick(View v) {
                sound.bassPoint = (sound.bassPoint + 1) % Sound.BASS_HZ.length;
                changed(true);
            }
        });
        power = add(top, "", 180, new View.OnClickListener() {
            @Override public void onClick(View v) { togglePower(); }
        });
        root.addView(top);

        LinearLayout list = row();
        for (int i = 0; i < presets.length; i++) {
            final int n = i;
            presets[i] = add(list, Sound.PRESETS[i], 0, new View.OnClickListener() {
                @Override public void onClick(View v) { load(Sound.preset(n)); }
            });
        }
        for (int i = 0; i < slots.length; i++) {
            final int n = i;
            slots[i] = add(list, "Của tôi " + (i + 1), 0, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (store.slot(n) == null) store.slot(n, sound);
                    else load(store.slot(n));
                    refresh();
                }
            });
        }
        add(list, "Lưu", 0, new View.OnClickListener() {
            @Override public void onClick(View v) { chooseSlot(); }
        });
        root.addView(list);

        LinearLayout middle = panel();
        middle.setOrientation(LinearLayout.HORIZONTAL);
        curve = new EqView(host, new EqView.Listener() {
            @Override public void changed(boolean finished) { SoundPage.this.changed(finished); }
        });
        middle.addView(curve, new LinearLayout.LayoutParams(0, -1, 1));
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));
        meter = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(60);
        meter.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        root.addView(meter, new LinearLayout.LayoutParams(-1, dp(20)));

        LinearLayout sliders = panel();
        sliders.setOrientation(LinearLayout.HORIZONTAL);
        bassText = text("", 22, Ui.TEXT, true);
        bass = slider(sliders, bassText, Sound.LIMIT, new Change() {
            @Override public void to(int v) { sound.bass = v; changed(false); }
        });
        trebleText = text("", 22, Ui.TEXT, true);
        treble = slider(sliders, trebleText, Sound.LIMIT, new Change() {
            @Override public void to(int v) { sound.treble = v; changed(false); }
        });
        gainText = text("", 22, Ui.TEXT, true);
        gain = slider(sliders, gainText, Sound.LIMIT, new Change() {
            @Override public void to(int v) { sound.gain = v; changed(false); }
        });
        balance(sliders, false, "Trái", "Phải");
        balance(sliders, true, "Sau", "Trước");
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(130));
        sp.topMargin = dp(8);
        root.addView(sliders, sp);
        return root;
    }

    /** Cân bằng dùng chức năng gốc của xe nên tác dụng cả khi EQ tắt. */
    private void balance(LinearLayout parent, final boolean fader, final String low, final String high) {
        final TextView t = text("", 22, Ui.TEXT, true);
        Integer now = car.get(fader);
        final SeekBar b = slider(parent, t, 9, new Change() {
            @Override public void to(int v) {
                boolean ok = car.set(fader, v);
                t.setText(ok ? place(v, low, high) : "Xe không nhận lệnh");
            }
        });
        b.setEnabled(now != null);
        if (now != null) b.setProgress(now + 9);
        t.setText(now == null ? low + "/" + high + " --" : place(now, low, high));
    }

    private static String place(int v, String low, String high) {
        return v == 0 ? low + "/" + high + ": giữa" : (v < 0 ? low : high) + " " + Math.abs(v);
    }

    private SeekBar slider(LinearLayout parent, TextView title, final int limit, final Change change) {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(title);
        SeekBar b = new SeekBar(host);
        b.setMax(limit * 2);
        b.setProgress(limit);
        b.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        b.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.TEXT));
        // Kéo thanh trượt thì không lật trang.
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) change.to(p - limit); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        c.addView(b, new LinearLayout.LayoutParams(-1, dp(64)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(dp(12), 0, dp(12), 0);
        parent.addView(c, p);
        return b;
    }

    private void load(Sound s) {
        sound = s;
        changed(true);
    }

    private void refresh() {
        boolean on = store.on();
        curve.show(sound, on);
        bass.setProgress(sound.bass + Sound.LIMIT);
        treble.setProgress(sound.treble + Sound.LIMIT);
        gain.setProgress(sound.gain + Sound.LIMIT);
        bassText.setText("Trầm " + Sound.db(sound.bass));
        trebleText.setText("Bổng " + Sound.db(sound.treble));
        gainText.setText("Độ lợi " + Sound.db(sound.gain));
        paint(power, on);
        power.setText(on ? "EQ: bật" : "EQ: tắt");
        paint(route, false);
        route.setText("Dò cách chỉnh");
        compress.setEnabled(!store.useCar());
        compress.setAlpha(store.useCar() ? 0.5f : 1f);
        paint(compress, sound.compress > 0);
        compress.setText("Nén: " + new String[]{"tắt", "nhẹ", "mạnh"}[sound.compress]);
        paint(bassPoint, false);
        bassPoint.setText("Trầm từ " + Sound.BASS_HZ[sound.bassPoint] + " Hz");
        paint(meterButton, store.meter());
        meter.setVisibility(store.meter() ? View.VISIBLE : View.GONE);
        String code = sound.encode();
        for (int i = 0; i < presets.length; i++) paint(presets[i], code.equals(Sound.preset(i).encode()));
        for (int i = 0; i < slots.length; i++) {
            Sound s = store.slot(i);
            paint(slots[i], s != null && code.equals(s.encode()));
            slots[i].setText(s == null ? "Trống " + (i + 1) : "Của tôi " + (i + 1));
        }
    }

    private void togglePower() {
        if (store.on()) {
            store.on(false);
            BackgroundService.sync(host, memory);
            refresh();
            return;
        }
        dialog("Bật EQ của HUE-EX2?", "Mức EQ gốc của xe được nhớ và trả lại khi bạn tắt. "
            + "Giảm âm lượng khi thử lần đầu. Khi bật, EQ tự chạy lại mỗi lần xe khởi động.", new String[]{"Bật EQ"}, new Change() {
                @Override public void to(int v) {
                    store.current(sound);
                    store.on(true);
                    BackgroundService.sync(host, memory);
                    refresh();
                }
            });
    }

    private void startTest() {
        dialog("Dò cách chỉnh âm thanh", "Phát nhạc với âm lượng vừa đủ nghe rõ. App thử 7 cách trong khoảng 45 giây; "
            + "mỗi lần tiếng sẽ nhỏ hẳn 4 giây nếu cách đó có tác dụng. Nhớ tên cách làm tiếng nhỏ đi.",
            new String[]{"Bắt đầu"}, new Change() {
                @Override public void to(int v) { runTest(); }
            });
    }

    private void runTest() {
        BackgroundService.testing = true;
        final boolean was = store.on();
        store.on(false);
        BackgroundService.sync(host, memory);
        test = new SoundTest(host.getApplicationContext());
        final SoundTest t = test;
        final Dialog d = new Dialog(host);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCancelable(false);
        LinearLayout c = panel();
        c.setPadding(dp(48), dp(40), dp(48), dp(40));
        final TextView big = text("Chuẩn bị", 72, Ui.TEXT, true);
        big.setGravity(Gravity.CENTER);
        final TextView small = text("", 30, Ui.MUTED, false);
        small.setGravity(Gravity.CENTER);
        c.addView(big);
        c.addView(small);
        d.setContentView(c, new ViewGroup.LayoutParams(dp(960), -2));
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(960), -2);
        new Thread(new Runnable() {
            @Override public void run() {
                t.run(new SoundTest.Progress() {
                    @Override public void step(final int r, final boolean low) {
                        ui.post(new Runnable() {
                            @Override public void run() {
                                if (r >= 0) {
                                    big.setText(Route.NAMES[r]);
                                    big.setTextColor(low ? Ui.ACCENT : Ui.MUTED);
                                    small.setText(low ? "Đang làm nhỏ tiếng. Có nhỏ đi không?" : "Trả lại như cũ");
                                    return;
                                }
                                BackgroundService.testing = false;
                                if (host.isDestroyed()) return;
                                d.dismiss();
                                askResult(t, was);
                            }
                        });
                    }
                });
            }
        }).start();
    }

    private void askResult(final SoundTest t, final boolean was) {
        final String[] names = java.util.Arrays.copyOf(Route.NAMES, Route.NAMES.length + 1);
        names[Route.NAMES.length] = "Không";
        dialog("Cách nào làm tiếng nhỏ hẳn?", "Nếu nhiều cách có tác dụng, chọn cách đầu tiên.", names, new Change() {
            @Override public void to(int v) {
                t.chosen(names[v]);
                if (v < Route.NAMES.length) store.route(v);
                store.on(v < Route.NAMES.length || was);
                BackgroundService.sync(host, memory);
                refresh();
            }
        });
    }

    private void chooseSlot() {
        String[] names = new String[SoundStore.SLOTS];
        for (int i = 0; i < names.length; i++) names[i] = (store.slot(i) == null ? "Trống " : "Ghi đè ") + (i + 1);
        dialog("Lưu cấu hình", "Chọn chỗ để lưu mức đang chỉnh.", names, new Change() {
            @Override public void to(int v) {
                store.slot(v, sound);
                SoundBackup.save(host, store);
                refresh();
            }
        });
    }

    private void toggleMeter() {
        if (store.meter()) {
            store.meter(false);
            releaseMeter();
            refresh();
        } else if (host.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            store.meter(true);
            refresh();
        } else {
            dialog("Cần quyền ghi âm", "Android đòi quyền này để đo mức nhạc đang phát. HUE-EX2 không dùng micro, "
                + "không ghi hay gửi âm thanh.", new String[]{"Tiếp tục"}, new Change() {
                    @Override public void to(int v) { host.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); }
                });
        }
    }

    void permission(int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) store.meter(true);
        refresh();
    }

    private void updateMeter() {
        int want = store.meter() ? SoundEngine.session : -1;
        try {
            if (want != visualized) {
                releaseMeter();
                visualized = want;
                if (want >= 0) {
                    visualizer = new Visualizer(want);
                    visualizer.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
                    visualizer.setEnabled(true);
                }
            }
            if (visualizer == null) {
                meter.setProgress(0);
                return;
            }
            Visualizer.MeasurementPeakRms m = new Visualizer.MeasurementPeakRms();
            visualizer.getMeasurementPeakRms(m);
            meter.setProgress(Math.max(0, 60 + m.mPeak / 100));
        } catch (RuntimeException e) {
            if (visualizer != null) visualizer.release();
            visualizer = null;
        }
    }

    private void releaseMeter() {
        if (visualizer != null) visualizer.release();
        visualizer = null;
        visualized = -1;
    }

    private void dialog(String title, String message, String[] choices, final Change done) {
        final Dialog d = new Dialog(host);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = panel();
        c.setPadding(dp(40), dp(32), dp(40), dp(32));
        c.addView(text(title, 34, Ui.TEXT, true));
        TextView m = text(message, 26, Ui.TEXT, false);
        m.setPadding(0, dp(16), 0, dp(24));
        c.addView(m);
        LinearLayout line = row();
        LinearLayout more = choices.length > 4 ? row() : line;
        paint(add(line, "Hủy", 0, new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        }), false);
        for (int i = 0; i < choices.length; i++) {
            final int n = i;
            paint(add(i < 4 ? line : more, choices[i], 0, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    done.to(n);
                }
            }), true);
        }
        c.addView(line, new LinearLayout.LayoutParams(-1, -2));
        if (more != line) c.addView(more, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(c, new ViewGroup.LayoutParams(dp(960), -2));
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(960), -2);
    }

    private int dp(int v) { return Math.round(v * host.getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(host);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(host);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout panel() {
        LinearLayout l = column();
        l.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.CARD);
        g.setCornerRadius(dp(16));
        l.setBackground(g);
        return l;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(host);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** width 0 = chia đều trong hàng. */
    private Button add(LinearLayout line, String s, int width, View.OnClickListener go) {
        Button b = new Button(host);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(Ui.TEXT);
        b.setPadding(dp(4), 0, dp(4), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.BUTTON);
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        b.setOnClickListener(go);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(width), dp(76), width == 0 ? 1 : 0);
        p.setMargins(dp(5), dp(6), dp(5), dp(6));
        line.addView(b, p);
        return b;
    }

    private void paint(Button b, boolean on) {
        b.setTextColor(on ? Ui.BG : Ui.TEXT);
        ((GradientDrawable) b.getBackground()).setColor(on ? Ui.ACCENT : Ui.BUTTON);
    }
}
