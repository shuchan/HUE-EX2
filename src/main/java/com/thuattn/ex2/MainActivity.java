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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.MediaController;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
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
    /** Trạng thái kết nối xe ở lần trước, để mất kết nối chỉ báo một lần. Static vì đổi màu hay đổi giao diện là dựng lại màn hình. */
    private static String link = "";
    private TextView rawText;
    private static final String[] TABS = {"Trang chủ", "Lái xe", "Âm thanh", "Giọng nói", "Ứng dụng", "Màn hình", "Cài đặt"};
    /** Trang đầu tiên của mỗi nhóm trong menu dọc bên trái. */
    private static final int[] FIRST = {0, 1, 6, 8, 10, 14, 18};
    private static final int DRIVE = 1, EQ = 6, MUSIC = 7, CARPLAY = 10, APPS = 11, SHOP = 13, RAW = 21;
    private static final String[][] SUBS = {{}, {"Chế độ lái", "Điều hòa", "Cửa và kính", "Camera", "Ghi hình"}, {"Bộ chỉnh âm", "Nhạc và âm lượng"}, {"Nút vô lăng", "Giọng đọc"}, {"CarPlay", "Hai app", "Quản lý app", "Kho app"}, {"Giao diện", "Độ sáng và đèn viền", "Widget", "Thanh trên, dưới"}, {"Chung", "Bảo trì, báo lỗi", "Giới thiệu", "Tín hiệu"}};
    private static final String[] TAB_ICONS = {"m_home", "m_car", "m_sound", "m_speech", "m_apps", "m_screen", "m_settings"};
    private final Button[] tabs = new Button[TABS.length];
    private Pager pager;
    private SoundPage sound;
    private final List<FormPage> forms = new ArrayList<FormPage>();
    private final List<Button[]> copies = new ArrayList<Button[]>();
    private Button ambient, aeb, linger;
    private final List<Slide> lights = new ArrayList<Slide>();
    /** Số nửa giờ, theo thứ tự trong hộp chọn. */
    private static final int[] LINGERS = {0, 1, 2, 4, 6, 8, 12, 16};
    private Button autoHold, wireless, defrostFront;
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
    private static boolean rebuilding;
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
    private Button ac;
    private final Button[] drive = new Button[3];
    private final Button[] regen = new Button[3];
    private TextView result;
    private Snapshot last;
    private Button hood, trunk, closeAll, leave, pairOpen, pairPick, pairClose;
    private Memory memory;
    /** Khóa tag giữ màu biểu tượng của nút; phải có dạng mã tài nguyên. */
    private static final int HUE = 0x7F7F0001;
    private boolean busy;
    private Runnable next;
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
            loud = carSound.volume();
            if (shown == 0) player = Player.now(getApplicationContext());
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
        look.addNew();
        source = new CarSource(getApplicationContext());
        commands = new Commands(source, 120);
        memory = new Memory(this);
        updater = new Updater(this);
        trip = new Trip(this);
        wheel = new WheelStore(this);
        sounds = new SoundStore(this);
        carSound = new CarSound(getApplicationContext());
        // Dựng lại màn hình vì đổi giao diện thì không phải là mở app.
        if (!rebuilding) barsOn();
        rebuilding = false;
        BackgroundService.sync(this, memory);
        thread = new HandlerThread("car-read");
        thread.start();
        worker = new Handler(thread.getLooper());
        // Nền của build() đã phủ kín, bỏ nền cửa sổ để GPU khỏi tô hai lần.
        getWindow().setBackgroundDrawable(null);
        setContentView(build());
        // Trang mới vẽ xong mới gỡ ảnh che của lần dựng lại.
        getWindow().getDecorView().post(new Runnable() {
            @Override public void run() { uncoverIn(350); }
        });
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

    @Override protected void attachBaseContext(android.content.Context c) { super.attachBaseContext(Dpi.fixed(c)); }

    @Override protected void onResume() {
        super.onResume();
        askDpi();
        // Hình nền xe có thể vừa đổi ở nơi khác.
        backdrop();
        active = true;
        visible = true;
        QuickBar.appChanged();
        if (pendingSay != null) {
            String s = pendingSay;
            pendingSay = null;
            if (android.os.SystemClock.elapsedRealtime() - pendingSayAt < 10000) {
                String a = voiceSetting(s);
                VoiceGuess.Found near = a == null ? VoiceGuess.find(s) : null;
                if (near != null) wonder(near.phrase);
                else if (a == null) google(s);
                else if (a.length() > 0) answer(a);
            }
        }
        sound.visible(pager.page() == EQ);
        worker.removeCallbacks(tick);
        worker.post(tick);
        // Vừa cài hoặc gỡ app: danh sách ở thẻ Phím tắt phải dựng lại.
        worker.post(new Runnable() {
            @Override public void run() {
                if (!launchable().equals(appsNow)) runOnUiThread(new Runnable() {
                    @Override public void run() { if (active) rebuild(); }
                });
            }
        });
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (Ui.stale(this)) rebuild();
    }

    private void rebuild() {
        // Đang chờ dựng lại: lần dựng đó đọc luôn lựa chọn mới nhất.
        if (rebuilding) return;
        Ui.theme(this);
        reopen = pager.page();
        rebuilding = true;
        BackgroundService.sync(this, memory);
        final Runnable go = new Runnable() {
            @Override public void run() {
                if (isFinishing() || isDestroyed()) {
                    rebuilding = false;
                    uncover();
                } else recreate();
            }
        };
        final View v = cover();
        if (v == null) {
            go.run();
            return;
        }
        // recreate() chiếm luồng chính cả giây: ảnh che phải lên màn hình trước, không thì vẫn thấy đen.
        final Handler h = new Handler(android.os.Looper.getMainLooper());
        h.postDelayed(go, 1000);
        v.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                v.getViewTreeObserver().removeOnPreDrawListener(this);
                h.removeCallbacks(go);
                h.postDelayed(go, 60);
                return true;
            }
        });
    }

    // Ảnh màn hình cũ nằm trên cùng trong lúc dựng lại, để không thấy khung đen.
    private static View cover;

    private View cover() {
        uncover();
        View root = getWindow().getDecorView();
        if (!visible || root.getWidth() == 0 || root.getHeight() == 0) return null;
        try {
            Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
            root.draw(new android.graphics.Canvas(b));
            int[] at = new int[2];
            root.getLocationOnScreen(at);
            ImageView v = new ImageView(getApplicationContext());
            v.setImageBitmap(b);
            android.view.WindowManager.LayoutParams p = new android.view.WindowManager.LayoutParams(b.getWidth(), b.getHeight(), 2038,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.LEFT;
            p.x = at[0];
            p.y = at[1];
            covers().addView(v, p);
            cover = v;
        } catch (RuntimeException | OutOfMemoryError e) {
            // Không che được thì vẫn dựng lại, chỉ là nháy như trước.
            android.util.Log.w("HueEx2", "Không che được lúc dựng lại", e);
            return null;
        }
        uncoverIn(4000);
        return cover;
    }

    private android.view.WindowManager covers() { return (android.view.WindowManager) getApplicationContext().getSystemService(WINDOW_SERVICE); }

    private void uncover() {
        if (cover == null) return;
        View v = cover;
        cover = null;
        try {
            covers().removeView(v);
        } catch (RuntimeException ignored) {
        }
    }

    private void uncoverIn(long ms) {
        final View mine = cover;
        if (mine == null) return;
        new Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { if (cover == mine) uncover(); }
        }, ms);
    }

    @Override protected void onPause() {
        camerasOff();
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

    private final Runnable quiet = new Runnable() {
        @Override public void run() { set(result, ""); }
    };

    private View build() {
        LinearLayout root = new LinearLayout(this);
        Backdrop.put(this, root);
        root.setPadding(dp(16), dp(12), dp(24), dp(12));

        // Màn hình rộng mà thấp: menu dọc bên trái để dành chiều cao cho nội dung.
        LinearLayout rail = column();
        LinearLayout menu = column();
        menu.setBackground(Ui.shape(this, Ui.PANEL, Ui.CARD_RADIUS));
        menu.setPadding(dp(6), dp(6), dp(6), dp(6));
        for (int i = 0; i < tabs.length; i++) {
            final int n = i;
            tabs[i] = Ui.button(this, TABS[i]);
            tabs[i].setSingleLine();
            tabs[i].setTextSize(18);
            // Trang chủ mang biểu tượng app, to hơn để còn nhìn ra hình.
            Drawable d = i == 0 ? getApplicationInfo().loadIcon(getPackageManager()) : Ui.icon(this, TAB_ICONS[i], Ui.MUTED);
            int size = dp(i == 0 ? 54 : 30);
            d.setBounds(0, 0, size, size);
            tabs[i].setCompoundDrawables(null, d, null, null);
            tabs[i].setPadding(dp(4), dp(i == 0 ? 6 : 14), dp(4), dp(i == 0 ? 6 : 10));
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pager.open(FIRST[n]); }
            });
            menu.addView(tabs[i], new LinearLayout.LayoutParams(-1, 0, 1));
        }
        rail.addView(menu, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tools = new LinearLayout(this);
        tools.setPadding(0, dp(12), 0, 0);
        View find = Ui.round(this, "search", "Tìm chức năng", Ui.PANEL, Ui.TEXT);
        find.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { search(); }
        });
        View mic = Ui.round(this, "m_mic", "Nói", Ui.isLight() ? Ui.ACCENT : Ui.PANEL, Ui.isLight() ? Ui.ON : Ui.MARK);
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
        FrameLayout stage = new FrameLayout(this);
        stage.addView(content, new FrameLayout.LayoutParams(-1, -1));
        root.addView(stage, new LinearLayout.LayoutParams(0, -1, 1));

        result = text("", 22, Ui.MARK, true);
        result.setMaxLines(2);
        result.setGravity(Gravity.CENTER);
        result.setPadding(dp(28), dp(14), dp(28), dp(14));
        GradientDrawable pill = Ui.shape(this, Ui.pane() > 0 ? Ui.CARD : Ui.BUTTON, 28);
        pill.setStroke(dp(1), Ui.MUTED);
        result.setBackground(pill);
        result.setVisibility(View.GONE);
        // Câu trả lời nổi trên nội dung rồi tự ẩn, không chiếm một hàng riêng.
        result.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                result.removeCallbacks(quiet);
                result.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                if (s.length() > 0) result.postDelayed(quiet, 5000);
            }
        });
        FrameLayout.LayoutParams low = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        low.setMargins(dp(40), 0, dp(24), dp(20));
        stage.addView(result, low);

        pager = new Pager(this, new Pager.Listener() {
            @Override public void page(int n) {
                showTab(n);
                if (n != 0) camerasOff();
            }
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
        pager.add(lightPage());
        pager.add(widgetPage());
        pager.add(barPage());
        pager.add(generalPage());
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
    private static final String NEWS = "Sửa lỗi app dừng khi bật Wi-Fi lúc Hotspot đang phát. Đổi giao diện, màu, cỡ chữ không còn nháy đen. CarPlay không dây: đổi sang iPhone khác thì nối ngay máy đang có Bluetooth, không chờ máy cũ. Bản 1.27.3: Bấm nút ở Trang chủ không còn kêu hai tiếng, bấm lại khi lệnh đang gửi thì không gửi lần nữa. Từ nay HUE-EX2 có hai bản, đều miễn phí. Bạn đang dùng ver 1, bản công khai mã nguồn, trước đây ghi số 0.27. Ver 2 có giao diện mới giống cài đặt gốc của xe, thêm Năng lượng và Tự động; app tự lên ver 2 khi có, muốn ở lại ver 1 thì tắt Tự lên ver 2 ở Cài đặt › Chung. Trình phát nhạc ở Trang chủ điều khiển được cả nhạc USB, nhạc Bluetooth của xe và mọi app YouTube. Mở kính là tự lấy gió ngoài, cả khi điều hòa đang tắt. Nói hạ kính thì kính nào chưa xuống hết được hạ tiếp. Tự luân phiên hướng gió chọn được từ 2 tới 20 phút. Kho app thêm SoundCloud, YouTube ReVanced và Waze Mod đọc giới hạn tốc độ. Cập nhật an toàn hơn: app chỉ cài bản mới có chữ ký riêng của tác giả. Thêm nút Gỡ sạch HUE-EX2 ở Bảo trì, báo lỗi: trả lại những gì app đã đổi trên xe rồi tự gỡ. Tải bản mới bị rớt mạng thì tự tải lại sau 15 phút. Auto Hold báo rõ khi xe đang khóa mục này. Bản 0.27.1: Trang chủ dịu mắt và gọn hơn: nút đang bật, ô số P và nút mic không còn mảng màu chói ở giao diện tối; nút Chế độ lái, Phanh tái sinh và Phím tắt nhỏ lại. Bản 0.27.0: Nền trong suốt kiểu kính: chọn một trong sáu nền màu hoặc theo hình nền xe ở Màn hình › Giao diện. App đếm số xe đang dùng, chỉ gửi phiên bản app và lượt đếm, không kèm thông tin người dùng hay mã nhận diện xe. Bản 0.26.0: Ra lệnh bằng giọng nói cả khi mất mạng: chọn bộ nghe ngoại tuyến ở Giọng nói › Giọng đọc › Khi mất mạng. Nói theo ý mình như cho mát tí, ngột ngạt quá; nghe sai một hai từ vẫn hiểu, không chắc thì hỏi lại. Hình nền xe bằng ảnh hoặc video. Lời chào khi bật xe, âm thanh khi tắt xe từ file của bạn. Tắt được camera 360 tự mở khi xi nhan. Bản 0.25.3: Nút ngôi nhà ở thanh dưới: đang ở HUE-EX2 mà CarPlay đã nối thì thành nút mở CarPlay, đang ở CarPlay thì thành nút mở HUE-EX2. Tắt Wi-Fi là xe tự phát Hotspot và nối lại CarPlay. Sửa lỗi lúc bật xe gọi nhầm iPhone vắng mặt rồi báo Kết nối Apple CarPlay thất bại. Bản 0.25.2: Trang chủ: cả bốn ô vuốt được vòng tròn, ô Phím tắt có thêm trang thứ hai; chọn trang cho từng ô ở Màn hình › Giao diện. Sửa màn hình CarPlay bị đen khi khởi động lại CarPlay. CarPlay không dây tự nối nhanh hơn khi bật xe: gọi máy nối lần trước, máy không trả lời thì gọi máy khác, rớt thì tự nối lại. Bản 0.25.1: Trang chủ cân lại: bốn ô bằng nhau, ô Phím tắt gọn còn 9 phím tự chọn. Xi nhan hiện camera bên và camera sau to đúng ô Trang chủ, chạm để đổi kiểu ngang hoặc dọc. Tự mở khi bật xe tách làm hai: chọn app (HUE-EX2, 2 app, app khác) và chọn mạng (Wi-Fi, Hotspot); tắt Khởi động cùng xe thì mạng và Bluetooth vẫn tự bật. CarPlay không dây: iPhone vào Hotspot là xe tự nối Bluetooth đúng máy đó. Nút Khởi động lại CarPlay có lại ở Ứng dụng. Bản 0.25.0: Xem lại được video đã ghi khi xe bật lâu ngày. Tự vào Wi-Fi thì CarPlay không dây thôi nối, không giành lại nữa. AEB, AVAS đã tắt được giữ tắt khi xe ở số P. Xi nhan hiện camera bên cùng camera sau, chạm để xoay camera bên thành ảnh dọc. Kho app tự tải và tự cài, không cần Aurora Store; thêm Waze, VLC và Metrolist (nghe YouTube Music). Vuốt từ thanh trên xuống là mở bảng điều khiển của xe. Mọi mục có nhiều lựa chọn đều hiện danh sách để chọn nhanh. Cài đặt xếp lại gọn hơn. Thêm phím tắt Khởi động lại CarPlay và Dừng app ngầm. Nhớ các điện thoại CarPlay và chọn máy ưu tiên. Âm thanh khóa xe riêng từ file của bạn.";

    private View homePage() {
        LinearLayout grid = new LinearLayout(this);
        LinearLayout car = panel();
        car.setPadding(dp(24), dp(16), dp(24), dp(16));
        LinearLayout body = new LinearLayout(this);
        body.setGravity(Gravity.CENTER_VERTICAL);
        carView = new CarView(this, new CarView.Listener() {
            @Override public void open(boolean rear) {
                Button b = rear ? trunk : hood;
                if (b.isEnabled()) b.callOnClick();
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
        note(open, 7);
        // Mở cả bốn kính là câu dài nhất: chữ nhỏ và phần còn lại của hàng để không đè lên cốp.
        notes[6].setTextSize(17);
        notes[7].setTextSize(17);
        notes[7].setGravity(Gravity.END);
        notes[7].setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, -2, 1);
        rest.leftMargin = dp(16);
        notes[7].setLayoutParams(rest);
        car.addView(open);

        LinearLayout modes = panel();
        modes.setPadding(dp(20), dp(8), dp(20), dp(8));
        modes(modes, "Chế độ lái", "sport", drive, new String[]{"eco", "comfort", "sport"});
        modes(modes, "Phanh tái sinh", "regen", regen, new String[]{"regen", "regen", "regen"});
        modes.addView(lightRow(), new LinearLayout.LayoutParams(-1, dp(56)));
        modes.setBackground(null);
        // Trước lampPage: nút đèn viền ở đó bấm hộ nút trong thẻ này.
        View driving = to(driveCard(), DRIVE);
        driving.setBackground(null);
        car.setBackground(null);
        // Dựng đủ mọi trang, kể cả trang chưa chọn: giọng nói vẫn gọi được nút trong đó.
        Map<String, View> pages = new LinkedHashMap<String, View>();
        pages.put(HomePages.DRIVE, driving);
        pages.put(HomePages.MUSIC, musicCard());
        pages.put(HomePages.CAR, car);
        pages.put(HomePages.TRIP, trips = tripCard());
        pages.put(HomePages.CAMERA, cameras = cameraCard());
        pages.put(HomePages.MODES, modes);
        pages.put(HomePages.AIR, airPage());
        pages.put(HomePages.LAMP, lampPage());
        pages.put(HomePages.GLASS, glassPage());
        pages.put(HomePages.CLOCK, clockPage());
        shortcutPages(pages);
        LinearLayout[] cells = new LinearLayout[HomePages.CARDS.length];
        List<List<String>> chosen = homePages();
        for (int i = 0; i < cells.length; i++) {
            cells[i] = panel();
            cells[i].setPadding(0, 0, 0, 0);
            View[] in = new View[chosen.get(i).size()];
            for (int k = 0; k < in.length; k++) in[k] = pages.remove(chosen.get(i).get(k));
            swipe(cells[i], in);
        }
        for (View v : pages.values()) spare.addView(v);

        grid.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(final View v, int l, int t, int r, int b, int l0, int t0, int r0, int b0) {
                // Chờ cửa sổ đặt xong mới hỏi được vị trí trên màn hình.
                v.post(new Runnable() {
                    @Override public void run() { if (v.isShown()) SideCamera.home(MainActivity.this, v); }
                });
            }
        });
        // Bốn thẻ bằng nhau.
        View[][] cards = {{cells[0], cells[2]}, {cells[1], cells[3]}};
        for (View[] c : cards) {
            LinearLayout side = column();
            side.addView(c[0], fillDown());
            side.addView(c[1], fillDown());
            grid.addView(side, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return grid;
    }

    /** Đặt các trang vuốt ngang vào thẻ, dưới cùng là hàng chấm; chạm chấm cũng đổi trang. */
    private Swipe swipe(LinearLayout card, final View... pages) {
        final LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        final Swipe s = new Swipe(this, new Pager.Listener() {
            @Override public void page(int n) {
                for (int i = 0; i < dots.getChildCount(); i++) dots.getChildAt(i).setAlpha(i == n ? 1f : 0.3f);
                if (pages[n] == cameras) camerasOn();
                else if (Arrays.asList(pages).contains(cameras)) camerasOff();
            }
        });
        for (int i = 0; i < pages.length; i++) {
            final int n = i;
            s.add(pages[i]);
            View dot = new View(this);
            dot.setBackground(new android.graphics.drawable.InsetDrawable(Ui.shape(this, Ui.TEXT, 4), dp(20), dp(4), dp(20), dp(8)));
            dot.setContentDescription(Lang.t("Trang") + " " + (i + 1));
            dot.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { s.open(n); }
            });
            dots.addView(dot, new LinearLayout.LayoutParams(dp(48), dp(20)));
        }
        card.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        if (pages.length > 1) card.addView(dots, new LinearLayout.LayoutParams(-1, dp(20)));
        s.open(0);
        return s;
    }

    private List<List<String>> homePages() {
        List<List<String>> saved = new ArrayList<List<String>>();
        for (int i = 0; i < HomePages.CARDS.length; i++) saved.add(look.slots(HOME_CARD + i, HomePages.FIRST[i]));
        return HomePages.resolve(saved);
    }

    /** Chọn và xếp các trang của một ô. Trang đang ở ô khác thì chuyển sang ô này. */
    private void editCard(final int card) {
        final List<List<String>> all = homePages();
        Map<String, String> pool = new LinkedHashMap<String, String>();
        List<String> order = Look.lines(HomePages.FITS[card]);
        int fits = order.size();
        for (String s : HomePages.ALL) if (!order.contains(s)) order.add(s);
        for (int n = 0; n < order.size(); n++) {
            String s = order.get(n);
            String name = Lang.t(s);
            boolean only = false;
            if (!all.get(card).contains(s)) {
                if (n < fits) name += " (" + Lang.t("gợi ý") + ")";
                for (int i = 0; i < all.size(); i++) {
                    if (!all.get(i).contains(s)) continue;
                    name += " · " + Lang.t(HomePages.CARDS[i]);
                    // Trang duy nhất của ô khác thì để yên, không thì ô đó trống.
                    only = all.get(i).size() == 1;
                }
            }
            if (!only) pool.put(s, name);
        }
        edit(HomePages.CARDS[card], new ArrayList<String>(all.get(card)), pool, HomePages.ALL.length, HomePages.FIRST[card], true, new Saver() {
            @Override public void save(List<String> now) {
                for (int i = 0; i < all.size(); i++) {
                    List<String> v = new ArrayList<String>(i == card ? now : all.get(i));
                    if (i != card) v.removeAll(now);
                    look.slots(HOME_CARD + i, v);
                }
            }
            @Override public void done() { rebuild(); }
        });
    }

    private static final String HOME_CARD = "trang-o-";
    private View trips;
    private TextView glassText, weather;

    private View glassPage() {
        LinearLayout c = column();
        c.setPadding(dp(15), dp(8), dp(15), 0);
        c.addView(heading("Kính và cốp", "window_up"), new LinearLayout.LayoutParams(-1, dp(40)));
        glassText = text(Snapshot.NONE, 26, Ui.TEXT, true);
        glassText.setGravity(Gravity.CENTER);
        c.addView(glassText, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout glass = new LinearLayout(this);
        fit(tile(copy(glass, "Đóng hết kính", closeAll), "window_up"));
        String[] names = {"Hé kính", "Mở hết kính"};
        int[] to = {10, 100};
        for (int i = 0; i < to.length; i++) {
            final int v = to[i];
            Button b = tile(control(glass, names[i]), "window");
            fit(b);
            paint(b, false, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { send(Commands.Kind.WINDOWS, v); }
            });
        }
        c.addView(glass, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout lids = new LinearLayout(this);
        fit(copy(lids, "Mở cốp trước", hood));
        fit(copy(lids, "Mở cốp sau", trunk));
        c.addView(lids, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private View clockPage() {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER);
        String[] formats = {"HH:mm", "dd/MM/yyyy"};
        int[] sizes = {130, 32};
        for (int i = 0; i < formats.length; i++) {
            android.widget.TextClock t = new android.widget.TextClock(this);
            t.setFormat12Hour(formats[i]);
            t.setFormat24Hour(formats[i]);
            t.setTypeface(text("", 20, Ui.TEXT, true).getTypeface());
            t.setTextSize(sizes[i]);
            t.setIncludeFontPadding(false);
            t.setTextColor(i == 0 ? Ui.TEXT : Ui.MUTED);
            c.addView(t, new LinearLayout.LayoutParams(-2, -2));
        }
        weather = text("", 32, Ui.TEXT, true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = dp(20);
        c.addView(weather, p);
        return c;
    }

    private FrameLayout cameras;
    private TextView cameraNote;
    private Trip trip;
    private String geared = "";

    private final TextView[] tripText = new TextView[3];

    /** Trang giữa của thẻ hình xe, tự hiện khi vào số D. */
    private View tripCard() {
        LinearLayout c = column();
        c.setPadding(dp(24), dp(16), dp(24), dp(16));
        c.addView(heading("Chuyến đi này", "route"), new LinearLayout.LayoutParams(-1, dp(44)));
        LinearLayout line = new LinearLayout(this);
        String[] names = {"Quãng đường", "Thời gian chạy", "Pin đã dùng"};
        for (int i = 0; i < names.length; i++) {
            LinearLayout one = column();
            one.setGravity(Gravity.CENTER);
            tripText[i] = text("--", 52, Ui.TEXT, true);
            TextView name = text(names[i], 22, Ui.MUTED, false);
            for (TextView t : new TextView[]{tripText[i], name}) {
                t.setGravity(Gravity.CENTER);
                t.setSingleLine();
                one.addView(t, new LinearLayout.LayoutParams(-1, -2));
            }
            line.addView(one, new LinearLayout.LayoutParams(0, -1, 1));
        }
        c.addView(line, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private void showTrip() {
        trip.look(last, System.currentTimeMillis());
        String[] s = trip.text(last);
        for (int i = 0; i < s.length; i++) set(tripText[i], s[i]);
    }

    /** Trang cuối của thẻ hình xe: camera quanh xe, chỉ nối khi đang xem. */
    private FrameLayout cameraCard() {
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(12), dp(12), dp(12), 0);
        cameraNote = text("Chạm để xem camera", 22, Ui.MUTED, false);
        cameraNote.setGravity(Gravity.CENTER);
        cameraNote.setPadding(dp(24), 0, dp(24), 0);
        cameraNote.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { camerasOn(); }
        });
        f.addView(cameraNote, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private void camerasOn() {
        SideCamera cam = SideCamera.get(this);
        if (cam.inside()) return;
        if (BackgroundService.reversing) {
            set(cameraNote, "Đang lùi, dùng camera lùi của xe");
            return;
        }
        set(cameraNote, "Chạm để xem camera");
        cam.embed(cameras, new SideCamera.Result() {
            @Override public void done(boolean picture, String why) {
                if (!picture) set(cameraNote, Lang.t("Không xem được camera, chạm để thử lại") + "\n" + Lang.t(why));
            }
        });
    }

    private void camerasOff() {
        SideCamera cam = SideCamera.get(this);
        if (cam.inside()) cam.hide();
    }

    /** Về P hoặc N thì ô có chuyến đi hoặc camera quay lại trang đầu, vào D thì sang chuyến đi (trừ khi đang xem camera); sau đó vẫn vuốt được. */
    private void carBack() {
        String g = last.gear();
        if (Snapshot.NONE.equals(g)) return;
        if (g.equals(geared)) return;
        for (View v : new View[]{trips, cameras}) {
            if (!(v.getParent() instanceof Swipe)) continue;
            Swipe s = (Swipe) v.getParent();
            if (g.equals("P") || g.equals("N")) s.open(0);
            else if (g.equals("D") && v == trips && s.page() == 0) s.open(s.indexOfChild(v));
        }
        geared = g;
    }

    private TextView song;
    private ImageView playKey;
    private Slide loudness;
    private volatile Player player;
    private volatile int[] loud;

    /** Trang thứ hai của thẻ lái xe: nhạc đang phát. */
    private View musicCard() {
        LinearLayout c = column();
        c.setPadding(dp(28), dp(16), dp(28), dp(8));
        c.addView(heading("Nhạc đang phát", "m_music"), new LinearLayout.LayoutParams(-1, dp(40)));
        song = text("Chưa có nhạc", 32, Ui.TEXT, true);
        ((Ui.Words) song).name = true;
        song.setGravity(Gravity.CENTER);
        song.setMaxLines(2);
        song.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(song, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout keys = new LinearLayout(this);
        keys.setGravity(Gravity.CENTER);
        String[] names = {"Bài trước", "Phát hoặc dừng", "Bài sau"};
        String[] icons = {"prev", "play", "next"};
        for (int i = 0; i < 3; i++) {
            final int which = i - 1;
            ImageView v = Ui.round(this, icons[i], names[i], i == 1 ? Ui.ACCENT : Ui.BUTTON, i == 1 ? Ui.ON : Ui.hue(icons[i]));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    Player now = Player.now(MainActivity.this);
                    if (!now.usable()) set(result, "Chưa có app nhạc nào đang mở");
                    else if (which < 0) now.previous();
                    else if (which > 0) now.next();
                    else now.toggle();
                    worker.removeCallbacks(tick);
                    worker.postDelayed(tick, 500);
                }
            });
            if (i == 1) playKey = v;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(80), dp(80));
            p.setMargins(dp(24), 0, dp(24), 0);
            keys.addView(v, p);
        }
        c.addView(keys, new LinearLayout.LayoutParams(-1, dp(112)));
        loudness = new Slide("volume", "Âm lượng") {
            @Override void moved(final int v) {
                set(level, String.valueOf(v));
                worker.post(new Runnable() {
                    @Override public void run() { carSound.volume(v); }
                });
            }
        };
        c.addView(loudness.line, new LinearLayout.LayoutParams(-1, dp(72)));
        return c;
    }

    private void showMusic() {
        Player p = player;
        if (p != null) {
            set(song, p.title);
            playKey.setAlpha(p.usable() ? 1f : 0.5f);
            if (!Boolean.valueOf(p.playing).equals(playKey.getTag())) {
                playKey.setTag(p.playing);
                playKey.setImageDrawable(Ui.icon(this, p.playing ? "pause" : "play", Ui.ON));
            }
        }
        int[] v = loud;
        loudness.bar.setEnabled(v != null);
        if (v == null || loudness.bar.isPressed()) return;
        loudness.bar.setMax(v[1]);
        loudness.bar.setProgress(v[0]);
        set(loudness.level, String.valueOf(v[0]));
    }

    private Button lampAuto, lampDrive, lampAir, screenAuto;

    /** Trang thứ ba của thẻ Chế độ lái: đèn viền và độ sáng màn hình. */
    private View lampPage() {
        LinearLayout c = column();
        c.setPadding(dp(15), dp(8), dp(15), 0);
        c.addView(heading("Đèn viền", "ambient"), new LinearLayout.LayoutParams(-1, dp(40)));
        LinearLayout lamps = new LinearLayout(this);
        fit(tile(copy(lamps, "Đèn viền", ambient), "ambient"));
        fit(lampAuto = tile(control(lamps, "Theo đèn pha"), "dark"));
        fit(lampDrive = tile(control(lamps, "Theo chế độ lái"), "sport"));
        fit(lampAir = tile(control(lamps, "Theo điều hòa"), "fan"));
        flip(lampDrive, Commands.Kind.AMBIENT_DRIVE);
        flip(lampAir, Commands.Kind.AMBIENT_HVAC);
        lampAuto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                memory.ambientAuto(!memory.ambientAuto());
                BackgroundService.sync(MainActivity.this, memory);
                refreshControls();
            }
        });
        c.addView(lamps, new LinearLayout.LayoutParams(-1, 0, 1));
        c.addView(heading("Độ sáng màn hình", "sun"), new LinearLayout.LayoutParams(-1, dp(40)));
        c.addView(lightRow(), new LinearLayout.LayoutParams(-1, dp(56)));
        LinearLayout screen = new LinearLayout(this);
        fit(screenAuto = tile(control(screen, "Tự đổi theo đèn pha"), "sun"));
        screenAuto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                memory.bright(!memory.bright());
                BackgroundService.sync(MainActivity.this, memory);
                refreshControls();
            }
        });
        Button off = tile(control(screen, "Tắt màn hình"), "dark");
        fit(off);
        paint(off, false, true);
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ChildLock.dark(MainActivity.this); }
        });
        c.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private final Map<QuickBar.Item, Button> air = new LinkedHashMap<QuickBar.Item, Button>();
    private final Map<QuickBar.Item, TextView> airNumbers = new LinkedHashMap<QuickBar.Item, TextView>();
    /** Nhiệt độ, quạt vừa chọn, giữ tới khi đọc lại xe để lần bấm sau cộng tiếp từ đó. */
    private final Map<QuickBar.Item, Integer> airWant = new LinkedHashMap<QuickBar.Item, Integer>();
    /** Phần của airWant chưa gửi. */
    private final List<QuickBar.Item> airDue = new ArrayList<QuickBar.Item>();

    /** Trang thứ hai của thẻ Chế độ lái: chỉnh điều hòa. */
    private View airPage() {
        LinearLayout c = column();
        c.setPadding(dp(15), dp(8), dp(15), 0);
        c.addView(heading("Điều hòa", "ac"), new LinearLayout.LayoutParams(-1, dp(40)));
        LinearLayout steps = new LinearLayout(this);
        airStep(steps, QuickBar.Item.TEMP);
        airStep(steps, QuickBar.Item.FAN);
        c.addView(steps, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout vents = new LinearLayout(this);
        airKey(vents, QuickBar.Item.FACE, "Mặt", Commands.Kind.VENT);
        airKey(vents, QuickBar.Item.FACE_FEET, "Mặt và chân", Commands.Kind.VENT);
        airKey(vents, QuickBar.Item.FEET, "Chân", Commands.Kind.VENT);
        airKey(vents, QuickBar.Item.FEET_GLASS, "Chân và kính", Commands.Kind.VENT);
        c.addView(vents, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout keys = new LinearLayout(this);
        airKey(keys, QuickBar.Item.CLIMATE, "Điều hòa", Commands.Kind.POWER);
        fit(tile(copy(keys, "A/C", ac), "ac"));
        airKey(keys, QuickBar.Item.RECIRC, "Gió trong", Commands.Kind.RECIRC);
        fit(tile(copy(keys, "Kính trước", defrostFront), "glass"));
        airKey(keys, QuickBar.Item.REAR, "Kính sau", Commands.Kind.REAR_DEFROST);
        c.addView(keys, new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    /** Nút cao bằng hàng của nó. */
    private void fit(Button b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(dp(5), dp(4), dp(5), dp(4));
        b.setLayoutParams(p);
    }

    private void airKey(LinearLayout line, final QuickBar.Item i, String name, final Commands.Kind kind) {
        Button b = tile(control(line, name), kind == Commands.Kind.POWER ? "power" : i.icon);
        fit(b);
        if (kind == Commands.Kind.VENT) b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(kind, QuickBar.vent(i)); }
        });
        else flip(b, kind);
        air.put(i, b);
    }

    private void airStep(LinearLayout line, final QuickBar.Item i) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS));
        TextView t = text(Snapshot.NONE, 34, Ui.TEXT, true);
        t.setSingleLine();
        t.setGravity(Gravity.CENTER_VERTICAL);
        Drawable d = Ui.icon(this, i.icon, Ui.hue(i.icon));
        d.setBounds(0, 0, dp(34), dp(34));
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(8));
        for (final int delta : new int[]{-1, 1}) {
            ImageView v = new ImageView(this);
            v.setImageDrawable(Ui.icon(this, delta < 0 ? "left" : "right", Ui.TEXT));
            v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            v.setPadding(0, dp(20), 0, dp(20));
            v.setContentDescription(Lang.t(i.label) + " " + Lang.t(delta < 0 ? "giảm" : "tăng"));
            Ui.press(this, v, Ui.RADIUS);
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { stepAir(i, delta); }
            });
            box.addView(v, new LinearLayout.LayoutParams(dp(96), -1));
            if (delta > 0) continue;
            LinearLayout middle = new LinearLayout(this);
            middle.setGravity(Gravity.CENTER);
            middle.addView(t);
            box.addView(middle, new LinearLayout.LayoutParams(0, -1, 1));
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(dp(5), dp(4), dp(5), dp(4));
        line.addView(box, p);
        airNumbers.put(i, t);
    }

    /** Bấm liền nhiều lần thì cộng dồn, ngừng bấm mới gửi một lệnh. */
    private void stepAir(QuickBar.Item i, int delta) {
        if (last == null || !Boolean.TRUE.equals(last.flag(Signals.HVAC_POWER))) {
            set(result, "Điều hòa đang tắt");
            return;
        }
        Double now = i == QuickBar.Item.TEMP ? last.tempValue() : last.fanValue();
        if (now == null) {
            set(result, "Chưa đọc được điều hòa");
            return;
        }
        int to = (airWant.containsKey(i) ? airWant.get(i) : (int) Math.round(now)) + delta;
        if (!Commands.valid(airKind(i), to)) {
            set(result, "Không chỉnh thêm được");
            return;
        }
        airWant.put(i, to);
        if (!airDue.contains(i)) airDue.add(i);
        showAir();
        pager.removeCallbacks(airSend);
        pager.postDelayed(airSend, 400);
    }

    private static Commands.Kind airKind(QuickBar.Item i) { return i == QuickBar.Item.TEMP ? Commands.Kind.TEMP : Commands.Kind.FAN; }

    private final Runnable airSend = new Runnable() {
        @Override public void run() {
            // Lệnh trước chưa xong thì đợi, không bỏ lần bấm này.
            if (!busy && !airDue.isEmpty()) {
                QuickBar.Item i = airDue.remove(0);
                send(airKind(i), airWant.get(i));
            }
            if (!airDue.isEmpty()) pager.postDelayed(this, 200);
        }
    };

    private static String airText(QuickBar.Item i, int v) { return i == QuickBar.Item.TEMP ? v + "°" : String.valueOf(v); }

    private void showAir() {
        boolean on = Boolean.TRUE.equals(last.flag(Signals.HVAC_POWER));
        for (Map.Entry<QuickBar.Item, Button> e : air.entrySet()) {
            QuickBar.Item i = e.getKey();
            boolean known = i == QuickBar.Item.CLIMATE ? last.flag(Signals.HVAC_POWER) != null
                : i == QuickBar.Item.REAR ? last.flag(Signals.DEFROST_REAR) != null
                : i == QuickBar.Item.RECIRC ? last.flag(Signals.HVAC_RECIRC) != null : on;
            paint(e.getValue(), known ? Boolean.valueOf(QuickBar.lit(i, last, on)) : null, true);
        }
        for (Map.Entry<QuickBar.Item, TextView> e : airNumbers.entrySet()) {
            if (!busy && !airDue.contains(e.getKey())) airWant.remove(e.getKey());
            Integer want = airWant.get(e.getKey());
            if (want != null) set(e.getValue(), airText(e.getKey(), want));
            else set(e.getValue(), QuickBar.value(e.getKey(), last, on, null));
        }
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
        value(line, 3, 60);
        values[3].setGravity(Gravity.CENTER);
        values[3].setIncludeFontPadding(false);
        values[3].setBackground(Ui.shape(this, Ui.ACCENT, Ui.RADIUS));
        Ui.gear(values[3], Snapshot.NONE);
        LinearLayout.LayoutParams gear = new LinearLayout.LayoutParams(dp(84), dp(84));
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
        // Không nằm trên thẻ này: chỉ để trang đèn viền ở thẻ dưới bấm hộ.
        ambient = button("Đèn viền");
        aeb = tile(control(keys, "AEB"), "aeb");
        aeb.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { aebFlag.set(!aebFlag.get()); }
        });
        linger = tile(control(keys, "Chờ khi rời xe"), "linger");
        for (Button b : new Button[]{shut, aeb, linger}) {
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
        // Nền trong suốt: khung và nút cùng trong thì chồng màu lên nhau, nên bỏ khung, để ba ô rời.
        boolean glass = Ui.pane() > 0;
        if (!glass) line.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS + 2));
        line.setPadding(dp(glass ? 0 : 4), dp(4), dp(glass ? 0 : 4), dp(4));
        for (int i = 0; i < originals.length; i++) {
            Button b = tile(copy(line, originals[i].getText().toString(), originals[i]), icons[i]);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            if (glass && i > 0) p.leftMargin = dp(10);
            b.setLayoutParams(p);
            Drawable d = picture(b);
            d.setBounds(0, 0, dp(36), dp(36));
            b.setCompoundDrawables(d, null, null, null);
            b.setCompoundDrawablePadding(dp(10));
        }
        // Dải thấp, nằm giữa phần còn trống: thẻ cao mấy nút cũng không giãn theo.
        LinearLayout room = new LinearLayout(this);
        room.setGravity(Gravity.CENTER_VERTICAL);
        room.addView(line, new LinearLayout.LayoutParams(-1, dp(72)));
        card.addView(room, new LinearLayout.LayoutParams(-1, 0, 1));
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
    private static final String HOME_FIRST = "Mở CarPlay\nCarPlay không dây\nKhởi động lại CarPlay\nDừng app ngầm\nMở 2 app\nSấy kính trước\nAuto Hold\nSạc không dây\nTắt màn hình\nKhóa trẻ em\nXem ghi hình";
    private static final String HOME_SECOND = "Xem ghi hình\nSạc không dây\nA/C\nMát dịu\nLàm nóng nhanh\nNghỉ trưa\nKhóa trẻ em\nCamera 360\nRời xe";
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
        m.put("Khởi động lại CarPlay", new Act("m_update", null, new Runnable() {
            @Override public void run() { restartPhone(Phone.CARPLAY); }
        }));
        m.put("Dừng app ngầm", new Act("ram", null, new Runnable() {
            @Override public void run() { stopApps(); }
        }));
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
    private List<String> homeSlots(String key, String first, Map<String, Act> acts) {
        List<String> out = new ArrayList<String>();
        for (String id : look.slots(key, first)) if (acts.containsKey(id) || id.startsWith(QuickBar.APP)) out.add(id);
        return out;
    }

    private View lightRow() {
        Slide s = new Slide("sun", "Độ sáng màn hình") {
            @Override void moved(int p) {
                // Dưới 5% thì gần như không thấy gì để kéo lên lại.
                int v = Math.max(5, p);
                set(level, v + "%");
                BackgroundService.bright(MainActivity.this, v);
            }
        };
        s.bar.setMax(100);
        lights.add(s);
        showLight();
        return s.line;
    }

    /** Một hàng: biểu tượng, thanh trượt, số. */
    private abstract class Slide {
        final LinearLayout line = new LinearLayout(MainActivity.this);
        final SeekBar bar = new SeekBar(MainActivity.this);
        final TextView level = text("", 26, Ui.TEXT, true);

        abstract void moved(int v);

        Slide(String icon, String name) {
            line.setGravity(Gravity.CENTER_VERTICAL);
            ImageView sun = new ImageView(MainActivity.this);
            sun.setImageDrawable(Ui.icon(MainActivity.this, icon, Ui.hue(icon)));
            line.addView(sun, new LinearLayout.LayoutParams(dp(30), dp(30)));
            bar.setContentDescription(Lang.t(name));
            // Thanh gốc của Android chỉ dày 2 px, khó thấy và khó chạm.
            android.graphics.drawable.LayerDrawable track = new android.graphics.drawable.LayerDrawable(new Drawable[]{Ui.shape(MainActivity.this, Ui.BUTTON, 8),
                new android.graphics.drawable.ClipDrawable(Ui.shape(MainActivity.this, Ui.MARK, 8), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)});
            track.setId(0, android.R.id.background);
            track.setId(1, android.R.id.progress);
            for (int i = 0; i < 2; i++) {
                track.setLayerHeight(i, dp(8));
                track.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
            }
            bar.setProgressDrawable(track);
            GradientDrawable knob = Ui.shape(MainActivity.this, Ui.TEXT, 12);
            knob.setSize(dp(24), dp(24));
            bar.setThumb(knob);
            bar.setThumbOffset(dp(12));
            bar.setPadding(dp(12), 0, dp(12), 0);
            bar.setSplitTrack(false);
            // Kéo thanh trượt thì không lật trang.
            bar.setOnTouchListener(new View.OnTouchListener() {
                @Override public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.getParent().requestDisallowInterceptTouchEvent(true);
                    return false;
                }
            });
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (user) moved(p);
                }
                @Override public void onStartTrackingTouch(SeekBar s) { }
                @Override public void onStopTrackingTouch(SeekBar s) { }
            });
            line.addView(bar, new LinearLayout.LayoutParams(0, -1, 1));
            level.setGravity(Gravity.END);
            line.addView(level, new LinearLayout.LayoutParams(dp(88), -2));
        }
    }

    private void showLight() {
        int now = Math.round(android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 2.55f);
        for (Slide s : lights) {
            if (s.bar.isPressed()) continue;
            s.bar.setProgress(now);
            set(s.level, now + "%");
        }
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

    private void shortcutPages(Map<String, View> pages) {
        Map<String, Act> acts = shortcuts = acts();
        appsNow = launchable();
        StringBuilder apps = new StringBuilder();
        for (String p : appsNow.subList(0, Math.min(HOME_MAX, appsNow.size()))) apps.append(QuickBar.APP).append(p).append("\n");
        String[] names = {HomePages.KEYS, HomePages.KEYS2, HomePages.APPS};
        String[] keys = {HOME_SLOTS, HOME_SLOTS + "-2", HOME_SLOTS + "-app"};
        String[] first = {HOME_FIRST, HOME_SECOND, apps.toString()};
        List<String> used = new ArrayList<String>();
        for (int i = 0; i < names.length; i++) {
            List<String> ids = homeSlots(keys[i], first[i], acts);
            used.addAll(ids.subList(0, Math.min(ids.size(), HOME_MAX)));
            pages.put(names[i], shortcutCard(names[i], i == 2 ? "pair" : "car", keys[i], first[i], acts));
        }
        // Phím tắt chưa chọn không hiện, nhưng giọng nói vẫn gọi được.
        spare = new LinearLayout(this);
        for (String id : acts.keySet()) if (!used.contains(id)) shortcut(spare, id, acts);
    }

    private View shortcutCard(final String title, String icon, final String key, final String first, final Map<String, Act> acts) {
        LinearLayout c = column();
        c.setPadding(dp(15), dp(12), dp(15), 0);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(heading(title, icon), new LinearLayout.LayoutParams(0, -2, 1));
        Button edit = button("Sửa");
        edit.setTextSize(18);
        paint(edit, false, true);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Map<String, String> pool = new LinkedHashMap<String, String>();
                for (String k : acts.keySet()) pool.put(k, k);
                edit(title, homeSlots(key, first, acts), pool, HOME_MAX, first, false, new Saver() {
                    @Override public void save(List<String> now) { look.slots(key, now); }
                    @Override public void done() { rebuild(); }
                });
            }
        });
        head.addView(edit, new LinearLayout.LayoutParams(-2, dp(44)));
        c.addView(head);
        List<String> ids = homeSlots(key, first, acts);
        c.addView(shortcutPage(ids.subList(0, Math.min(ids.size(), HOME_MAX)), acts), new LinearLayout.LayoutParams(-1, 0, 1));
        return c;
    }

    private List<String> appsNow;
    private Map<String, Act> shortcuts;
    private LinearLayout spare;

    /** Mã các app mở được, xếp theo tên, trừ HUE-EX2. */
    private List<String> launchable() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        List<String> out = new ArrayList<String>();
        for (ResolveInfo a : apps) {
            String p = a.activityInfo.packageName;
            if (!p.equals(getPackageName()) && !out.contains(p)) out.add(p);
        }
        return out;
    }

    private View shortcutPage(List<String> ids, Map<String, Act> acts) {
        LinearLayout c = column();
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
            Drawable d = picture(b);
            d.setBounds(0, 0, dp(38), dp(38));
            b.setCompoundDrawables(null, d, null, null);
            line.removeView(b);
            line.addView(roomy(b), new LinearLayout.LayoutParams(0, -1, 1));
        }
        return c;
    }

    /** Nút thấp nằm giữa ô; chạm chỗ nào trong ô cũng là bấm nút. */
    private View roomy(final Button b) {
        FrameLayout f = new FrameLayout(this);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, dp(80), Gravity.CENTER);
        p.setMargins(dp(8), 0, dp(8), 0);
        f.addView(b, p);
        f.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (b.isEnabled()) b.callOnClick(); }
        });
        f.setSoundEffectsEnabled(false);
        f.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return f;
    }

    /** Biểu tượng của nút, nằm trên hoặc bên trái chữ. */
    private static Drawable picture(Button b) {
        Drawable[] d = b.getCompoundDrawables();
        return d[1] != null ? d[1] : d[0];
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
        paint(b, false, true);
        if (a == null) {
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                d.setBounds(0, 0, dp(38), dp(38));
                // Đặt sau paint() để icon app giữ màu gốc.
                b.setCompoundDrawables(null, d, null, null);
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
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
        Drawable d = Ui.icon(this, icon, Ui.hue(icon));
        b.setTag(HUE, Ui.hue(icon));
        d.setBounds(0, 0, dp(34), dp(34));
        b.setCompoundDrawables(null, d, null, null);
        b.setCompoundDrawablePadding(dp(4));
        b.setTextSize(18);
        b.setSingleLine();
        b.setPadding(dp(4), dp(8), dp(4), dp(4));
        // Nút cao thấp, rộng hẹp tùy chỗ: giữ biểu tượng và chữ sát nhau ở giữa nút.
        b.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int m, int ol, int ot, int or, int om) {
                Drawable[] at = b.getCompoundDrawables();
                if (at[0] != null) {
                    float wide = at[0].getBounds().width() + b.getCompoundDrawablePadding() + b.getPaint().measureText(b.getText().toString());
                    final int side = Math.max(dp(4), Math.round((r - l - wide) / 2));
                    if (side == b.getPaddingLeft()) return;
                    b.post(new Runnable() {
                        @Override public void run() { b.setPadding(side, 0, dp(4), 0); }
                    });
                    b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                    return;
                }
                int tall = at[1] == null ? dp(34) : at[1].getBounds().height();
                final int pad = Math.max(dp(4), (m - t - tall - dp(4) - b.getLineHeight()) / 2 - dp(4));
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
        Drawable d = Ui.icon(this, icon, Ui.hue(icon));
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

    /** Sửa một danh sách icon, hoặc trang của một ô khi pages: đổi chỗ, xóa, thêm. pool: mã và tên các nút có sẵn; app đã cài thêm được. */
    private void edit(String title, final List<String> now, final Map<String, String> pool, final int max, final String first, final boolean pages, final Saver saver) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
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
                    line.addView(text((i + 1) + ".  " + (pages ? Lang.t(now.get(i)) : slotName(now.get(i), pool)), 24, Ui.TEXT, false), new LinearLayout.LayoutParams(0, -2, 3));
                    change(line, "Lên", i > 0, new Runnable() {
                        @Override public void run() { Collections.swap(now, n, n - 1); }
                    }, saver, now, fill);
                    change(line, "Xuống", i < now.size() - 1, new Runnable() {
                        @Override public void run() { Collections.swap(now, n, n + 1); }
                    }, saver, now, fill);
                    change(line, "Xóa", !pages || now.size() > 1, new Runnable() {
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
                else addSlot(now, pool, pages, saver, fill[0]);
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

    private void addSlot(final List<String> now, Map<String, String> pool, boolean pages, final Saver saver, final Runnable fill) {
        final PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        Map<String, String> all = new LinkedHashMap<String, String>(pool);
        if (!pages) for (ResolveInfo a : apps) {
            if (!a.activityInfo.packageName.equals(getPackageName())) all.put(QuickBar.APP + a.activityInfo.packageName, "App " + a.loadLabel(pm));
        }
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text(pages ? "Thêm trang" : "Thêm nút", 32, Ui.TEXT, true));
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
            // performClick kêu thêm một tiếng chạm nữa.
            @Override public void onClick(View v) { original.callOnClick(); }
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
                send(Commands.Kind.AUTO_HOLD, Boolean.TRUE.equals(on) ? 0 : 1);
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
            .toggle("Nhớ chế độ", "Tự lưu chế độ lái và phanh tái sinh chọn lần cuối trong app, đặt lại mỗi lần bật xe khi còn ở số P.", new FormPage.Flag() {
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
            .action("Mức báo rút sạc", "", new PickNumber("Mức báo rút sạc", "%", 70, 80, 90, 100) {
                @Override int value() { return memory.chargeLevel(); }
                @Override void value(int v) { memory.chargeLevel(v); }
            }).only(new FormPage.Flag() {
                @Override public boolean get() { return memory.chargeAlert(); }
                @Override public void set(boolean v) { }
            }).custom(extras)).view;
    }

    private View recordPage() {
        final Recorder rec = Recorder.get(this);
        return form(1, 4)
            .toggle("Ghi hình", "Ghi liên tục cả bốn camera khi xe bật, cắt thành từng đoạn. Tạm dừng khi vào số R để không giành camera lùi.", new Setting() {
                @Override public boolean get() { return rec.on(); }
                @Override void save(boolean v) { rec.on(v); }
            })
            .action("Lưu vào", "Thẻ nhớ hoặc USB phải cắm sẵn. Rút ra thì dừng ghi, không tự ghi sang chỗ khác.", new Pick("Lưu vào") {
                @Override String[] names() {
                    String[] out = new String[Recorder.stores(MainActivity.this).size()];
                    for (int i = 0; i < out.length; i++) out[i] = rec.storeName(i);
                    return out;
                }
                @Override int now() { return rec.store(); }
                @Override void take(int v) { if (v != rec.store()) rec.store(v); }
                @Override public String get() { return rec.storeName(); }
            })
            .action("Độ dài mỗi đoạn", "Đoạn ngắn dễ tìm và giữ đúng lúc cần, đoạn dài ít file hơn. Áp dụng từ lần ghi sau.", new PickNumber("Độ dài mỗi đoạn", " phút", Recorder.MINUTES) {
                @Override int value() { return rec.minutes(); }
                @Override void value(int v) { rec.minutes(v); }
            })
            .action("Giới hạn dung lượng", "Đầy thì tự xóa đoạn cũ nhất. Đoạn đã giữ không bị xóa nhưng vẫn tính vào giới hạn.", new PickNumber("Giới hạn dung lượng", " GB", Recorder.LIMITS_GB) {
                @Override int value() { return Recorder.LIMITS_GB[rec.limit()]; }
                @Override void value(int v) { rec.limit(v); }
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
        LinearLayout c = sheet();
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
                    try {
                        final Drawable p = new android.graphics.drawable.BitmapDrawable(getResources(), Film.picture(e.getKey(), w, h));
                        p.setBounds(0, 0, w, h);
                        runOnUiThread(new Runnable() {
                            @Override public void run() { e.getValue().setCompoundDrawables(p, null, null, null); }
                        });
                    } catch (IOException x) {
                        // Xe hoặc app dừng giữa lúc ghi thì file thiếu phần mục lục, không xem được.
                        runOnUiThread(new Runnable() {
                            @Override public void run() { e.getValue().setText(e.getValue().getText() + "  · " + Lang.t("không xem được")); }
                        });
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
        LinearLayout c = sheet();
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

    /** Video đang xem, chỉ ở số P. */
    private Dialog playing;

    private void play(final File f) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final android.view.SurfaceView v = new android.view.SurfaceView(this) {
            // Thanh điều khiển nằm trong hộp này nên tính chỗ theo hộp, không theo màn hình.
            @Override public void getLocationOnScreen(int[] at) { getLocationInWindow(at); }
        };
        // MediaController mặc định gắn vào cửa sổ của Activity nên nằm khuất sau hộp này.
        final MediaController mc = new MediaController(new android.content.ContextWrapper(this) {
            @Override public Object getSystemService(String name) {
                return WINDOW_SERVICE.equals(name) ? d.getWindow().getWindowManager() : super.getSystemService(name);
            }
        });
        mc.setAnchorView(v);
        final Film[] film = new Film[1];
        v.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
            @Override public void surfaceCreated(android.view.SurfaceHolder h) {
                film[0] = new Film(f, h.getSurface(), new Film.Failed() {
                    @Override public void run() {
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                if (d.isShowing()) d.dismiss();
                                set(result, "Không phát được: đoạn này ghi dở do xe hoặc app dừng giữa chừng");
                            }
                        });
                    }
                });
                mc.setMediaPlayer(film[0]);
                mc.setEnabled(true);
            }
            @Override public void surfaceChanged(android.view.SurfaceHolder h, int format, int w, int height) { }
            @Override public void surfaceDestroyed(android.view.SurfaceHolder h) { if (film[0] != null) film[0].close(); }
        });
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                if (mc.isShowing()) mc.hide();
                else if (film[0] != null) mc.show();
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
                String now = film[0] == null ? null : cues.get(film[0].getCurrentPosition() / 1000);
                if (now != null) set(words, now);
                words.postDelayed(this, 500);
            }
        };
        if (!cues.isEmpty()) words.post(follow);
        else words.setVisibility(View.GONE);
        d.setContentView(box);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(android.content.DialogInterface x) {
                playing = null;
                words.removeCallbacks(follow);
                mc.hide();
                if (film[0] != null) film[0].close();
            }
        });
        playing = d;
        d.show();
        // Khung 1920x800 thu theo chiều ngang màn hình.
        d.getWindow().setLayout(dp(1800), dp(750));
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
            .toggle("Hiện camera bên và camera sau", "Rẽ bên nào hiện camera bên đó cùng camera sau, thay vì mở camera 360. Chạm vào hình để đổi kiểu ngang hoặc dọc.", new Setting() {
                @Override public boolean get() { return memory.turnSide(); }
                @Override void save(boolean v) { memory.turnSide(v); }
            }).only(turning)
            .toggle("Xe tự mở camera 360 khi xi nhan", "Tắt để xi nhan chỉ hiện camera bên và camera sau; app tự bật hai mục đó. Camera lùi và nút camera 360 vẫn như cũ.", new FormPage.Flag() {
                @Override public boolean get() { return TurnView.on(); }
                @Override public void set(final boolean v) {
                    apart("360 KHI XI NHAN", "Đang đổi", new Job() {
                        @Override public String run() {
                            String told = TurnView.set(v);
                            if (!TurnView.on()) {
                                memory.turn(true);
                                memory.turnSide(true);
                                BackgroundService.sync(MainActivity.this, memory);
                            }
                            return told;
                        }
                    });
                }
            })
            .action("Xem thử camera trái", "", label("Xem"), new Runnable() {
                @Override public void run() { trySide(true); }
            })
            .action("Xem thử camera phải", "", label("Xem"), new Runnable() {
                @Override public void run() { trySide(false); }
            })
            .view;
    }

    private static final int WARN = Color.rgb(224, 96, 80);

    /** Dùng chung cho công tắc ở trang Chế độ lái và nút ở Trang chủ, nên nút cũng hỏi trước khi tắt. */
    private final FormPage.Flag aebFlag = safety(Commands.Kind.AEB, "Tắt phanh khẩn cấp?",
                "Xe sẽ không tự phanh khi sắp va chạm với xe hoặc người phía trước. Bạn phải tự xử lý hoàn toàn. Từ nay mỗi lần bật xe, HUE-EX2 tự tắt lại khi còn ở số P, cho tới khi bạn bật lại ở đây.");

    private FormPage safetyRows(FormPage f) {
        return f.note(new FormPage.Label() {
                @Override public String get() { return "AEB đổi được cả khi đang chạy, các mục khác chỉ ở số P. Đã tắt thì mỗi lần bật xe sẽ tự tắt lại; hãy bật lại ngay sau khi hết cần."; }
            })
            .toggle("Phanh khẩn cấp tự động (AEB)", "Tự phanh khi sắp va chạm. Tắt thì xe không tự phanh nữa.", aebFlag)
            .toggle("Âm báo người đi bộ (AVAS)", "Tiếng phát ra ngoài khi xe chạy chậm để người đi bộ biết.", new FormPage.Flag() {
                @Override public boolean get() { return avas != null && avas > 0; }
                @Override public void set(boolean v) { askAvas(v); }
            })
            .toggle("Đèn dẫn đường", "Đèn pha còn sáng một lúc sau khi khóa xe (Follow Me Home).", new FormPage.Flag() {
                private Integer now() { return last == null ? null : last.guideLight(); }

                @Override public boolean get() { return now() != null && now() > 0; }

                @Override public void set(boolean v) {
                    if (now() == null) {
                        MainActivity.this.set(result, "Chưa đọc được trạng thái, không gửi lệnh");
                        return;
                    }
                    if (now() > 0) memory.guideBefore(now());
                    send(Commands.Kind.GUIDE_LIGHT, v ? memory.guideBefore() : 0);
                }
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
                perform("AVAS=" + mode, SENDING, new Job() {
                    @Override public String run() {
                        if (!commands.parkedNow()) return Talk.NOT_PARKED;
                        boolean ok = carSound.avas(mode);
                        avas = carSound.avas();
                        if (ok) memory.avasOff(!on);
                        return ok ? (on ? "Đã bật âm báo người đi bộ" : "Đã tắt âm báo người đi bộ") : "Xe không nhận lệnh";
                    }
                });
            }
        };
        if (on) go.run();
        else dialog("Tắt âm báo người đi bộ?", "Người đi bộ, trẻ em và người khiếm thị sẽ khó biết xe đang tới khi chạy chậm. "
            + "Nơi bạn ở có thể quy định xe điện phải có âm này. Từ nay mỗi lần bật xe, HUE-EX2 tự tắt lại khi còn ở số P, cho tới khi bạn bật lại ở đây.", "Vẫn tắt", go);
    }

    private View lookPage() {
        return form(5, 0)
            .action("Giao diện", "Theo xe: sáng ban ngày, tối ban đêm nếu xe tự đổi.", new Pick("Giao diện") {
                @Override String[] names() { return Look.THEMES; }
                @Override int now() { return look.theme(); }
                @Override void take(int v) {
                    look.theme(v);
                    if (Ui.stale(MainActivity.this)) rebuild();
                }
            })
            .action("Màu nút", "Màu của nút đang chọn, công tắc và chữ nổi bật.", new Pick("Màu nút") {
                @Override String[] names() { return Look.ACCENTS; }
                @Override int now() { return look.accent(); }
                @Override void take(int v) {
                    look.accent(v);
                    rebuild();
                }
            })
            .action("Nền trong suốt", "Nền nhiều màu phía sau, các thẻ trong suốt như kính. Theo hình nền xe: lấy hình nền đang đặt rồi làm mờ; hình nền động thì lấy một khung hình.", new Pick("Nền trong suốt") {
                @Override String[] names() { return Look.BACKS; }
                @Override int now() { return look.back(); }
                @Override void take(final int v) {
                    Runnable go = new Runnable() {
                        @Override public void run() {
                            look.back(v);
                            rebuild();
                        }
                    };
                    // Android đòi quyền đọc bộ nhớ mới cho lấy hình nền.
                    if (v != Backdrop.WALLPAPER || checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) go.run();
                    else {
                        afterRead = go;
                        requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 3);
                    }
                }
            })
            .action("Độ trong của thẻ", "Càng trong thì nền càng rõ, chữ khó đọc hơn.", new Pick("Độ trong của thẻ") {
                @Override String[] names() { return Look.PANES; }
                @Override int now() { return look.pane(); }
                @Override void take(int v) {
                    look.pane(v);
                    rebuild();
                }
            }).only(new FormPage.Flag() {
                @Override public boolean get() { return look.back() > 0; }
                @Override public void set(boolean v) { }
            })
            .action("Hình nền", "Ảnh tĩnh (JPG, PNG) hoặc video động không tiếng (MP4, MOV, WEBM). Chép file vào USB hoặc thư mục Download của xe rồi bấm Đổi. Video chỉ chạy khi đang ở màn hình chính.", label("Đổi"), new Runnable() {
                @Override public void run() { chooseWallpaper(); }
            })
            .action(HomePages.CARDS[0], CARD_PAGES, label("Sửa"), cardEditor(0))
            .action(HomePages.CARDS[1], CARD_PAGES, label("Sửa"), cardEditor(1))
            .action(HomePages.CARDS[2], CARD_PAGES, label("Sửa"), cardEditor(2))
            .action(HomePages.CARDS[3], CARD_PAGES, label("Sửa"), cardEditor(3))
            .action("DPI", "Cỡ chữ và nút của mọi app khác: số nhỏ thì hiện được nhiều hơn, số lớn thì to hơn. Không làm app nhanh hơn. Gốc của xe là 160.", new FormPage.Label() {
                @Override public String get() { return String.valueOf(Dpi.now(MainActivity.this)); }
            }, new Runnable() {
                @Override public void run() { chooseDpi(); }
            })
            .action("Tắt màn hình", "Màn hình đen, nhạc vẫn chạy. Chạm để sáng lại; vào số R thì tự sáng.", label("Tắt"), new Runnable() {
                @Override public void run() { ChildLock.dark(MainActivity.this); }
            })
            .action("Khóa màn hình cho trẻ em", "Chặn chạm nhưng hình vẫn hiện, kể cả camera lùi. Giữ 3 giây để mở.", label("Khóa"), new Runnable() {
                @Override public void run() { lockScreen(); }
            }).view;
    }

    private static final String CARD_PAGES = "Trang chủ: chọn và xếp các trang vuốt được trong ô này. Trang đầu hiện sẵn.";

    private Runnable cardEditor(final int card) {
        return new Runnable() {
            @Override public void run() { editCard(card); }
        };
    }

    private View lightPage() {
        FormPage.Flag lamps = new FormPage.Flag() {
            @Override public boolean get() { return memory.bright(); }
            @Override public void set(boolean v) { }
        };
        return form(5, 1)
            .toggle("Độ sáng theo đèn pha", "Đổi độ sáng màn hình khi đèn pha bật hoặc tắt. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.bright(); }
                @Override void save(boolean v) { memory.bright(v); }
            })
            .action("Độ sáng ban ngày", "Khi đèn pha tắt. Chọn là thấy ngay.", brightness("Độ sáng ban ngày", false)).only(lamps)
            .action("Độ sáng ban đêm", "Khi đèn pha bật. Chọn là thấy ngay.", brightness("Độ sáng ban đêm", true)).only(lamps)
            .toggle("Tự bật đèn viền theo đèn pha", "Đèn pha bật (trời tối) thì bật đèn viền, tắt thì tắt. Đèn viền là lệnh xe nên chỉ đổi khi xe ở số P.", new Setting() {
                @Override public boolean get() { return memory.ambientAuto(); }
                @Override void save(boolean v) { memory.ambientAuto(v); }
            })
            .toggle("Đèn viền theo chế độ lái", "Để xe tự đổi đèn viền theo chế độ lái.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.AMBIENT_DRIVE)); }
                @Override public void set(boolean v) { send(Commands.Kind.AMBIENT_DRIVE, v ? 1 : 0); }
            })
            .toggle("Đèn viền theo điều hòa", "Để xe tự đổi đèn viền theo nhiệt độ điều hòa.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.AMBIENT_HVAC)); }
                @Override public void set(boolean v) { send(Commands.Kind.AMBIENT_HVAC, v ? 1 : 0); }
            }).view;
    }

    private Pick brightness(String title, final boolean night) {
        return new PickNumber(title, "%", 10, 20, 30, 40, 50, 60, 70, 80, 90, 100) {
            @Override int value() { return memory.brightness(night); }
            @Override void value(int v) {
                memory.brightness(night, v);
                BackgroundService.bright(MainActivity.this, memory, night);
            }
        };
    }

    private void backdrop() { Backdrop.put(this, ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0)); }

    /** Nền trong suốt lấy theo hình nền xe thì đổi theo ngay. */
    private String wallpaperDone(String told) {
        runOnUiThread(new Runnable() {
            @Override public void run() { if (!isDestroyed()) backdrop(); }
        });
        return told;
    }

    private void chooseWallpaper() {
        choose("Hình nền", new String[]{"Ảnh tĩnh", "Video động", "Hình nền gốc của xe"}, -1, new Choice() {
            @Override public void take(int v) {
                if (v == 0) findWallpapers();
                else if (v == 1) find("Đang tìm video", "Không thấy video trong USB hoặc Download", "Chọn video", new Taker() {
                    @Override public void take(final File f) {
                        apart("HÌNH NỀN ĐỘNG", "Đang đổi hình nền", new Job() {
                            @Override public String run() { return wallpaperDone(MovingWallpaper.choose(getApplicationContext(), f)); }
                        });
                    }
                }, MovingWallpaper.ENDS);
                else apart("HÌNH NỀN GỐC", "Đang đổi hình nền", new Job() {
                    @Override public String run() { return wallpaperDone(MovingWallpaper.factory(getApplicationContext())); }
                });
            }
        });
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
                                    return wallpaperDone("Đã đổi hình nền");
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
        FormPage f = form(5, 2);
        for (final HomeCards.Kind k : HomeCards.Kind.values()) {
            f.toggle("Widget " + k.label.toLowerCase(Locale.ROOT), CARD_ABOUT[k.ordinal()], new Setting() {
                @Override public boolean get() { return look.card(k); }
                @Override void save(boolean v) { look.card(k, v); }
            });
        }
        f.info("Độ trong suốt của widget", "100% chỉ còn chữ và biểu tượng, 0% là nền kín.").custom(clearLine());
        return f.toggle("Hiện widget trên mọi app", "Tắt: mọi widget chỉ hiện ở màn hình chính của xe, mở app khác là tự ẩn.", new Setting() {
                @Override public boolean get() { return look.everywhere(); }
                @Override void save(boolean v) { look.everywhere(v); }
            })
            .toggle("Widget số và tốc độ", "Hiện số, tốc độ, pin và quãng đường. Chạm để mở HUE-EX2.", new Setting() {
                @Override public boolean get() { return look.widget(); }
                @Override void save(boolean v) { look.widget(v); }
            })
            .action("Cỡ widget", "Áp dụng cho widget số và tốc độ.", new Pick("Cỡ widget") {
                @Override String[] names() { return Look.SIZE_NAMES; }
                @Override int now() { return look.size(); }
                @Override void take(int v) {
                    look.size(v);
                    BackgroundService.sync(MainActivity.this, memory);
                }
            }).only(new FormPage.Flag() {
                @Override public boolean get() { return look.widget(); }
                @Override public void set(boolean v) { }
            })
            .toggle("Khóa vị trí widget", "Tránh kéo nhầm khi chạm lúc đang lái.", new Setting() {
                @Override public boolean get() { return look.locked(); }
                @Override void save(boolean v) { look.locked(v); }
            })
            .action("Vị trí", "Kéo widget để dời. Bấm để đưa mọi widget về chỗ ban đầu.", label("Về chỗ cũ"), new Runnable() {
                @Override public void run() {
                    look.cardsBack();
                    BackgroundService.sync(MainActivity.this, memory);
                }
            })
            .note(label("Mọi widget tự ẩn khi HUE-EX2 đang mở và khi vào số R.")).view;
    }

    /** Widget đang ẩn khi mở app nên cần chỗ xem thử, trên nền nhiều màu như hình nền. */
    private View clearLine() {
        final TextView sample = text("22°", 30, Ui.TEXT, true);
        sample.setGravity(Gravity.CENTER);
        Ui.shadow(sample);
        final Runnable apply = new Runnable() {
            @Override public void run() { BackgroundService.sync(MainActivity.this, memory); }
        };
        Slide see = new Slide("sun", "Độ trong suốt của widget") {
            @Override void moved(int v) {
                look.clear(v);
                set(level, v + "%");
                sample.setBackground(Ui.glass(MainActivity.this, v));
                bar.removeCallbacks(apply);
                bar.postDelayed(apply, 400);
            }
        };
        see.bar.setMax(100);
        see.bar.setProgress(look.clear());
        set(see.level, look.clear() + "%");
        sample.setBackground(Ui.glass(this, look.clear()));
        FrameLayout wall = new FrameLayout(this);
        GradientDrawable colors = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF2B6CB0, 0xFF8E9BD8, 0xFFE8B27A});
        colors.setCornerRadius(dp(16));
        wall.setBackground(colors);
        wall.addView(sample, new FrameLayout.LayoutParams(dp(150), dp(56), Gravity.CENTER));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(dp(240), dp(80));
        right.leftMargin = dp(20);
        see.line.addView(wall, right);
        return see.line;
    }

    private void chooseDpi() {
        if (last == null || !last.parked()) {
            dialog("DPI", "Chỉ đổi DPI khi xe ở số P và đứng yên.", null, null);
            return;
        }
        String[] names = new String[Dpi.STEPS.length];
        int current = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = String.valueOf(Dpi.STEPS[i]);
            if (Dpi.STEPS[i] == Dpi.now(this)) current = i;
        }
        choose("DPI", names, current, new Choice() {
            @Override public void take(int i) {
                if (Dpi.STEPS[i] == Dpi.now(MainActivity.this)) return;
                String error = Dpi.attempt(MainActivity.this, Dpi.STEPS[i]);
                if (error != null) dialog("DPI", error, null, null);
                else pager.postDelayed(new Runnable() {
                    @Override public void run() { if (visible) askDpi(); }
                }, 1500);
            }
        });
    }

    private boolean askingDpi;

    /** Đổi DPI có thể dựng lại màn hình nên hỏi ở onResume, và hỏi sau 1,5 giây nếu màn hình không dựng lại. */
    private void askDpi() {
        if (Dpi.left() == 0 || askingDpi) return;
        askingDpi = true;
        dialog("Giữ DPI này?", "Không bấm Giữ thì sau 15 giây tự về mức cũ.", "Giữ", new Runnable() {
            @Override public void run() { Dpi.keep(); }
        });
        pager.postDelayed(new Runnable() {
            @Override public void run() { askingDpi = false; }
        }, Dpi.left());
    }

    /** Cùng thứ tự với HomeCards.Kind. */
    private static final String[] CARD_ABOUT = {"Nhiệt độ, hướng gió, sấy kính, gió trong.", "Tăng giảm quạt.", "Âm lượng nhạc của xe.", "Tên bài, bài trước, phát hoặc dừng, bài sau.",
        "Giờ to, thứ và ngày.", "Nhiệt độ bên ngoài xe.", "Phần trăm pin và số km còn đi được.", "Tăng giảm độ sáng màn hình.",
        "Eco, Comfort, Sport.", "Thấp, Vừa, Cao.", "Đóng, hé hoặc mở cả bốn kính, bấm là chạy ngay.", "Camera 360, hai app, nói, ứng dụng, tắt màn hình, khóa trẻ em."};

    private View barPage() {
        return form(5, 3)
            .toggle("Thanh trên", "Phủ lên thanh trạng thái gốc: Wi-Fi, Bluetooth và USB của xe sẽ bị che.", barFlag(QuickBar.TOP))
            .action("Icon thanh trên", "Thêm, xóa, xếp lại.", label("Sửa"), barEdit(QuickBar.TOP, "Icon thanh trên"))
            .toggle("Thanh dưới", "Phủ lên thanh gốc dưới màn hình. Điều hòa, quạt, âm lượng hiện số, bấm mũi tên để chỉnh, bấm vào số nhiệt độ để bật tắt.", barFlag(QuickBar.BOTTOM))
            .action("Icon thanh dưới", "Thêm, xóa, xếp lại. Thêm được cả app đã cài.", label("Sửa"), barEdit(QuickBar.BOTTOM, "Icon thanh dưới"))
            .info("Mở bảng điều khiển của xe", "Vuốt từ thanh trên xuống như bình thường, không cần ẩn thanh.")
            .info("Cần dùng thanh gốc", "Bấm mũi tên ở đầu thanh để ẩn thanh và dùng thanh gốc; bấm mũi tên nhỏ ở góc để hiện lại. Mỗi lần mở HUE-EX2, cả hai thanh tự bật lại.")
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
                edit(title, look.icons(which), pool, QuickBar.MAX, QuickBar.DEFAULTS[which], false, new Saver() {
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
                set(result, picture ? "Có hình. Chạm vào hình để đổi kiểu ngang, dọc; bấm ✕ để đóng" : "Không xem được: " + why);
                final String told = "Xem thử camera " + (left ? "trái: " : "phải: ") + (picture ? "có hình" : why);
                log.add(stamp("HH:mm:ss") + " " + told);
                // Đọc logcat lâu, không để chặn việc đọc xe.
                new Thread(new Runnable() {
                    @Override public void run() { CameraLog.save(getApplicationContext(), told); }
                }, "camera-log").start();
            }
        });
    }

    private void climateRows(FormPage f) {
        // Không nằm trên trang: chỉ để phím tắt ở Trang chủ bấm hộ.
        ac = button("A/C");
        defrostFront = button("Sấy kính trước");
        flip(ac, Commands.Kind.AC);
        flip(defrostFront, Commands.Kind.FRONT_DEFROST);
        f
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
            .action("Đổi hướng gió sau mỗi", "", new PickNumber("Đổi hướng gió sau mỗi", " phút", 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20) {
                @Override int value() { return memory.ventMinutes(); }
                @Override void value(int v) { memory.ventMinutes(v); }
            }).only(new FormPage.Flag() {
                @Override public boolean get() { return memory.ventCycle(); }
                @Override public void set(boolean v) { }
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
        // Không nằm trên trang: hình xe, nút ở Trang chủ và giọng nói bấm hộ.
        hood = button("Mở cốp trước");
        trunk = button("Mở cốp sau");
        closeAll = button("Đóng hết kính");
        LinearLayout c = new LinearLayout(this);
        leave = control(c, "Rời xe: đóng kính, tắt điều hòa, dừng nhạc");
        ask(hood, "Mở cốp trước?", "Cốp trước phải đóng lại bằng tay.", "Mở", run(Commands.Kind.HOOD, 1));
        ask(trunk, "Mở cốp sau?", "Kiểm tra phía sau xe không có người và đủ khoảng trống.", "Mở", run(Commands.Kind.TRUNK, 1));
        window(closeAll, Commands.Kind.WINDOWS, 0);
        ask(leave, "Rời xe?", "Đóng cả bốn kính, tắt điều hòa và dừng nhạc. " + PINCH
            + " Không để người hay thú nuôi lại trong xe. Nút này không khóa cửa.", "Rời xe", new Runnable() {
                @Override public void run() { leaveCar(); }
            });
        f.custom(c)
            .toggle("Mở cửa tự hé kính", "Mở cửa nào thì hé kính cửa đó để đóng cửa nhẹ hơn, đóng cửa xong thì kéo kính lên ngay. Chỉ khi xe ở số P và đứng yên. Không hỏi xác nhận: cẩn thận tay khi kính kéo lên.", new Setting() {
                @Override public boolean get() { return memory.doorVent(); }
                @Override void save(boolean v) { memory.doorVent(v); }
            })
            .toggle("Âm báo khi khóa xe", "Bật, tắt tiếng bíp khi khóa xe.", new FormPage.Flag() {
                @Override public boolean get() { return Boolean.TRUE.equals(last == null ? null : last.flag(Signals.LOCK_SOUND)); }
                @Override public void set(boolean v) { send(Commands.Kind.LOCK_SOUND, v ? 1 : 0); }
            });
    }

    /** Chọn, nghe thử âm thanh riêng khi bật hoặc tắt xe. */
    private void soundRows(FormPage f, final String which, final String title, String hint) {
        FormPage.Flag chosen = new FormPage.Flag() {
            @Override public boolean get() { return LockSound.chosen(MainActivity.this, which); }
            @Override public void set(boolean v) { }
        };
        f.action(title, hint, new FormPage.Label() {
            @Override public String get() { return LockSound.chosen(MainActivity.this, which) ? memory.soundName(which) : "Chọn file"; }
        }, new Runnable() {
            @Override public void run() { chooseSound(which, title); }
        });
        if (which.equals(LockSound.OFF)) f.action("Phát âm thanh tắt xe ra", "Loa ngoài là loa của âm báo người đi bộ.", new Pick("Phát âm thanh tắt xe ra") {
            @Override String[] names() { return new String[]{"Loa trong xe", "Loa ngoài"}; }
            @Override int now() { return memory.lockOutside() ? 1 : 0; }
            @Override void take(int v) { memory.lockOutside(v == 1); }
        }).only(chosen);
        f.action(which.equals(LockSound.OFF) ? "Nghe thử âm thanh tắt xe" : "Nghe thử âm thanh bật xe", "", label("Nghe thử"), new Runnable() {
            @Override public void run() {
                apart("NGHE THỬ " + which, "Đang phát", new Job() {
                    @Override public String run() { return LockSound.play(getApplicationContext(), which); }
                });
            }
        }).only(chosen);
    }

    private void chooseSound(final String which, String title) {
        final Runnable look = new Runnable() {
            @Override public void run() {
                find("Đang tìm file âm thanh", "Không thấy file âm thanh trong USB hoặc Download", "Chọn âm thanh", new Taker() {
                    @Override public void take(final File f) {
                        apart("ÂM THANH " + which, "Đang đọc file", new Job() {
                            @Override public String run() { return LockSound.choose(getApplicationContext(), which, f); }
                        });
                    }
                }, LockSound.ENDS);
            }
        };
        if (!LockSound.chosen(this, which)) {
            look.run();
            return;
        }
        choose(title, new String[]{"Chọn file khác", "Không dùng"}, -1, new Choice() {
            @Override public void take(int v) {
                if (v == 0) look.run();
                else LockSound.clear(MainActivity.this, which);
                refreshForms();
            }
        });
    }

    private void window(Button b, final Commands.Kind kind, final int value) {
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(kind, value); }
        });
    }

    private View musicPage() {
        FormPage f = form(2, 1);
        soundRows(f, LockSound.START, "Âm thanh khi bật xe", "Lời chào của bạn, phát ở loa trong xe vài giây sau khi bật xe. File mp3, m4a, wav, ogg; tối đa 10 giây. Chép file vào USB hoặc thư mục Download.");
        soundRows(f, LockSound.OFF, "Âm thanh khi tắt xe", "Phát khi xe tắt nguồn ở số P. Tiếng bíp khóa xe có công tắc riêng ở Lái xe › Cửa và kính.");
        return backupRows(f
            .toggle("Dừng nhạc khi mở cửa", "Chỉ khi xe đứng yên. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.doorPause(); }
                @Override void save(boolean v) { memory.doorPause(v); }
            })
            .toggle("Giới hạn âm lượng lúc khởi động", "Giảm xuống mức dưới đây khi bật xe, không bao giờ tăng. " + sapo(), new Setting() {
                @Override public boolean get() { return memory.cap(); }
                @Override void save(boolean v) { memory.cap(v); }
            })
            .action("Mức tối đa lúc khởi động", "", new PickNumber("Mức tối đa lúc khởi động", "%", 20, 25, 30, 35, 40, 45, 50, 55, 60) {
                @Override int value() { return memory.capPercent(); }
                @Override void value(int v) { memory.capPercent(v); }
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
            .action("Khôi phục EQ", "Bản sao tự tạo mỗi khi bạn đổi EQ. Bấm để thay mức đang chỉnh và ba chỗ lưu bằng bản sao gần nhất.", label("Khôi phục"), new Runnable() {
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
            + "Luôn Siri: app bỏ qua mọi kiểu bấm nút mic. Luôn HUE-EX2: kể cả khi có CarPlay, nút không gọi Siri nữa; Android Auto vẫn có thể gọi trợ lý cùng lúc.", new Pick("Nút mic dùng cho") {
                @Override String[] names() { return WheelStore.MIC_MODES; }
                @Override int now() { return wheel.micMode(); }
                @Override void take(int v) { wheel.micMode(v); }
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

    /** Mục có nhiều lựa chọn: nút hiện lựa chọn đang dùng, bấm là hiện cả danh sách để chọn thẳng, không phải bấm nhiều lần. */
    private abstract class Pick implements FormPage.Label, Runnable {
        private final String title;

        Pick(String title) { this.title = title; }

        abstract String[] names();
        abstract int now();
        abstract void take(int v);

        @Override public String get() {
            int i = now();
            return i < 0 ? "Chọn" : names()[i];
        }

        @Override public void run() {
            choose(title, names(), now(), new Choice() {
                @Override public void take(int v) { Pick.this.take(v); }
            });
        }
    }

    /** Lựa chọn là một trong các số cho sẵn. */
    private abstract class PickNumber extends Pick {
        private final int[] all;
        private final String unit;

        PickNumber(String title, String unit, int... all) {
            super(title);
            this.unit = unit;
            this.all = all;
        }

        abstract int value();
        abstract void value(int v);

        @Override String[] names() {
            String[] out = new String[all.length];
            for (int i = 0; i < out.length; i++) out[i] = all[i] + unit;
            return out;
        }
        @Override int now() {
            for (int i = 0; i < all.length; i++) if (all[i] == value()) return i;
            return -1;
        }
        @Override void take(int v) { value(all[v]); }
        @Override public String get() { return value() + unit; }
    }

    private void choose(String title, String[] names, int current, final Choice choice) {
        if (isFinishing() || isDestroyed()) return;
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        ((GradientDrawable) c.getBackground()).setStroke(dp(2), Ui.BUTTON);
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout rows = column();
        ScrollView box = new ScrollView(this);
        box.addView(rows);
        c.addView(box, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout line = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                rows.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            final int v = i;
            Button b = control(line, names[i]);
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            paint(b, i == current, true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    d.dismiss();
                    choice.take(v);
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
            .action("Khi mất mạng", "Bộ A: nghe được câu bất kỳ, chịu ồn tốt hơn, nên dùng. Bộ B: chỉ nghe được các câu lệnh xe có sẵn, không nghe được tên app và tên cài đặt. Mỗi bộ tải một lần khoảng 38 MB.", new Pick("Khi mất mạng") {
                @Override String[] names() { return Offline.NAMES; }
                @Override int now() { return memory.offline(); }
                @Override void take(final int v) {
                    memory.offline(v);
                    if (v == 0 || Apps.installed(MainActivity.this, Offline.pkg(v))) return;
                    download("bộ nghe ngoại tuyến", new Job() {
                        @Override public String run() { return Offline.install(getApplicationContext(), v); }
                    });
                }
                @Override public String get() {
                    int v = memory.offline();
                    int p = v == 0 ? -1 : Shop.progress(Offline.pkg(v));
                    return p >= 0 ? "Đang tải " + p + "%" : v == 0 || Apps.installed(MainActivity.this, Offline.pkg(v)) ? Offline.NAMES[v] : "Chưa tải được, bấm chọn lại";
                }
            })
            .action("Nghe thử", "Không nghe thấy thì đổi kênh phát bên dưới.", label("Nghe thử"), new Runnable() {
                @Override public void run() { speaker.test(); }
            })
            .action("Giọng tiếng Việt", "Chọn là nghe thử ngay. Đọc bằng máy chủ của Google nên xe cần có Internet.", new Pick("Giọng tiếng Việt") {
                @Override String[] names() { return speaker.voiceNames(); }
                @Override int now() { return speaker.voiceNow(); }
                @Override void take(int v) { speaker.voice(v); }
                @Override public String get() { return speaker.voiceName(); }
            })
            .action("Kênh phát", "Mỗi kênh có âm lượng riêng trên xe. Chọn là nghe thử ngay.", new Pick("Kênh phát") {
                @Override String[] names() { return Speaker.CHANNELS; }
                @Override int now() { return speaker.channel(); }
                @Override void take(int v) { speaker.channel(v); }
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
        return f.toggle("CarPlay không dây", "Bật: xe phát Hotspot, rời Wi-Fi rồi nối iPhone, mỗi lần bật xe cũng vậy; chờ 10 phút không thấy thì về Wi-Fi. Tắt: xe dùng Wi-Fi. Bạn tự vào Wi-Fi thì xe thôi nối; tắt Wi-Fi là xe nối lại.", new Setting() {
            @Override public boolean get() { return memory.wireless(); }
            @Override void save(boolean v) { wireless(v); }
        })
            .action("Điện thoại ưu tiên", "Dùng cho CarPlay không dây. Tự động: gọi máy nối lần cuối trước. Chọn một máy: chờ máy đó trước, không thấy mới nối máy khác.", new FormPage.Label() {
                @Override public String get() {
                    String name = memory.favorite().length() == 0 ? null : WirelessCarPlay.phones(MainActivity.this).get(memory.favorite());
                    return name == null ? "Tự động" : name;
                }
            }, new Runnable() {
                @Override public void run() { choosePhone(); }
            })
            .action("Nối Bluetooth cho CarPlay không dây", "Làm trước khi bật: nối Bluetooth iPhone với xe, bật Wi-Fi trên iPhone.", label("Mở Bluetooth"), new Runnable() {
                @Override public void run() { settings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS); }
            })
            .action("Khởi động lại CarPlay", "Khi màn hình đen, không nối được iPhone hoặc mất tiếng.", label("Khởi động lại"), new Runnable() {
                @Override public void run() { restartPhone(Phone.CARPLAY); }
            })
            .action("Mở Android Auto", "", label("Mở"), new Runnable() {
                @Override public void run() { openApp(Phone.AUTO); }
            })
            .action("Khởi động lại Android Auto", "Khi màn hình đen, không nối được điện thoại hoặc mất tiếng.", label("Khởi động lại"), new Runnable() {
                @Override public void run() { restartPhone(Phone.AUTO); }
            })
            .view;
    }

    /** Các điện thoại đã nối, chọn một máy ưu tiên hoặc để tự động. */
    private void choosePhone() {
        final Map<String, String> all = WirelessCarPlay.phones(this);
        final List<String> at = new ArrayList<String>(all.keySet());
        final List<String> names = new ArrayList<String>(all.values());
        names.add(0, "Tự động");
        if (!memory.phones().isEmpty()) names.add("Quên các máy đã nhớ");
        choose(at.isEmpty() ? "Chưa có điện thoại nào, hãy nối Bluetooth trước" : "Điện thoại ưu tiên", names.toArray(new String[0]), at.indexOf(memory.favorite()) + 1, new Choice() {
            @Override public void take(int v) {
                if (v > at.size()) memory.phones(new LinkedHashMap<String, String>());
                memory.favorite(v == 0 || v > at.size() ? "" : at.get(v - 1));
            }
        });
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
        // Bản cũ cho chọn Tắt: người đã chọn thì vẫn giữ là không mở gì.
        return s.length() == 0 ? "Không mở" : s.equals(Memory.PAIR) ? "Mở 2 app" : s.equals(Memory.OWN) ? "HUE-EX2" : Phone.isProjection(s) ? Phone.name(s) : appName(s);
    }

    private void start(String what) {
        memory.startApp(what);
        BackgroundService.sync(this, memory);
        refreshForms();
    }

    private void chooseStart() {
        String s = memory.startApp();
        choose("Tự mở app khi bật xe", new String[]{"HUE-EX2", "Mở 2 app", "App khác"}, s.length() == 0 ? -1 : s.equals(Memory.OWN) ? 0 : s.equals(Memory.PAIR) ? 1 : 2, new Choice() {
            @Override public void take(int v) {
                if (v == 0) start(Memory.OWN);
                else if (v == 1) {
                    start(Memory.PAIR);
                    // Chưa chọn cặp app hoặc chưa bật cửa sổ tự do thì lúc bật xe sẽ không mở được.
                    if (memory.left().length() == 0 || memory.right().length() == 0) pickPair();
                    else if (!SplitWindows.enabled(MainActivity.this)) openPair();
                } else pick("Tự mở app khi bật xe", null, new Picked() {
                    @Override public void take(String pkg) { start(pkg); }
                }, Phone.CARPLAY, Phone.AUTO);
            }
        });
    }

    private View generalPage() {
        FormPage.Flag withCar = new FormPage.Flag() {
            @Override public boolean get() { return memory.autoStart(); }
            @Override public void set(boolean v) { }
        };
        return form(6, 0)
            .toggle("Khởi động cùng xe", "Tắt thì lúc bật xe không tự mở app; thanh trên, thanh dưới, widget, nút vô lăng và các việc tự động chờ tới khi bạn mở HUE-EX2. Mạng và Bluetooth vẫn tự bật.", new Setting() {
                @Override public boolean get() { return memory.autoStart(); }
                @Override void save(boolean v) { memory.autoStart(v); }
            })
            .action("Tự mở app khi bật xe", "Hiện ra sau khoảng 10 giây, không mở khi đang ở số R. CarPlay nối xong thì tự hiện lên trên.", new FormPage.Label() {
                @Override public String get() { return startName(); }
            }, new Runnable() {
                @Override public void run() { chooseStart(); }
            }).only(withCar)
            .action("Tự mở mạng khi bật xe", "Chọn một trong hai, Bluetooth thì luôn tự bật. CarPlay: phát Hotspot và nối CarPlay không dây với iPhone ngay khi bật xe, rớt thì tự nối lại. Đổi là chuyển ngay.", new Pick("Tự mở mạng khi bật xe") {
                @Override String[] names() { return new String[]{"Wi-Fi", "CarPlay"}; }
                @Override int now() { return memory.wireless() ? 1 : 0; }
                @Override void take(int v) {
                    if (v == now()) return;
                    wireless(v == 1);
                    refreshForms();
                }
            })
            .action("Ngôn ngữ", "Language of this app. Lệnh giọng nói và giọng đọc vẫn là tiếng Việt.", new Pick("Ngôn ngữ") {
                @Override String[] names() { return new String[]{"Tiếng Việt", "English"}; }
                @Override int now() { return look.english() ? 1 : 0; }
                @Override void take(int v) {
                    if (v == now()) return;
                    look.english(v == 1);
                    reload();
                }
            })
            .action("Phiên bản đang dùng", "Bấm để xem có gì mới.", label(updater.current()), new Runnable() {
                @Override public void run() { dialog("Có gì mới trong " + updater.current(), NEWS, null, null); }
            })
            .toggle("Tự cập nhật", "Tải bản mới từ GitHub, chỉ cài khi xe ở số P và đứng yên.", new Setting() {
                @Override public boolean get() { return updater.auto(); }
                @Override void save(boolean v) { updater.auto(v); }
            })
            .toggle("Tự lên ver 2", "Ver 2 có giao diện mới giống cài đặt gốc của xe, miễn phí. Tắt để ở lại ver 1; đã lên ver 2 thì không quay về ver 1.", new Setting() {
                @Override public boolean get() { return updater.follow(); }
                @Override void save(boolean v) { updater.follow(v); }
            })
            .action("Kiểm tra bản mới", "github.com/" + Updater.REPO, label("Kiểm tra"), new Runnable() {
                @Override public void run() { checkUpdate(); }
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
                apart("CÀI ĐỦ TÍNH NĂNG", "Đang cài, app lớn mất vài phút", new Job() {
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
        dialog("Cài đủ tính năng", lacking(missing) + "\n\n" + Lang.t("Tải ở Ứng dụng › Kho app khi xe có mạng."), "Mở Kho app", new Runnable() {
            @Override public void run() { pager.open(SHOP); }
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
        if (isFinishing() || isDestroyed()) return;
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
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
        return form(4, 2)
            .action("App đã cài thêm", "Mở, dừng hoặc gỡ từng app. App gốc của xe không nằm trong danh sách.", label("Xem"), new Runnable() {
                @Override public void run() { manage(); }
            })
            .toggle("Tự làm máy nhẹ", "App cài thêm đã rời màn hình khoảng 1 phút mà không phát tiếng thì tự dừng, để app đang xem mượt hơn. Giữ lại app đang phát nhạc, Vietmap, Waze và Google.", new Setting() {
                @Override public boolean get() { return memory.smooth(); }
                @Override void save(boolean v) { memory.smooth(v); }
            })
            .toggle("Giữ nhạc và dẫn đường chạy nền", "Xe tự đóng app cài thêm sau 30 giây ở nền, kể cả khi đang phát nhạc. Bật để xe không đóng SmartTube, Metrolist, Spotify, Vietmap, Waze... Màn hình chính của xe mở lại một lần.", new FormPage.Flag() {
                @Override public boolean get() { return Apps.keptAlive(); }
                @Override public void set(final boolean v) {
                    perform("GIỮ APP CHẠY NỀN", "Đang đổi", new Job() {
                        @Override public String run() { return Apps.keepAlive(getApplicationContext(), v); }
                    });
                }
            })
            .note(label("Dừng mọi app chạy ngầm: phím tắt ở Trang chủ.")).view;
    }

    private void stopApps() {
        dialog("Dừng mọi app cài thêm?", "Nhạc hoặc chỉ đường đang chạy trong các app này sẽ tắt.", "Dừng hết", new Runnable() {
            @Override public void run() {
                perform("DỪNG APP", "Đang dừng app", new Job() {
                    @Override public String run() { return Apps.stopAll(getApplicationContext()); }
                });
            }
        });
    }

    private View shopPage() {
        FormPage f = form(4, 3);
        f.note(new FormPage.Label() {
            @Override public String get() {
                lookShop();
                return "Bấm Tải là app tự tải và tự cài. App lớn mất vài phút, nên dùng Wi-Fi.";
            }
        });
        for (String[] app : Shop.APPS) shopRow(f, app);
        return installRows(f).view;
    }

    private boolean lookingShop;

    /** Trang kho đang mở: lấy hình và số phiên bản mới nhất trên luồng nền. */
    private void lookShop() {
        if (lookingShop) return;
        lookingShop = true;
        new Thread("kho-app-hinh") {
            @Override public void run() {
                final boolean fresh = Shop.look(getApplicationContext());
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (fresh) refreshForms();
                        lookingShop = false;
                    }
                });
            }
        }.start();
    }

    private void shopRow(FormPage f, final String[] app) {
        final String pkg = app[2];
        f.action(app[0], app[1], new FormPage.Label() {
            @Override public String get() {
                int done = Shop.progress(app);
                return done >= 0 ? done + "%" : !Shop.installed(MainActivity.this, app) ? "Tải" : Shop.stale(MainActivity.this, app) ? "Cập nhật" : "Mở";
            }
        }, new Runnable() {
            @Override public void run() {
                if (Shop.progress(app) >= 0) set(result, "Đang tải " + app[0]);
                else if (Shop.installed(MainActivity.this, app) && !Shop.stale(MainActivity.this, app)) openApp(pkg);
                else askShop(app);
            }
        }).detail(new FormPage.Picture() {
            @Override public android.graphics.drawable.Drawable get() { return Shop.icon(MainActivity.this, pkg); }
        }, new FormPage.Label() {
            @Override public String get() { return Shop.version(MainActivity.this, app); }
        }, new FormPage.Shade() {
            @Override public int get() {
                return Shop.progress(app) >= 0 ? 0 : !Shop.installed(MainActivity.this, app) ? Ui.RED : Shop.stale(MainActivity.this, app) ? 0xFFE8850C : Ui.GREEN;
            }
        });
    }

    private void askShop(final String[] app) {
        boolean swap = Shop.WAZE.equals(app[2]) && Apps.installed(this, Shop.WAZE) && !Shop.installed(this, app);
        dialog("Cài " + app[0] + "?", swap ? "Đang có bản Waze khác. HUE-EX2 tải xong sẽ gỡ bản đó rồi cài bản này, bạn phải đăng nhập và chỉnh lại trong Waze."
            : Shop.SETTINGS.equals(app[2]) ? "App này có quyền hệ thống. Đổi nhầm mạng, quyền hoặc xóa dữ liệu app gốc có thể làm đầu xe lỗi. Đừng bấm đặt lại về mặc định. Không thích thì gỡ ở Quản lý app."
            : app[3].length() == 0 ? "Tải từ kho APKPure. HUE-EX2 kiểm tra đúng chữ ký của hãng rồi mới cài."
            : Shop.modded(app) ? "Bản do cộng đồng sửa, không phải của hãng. HUE-EX2 chỉ cài đúng file đã kiểm tra." : "Tải thẳng từ trang chính thức của app. HUE-EX2 kiểm tra chữ ký rồi mới cài.", "Cài", new Runnable() {
                @Override public void run() { shop(app); }
            });
    }

    private void shop(final String[] app) {
        result.postDelayed(new Runnable() {
            @Override public void run() {
                refreshForms();
                if (Shop.progress(app) >= 0) result.postDelayed(this, 1000);
            }
        }, 1000);
        download(app[0], new Job() {
            @Override public String run() { return Shop.install(getApplicationContext(), app[2], app[3], app[4]); }
        });
    }

    private static final Object SLOW = new Object();

    /** Việc chờ lâu (tải, nối điện thoại, cài app): lần lượt trên luồng riêng để luồng đọc xe và các nút không phải đợi. */
    private void apart(final String name, String waiting, final Job job) {
        final boolean aloud = speak;
        speak = false;
        set(result, waiting);
        new Thread("viec-lau") {
            @Override public void run() {
                String told;
                synchronized (SLOW) {
                    try {
                        told = job.run();
                    } catch (RuntimeException e) {
                        told = "Lỗi: " + e;
                    }
                }
                final String said = told;
                log.add(stamp("HH:mm:ss") + " " + name + ": " + said);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (aloud && !isDestroyed()) answer(said);
                        else MainActivity.set(result, said);
                    }
                });
            }
        }.start();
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
                }
            });
            set(result, status == android.content.pm.PackageInstaller.STATUS_SUCCESS ? (gone ? "Đã gỡ app" : "Cài xong") : (gone ? "Gỡ" : "Cài") + " không thành công: " + msg);
        }
    };

    private void search() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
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
        for (final Map.Entry<String, Act> e : shortcuts.entrySet()) {
            if (!Find.matches(q, e.getKey()) && !Find.matches(q, Lang.t(e.getKey()))) continue;
            n++;
            TextView t = text(e.getKey() + "\nPhím tắt", 24, Ui.TEXT, false);
            t.setPadding(dp(20), dp(14), dp(20), dp(14));
            t.setBackground(Ui.shape(this, Ui.BUTTON, Ui.RADIUS));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.dismiss();
                    if (e.getValue().original != null) e.getValue().original.callOnClick();
                    else e.getValue().go.run();
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(8);
            list.addView(t, p);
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
        dialog("Cài bản " + r.version + "?", (Updater.two(r.version) ? "Ver 2 có giao diện mới và miễn phí, không công khai mã nguồn. Cài đặt được giữ, trừ màu, nền và cách xếp Trang chủ, nhưng đã lên thì không quay về ver 1. " : "") + "App sẽ tải bản mới từ GitHub, tự đóng trong lúc cài rồi chạy lại. Chỉ cài khi xe ở số P và đứng yên.", "Cài", new Runnable() {
            @Override public void run() {
                if (last == null || !last.parked()) {
                    set(result, Talk.NOT_PARKED);
                    return;
                }
                apart("CẬP NHẬT " + r.version, "Đang tải bản " + r.version, new Job() {
                    @Override public String run() {
                        String bad;
                        try {
                            bad = updater.prepare(r);
                        } catch (java.io.IOException e) {
                            bad = "Không cập nhật được: " + e.getMessage();
                        }
                        // Tải mất vài phút, xe có thể đã chạy.
                        return bad != null ? bad : commands.parkedNow() ? updater.commit(r) : Talk.NOT_PARKED;
                    }
                });
            }
        });
    }

    private void restartPhone(final String pkg) {
        final String n = Phone.name(pkg);
        dialog("Khởi động lại " + n + "?", n + " sẽ tắt vài giây, nhạc và chỉ đường trên điện thoại tạm ngắt rồi nối lại.", "Khởi động lại", new Runnable() {
            @Override public void run() {
                final boolean reverse = last != null && "R".equals(last.gear());
                final long tapped = android.os.SystemClock.elapsedRealtime();
                apart("KHỞI ĐỘNG LẠI " + n, "Đang khởi động lại " + n, new Job() {
                    @Override public String run() {
                        // App gốc dừng là quên cờ không dây.
                        return Phone.CARPLAY.equals(pkg) && memory.wireless() && !reverse
                            ? BackgroundService.keepCalling(getApplicationContext(), WirelessCarPlay.restart(getApplicationContext(), tapped)) : Phone.restart(getApplicationContext(), pkg, reverse);
                    }
                });
            }
        });
    }

    private volatile boolean carPlayAsked;

    private void openCarPlay() {
        // Bấm nhiều lần thì các lần sau từng xếp hàng rồi chạy nối nhau nhiều phút, giành lại Hotspot của người đang dùng Wi-Fi.
        if (carPlayAsked) {
            set(result, WirelessCarPlay.BUSY);
            return;
        }
        carPlayAsked = true;
        apart("MỞ CARPLAY", "Đang mở CarPlay", new Job() {
            @Override public String run() {
                try {
                    return BackgroundService.keepCalling(getApplicationContext(), WirelessCarPlay.open(getApplicationContext()));
                } finally {
                    carPlayAsked = false;
                }
            }
        });
    }

    private void wireless(final boolean v) {
        memory.wireless(v);
        final int order = WirelessCarPlay.cancel();
        apart("CARPLAY KHÔNG DÂY", v ? "Đang bật CarPlay không dây" : "Đang tắt CarPlay không dây", new Job() {
            @Override public String run() {
                // Đã bấm lại trong lúc chờ tới lượt: chỉ làm theo lần bấm cuối.
                if (!WirelessCarPlay.current(order)) return "";
                return v ? BackgroundService.keepCalling(getApplicationContext(), WirelessCarPlay.connect(getApplicationContext(), order)) : WirelessCarPlay.off(getApplicationContext());
            }
        });
    }

    /** CH Play đưa bản cho xe hơi khi kho chưa được đặt làm điện thoại; bản đó không có màn hình (Spotify). */
    private void askPhoneVersion(final String pkg) {
        dialog("Cài lại " + appName(pkg) + "?", "Đang cài bản dành cho xe hơi, bản này không có màn hình. HUE-EX2 gỡ đi rồi tải bản điện thoại nếu Kho app có.", "Gỡ và tải lại", new Runnable() {
            @Override public void run() {
                Apps.uninstall(getApplicationContext(), pkg);
                for (String[] app : Shop.APPS) if (app[2].equals(pkg)) shop(app);
            }
        });
    }

    private void openApp(String pkg) {
        if (Phone.CARPLAY.equals(pkg)) {
            openCarPlay();
            return;
        }
        if (BackgroundService.reversing) {
            set(result, "Chưa mở được, xe đang lùi");
            return;
        }
        Intent i = Phone.open(this, pkg);
        if (i == null && Apps.forCar(this, pkg)) askPhoneVersion(pkg);
        else if (i == null) set(result, Apps.installed(this, pkg) ? "App này chạy ngầm, không có màn hình để mở" : "Xe chưa cài " + appName(pkg));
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
        }).action("Tỉ lệ chia màn hình", "Bề ngang của app bên trái. Áp dụng từ lần mở sau.", new PickNumber("Tỉ lệ chia màn hình", "%", Memory.SPLITS) {
            @Override int value() { return memory.split(); }
            @Override void value(int v) { memory.split(v); }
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
        return page.view;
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

    /** Hỏi một lần. Không đọc được số thì vẫn hỏi: đó là xe cần báo lỗi nhất. */
    private void askReport(Snapshot s) {
        if (Report.asked() || pending != null || !(s.parked() || Snapshot.NONE.equals(s.gear()))) return;
        Report.on(false);
        dialog("Gửi báo lỗi ẩn danh để cải tiến app?", "App gửi cho tác giả: phiên bản app và phần mềm xe, lỗi làm app dừng, lệnh nào xe không nhận, tín hiệu nào xe không có. Tối đa một lần mỗi ngày. Không gửi câu nói, vị trí, tên thiết bị hay hình ảnh, không kèm mã nhận diện. Tắt được bất cứ lúc nào ở Cài đặt › Giới thiệu.", "Đồng ý", new Runnable() {
            @Override public void run() {
                Report.on(true);
                BackgroundService.sync(MainActivity.this, memory);
                refreshForms();
            }
        });
    }

    private void report() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text("Gửi báo lỗi ngay", 34, Ui.TEXT, true));
        final android.widget.EditText box = new android.widget.EditText(this);
        box.setHint(Lang.t("Lỗi gì, lúc đang làm gì? Đừng ghi thông tin riêng."));
        box.setTextSize(26);
        box.setTextColor(Ui.TEXT);
        box.setHintTextColor(Ui.MUTED);
        box.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});
        c.addView(box, new LinearLayout.LayoutParams(-1, dp(120)));
        c.addView(text("Nội dung sẽ gửi kèm:", 22, Ui.MUTED, false));
        final TextView preview = text("Đang đọc xe...", 20, Ui.MUTED, false);
        ScrollView s = new ScrollView(this);
        s.addView(preview);
        c.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout line = new LinearLayout(this);
        Button no = control(line, "Đóng");
        paint(no, false, true);
        no.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        final Button ok = control(line, "Gửi");
        paint(ok, true, false);
        // Nằm trên phần xem trước để bàn phím không che.
        c.addView(line, 2);
        d.setContentView(c);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
        d.getWindow().setLayout(dp(1300), dp(820));
        worker.post(new Runnable() {
            @Override public void run() {
                final org.json.JSONObject o = Report.build(source.readAll(), "");
                final String shown = Report.pretty(o);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!d.isShowing()) return;
                        preview.setText(new android.text.SpannableString(shown));
                        paint(ok, true, true);
                        ok.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                d.dismiss();
                                sendReport(o, box.getText().toString().trim());
                            }
                        });
                    }
                });
            }
        });
    }

    private void sendReport(final org.json.JSONObject o, final String note) {
        set(result, "Đang gửi báo lỗi");
        // Mạng chậm không được chặn luồng đọc xe.
        new Thread(new Runnable() {
            @Override public void run() {
                String said;
                try {
                    Report.send(o.put("note", note));
                    said = "Đã gửi báo lỗi, cảm ơn bạn";
                } catch (IOException e) {
                    said = "Không gửi được báo lỗi: " + e.getMessage();
                } catch (org.json.JSONException e) {
                    said = "Không gửi được báo lỗi: " + e.getMessage();
                }
                final String told = said;
                runOnUiThread(new Runnable() {
                    @Override public void run() { set(result, told); }
                });
            }
        }, "bao-loi").start();
    }

    private void privacy() {
        read("Riêng tư",
            "App gửi gì cho tác giả", "HUE-EX2 không bán dữ liệu, không quảng cáo, không theo dõi, không cần tài khoản. App chỉ đếm số xe đang dùng: chỉ gửi phiên bản app và lượt đếm theo ngày, tuần, tháng, không kèm thông tin người dùng hay mã nhận diện xe. Báo lỗi chỉ gửi khi bạn bật hoặc tự bấm.",
            "Báo lỗi ẩn danh", "Tắt sẵn. Khi bật, mỗi ngày tối đa một lần app gửi: phiên bản app, phần mềm và model đầu xe, tên lỗi và vị trí trong mã khi app bị dừng, số lần xe nhận hay từ chối từng lệnh, tên tín hiệu xe không có. Không gửi câu nói, vị trí, số khung, tên điện thoại, Wi-Fi, hình ảnh hay giá trị đọc từ xe, và không kèm mã nhận diện. Khi bạn tự bấm gửi, báo lỗi có thể kèm lời nhắn bạn tự gõ, và bạn xem trước toàn bộ nội dung trước khi gửi. Máy chủ đặt ở Cloudflare, không lưu địa chỉ IP, tự xóa sau 90 ngày. Tắt đi là xóa luôn phần chưa gửi.",
            "Mọi thứ nằm trên xe", "Cài đặt, bản sao lưu và nhật ký chỉ lưu trong bộ nhớ đầu xe và USB bạn cắm. Gỡ app là xóa hết.",
            "Kết nối mạng", "App hỏi GitHub xem có bản mới không (tắt được ở Cài đặt › Chung). Khi bạn mở Kho app, app lấy hình và số phiên bản từ CH Play, APKPure, GitHub và VideoLAN; bấm Tải thì tải từ APKPure hoặc trang chính thức của app. Chỉ gửi tên app cần tải, bản Android và loại chip.",
            "Giọng nói", "Câu bạn nói do dịch vụ nhận giọng nói có sẵn trên đầu xe chuyển thành chữ, theo chính sách của nhà cung cấp dịch vụ đó. Khi mất mạng và bạn đã cài bộ nghe ngoại tuyến thì câu nói được xử lý ngay trên xe, không gửi đi đâu. HUE-EX2 không ghi âm, chỉ ghi chữ của lệnh vào nhật ký trên xe. Câu hỏi không phải lệnh xe được tìm trên Google (tắt được ở Giọng nói › Giọng đọc). Tên bài hát, ca sĩ bạn nói được tìm trên YouTube.",
            "Mã nguồn công khai", "Ver 1 công khai mã nguồn, ai cũng kiểm tra được tại github.com/shuchan/HUE-EX2.");
    }

    private void donate() {
        ImageView qr = new ImageView(this);
        qr.setImageResource(getResources().getIdentifier("donate_qr", "drawable", getPackageName()));
        qr.setAdjustViewBounds(true);
        LinearLayout c = sheet();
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
        LinearLayout c = sheet();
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

    private void askRemove() {
        dialog("Gỡ sạch HUE-EX2?", "App trả lại EQ gốc, AEB, AVAS, camera 360 khi xi nhan, chế độ hai app, hình nền video và danh sách app chạy nền, rồi gỡ HUE-EX2 cùng các gói đi kèm.\n\n"
            + "Video ghi hình, bản sao cài đặt và nhật ký của app bị xóa, kể cả trên USB đang cắm: chép ra máy khác trước nếu cần. App tải từ Kho app và cổng ADB được giữ nguyên.", "Gỡ sạch", new Runnable() {
            @Override public void run() {
                if (last == null || !last.parked()) {
                    set(result, Talk.NOT_PARKED);
                    return;
                }
                // Dừng mọi việc chạy nền và trả EQ gốc.
                Workshop.enter(MainActivity.this);
                apart("GỠ SẠCH", "Đang trả lại cài đặt gốc", new Job() {
                    @Override public String run() {
                        final String left = Removal.undo(getApplicationContext(), memory, commands, carSound);
                        if (left.length() == 0) {
                            Removal.remove(getApplicationContext());
                            return "Đang gỡ HUE-EX2";
                        }
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                Workshop.exit(MainActivity.this);
                                dialog("Chưa trả lại được hết", Lang.t("Còn lại: ") + left + ". " + Lang.t("Vẫn gỡ thì các mục này giữ như hiện tại, chỉnh lại trong cài đặt gốc của xe hoặc khôi phục cài đặt gốc."), "Vẫn gỡ", new Runnable() {
                                    @Override public void run() { Removal.remove(getApplicationContext()); }
                                });
                            }
                        });
                        return "Chưa gỡ";
                    }
                });
            }
        });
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
            .action("Nhật ký", "Lưu dữ liệu xe và các lệnh đã gửi để tìm lỗi.", label("Lưu nhật ký"), new Runnable() {
                @Override public void run() { saveLog(); }
            })
            .toggle("Gửi báo lỗi ẩn danh", "Tắt sẵn. Mỗi ngày tối đa một lần, gửi lỗi làm app dừng và lệnh nào xe không nhận, để tác giả sửa cho đúng từng đời xe. Không gửi câu nói, vị trí hay tên thiết bị.", new Setting() {
                @Override public boolean get() { return Report.on(); }
                @Override void save(boolean v) { Report.on(v); }
            })
            .action("Gửi báo lỗi ngay", "Thêm mô tả nếu muốn, xem trước nội dung rồi gửi.", label("Soạn"), new Runnable() {
                @Override public void run() { report(); }
            })
            .action("Gỡ sạch HUE-EX2", "Trả lại những gì app đã đổi trên xe rồi gỡ app. Chỉ làm được khi xe ở số P và đứng yên.", label("Gỡ sạch"), new Runnable() {
                @Override public void run() { askRemove(); }
            }).view;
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
            .action("Dev", "App miễn phí. Bản chính thức chỉ có tại github.com/shuchan/HUE-EX2.", label("Thuat Ice Tea (Shuchan)"), new Runnable() {
                @Override public void run() { }
            })
            .action("Lưu ý khi dùng", "Xe đã thử, trách nhiệm, giới hạn an toàn, cách gỡ khi không hợp với xe.", label("Xem"), new Runnable() {
                @Override public void run() {
                    read("Lưu ý khi dùng",
                        "Xe đã thử", "App được viết và thử trên Geely EX2 Max, đầu xe IHU629G, phần mềm 1121. Xe đời khác hoặc phần mềm khác có thể dùng tín hiệu khác, nên một số mục có thể không chạy hoặc chạy chưa đúng.",
                        "Trách nhiệm khi dùng", "Đây là app miễn phí, không chính thức, không liên quan tới Geely hay đại lý. Bạn tự quyết định và tự chịu trách nhiệm với mọi cài đặt, mọi lệnh gửi tới xe. Khi xe đang chạy, hãy tập trung lái và hạn chế thao tác trên màn hình.",
                        "Giới hạn an toàn có sẵn", "Trừ điều hòa, sạc không dây, âm lượng, chế độ lái, phanh tái sinh, kính và AEB, mọi lệnh chỉ gửi khi xe ở số P và đứng yên. Cốp và rời xe luôn hỏi xác nhận. Khi vào số R, app không che camera lùi.",
                        "Nếu không tương thích với xe của bạn", "App không sửa phần mềm gốc của xe. Gặp lỗi: tắt mục đó trong app, hoặc bấm Gỡ sạch HUE-EX2 ở Bảo trì, báo lỗi. Những gì app đã đổi trên xe (chế độ lái, AEB, AVAS, EQ…) vẫn chỉnh lại được trong cài đặt gốc của xe. Cách cuối cùng: khôi phục cài đặt gốc của đầu xe.");
                }
            })
            .action("Riêng tư", "App chỉ đếm số xe đang dùng. Báo lỗi chỉ gửi khi bạn đồng ý.", label("Xem"), new Runnable() {
                @Override public void run() { privacy(); }
            })
            .action("Ủng hộ tác giả", "App miễn phí. Nếu thấy hữu ích, bạn có thể mời tác giả ly cà phê.", label("Mã QR"), new Runnable() {
                @Override public void run() { donate(); }
            })
            .action("Liên hệ tác giả", "Quét mã Zalo để báo lỗi hoặc hỏi về app.", label("Zalo"), new Runnable() {
                @Override public void run() { zalo(); }
            })
            .info("Báo lỗi, góp ý", "Nhắn Zalo ở trên, hoặc vào Bảo trì, báo lỗi bấm Lưu nhật ký rồi gửi kèm mô tả lỗi tại github.com/shuchan/HUE-EX2/issues.").view;
    }

    static final int VERSION = 66;

    /** Mỗi phiên bản tự chụp các trang một lần vào thư mục nhật ký, để kiểm tra giao diện mà không cần chạm màn hình xe. */
    private void shoot() {
        if (memory.shot() == VERSION || pager.getWidth() == 0) return;
        memory.shot(VERSION);
        // Mỗi lần một trang, vẽ cả 21 trang liền một mạch thì màn hình đứng.
        for (int i = 0; i < pager.getChildCount(); i++) {
            final int n = i;
            pager.postDelayed(new Runnable() {
                @Override public void run() { if (!isDestroyed()) shoot(n); }
            }, 300 * i);
        }
    }

    private void shoot(int i) {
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
            if (i > 0) tabs[i].getCompoundDrawables()[1].setTint(on ? Ui.TEXT : Ui.MUTED);
            ((GradientDrawable) tabs[i].getBackground()).setColor(on ? Ui.BUTTON : 0);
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
                + "để chuyển thành chữ. Mất mạng thì chỉ nghe được khi đã cài bộ nghe ngoại tuyến, lúc đó âm thanh không rời khỏi xe. HUE-EX2 không lưu âm thanh.", "Đồng ý", new Runnable() {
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
            @Override public void heard(String said) {
                String s = VoiceGuess.answer(said);
                set(result, s);
                orb.show(Orb.THINK, s, 60000);
                log.add(stamp("HH:mm:ss") + " NÓI: " + s + " [" + voice.timing() + "]");
                obey(s, VoiceIntent.parse(s));
            }
        });
    }

    /** Câu trả lời tới muộn, từ luồng khác. */
    private final AskGoogle.Said later = new AskGoogle.Said() {
        @Override public void answer(final String a) {
            runOnUiThread(new Runnable() {
                @Override public void run() { if (!isDestroyed()) MainActivity.this.answer(a); }
            });
        }
    };

    private void obey(String heard, VoiceIntent v) {
        if (v.type == VoiceIntent.Type.SONG) {
            Songs.play(getApplicationContext(), Songs.wanted(heard), later);
            return;
        }
        if (Apps.pair(getApplicationContext(), heard, v, later)) return;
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
            @Override public void wonder(String phrase) { MainActivity.this.wonder(phrase); }
            @Override public void ask(String s) { google(s); }
        });
    }

    private void wonder(String phrase) {
        String q = VoiceGuess.ask(phrase);
        set(result, q);
        if (orb == null) orb = new Orb(this);
        orb.ask(q, new Runnable() {
            @Override public void run() {
                if (isDestroyed()) return;
                String s = VoiceGuess.answer("đúng");
                obey(s, VoiceIntent.parse(s));
            }
        });
        if (voice == null) voice = new Voice(getApplicationContext());
        voice.say(q);
    }

    private void google(String s) {
        AskGoogle.ask(getApplicationContext(), s, later);
    }

    private void confirm(VoiceIntent v) {
        if (v.type == VoiceIntent.Type.LEAVE) confirmAloud(leave, "Bạn xác nhận rời xe trên màn hình");
        else if (v.kind == Commands.Kind.HOOD) confirmAloud(hood, "Bạn xác nhận mở cốp trước trên màn hình");
        else if (v.kind == Commands.Kind.TRUNK) confirmAloud(trunk, "Bạn xác nhận mở cốp sau trên màn hình");
        else if (last == null || !last.parked()) answer(Talk.NOT_PARKED);
        else {
            answer("Bạn xác nhận trên màn hình");
            askLinger(v.value);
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

    /** Mở app là hai thanh hiện lại, kể cả khi đã tắt hoặc đã ẩn (anh Thuật chọn 29/12/2026). */
    private void barsOn() {
        Look k = new Look(this);
        k.bar(QuickBar.TOP, true);
        k.bar(QuickBar.BOTTOM, true);
        QuickBar.unhide();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction())) {
            barsOn();
            BackgroundService.sync(this, memory);
        }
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
        if (voice != null && voice.listening()) return;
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
        buttons(spare, 0);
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

    /** Khung hộp thoại: luôn kín vì phía sau là trang khác. */
    private LinearLayout sheet() {
        LinearLayout c = panel();
        c.setBackground(Ui.shape(this, Ui.CARD, Ui.CARD_RADIUS));
        return c;
    }

    private LinearLayout panel() {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(24), dp(8), dp(24), dp(8));
        c.setBackground(Ui.shape(this, Ui.PANEL, Ui.CARD_RADIUS));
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
        // Kết quả tới muộn, màn hình đã đóng hoặc dựng lại.
        if (isFinishing() || isDestroyed()) return;
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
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
                        // Mời bật cửa sổ tự do ngay, không thì cặp này không mở được.
                        if (!SplitWindows.enabled(MainActivity.this)) openPair();
                    }
                });
            }
        });
    }

    /** skip: app không hiện trong danh sách, null là hiện hết. first: app không có biểu tượng trên màn hình, xếp lên đầu nếu xe có. */
    private void pick(String title, final String skip, final Picked picked, String... first) {
        final PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        Map<String, String> all = new LinkedHashMap<String, String>();
        for (String p : first) if (Phone.open(this, p) != null) all.put(p, Phone.name(p));
        for (ResolveInfo a : apps) if (!all.containsKey(a.activityInfo.packageName)) all.put(a.activityInfo.packageName, a.loadLabel(pm).toString());
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout c = sheet();
        c.setPadding(dp(32), dp(24), dp(32), dp(24));
        c.addView(text(title, 32, Ui.TEXT, true));
        LinearLayout list = column();
        LinearLayout line = null;
        int n = 0;
        for (Map.Entry<String, String> a : all.entrySet()) {
            final String pkg = a.getKey();
            if (pkg.equals(getPackageName()) || pkg.equals(skip)) continue;
            if (n++ % 3 == 0) {
                line = new LinearLayout(this);
                list.addView(line);
            }
            Button b = control(line, a.getValue());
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
                // Đóng kính gửi được cả khi chạy, nên phải tự kiểm số P trước khi tắt điều hòa và dừng nhạc.
                if (!commands.parkedNow()) return Talk.NOT_PARKED;
                String w = commands.send(Commands.Kind.WINDOWS, 0);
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
        perform("LỆNH " + kind + "=" + value, SENDING, new Job() {
            @Override public String run() {
                final String answer = commands.send(kind, value);
                // Trả lời ngay, không chờ đọc lại toàn bộ tín hiệu và ghi nhật ký.
                if (aloud) runOnUiThread(new Runnable() {
                    @Override public void run() { answer(Talk.reply(kind, value, answer)); }
                });
                if (answer.equals(Commands.DONE)) memory.chosen(kind, value);
                return answer;
            }
        });
    }

    /** Lệnh chạy êm thì nút đổi màu là đủ, chỉ hiện thẻ khi xe từ chối hoặc có lỗi. */
    private static final String SENDING = "Đang gửi lệnh";

    private String running = "";

    private void perform(final String name, final String waiting, final Job job) {
        if (busy && name.equals(running)) {
            // Bấm lại đúng lệnh đang gửi: không gửi lần nữa.
            speak = false;
            next = null;
            return;
        }
        if (busy) {
            // Nút không mờ đi khi lệnh trước chưa xong (mờ cả loạt rồi sáng lại là nháy), nên giữ lần bấm cuối để chạy tiếp.
            final boolean loud = speak;
            speak = false;
            next = new Runnable() {
                @Override public void run() {
                    speak = loud;
                    perform(name, waiting, job);
                }
            };
            return;
        }
        // Lệnh xe tự trả lời ngay trong send(); việc khác trả lời khi xong.
        final boolean aloud = speak && !name.startsWith("LỆNH ");
        busy = true;
        running = name;
        set(result, waiting.equals(SENDING) ? "" : waiting);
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
                final String shown = answer.equals(Commands.DONE) ? "" : answer;
                log.add(stamp("HH:mm:ss") + " " + name + ": " + answer);
                runOnUiThread(new Runnable() {
                    @Override public void run() { MainActivity.set(result, shown); }
                });
                final Map<Signals, Reading> data = source.readSome(lastRead, ticks);
                lastRead = data;
                log.record(stamp("HH:mm:ss"), data);
                final String state = source.status();
                final String table = log.table();
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        set(result, shown);
                        speak = false;
                        if (aloud) answer(answer);
                        if (active) show(new Snapshot(data), state, table);
                        Runnable n = next;
                        next = null;
                        if (n != null) n.run();
                    }
                });
            }
        });
    }

    private void refreshControls() {
        if (last == null) return;
        boolean ready = last.parked();
        boolean on = Boolean.TRUE.equals(last.flag(Signals.HVAC_POWER));
        paint(ac, last.flag(Signals.HVAC_AC), on);
        paint(hood, last.isOpen(Signals.HOOD), ready && Boolean.FALSE.equals(last.isOpen(Signals.HOOD)));
        paint(trunk, last.isOpen(Signals.TRUNK), ready && Boolean.FALSE.equals(last.isOpen(Signals.TRUNK)));
        paint(closeAll, false, true);
        paint(leave, false, ready);
        paint(pairOpen, false, true);
        paint(pairPick, false, true);
        paint(pairClose, false, pairActive);
        for (int i = 0; i < 3; i++) {
            paint(drive[i], Commands.DRIVE_NAMES[i].equals(last.driveMode()), !Snapshot.NONE.equals(last.driveMode()));
            paint(regen[i], Commands.REGEN_NAMES[i].equals(last.regen()), !Snapshot.NONE.equals(last.regen()));
        }
        paint(defrostFront, last.flag(Signals.DEFROST_FRONT), true);
        paint(autoHold, last.holdLocked() ? Boolean.FALSE : last.autoHold(), ready);
        paint(wireless, last.wireless(), true);
        paint(carWifi, memory.wireless(), true);
        paint(ambient, last.flag(Signals.AMBIENT), ready);
        paint(aeb, last.aeb(), true);
        paint(linger, last.linger() == null ? null : Boolean.valueOf(last.linger() != 0), ready);
        set(linger, last.linger() == null || last.linger() == 0 ? "Chờ khi rời xe" : "Chờ khi rời xe: " + Snapshot.lingerName(last.linger()));
        paint(lampAuto, memory.ambientAuto(), true);
        paint(lampDrive, last.flag(Signals.AMBIENT_DRIVE), ready);
        paint(lampAir, last.flag(Signals.AMBIENT_HVAC), ready);
        paint(screenAuto, memory.bright(), true);
        showLight();
        showMusic();
        carBack();
        showTrip();
        showAir();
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
        b.setTextColor(lit ? Ui.LIT_TEXT : Ui.TEXT);
        Drawable icon = b.getTag(HUE) == null ? b.getCompoundDrawables()[1] : picture(b);
        if (icon != null) icon.setTint(lit ? Ui.LIT_ICON : b.getTag(HUE) == null ? Ui.TEXT : (Integer) b.getTag(HUE));
        Ui.lit(b, lit);
    }

    private Button control(LinearLayout line, String s) {
        Button b = button(s);
        b.setPadding(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(88), 1);
        p.setMargins(dp(5), dp(6), dp(5), dp(6));
        line.addView(b, p);
        return b;
    }

    private void show(Snapshot s, String state, String table) {
        last = s;
        if (playing != null && !s.parked()) playing.dismiss();
        if (!state.equals(link)) {
            link = state;
            if (!state.equals(CarSource.CONNECTED)) set(result, state);
        }
        String[] v = {s.soc(), s.range(), s.speed(), s.gear(),
            s.outside(), s.auxBattery(), s.doors(), s.windows()};
        String[] n = {s.plug(), "Đã đi " + s.odometer(), "", "", "", "", s.trunks(), s.openWindows()};
        for (int i = 0; i < v.length; i++) {
            // Số hiện bằng dải P R N D nên không có ô chữ riêng.
            if (values[i] != null) set(values[i], v[i]);
            if (notes[i] != null) set(notes[i], n[i]);
        }
        if (values[3] != null) {
            Ui.gear(values[3], s.gear());
        }
        set(glassText, s.windows() + "\n" + s.trunks());
        set(weather, s.outside() + "  ·  " + s.soc());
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
        askReport(s);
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
        String head = "HUE-EX2 " + updater.current() + "\n" + stamp("yyyy-MM-dd HH:mm:ss")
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
