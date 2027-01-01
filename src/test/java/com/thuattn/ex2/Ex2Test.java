package com.thuattn.ex2;
import static org.junit.Assert.*;
import android.car.Car;
import java.util.*;
import org.junit.*;
public class Ex2Test {
    public static class Val { final Object v; final int s; Val(Object v,int s){this.v=v;this.s=s;}
        public Object getValue(){return v;} public int getStatus(){return s;} }
    public static class Two { public Val getProperty(int id,int area){
        if(id==Signals.SOC.id) return new Val(805,0);
        if(id==Signals.TIRE_FL.id) return new Val(0,3);
        throw new IllegalArgumentException("missing"); } }
    /** Giá trị thật chép từ nhật ký xe 1121 ngày 27/12/2026. */
    public static class Real { final Map<Long,Val> m=new HashMap<>(); boolean deaf; int writes; float temp=24;
        Real(){ put(Signals.SOC,30.7f,0);put(Signals.RANGE,124f,0);put(Signals.SPEED_PANEL,0,0);put(Signals.GEAR,4,0);put(Signals.TEMP_OUT,111,3);put(Signals.TEMP_OUT_ALT,25f,3);
          put(Signals.DRIVE_MODE,570491137,0);put(Signals.REGEN,537003266,0);put(Signals.AUX_BATTERY,138,3);put(Signals.HVAC_POWER,true,0);put(Signals.HVAC_AC,true,0);put(Signals.HVAC_FAN,1,0);put(Signals.HVAC_RECIRC,true,0);
          for(Signals d:new Signals[]{Signals.DOOR_FL,Signals.DOOR_FR,Signals.DOOR_RL,Signals.DOOR_RR}) put(d,2,3);
          put(Signals.WIN_FL,0,3);put(Signals.WIN_FR,100,3);put(Signals.WIN_RL,0,3);put(Signals.WIN_RR,0,3);put(Signals.HOOD,0,3);put(Signals.TRUNK,false,3);put(Signals.TIRE_FL,0f,3);put(Signals.PLUG_FUNC,605225490,0);}
        void put(Signals s,Object v,int st){ m.put(s.id*4096L+s.area,new Val(v,st)); }
        public Val getProperty(int id,int a){ return m.get(id*4096L+a); }
        public float getFloatProperty(int id,int a){ return temp; }
        public void setBooleanProperty(int id,int a,boolean v){ writes++; if(!deaf){ if(id==0x16400B01) put(Signals.HOOD,1,3); else m.put(id*4096L+a,new Val(v,0)); } }
        public void setFloatProperty(int id,int a,float v){ writes++; if(!deaf) temp=v; }
        public void setIntProperty(int id,int a,int v){ writes++; if(deaf) return; if(id==0x16400B01){ put(Signals.TRUNK,true,3); return; } if(id==0x13400BC0){ for(Signals w:new Signals[]{Signals.WIN_FL,Signals.WIN_FR,Signals.WIN_RL,Signals.WIN_RR}) if(w.area==a) put(w,v,3); return; } if(id==0x22010100) put(Signals.DRIVE_MODE,v,0); else if(id==0x20020500) put(Signals.REGEN,v,0); else m.put(id*4096L+a,new Val(v,0)); } }
    static Commands cmd(Real r){ Car.manager=r; return new Commands(new CarSource(null),1); }
    @Test public void realCarValues(){ Car.manager=new Real(); Snapshot s=new Snapshot(new CarSource(null).readAll());
        assertEquals("30,7%",s.soc()); assertEquals("15,5°C",s.outside()); assertEquals("13,8 V",s.auxBattery()); assertEquals("Đóng hết",s.doors()); assertEquals("Mở 1",s.windows());
        assertEquals("Eco",s.driveMode()); assertEquals("24°C",s.climate()); assertEquals("Cốp trước đóng · Cốp sau đóng",s.trunks()); assertEquals("Trước phải 100%",s.openWindows()); assertEquals("Chưa cắm sạc",s.plug()); assertTrue(s.parked()); }
    @Test public void commandsConfirm(){ Real r=new Real(); Commands c=cmd(r); String ok="Xe đã nhận lệnh";
        assertEquals(ok,c.send(Commands.Kind.POWER,0)); assertEquals(ok,c.send(Commands.Kind.AC,0)); assertEquals(ok,c.send(Commands.Kind.RECIRC,0));
        assertEquals(ok,c.send(Commands.Kind.FAN,4)); assertEquals(ok,c.send(Commands.Kind.TEMP,26)); assertEquals(26f,r.temp,0);
        for(int i=1;i<=3;i++){ assertEquals(ok,c.send(Commands.Kind.DRIVE,i)); assertEquals(ok,c.send(Commands.Kind.REGEN,i)); } }
    @Test public void blockedUnlessParked(){ Real r=new Real(); r.put(Signals.GEAR,8,0); Commands c=cmd(r); for(Commands.Kind k:new Commands.Kind[]{Commands.Kind.HOOD,Commands.Kind.TRUNK,Commands.Kind.AMBIENT}) assertTrue(c.send(k,1).startsWith("Chưa gửi"));
        r.put(Signals.GEAR,4,0); r.put(Signals.SPEED_PANEL,40,0); assertTrue(c.send(Commands.Kind.HOOD,1).startsWith("Chưa gửi"));
        r.m.remove(Signals.SPEED_PANEL.id*4096L); assertTrue(c.send(Commands.Kind.HOOD,1).startsWith("Chưa gửi")); assertEquals(0,r.writes); }
    @Test public void reportsIgnoredCommand(){ Real r=new Real(); r.deaf=true; assertEquals("Đã gửi nhưng xe không đổi",cmd(r).send(Commands.Kind.FAN,5)); }
    @Test public void rejectsBadValues(){ Real r=new Real(); Commands c=cmd(r); assertEquals("Giá trị không hợp lệ",c.send(Commands.Kind.TEMP,40)); assertEquals("Giá trị không hợp lệ",c.send(Commands.Kind.DRIVE,4)); assertEquals(0,r.writes); }
    public static class Dead { public Val getProperty(int id,int a){ throw new IllegalStateException("dead"); } }
    @Before public void reset(){ Car.created=0; }
    static Snapshot snap(Object... kv){ Map<Signals,Reading> m=new EnumMap<>(Signals.class);
        for(int i=0;i<kv.length;i+=2) m.put((Signals)kv[i], Reading.of(kv[i+1],0)); return new Snapshot(m); }
    @Test public void readsAndKeepsStatus(){ Car.manager=new Two(); CarSource c=new CarSource(null);
        Map<Signals,Reading> m=c.readAll(); 
        assertEquals(80.5,new Snapshot(m).socValue(),0.001); assertFalse(m.get(Signals.TIRE_FL).ok);
        assertTrue(m.get(Signals.TIRE_FL).raw.contains("status=3")); assertTrue(m.get(Signals.RANGE).raw.contains("missing"));
        assertEquals("Đã kết nối xe",c.status()); }
    @Test public void reconnectsAfterDeadService(){ Car.manager=new Dead(); CarSource c=new CarSource(null);
        for(int i=0;i<3;i++) c.readAll(); assertEquals(1,Car.created); Car.manager=new Two();
        assertEquals(80.5,new Snapshot(c.readAll()).socValue(),0.001); assertEquals(2,Car.created); }
    @Test public void noManager(){ Car.manager=null; CarSource c=new CarSource(null); c.readAll(); assertTrue(c.status().startsWith("Chưa kết nối")); }
    @Test public void emptyShowsDashes(){ Snapshot s=snap(); for(String x:new String[]{s.soc(),s.range(),s.speed(),s.gear(),s.climate(),s.fan(),s.outside(),s.driveMode(),s.regen(),s.doors(),s.windows(),s.chargePower(),s.odometer(),s.auxBattery(),s.chargeLimit()}) assertEquals("--",x); }
    @Test public void decodes(){ assertEquals("60 km/h",snap(Signals.SPEED_PANEL,1067).speed()); assertEquals("30,0°C",snap(Signals.TEMP_OUT,140).outside());
        assertEquals("13,7 V",snap(Signals.AUX_BATTERY,137).auxBattery()); assertEquals("P",snap(Signals.GEAR,4).gear()); assertEquals("R",snap(Signals.GEAR,2).gear());
        assertEquals("D",snap(Signals.GEAR,8).gear()); assertEquals("D",snap(Signals.GEAR,16).gear()); assertEquals("--",snap(Signals.GEAR,3).gear());
        assertEquals("Eco",snap(Signals.DRIVE_MODE,2).driveMode()); assertEquals("Vừa",snap(Signals.REGEN,537003266).regen());
        assertEquals("Tắt",snap(Signals.HVAC_POWER,false,Signals.HVAC_TEMP_C,24f).climate()); assertEquals("6,6 kW",snap(Signals.CHARGE_AMP,-30f,Signals.CHARGE_VOLT,220f).chargePower());
        assertEquals("--",snap(Signals.SOC,Float.NaN).soc()); assertEquals("0,0%",snap(Signals.SOC,0).soc()); }
    @Test public void doorsNeedAllFour(){ assertEquals("--",snap(Signals.DOOR_FL,2).doors()); assertEquals("Mở 1",snap(Signals.DOOR_FL,1).doors()); }
    @Test public void logBoundedAndOnlyChanges(){ SignalLog l=new SignalLog(2); for(int i=0;i<5;i++){ Map<Signals,Reading> m=new EnumMap<>(Signals.class); m.put(Signals.TURN_LEVER,Reading.of(i/1,0)); l.record("t"+i,m); l.record("same",m);} 
        String r=l.report("h"); assertFalse(r.contains("same")); assertFalse(r.contains("t2 ")); assertTrue(r.contains("t4 TURN_LEVER: 3 -> 4")); }
    @Test public void modesAndClosingWindowsWorkWhileDriving(){ Real r=new Real(); r.put(Signals.GEAR,8,0); r.put(Signals.SPEED_PANEL,900,0); Commands c=cmd(r); assertEquals(Commands.DONE,c.send(Commands.Kind.DRIVE,3)); assertEquals(Commands.DONE,c.send(Commands.Kind.REGEN,1)); assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOWS,0)); assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOWS,100)); }
    @Test public void climateWorksWhileDriving(){ Real r=new Real(); r.put(Signals.GEAR,8,0); r.put(Signals.SPEED_PANEL,900,0); assertEquals(Commands.DONE,cmd(r).send(Commands.Kind.FAN,3)); }
    /** Kính sau trái dừng ở 60 lần đầu, gửi lại mới xuống hết. */
    public static class Sticky extends Real { int sent; @Override public void setIntProperty(int id,int a,int v){ if(id==0x13400BC0&&a==256&&sent++==0){ put(Signals.WIN_RL,60,3); return; } super.setIntProperty(id,a,v); } }
    @Test public void lowersEveryWindowAllTheWay(){ Sticky r=new Sticky(); assertEquals(Commands.DONE,cmd(r).send(Commands.Kind.WINDOWS,100)); assertEquals(2,r.sent);
        assertEquals("COMMAND:WINDOWS:100",v("hạ tất cả kính")); assertEquals("COMMAND:WINDOWS:0",v("đóng tất cả kính")); assertEquals("COMMAND:WINDOWS:100",v("hạ hết kiếng xuống")); }
    @Test public void acceptsWindowsThatStopNearTheBottom(){ Real r=new Real(){ @Override public void setIntProperty(int id,int a,int v){ super.setIntProperty(id,a,id==0x13400BC0&&v==100?95:v); } }; assertEquals(Commands.DONE,cmd(r).send(Commands.Kind.WINDOWS,100)); }
    /** Kéo lên mà kẹt (có thể vướng tay) thì không được gửi lại. */
    @Test public void neverRepeatsClosing(){ Real r=new Real(){ @Override public void setIntProperty(int id,int a,int v){ writes++; } }; r.put(Signals.WIN_RL,60,3); assertEquals(Commands.UNCHANGED,cmd(r).send(Commands.Kind.WINDOWS,0)); assertEquals(4,r.writes); }
    @Test public void playingBeatsPaused(){ assertTrue(Player.rank(3)>Player.rank(6)); assertTrue(Player.rank(6)>Player.rank(2)); assertTrue(Player.rank(2)>Player.rank(0)); }
    @Test public void windowsAndTrunks(){ Real r=new Real(); Commands c=cmd(r); assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOWS,10)); assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOWS,0));
        assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOWS,50)); assertEquals("Giá trị không hợp lệ",c.send(Commands.Kind.WINDOWS,40)); assertEquals(Commands.DONE,c.send(Commands.Kind.HOOD,1)); assertEquals(Commands.DONE,c.send(Commands.Kind.TRUNK,1));
        int n=r.writes; assertEquals("Cốp đang mở sẵn",c.send(Commands.Kind.TRUNK,1)); r.m.remove(Signals.HOOD.id*4096L); assertTrue(c.send(Commands.Kind.HOOD,1).startsWith("Chưa gửi")); assertEquals(n,r.writes); }
    @Test public void restoresOnlyWhenParkedAndDifferent(){ Real r=new Real(); Commands c=cmd(r); SignalLog l=new SignalLog(10); r.put(Signals.GEAR,8,0); assertFalse(c.restore(3,3,l,"t")); assertEquals(0,r.writes);
        r.put(Signals.GEAR,4,0); assertTrue(c.restore(1,2,l,"t")); assertEquals(0,r.writes); assertTrue(c.restore(3,3,l,"t")); assertTrue(l.report("").contains("NHỚ DRIVE=3: Xe đã nhận lệnh")); }
    @Test public void warnsWhatIsStillOpen(){ assertEquals("",snap(Signals.HOOD,0,Signals.TRUNK,false).stillOpen()); assertEquals("cốp trước, cốp sau, cửa",snap(Signals.HOOD,1,Signals.TRUNK,true,Signals.DOOR_FL,1).stillOpen()); }
    @Test public void cameraTrigger(){ DriveTrigger t=new DriveTrigger(); DriveTrigger.Action N=DriveTrigger.Action.NONE,O=DriveTrigger.Action.OPEN,C=DriveTrigger.Action.CLOSE;
        assertEquals(N,t.update("D",40.0)); assertEquals(N,t.update("D",0.0)); assertEquals(N,t.update("P",0.0)); assertEquals(N,t.update("--",null)); assertEquals(O,t.update("D",0.0)); assertEquals(N,t.update("D",10.0));
        assertEquals(C,t.update("D",16.0)); assertEquals(N,t.update("D",50.0)); assertEquals(N,t.update("N",50.0)); assertEquals(N,t.update("D",50.0)); assertEquals(N,t.update("R",0.0)); assertEquals(O,t.update("D",2.0));
        t.reset(); assertEquals(N,t.update("D",0.0)); assertEquals(N,t.update("D",30.0)); }
    @Test public void soundRoundTripAndClamp(){ Sound s=Sound.preset(1); s.bass=3; s.treble=-2; s.gain=4; s.compress=2; assertEquals(s.encode(),Sound.decode(s.encode()).encode());
        assertNull(Sound.decode(null)); assertNull(Sound.decode("1,2")); assertNull(Sound.decode(s.encode().replace("4,4","x,4"))); assertEquals(6,Sound.decode("99,0,0,0,0,0,0,0,0,0,0,0,50,9,9").bands[0]); }
    @Test public void curveHitsBandsAndShelves(){ Sound s=Sound.preset(3); for(int i=0;i<10;i++) assertEquals(s.bands[i],s.at(Sound.FREQS[i]),1e-9); Sound b=new Sound(); b.bass=6; b.treble=6;
        assertTrue(b.at(31)>5); assertTrue(b.at(1000)<0.4); assertTrue(b.at(16000)>5); for(int i=0;i<10;i++) b.bands[i]=6; assertEquals(12,b.at(20),0.4); assertTrue(b.at(20)<=12); assertEquals("0 dB",Sound.db(0)); assertEquals("+3 dB",Sound.db(3)); assertEquals("-2 dB",Sound.db(-2)); }
    @Test public void findsMusicSessions(){ String d="Clients:\n  pid: 9\nGlobal session refs:\n  session   pid count\n     1249  2001     1\n     1257  2002     2\n     1265  2001     1\nHardware status: 0\n  999 2001 1\n";
        assertArrayEquals(new int[]{1249,1265},Sound.sessions(d,new HashSet<>(Arrays.asList(2001)))); assertEquals(0,Sound.sessions("",new HashSet<>(Arrays.asList(1))).length); }
    @Test public void carBands(){ assertArrayEquals(new int[6],new Sound().carBands()); Sound s=new Sound(); s.gain=2; assertArrayEquals(new int[]{2,2,2,2,2,2},s.carBands());
        for(int i=0;i<10;i++) s.bands[i]=6; s.bass=6; s.gain=6; for(int v:s.carBands()) assertEquals(10,v); assertArrayEquals(new int[]{6,8,8,5,4,5,-2},CarEq.decode(CarEq.encode(6,new int[]{8,8,5,4,5,-2}))); }
    /** Đầu xe giả: nhớ kiểu và mức EQ. */
    public static class Amp { public int mode=6; public int[] b={8,8,5,4,5,-2}; public int getEqMode(){return mode;} public int[] getEqBandsFreq(){return b.clone();} public void setEqMode(int m){mode=m;} public void setEqBandsFreq(int[] v){b=v.clone();} public void setEqBandFreq(int i,float v){b[i]=(int)v;} public int setBandLevel(int i,int v){b[i]=v;return 0;} }
    @Test public void carSoundWrites() throws Exception { Amp a=new Amp(); Car.manager=a; CarSound c=new CarSound(null); c.eq(0,6,Sound.preset(1).carBands()); assertArrayEquals(Sound.preset(1).carBands(),c.eqBands()); c.eq(1,6,new int[]{8,8,5,4,5,-2}); assertArrayEquals(new int[]{8,8,5,4,5,-2},a.b); for(int r=0;r<4;r++){ int[] w={r,1,2,3,4,5}; c.eq(r,6,w); assertArrayEquals(w,a.b); assertEquals(6,a.mode);} }
    @Test public void findsPlayingTracks(){ String d="  3 Tracks of which 2 are active\n    Type     Id Active Client Session Port Id S  Flags\n             21    yes   1500     441      12 A  0x000\n         F    22     no   1500     449      13 I  0x000\n         S 23 yes 3182 57 14 A 0x001\n  Hardware status: 0\n";
        assertArrayEquals(new int[]{57,441},Sound.playing(d,1)); assertArrayEquals(new int[]{441},Sound.playing(d,3182)); assertArrayEquals(new int[]{1249,1257},Sound.allSessions("Global session refs:\n  session   pid count\n 1249 2001 1\n 1257 2002 2\n")); }
    @Test public void keepsMusicSkipsClicks(){ Set<Integer> none=new HashSet<>(), a=new HashSet<>(Arrays.asList(441)), c=new HashSet<>(Arrays.asList(73));
        assertEquals(0,Sound.choose(new int[]{73},none,none,new int[]{73}).length); assertArrayEquals(new int[]{441},Sound.choose(new int[]{73,441},a,none,new int[]{73,441}));
        assertArrayEquals(new int[]{441},Sound.choose(new int[0],none,a,new int[]{73,441})); assertEquals(0,Sound.choose(new int[]{441},c,a,new int[]{73}).length); }
    static String v(String s){ VoiceIntent i=VoiceIntent.parse(s); return i.type+(i.kind==null?"":":"+i.kind)+":"+i.value; }
    @Test public void understandsVietnamese(){ String[][] c={{"Bật điều hòa","COMMAND:POWER:1"},{"tắt máy lạnh đi","COMMAND:POWER:0"},{"đặt nhiệt độ 24 độ","COMMAND:TEMP:24"},{"điều hòa hai mươi tư độ","COMMAND:TEMP:24"},{"hai mươi lăm độ","COMMAND:TEMP:25"},
        {"tăng nhiệt độ","STEP:TEMP:1"},{"nóng quá","STEP:TEMP:-1"},{"lạnh quá","STEP:TEMP:1"},{"quạt mức 3","COMMAND:FAN:3"},{"quạt mức ba","COMMAND:FAN:3"},{"giảm quạt","STEP:FAN:-1"},{"bật gió trong","COMMAND:RECIRC:1"},{"mở gió ngoài","COMMAND:RECIRC:0"},
        {"Đóng kính lại","COMMAND:WINDOWS:0"},{"hé kính","COMMAND:WINDOWS:10"},{"mở cửa sổ","COMMAND:WINDOWS:100"},{"hạ kính bên ghế lái","COMMAND:WINDOW_FL:100"},{"mở kính lái","COMMAND:WINDOW_FL:100"},{"đóng kính sau bên phải","COMMAND:WINDOW_RR:0"},{"hé kính phụ","COMMAND:WINDOW_FR:10"},{"đóng tất cả các kính","COMMAND:WINDOWS:0"},{"hạ kính sau","UNKNOWN:0"},{"bật sấy kính sau","COMMAND:REAR_DEFROST:1"},{"tắt sấy kính trước","COMMAND:FRONT_DEFROST:0"},{"mở camera","CAMERA:0"},{"tăng âm lượng","VOLUME:3"},{"giảm âm lượng","VOLUME:-3"},{"bài tiếp theo","MUSIC:1"},{"dừng nhạc","MUSIC:0"},{"phát nhạc","MUSIC:2"},{"bài trước","MUSIC:-1"},{"mở cốp sau","COMMAND:TRUNK:1"},{"mở cốp trước","COMMAND:HOOD:1"},{"đóng cốp","UNSUPPORTED:0"},
        {"chuyển sang Eco","COMMAND:DRIVE:1"},{"chế độ thể thao","COMMAND:DRIVE:3"},{"phanh tái sinh thấp","COMMAND:REGEN:1"},{"tắt EQ","EQ:0"},{"giọng hát","PRESET:2"},{"trầm ấm","PRESET:1"},{"rời xe","LEAVE:0"},
        {"pin còn bao nhiêu","ASK_BATTERY:0"},{"kính còn mở không","ASK_OPEN:0"},{"cốp đóng chưa","ASK_OPEN:0"},{"còn mở cửa nào","ASK_OPEN:0"},{"ngoài trời bao nhiêu độ","ASK_OUTSIDE:0"}};
        for(String[] x:c) assertEquals(x[0],x[1],v(x[0])); }
    @Test public void refusesUnclearVoice(){ for(String x:new String[]{"","hôm nay ăn gì","đừng mở cốp sau","không mở kính","đặt nhiệt độ 50 độ","quạt mức 9","kính"}) assertEquals(x,"UNKNOWN:0",v(x)); }
    @Test public void backupRoundTrip(){ Sound a=Sound.preset(1),b=Sound.preset(2); String t=Backup.write(a,new Sound[]{null,b,null},Route.ALL_SESSIONS); Map<String,Sound> m=Backup.read(t.replace("\n","\r\n"));
        assertEquals(a.encode(),m.get("now").encode()); assertEquals(b.encode(),m.get("slot1").encode()); assertFalse(m.containsKey("slot0")); assertEquals(Route.ALL_SESSIONS,Backup.route(t)); assertNull(Backup.read("")); assertNull(Backup.read(t+"slot2=1,2")); }
    @Test public void wheelGestures(){ WheelTap t=new WheelTap(); WheelTap.Gesture N=WheelTap.Gesture.NONE;
        assertEquals(N,t.release(0)); assertEquals(N,t.settle(1000)); // giá trị ban đầu không phải lần bấm
        t.press(1000); assertEquals(N,t.release(1100)); assertEquals(N,t.settle(1200)); assertEquals(WheelTap.Gesture.ONE,t.settle(1520)); assertEquals(N,t.settle(2000));
        t.press(3000); t.release(3100); t.press(3300); assertEquals(N,t.settle(3520)); assertEquals(WheelTap.Gesture.TWO,t.release(3600)); assertEquals(N,t.settle(4100));
        t.press(5000); assertEquals(WheelTap.Gesture.HOLD,t.release(7000)); assertEquals(N,t.settle(7500)); }
    public interface Cb { void onChangeEvent(Object v); void onErrorEvent(int a,int b); }
    public static class Ev { final int id; final Object v; Ev(int id,Object v){this.id=id;this.v=v;} public int getPropertyId(){return id;} public Object getValue(){return v;} }
    public static class Bus extends Real { Cb cb; boolean accept=true; public boolean registerCallback(Cb c,int id,float r){ cb=c; return accept; } public void unregisterCallback(Cb c){ if(c.equals(cb)) removed=true; } boolean removed; }
    @Test public void listensAndStops(){ Bus b=new Bus(); Car.manager=b; CarSource c=new CarSource(null); final List<Object> got=new ArrayList<>(); CarSource.Listener l=new CarSource.Listener(){ public void changed(Object v){ got.add(v); } };
        assertNull(c.listen(7,l)); b.cb.onChangeEvent(new Ev(7,1)); b.cb.onChangeEvent(new Ev(8,1)); b.cb.onErrorEvent(7,0); assertEquals(Arrays.<Object>asList(1),got);
        c.close(); assertTrue(b.removed); b.cb.onChangeEvent(new Ev(7,2)); assertEquals(1,got.size()); b.accept=false; assertNotNull(c.listen(7,l)); }
    @Test public void voiceNeedsConfirmForDoorsOnly(){ for(String x:new String[]{"mở cốp sau","mở cốp trước","rời xe"}) assertTrue(x,Talk.needsConfirm(VoiceIntent.parse(x))); for(String x:new String[]{"đóng kính","bật điều hòa","chuyển sang Eco","tắt EQ","pin còn bao nhiêu","linh tinh"}) assertFalse(x,Talk.needsConfirm(VoiceIntent.parse(x))); }
    @Test public void turnCamera(){ TurnTrigger t=new TurnTrigger(); DriveTrigger.Action N=DriveTrigger.Action.NONE,O=DriveTrigger.Action.OPEN,C=DriveTrigger.Action.CLOSE;
        assertEquals(N,t.update(null,10.0,true,true,0)); assertEquals(N,t.update(true,50.0,true,true,0)); assertEquals(N,t.update(true,null,true,true,0)); assertEquals(O,t.update(true,20.0,true,true,100)); assertEquals(N,t.update(true,20.0,true,true,200));
        assertEquals(N,t.update(false,20.0,true,true,1000)); assertEquals(N,t.update(true,20.0,true,true,3000)); assertEquals(N,t.update(false,20.0,true,true,4000)); assertEquals(N,t.update(false,20.0,true,true,8000)); assertEquals(C,t.update(false,20.0,true,true,9000)); assertEquals(N,t.update(false,20.0,true,true,9500));
        assertEquals(O,t.update(true,90.0,false,false,10000)); assertEquals(N,t.update(false,90.0,false,false,10100)); assertEquals(C,t.update(false,90.0,false,false,10700)); }
    @Test public void volumeLimit(){ assertEquals(13,Habits.limit(39,35)); assertEquals(1,Habits.limit(4,20)); }
    @Test public void endsSpeechEarly(){ EarlyEnd e=new EarlyEnd(); assertFalse(e.done(99999)); e.heard("bật",0); assertFalse(e.done(1100)); e.heard("bật điều hòa",1700); e.heard("Bật điều hòa",2000); assertFalse(e.done(2100)); assertTrue(e.done(2150));
        e=new EarlyEnd(); e.heard("nhiệt độ hai mươi",0); assertFalse(e.done(700)); e.heard("nhiệt độ hai mươi bốn",700); assertFalse(e.done(1100)); assertTrue(e.done(1150));
        e=new EarlyEnd(); e.heard("mở cốp",0); assertFalse(e.done(800)); assertTrue(e.done(900)); e=new EarlyEnd(); e.heard("tắt điều hòa",0); e.ended(); assertTrue(e.done(150)); e=new EarlyEnd(); e.heard("hôm nay ăn gì",0); assertFalse(e.done(1100)); assertTrue(e.done(1200));
        final java.util.List<String> names=java.util.Arrays.asList("Camera khi lùi","Tự cập nhật"); EarlyEnd.extra=new EarlyEnd.Known(){ public boolean knows(String x){ return VoiceMatch.best(x,names)>=0; } public boolean grows(String x){ return VoiceMatch.grows(x,names); } };
        e=new EarlyEnd(); e.heard("bật camera",0); assertFalse(e.done(700)); assertTrue(e.done(800)); e=new EarlyEnd(); e.heard("tắt tự cập nhật",0); assertFalse(e.done(400)); assertTrue(e.done(450)); e=new EarlyEnd(); e.heard("bật điều hòa",0); assertTrue(e.done(450)); EarlyEnd.extra=null;
        assertTrue(VoiceMatch.grows("bật camera","Camera khi lùi")); assertFalse(VoiceMatch.grows("bật camera khi lùi","Camera khi lùi")); assertFalse(VoiceMatch.grows("bật đèn","Camera khi lùi")); }
    @Test public void voiceFindsSettings(){ java.util.List<String> n=java.util.Arrays.asList("Camera","Camera khi lùi","Tự cập nhật","Giữ gió trong khi bật xe","Thanh dưới");
        assertEquals(1,VoiceMatch.best("bật camera khi lùi",n)); assertEquals(0,VoiceMatch.best("mở camera",n)); assertEquals(2,VoiceMatch.best("tắt tự cập nhật đi",n)); assertEquals(3,VoiceMatch.best("bật giữ gió trong",n)); assertEquals(-1,VoiceMatch.best("camera đẹp quá",n)); assertEquals(-1,VoiceMatch.best("hôm nay ăn gì",n));
        assertEquals(VoiceMatch.OFF,VoiceMatch.verb("Tắt thanh dưới")); assertEquals(VoiceMatch.ON,VoiceMatch.verb("mở camera")); assertEquals(VoiceMatch.NONE,VoiceMatch.verb("camera khi lùi")); assertTrue(VoiceMatch.strong("bật camera khi lùi","Camera khi lùi")); assertFalse(VoiceMatch.strong("bật camera","Camera")); }
    @Test public void spokenReplies(){ assertEquals("Đã bật điều hòa",Talk.reply(Commands.Kind.POWER,1,Commands.DONE)); assertEquals("Đã chuyển sang Eco",Talk.reply(Commands.Kind.DRIVE,1,Commands.DONE)); assertEquals("Phanh tái sinh vừa",Talk.reply(Commands.Kind.REGEN,2,Commands.DONE)); assertEquals("lỗi",Talk.reply(Commands.Kind.TEMP,24,"lỗi")); }
    @Test public void newCommands(){ Real r=new Real(); r.put(Signals.HVAC_VENT,1,0); r.put(Signals.DEFROST_REAR,false,0); r.put(Signals.AUTO_HOLD,2,0); r.put(Signals.WIRELESS,0,0); Commands c=cmd(r); assertFalse(new Snapshot(new CarSource(null).readAll()).wireless());
        assertEquals(Commands.DONE,c.send(Commands.Kind.VENT,3)); assertEquals("Giá trị không hợp lệ",c.send(Commands.Kind.VENT,5)); assertEquals(Commands.DONE,c.send(Commands.Kind.REAR_DEFROST,1)); assertEquals(Commands.DONE,c.send(Commands.Kind.AUTO_HOLD,0)); c.send(Commands.Kind.WIRELESS,1); assertEquals(1,((Number)r.getProperty(Signals.WIRELESS.id,5).getValue()).intValue()); r.put(Signals.WIRELESS,1,0);
        assertEquals(Commands.DONE,c.send(Commands.Kind.WINDOW_FL,100)); Snapshot s=new Snapshot(new CarSource(null).readAll()); assertEquals(100,s.windowValue(Signals.WIN_FL),0); assertEquals(0,s.windowValue(Signals.WIN_RL),0); assertTrue(s.wireless()); assertFalse(s.autoHold());
        r.put(Signals.GEAR,8,0); assertTrue(c.send(Commands.Kind.AUTO_HOLD,1).startsWith("Chưa gửi")); assertEquals(Commands.DONE,c.send(Commands.Kind.VENT,1)); }
    @Test public void heldKey(){ WheelTap t=new WheelTap(); assertEquals(WheelTap.Gesture.NONE,t.held()); t.press(0); assertEquals(WheelTap.Gesture.HOLD,t.held()); assertEquals(WheelTap.Gesture.NONE,t.release(3000)); assertEquals(WheelTap.Gesture.NONE,t.settle(4000)); }
    @Test public void safetySwitches(){ Real r=new Real(); r.put(Signals.AEB,1,0); Commands c=cmd(r);
        assertEquals(Commands.DONE,c.send(Commands.Kind.AEB,0)); assertEquals(Boolean.FALSE,new Snapshot(new CarSource(null).readAll()).aeb()); assertEquals(Commands.DONE,c.send(Commands.Kind.AEB,1)); assertNotEquals(Boolean.FALSE,new Snapshot(new CarSource(null).readAll()).aeb());
        r.put(Signals.GEAR,8,0); int n=r.writes; assertFalse(c.aebOffAgain(new SignalLog(10),"t")); assertEquals(n,r.writes); assertEquals(Commands.DONE,c.send(Commands.Kind.AEB,0)); }
    @Test public void batteryLooksFull(){ assertEquals(100,BatteryLink.value(4)); assertEquals(5,BatteryLink.value(6)); assertEquals(0,BatteryLink.value(1)); }
    @Test public void holdKeyFiresOnce(){ HoldKey h=new HoldKey(); assertFalse(h.release()); assertFalse(h.held(5000,true));
        assertTrue(h.press(0)); assertFalse(h.press(500)); assertFalse(h.held(550,false)); assertTrue(h.held(600,false)); assertFalse(h.held(2000,true)); assertTrue(h.release()); assertFalse(h.held(9000,false));
        assertTrue(h.press(10000)); assertFalse(h.release()); assertTrue(h.press(10300)); assertFalse(h.held(10850,false)); assertTrue(h.held(10860,true));
        assertFalse(h.press(12000)); assertTrue(h.press(13500)); assertTrue(h.held(14700,false)); }
    @Test public void listensToFourKeys(){ Bus b=new Bus(); Car.manager=b; CarSource c=new CarSource(null); final List<String> got=new ArrayList<>();
        assertNull(c.listen(WheelStore.Key.ids(),new CarSource.Keys(){ public void changed(int id,Object v){ got.add(WheelStore.Key.of(id)+"="+v); } }));
        b.cb.onChangeEvent(new Ev(0x41020100,1)); b.cb.onChangeEvent(new Ev(0x41020500,1)); b.cb.onChangeEvent(new Ev(0x41020400,2)); assertEquals(Arrays.asList("LOUDER=1","PREVIOUS=2"),got); }
    @Test public void wheelActionsThatCoverScreen(){ assertTrue(WheelStore.covers(WheelStore.CAMERA)); assertTrue(WheelStore.covers(WheelStore.HOME)); assertFalse(WheelStore.covers(WheelStore.CLIMATE)); assertTrue(WheelStore.covers(WheelStore.DARK)); assertEquals(WheelStore.KEEP+1,WheelStore.ACTIONS.length); }
    @Test public void turnTakesOverCamera(){ TurnTrigger t=new TurnTrigger(); t.adopt(); assertEquals(DriveTrigger.Action.NONE,t.update(true,40.0,false,false,0)); assertEquals(DriveTrigger.Action.NONE,t.update(false,40.0,false,false,100)); assertEquals(DriveTrigger.Action.CLOSE,t.update(false,40.0,false,false,800)); }
    @Test public void cameraLogLines(){ assertTrue(CameraLog.about("I/EvsEngine( 1): x")); assertTrue(CameraLog.about("E/BufferQueueProducer: abandoned")); assertFalse(CameraLog.about("I/WifiHAL: scan")); }
    @Test public void updateVersions(){ assertTrue(Updater.newer("v0.13.3","0.13.2")); assertTrue(Updater.newer("v1.27.2","0.27.2")); assertTrue(Updater.two("v2.0.0")); assertFalse(Updater.two("v1.27.10")); assertFalse(Updater.two("kho-app")); assertTrue(Updater.newer("v0.14.0","0.13.9")); assertTrue(Updater.newer("1.0","0.99.99")); assertFalse(Updater.newer("v0.13.2","0.13.2")); assertFalse(Updater.newer("v0.13.1","0.13.2")); assertFalse(Updater.newer("v0.13","0.13.0")); assertTrue(Updater.newer("v0.13.10","0.13.9")); }
    @Test public void findWithoutAccents(){ assertEquals("dieu hoa",Find.fold("Điều hòa")); assertTrue(Find.matches("kinh lai","Kính lái")); assertTrue(Find.matches("CAMERA xi nhan","Camera khi bật xi nhan")); assertFalse(Find.matches("cop","Camera")); assertFalse(Find.matches("  ","Camera")); }
    @Test public void recorderMakesRoom() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("ghi").toFile();
        java.io.File keep = new java.io.File(dir, Recorder.KEEP); keep.mkdirs();
        String[] names = {"20261228-100000.mp4", "20261228-100300.mp4", "20261228-100600.mp4"};
        for (String n : names) java.nio.file.Files.write(new java.io.File(dir, n).toPath(), new byte[100]);
        java.nio.file.Files.write(new java.io.File(keep, "20261228-090000.mp4").toPath(), new byte[100]);
        assertNull(Recorder.makeRoom(dir, 450, 100, 0));
        assertFalse(new java.io.File(dir, names[0]).exists());
        assertTrue(new java.io.File(dir, names[1]).exists());
        assertNotNull(Recorder.makeRoom(dir, 150, 100, 0));
        assertEquals(0, Recorder.files(dir).size());
        assertEquals(1, Recorder.files(keep).size());
    }
    @Test public void swipeGoesAround() {
        assertEquals(1, Swipe.step(-200, 3, 800));
        assertEquals(-1, Swipe.step(200, 3, 800));
        assertEquals(0, Swipe.step(-50, 3, 800));
        assertEquals(0, Swipe.step(-200, 1, 800));
        assertEquals(0, Swipe.around(2, 1, 3));
        assertEquals(2, Swipe.around(0, -1, 3));
        assertEquals(1, Swipe.around(0, -1, 2));
    }

    @Test public void homePagesNeverRepeatOrLeaveACardEmpty() {
        java.util.List<java.util.List<String>> saved = new java.util.ArrayList<java.util.List<String>>();
        for (String f : HomePages.FIRST) saved.add(Look.lines(f));
        assertEquals(saved, HomePages.resolve(saved));
        saved.set(0, java.util.Arrays.asList(HomePages.ALL));
        saved.set(1, java.util.Arrays.asList("không có", HomePages.CAR));
        java.util.List<java.util.List<String>> out = HomePages.resolve(saved);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        int n = 0;
        for (java.util.List<String> c : out) {
            assertFalse(c.isEmpty());
            seen.addAll(c);
            n += c.size();
        }
        assertEquals(HomePages.ALL.length, n);
        assertEquals(n, seen.size());
    }

    @Test public void lampsFollowTheKnob() {
        assertFalse(BackgroundService.lampsOn(0, 22));
        assertTrue(BackgroundService.lampsOn(1, 12));
        assertTrue(BackgroundService.lampsOn(256, 19));
        assertFalse(BackgroundService.lampsOn(256, 12));
    }

    @Test public void guideLightReadsAndWrites() {
        java.util.Map<Signals, Reading> m = new java.util.EnumMap<Signals, Reading>(Signals.class);
        assertNull(new Snapshot(m).guideLight());
        m.put(Signals.GUIDE_LIGHT, Reading.of(537134849, 0, false));
        assertEquals(Integer.valueOf(1), new Snapshot(m).guideLight());
        m.put(Signals.GUIDE_LIGHT, Reading.of(0, 0, false));
        assertEquals(Integer.valueOf(0), new Snapshot(m).guideLight());
        assertTrue(Commands.valid(Commands.Kind.GUIDE_LIGHT, 12));
        assertFalse(Commands.valid(Commands.Kind.GUIDE_LIGHT, 13));
    }

    private static String pure(String type, String c) {
        String url = "https://download.pureapk.com/b/" + type + "/x?_fn=a&c=" + c;
        return "" + type + "J" + (char) (url.length() & 127 | (url.length() > 127 ? 128 : 0)) + (url.length() > 127 ? "" + (char) (url.length() >> 7) : "") + url + "Rhi";
    }

    @Test public void turnCamerasFitTheHomeCards() {
        for (boolean tall : new boolean[]{false, true}) for (boolean left : new boolean[]{false, true}) {
            int[][] c = SideCamera.cells(1700, 862, 12, left, tall);
            for (int i = 0; i < 2; i++) {
                assertTrue(c[i][0] >= 0 && c[i][1] >= 0 && c[i][0] + c[i][2] <= 1700 && c[i][1] + c[i][3] <= 862);
                for (int k = 0; k < i; k++) assertTrue(c[i][0] >= c[k][0] + c[k][2] || c[k][0] >= c[i][0] + c[i][2] || c[i][1] >= c[k][1] + c[k][3]);
            }
            // Hình bên luôn nằm sát mép phía đang rẽ.
            assertEquals(left ? 0 : 1700, left ? c[0][0] : c[0][0] + c[0][2]);
        }
    }

    @Test public void findsTheIphoneThatJoinedTheHotspot() {
        java.util.Map<String, String> phones = new java.util.HashMap<String, String>();
        phones.put("A", "iPhone của Thuật");
        phones.put("B", "Huong's iPhone");
        assertEquals("A", WirelessCarPlay.named(phones, "100 aa 192.168.43.5 iPhone-cua-Thuat 01:aa\n"));
        assertEquals("B", WirelessCarPlay.named(phones, "100 aa 192.168.43.5 iPhone-cua-Thuat *\n200 bb 192.168.43.6 Huongs-iPhone *\n"));
        assertNull(WirelessCarPlay.named(phones, "100 aa 192.168.43.5 iPhone *\n"));
        assertNull(WirelessCarPlay.named(phones, "100 aa 192.168.43.5 * *\n"));
        assertNull(WirelessCarPlay.named(phones, ""));
        phones.put("C", "iPhone cua Thuat");
        assertNull(WirelessCarPlay.named(phones, "100 aa 192.168.43.5 iPhone-cua-Thuat *"));
    }

    @Test public void shopReadsPages() {
        assertEquals("https://play-lh.googleusercontent.com/ab=s128", Shop.pictureIn("<meta property=\"og:image\" content=\"https://play-lh.googleusercontent.com/ab=w9\">"));
        assertNull(Shop.pictureIn(""));
        assertEquals("3.7.1", Shop.listed("<a href=\"VLC-Android-3.7.1-arm64-v8a.apk\">", "VLC-Android-{v}-arm64-v8a.apk"));
        assertEquals("", Shop.listed("trống", "VLC-Android-{v}-arm64-v8a.apk"));
    }

    @Test public void shopPrefersTheWholeBundle() {
        String c = "1%7CMAPS_AND_NAVIGATION%7CZGV2PVdhemUmdD14YXBrJnM9ODM1OTkyNDImdm49NS45LjUuNCZ2Yz0xMDMwNjI5";
        Shop.Pure p = Shop.newest(pure("APK", "1%7CA%7Cdm49OQ") + pure("XAPK", c) + pure("XAPK", "1%7CA%7Cdm49MQ"));
        assertEquals("5.9.5.4", p.name);
        assertEquals(1030629, p.code);
        assertTrue(p.url.endsWith(c));
        assertEquals("9", Shop.newest(pure("APK", "1%7CA%7Cdm49OQ")).name);
        assertNull(Shop.newest("không có gì"));
        // vn=1-tv-release: bản cho TV thì bỏ qua.
        assertEquals("9", Shop.newest(pure("XAPK", "1%7CA%7Cdm49MS10di1yZWxlYXNl") + pure("XAPK", "1%7CA%7Cdm49OQ")).name);
        for (String[] a : Shop.APPS) assertEquals(a[0], 64, a[4].length());
    }

    @Test public void doorVentOpensThenCloses() {
        DoorVent v = new DoorVent();
        Boolean[] shut = {false, false, false, false};
        Boolean[] fl = {true, false, false, false};
        Double[] down = {0.0, 0.0, 0.0, 0.0};
        Double[] vent = {10.0, 0.0, 0.0, 0.0};
        assertEquals(DoorVent.NONE, v.step(true, shut, down, 0)[0]);
        assertEquals(DoorVent.VENT, v.step(true, fl, down, 100)[0]);
        assertEquals(DoorVent.CLOSE, v.step(true, shut, vent, 200)[0]);
        // Chỉ kéo một lần.
        assertEquals(DoorVent.NONE, v.step(true, shut, vent, 1600)[0]);
        assertEquals(DoorVent.NONE, v.step(true, shut, down, 5000)[0]);
        // Không ở P: không hé.
        assertEquals(DoorVent.NONE, v.step(false, fl, down, 6000)[0]);
        // Người dùng đã hạ kính thêm thì không kéo lên.
        DoorVent w = new DoorVent();
        w.step(true, shut, down, 0);
        w.step(true, fl, down, 100);
        w.step(true, shut, new Double[]{60.0, 0.0, 0.0, 0.0}, 200);
        assertEquals(DoorVent.NONE, w.step(true, shut, new Double[]{60.0, 0.0, 0.0, 0.0}, 3000)[0]);
    }

    @Test public void doorVentStillClosesWhenReadingsAreRough() {
        Boolean[] shut = {false, false, false, false}, open = {true, false, false, false};
        Double[] down = {0.0, 0.0, 0.0, 0.0}, late = {18.0, 0.0, 0.0, 0.0};
        DoorVent v = new DoorVent();
        v.step(true, shut, down, 0);
        assertEquals(DoorVent.VENT, v.step(true, open, down, 100)[0]);
        // Xuống xe: mất số một lúc, màn hình sáng lại, kính dừng quá mức hé.
        assertEquals(DoorVent.NONE, v.step(null, open, late, 800)[0]);
        v.wake(1000);
        assertEquals(DoorVent.NONE, v.step(null, shut, late, 1500)[0]);
        assertEquals(DoorVent.NONE, v.step(null, shut, late, 2500)[0]);
        assertEquals(DoorVent.CLOSE, v.step(true, shut, late, 3200)[0]);
        // Mở rồi đóng thật nhanh: kính chưa kịp hé thì chờ nó hé rồi mới kéo.
        DoorVent q = new DoorVent();
        q.step(true, shut, down, 0);
        q.step(true, open, down, 100);
        q.step(true, shut, down, 200);
        assertEquals(DoorVent.NONE, q.step(true, shut, down, 1200)[0]);
        assertEquals(DoorVent.CLOSE, q.step(true, shut, late, 1900)[0]);
        // Xe đã chạy thì thôi.
        DoorVent r = new DoorVent();
        r.step(true, shut, down, 0);
        r.step(true, open, down, 100);
        r.step(false, shut, late, 200);
        assertEquals(DoorVent.NONE, r.step(true, shut, late, 2000)[0]);
    }

    @Test public void aebTurnsOffAgainOnlyWhenCarTurnedItOn() {
        Real r = new Real(); Commands c = cmd(r); SignalLog l = new SignalLog(10);
        r.put(Signals.GEAR, 4, 0);
        assertFalse(c.aebOffAgain(l, "t"));
        r.put(Signals.AEB, 0, 0);
        assertFalse(c.aebOffAgain(l, "t"));
        assertEquals(0, r.writes);
        r.put(Signals.AEB, 1, 0);
        assertTrue(c.aebOffAgain(l, "t"));
        assertEquals(1, r.writes);
        // Đang chạy thì không động vào.
        r.put(Signals.AEB, 1, 0); r.put(Signals.GEAR, 8, 0);
        assertFalse(c.aebOffAgain(l, "t"));
        assertEquals(1, r.writes);
    }

    @Test public void barSlotsAndIp() {
        assertEquals(java.util.Arrays.asList("HOME", "app:a.b"), Look.lines("HOME"+(char)10+(char)10+"app:a.b"+(char)10+"HOME"));
        assertTrue(Look.lines("").isEmpty());
        for (String d : QuickBar.DEFAULTS) {
            assertTrue(Look.lines(d).size() <= QuickBar.MAX);
            for (String id : Look.lines(d)) assertNotNull(id, QuickBar.Item.of(id));
        }
        assertEquals("[WIFI, CLOCK, CPU, RAM, IP, CAMERA]", Look.insert(Look.lines("WIFI\nCLOCK\nIP\nCAMERA"), "CPU", "RAM", "WIFI").toString());
        assertEquals("[CLOCK, IP]", Look.insert(Look.lines("CLOCK"), "IP").toString());
        assertEquals("192.168.1.50", QuickBar.ip(0x3201A8C0));
        assertEquals("10.0.0.200", QuickBar.ip(0xC800000A));
        assertEquals("", QuickBar.ip(0));
        assertTrue(BackgroundService.arrived(0,60000)); assertFalse(BackgroundService.arrived(0,3600000)); assertFalse(BackgroundService.arrived(1000,300000)); assertTrue(BackgroundService.arrived(1000,601000));
        assertTrue(BackgroundService.woke(0, 60000, true, 5, 5));
        assertFalse("chạy lại giữa đường", BackgroundService.woke(0, 3600000, true, 5, 5));
        assertTrue("bị tắt lúc ngủ rồi màn hình sáng", BackgroundService.woke(1000, 3600000, true, 5, 5));
        assertFalse("bị tắt lúc ngủ, màn hình còn tắt", BackgroundService.woke(1000, 3600000, false, 5, 5));
        assertTrue("máy khởi động lâu mới gọi app", BackgroundService.woke(0, 400000, true, 6, 5));
        assertFalse("vừa cập nhật từ bản cũ", BackgroundService.woke(0, 3600000, true, 5, -1));
    }

    @Test public void groupsSplitApks() {
        java.io.File b = new java.io.File("/u/g/base.apk"), s = new java.io.File("/u/g/split_a.apk"), o = new java.io.File("/u/x.apk"), lone = new java.io.File("/u/split_b.apk");
        assertEquals(Arrays.asList(Arrays.asList(b, s), Arrays.asList(o)), Kit.group(Arrays.asList(s, b, o, lone)));
    }

    @Test public void micYieldsToPhone() {
        WheelTap.Gesture one = WheelTap.Gesture.ONE, two = WheelTap.Gesture.TWO;
        assertTrue(WheelStore.yields(WheelStore.MIC_AUTO, one, WheelStore.LISTEN, true));
        assertTrue(WheelStore.yields(WheelStore.MIC_AUTO, two, WheelStore.LISTEN, true));
        assertFalse(WheelStore.yields(WheelStore.MIC_AUTO, two, WheelStore.CAMERA, true));
        assertFalse(WheelStore.yields(WheelStore.MIC_AUTO, one, WheelStore.LISTEN, false));
        assertTrue(WheelStore.yields(WheelStore.MIC_PHONE, two, WheelStore.CAMERA, false));
        assertFalse(WheelStore.yields(WheelStore.MIC_PHONE, null, WheelStore.OPEN, true));
        assertTrue(WheelStore.yields(WheelStore.MIC_PHONE, null, WheelStore.LISTEN, true));
        assertFalse(WheelStore.yields(WheelStore.MIC_APP, one, WheelStore.LISTEN, true));
    }

    @Test public void carPlayPort() {
        assertTrue(WirelessCarPlay.live("   3: 000080FE00000000FFC48FE8E94429FE:1B58 000080FE00000000E62EFF0CD9AD08EE:EEA2 01 00000000:00000000 00:00000000"));
        assertFalse(WirelessCarPlay.live("   0: 00000000000000000000000000000000:1B58 00000000000000000000000000000000:0000 0A 00000000:00000000"));
        assertFalse(WirelessCarPlay.live("   1: 000080FE00000000FFC48FE8E94429FE:15B3 000080FE00000000E62EFF0CD9AD08EE:1B58 01"));
        assertFalse(WirelessCarPlay.live("  sl  local_address remote_address st"));
    }

    /** ADB giả: nhận lệnh, trả lời làm hai gói rồi đóng; lần hai đòi khóa. */
    @Test public void rootShell() throws Exception {
        final java.net.ServerSocket server = new java.net.ServerSocket(0);
        final String[] got = new String[1];
        Thread t = new Thread() {
            @Override public void run() {
                try {
                    int[] h = new int[3];
                    java.net.Socket s = server.accept();
                    java.io.DataInputStream in = new java.io.DataInputStream(s.getInputStream());
                    RootShell.read(in, h);
                    RootShell.send(s.getOutputStream(), RootShell.CNXN, 0x01000000, 4096, "device::".getBytes());
                    got[0] = new String(RootShell.read(in, h));
                    RootShell.send(s.getOutputStream(), RootShell.OKAY, 7, 1, new byte[0]);
                    for (String x : new String[]{"HUE", "-OK"}) {
                        RootShell.send(s.getOutputStream(), RootShell.WRTE, 7, 1, x.getBytes());
                        RootShell.read(in, h);
                        if (h[0] != RootShell.OKAY || h[2] != 7) return;
                    }
                    RootShell.send(s.getOutputStream(), RootShell.CLSE, 7, 1, new byte[0]);
                    s = server.accept();
                    RootShell.read(new java.io.DataInputStream(s.getInputStream()), h);
                    RootShell.send(s.getOutputStream(), RootShell.AUTH, 1, 0, new byte[20]);
                } catch (java.io.IOException e) {
                    got[0] = e.toString();
                }
            }
        };
        t.start();
        assertEquals("HUE-OK", RootShell.run(server.getLocalPort(), "echo"));
        assertEquals("shell:echo\0", got[0]);
        try {
            RootShell.run(server.getLocalPort(), "echo");
            fail();
        } catch (java.io.IOException e) {
            assertTrue(e.getMessage().contains("khóa"));
        }
        server.close();
    }

    @Test public void english() throws Exception {
        Lang.use(Lang.read(new java.io.ByteArrayInputStream("Cài = Install\nĐoạn đang ghi = Current clip\nĐang = Now\nphút = min\nMở CarPlay = Open CarPlay\nMở = Open".getBytes("UTF-8"))));
        assertEquals("Install Waze?", Lang.translate("Cài Waze?"));
        assertEquals("3 min · current clip", Lang.translate("3 phút · đoạn đang ghi"));
        assertEquals("Open CarPlay", Lang.translate("Mở CarPlay"));
        assertEquals("Cài đặtx", Lang.translate("Cài đặtx").replace("Install", "Cài"));
        assertEquals("Mởx", Lang.translate("Mởx"));
        java.io.File f = new java.io.File("res/raw/en.txt");
        java.util.Map<String, String> all = Lang.read(new java.io.FileInputStream(f));
        assertTrue(all.size() > 300);
        for (java.util.Map.Entry<String, String> e : all.entrySet()) {
            assertFalse(e.toString(), e.getValue().trim().isEmpty() || java.util.regex.Pattern.compile("[ạ-ỹđĐơƠưƯ]").matcher(e.getValue()).find());
        }
    }

    @Test public void settingsBackup() {
        java.util.Map<String, java.util.Map<String, ?>> all = new java.util.LinkedHashMap<String, java.util.Map<String, ?>>();
        java.util.Map<String, Object> nho = new java.util.LinkedHashMap<String, Object>();
        nho.put("on", true); nho.put("capPercent", 35); nho.put("left", "a b\nc|đ"); nho.put("shot", 39);
        java.util.Map<String, Object> am = new java.util.LinkedHashMap<String, Object>();
        am.put("before", "gốc"); am.put("rong", "");
        all.put("nho", nho); all.put("am", am);
        String text = Keep.write("ma", all);
        java.util.Map<String, java.util.Map<String, Object>> back = Keep.read(text);
        nho.remove("shot"); am.remove("before");
        assertEquals(all, back);
        assertNull(Keep.read(text.substring(0, text.length() - 5)));
        assertFalse(Keep.read(text.replace("nho b", "ha b")).containsKey("ha"));
        assertNull(Keep.read("linh tinh"));
    }

    @Test public void clipWords() throws Exception {
        String s = Recorder.cue(0, "A") + Recorder.cue(61, "B");
        assertTrue(s.contains("00:01:01,000 --> 00:01:02,000"));
        assertEquals("A", Recorder.cues(s).get(0)); assertEquals("B", Recorder.cues(s).get(61)); assertNull(Recorder.cues(s).get(5));
        java.io.File dir = java.nio.file.Files.createTempDirectory("clip").toFile();
        java.io.File v = new java.io.File(dir, "1.mp4");
        assertTrue(v.createNewFile() && Recorder.words(v).createNewFile());
        assertTrue(Recorder.move(v, new java.io.File(dir, "2.mp4"))); assertTrue(new java.io.File(dir, "2.srt").exists());
        assertTrue(Recorder.erase(new java.io.File(dir, "2.mp4"))); assertEquals(0, dir.list().length);
    }

    @Test public void airByWeather() {
        assertEquals(Memory.HOT, Memory.airFor(30.0)); assertEquals(Memory.COLD, Memory.airFor(18.0));
        assertEquals(Memory.ANY, Memory.airFor(25.0)); assertEquals(Memory.ANY, Memory.airFor(null));
    }

    @Test public void workshopFiveTaps() {
        long[] t = new long[Workshop.TAPS];
        for (int i = 0; i < 4; i++) assertFalse(Workshop.tapped(t, 1000 + i * 300));
        assertTrue(Workshop.tapped(t, 2200));
        long[] slow = new long[Workshop.TAPS];
        for (int i = 0; i < 5; i++) assertFalse(Workshop.tapped(slow, 1000 + i * 1000));
    }
    @Test public void cameraText(){ assertArrayEquals(new int[]{0x00727664},SideCamera.words("dvr")); assertArrayEquals(new int[]{0x64636261,0},SideCamera.words("abcd")); }

    private static Tasks.Task window(int id, String pkg, int mode) { return new Tasks.Task(id, pkg, mode, null, 1); }

    @Test public void readsGoogleAnswers() {
        String head = "Tất cả\nKết quả tìm kiếm\n", ai = head + "Thông tin tổng quan do AI tạo\nThủ đô của Úc là Canberra.\n•\nVị trí: phía đông nam.\n";
        assertEquals("Thủ đô của Úc là Canberra. Vị trí: phía đông nam.", AskGoogle.overview(AskGoogle.lines(ai + "Hiện thêm\nrác")));
        assertNull(AskGoogle.overview(AskGoogle.lines(ai)));
        assertTrue(AskGoogle.lines("Tất cả\nHình ảnh").isEmpty());
        assertEquals("25 nhân 37 bằng 925", AskGoogle.result(AskGoogle.lines(head + "25 nhân 37 =\n925")));
        assertEquals("Đà Nẵng: Thứ Ba, Có mây, Cao: 26 độ Thấp: 17 độ", AskGoogle.result(AskGoogle.lines(head
            + "GióĐĐB 5 mi/h. Chất lượng không khíXấu. Độ ẩm71%. Điểm sương60° F.\nĐà Nẵng / Thời tiết\nThứ Ba\nCó mây\nCao: 26°C Thấp: 17°C")));
        assertEquals("Neil Armstrong đáp xuống Mặt Trăng ngày 20 tháng 7 năm 1969.", AskGoogle.result(AskGoogle.lines(head
            + "Neil Armstrong là người đầu tiên đặt chân lên Mặt Trăng\na.vn › b\n13 thg 8, 2025 · Neil Armstrong đáp xuống Mặt Trăng ngày 20 tháng 7 năm 1969.")));
    }

    @Test public void carPlayScreenBelongsToAdapter() {
        assertEquals(Phone.CARPLAY, Phone.screen("com.njda.adapter", "com.njda.adapter.view.CarplayMainActivity"));
        assertEquals(Phone.AUTO, Phone.screen("com.njda.adapter", "com.njda.adapter.view.AutoMainActivity"));
        assertNull(Phone.screen("com.njda.adapter", "com.njda.adapter.view.TransparentActivity"));
        assertNull(Phone.screen("com.thuattn.ex2", "com.thuattn.ex2.MainActivity"));
    }

    @Test public void opensTwoApps() {
        for (String s : new String[]{"mở 2 app", "Mở hai app", "mở hai ứng dụng lên", "chia đôi màn hình", "chia màn hình", "bật màn hình đôi", "mở cặp app", "mở 2 app Vietmap và SmartTube"}) assertEquals(s, "PAIR:1", v(s));
        for (String s : new String[]{"thoát 2 app", "tắt chia đôi màn hình", "đóng hai ứng dụng"}) assertEquals(s, "PAIR:0", v(s));
        for (String s : new String[]{"đừng mở 2 app", "chọn 2 app", "mở trang hai app", "mở app"}) assertEquals(s, "UNKNOWN:0", v(s));
        assertEquals("COMMAND:WINDOWS:100", v("mở hai cửa sổ"));
        assertEquals("COMMAND:WINDOWS:0", v("đóng hai kính"));
        List<String> n = Arrays.asList("Vietmap Live", "SmartTube", "YouTube", "HUE-EX2");
        assertArrayEquals(new int[]{0, 1}, VoiceMatch.two("mở Vietmap và Smart Tube", n, false));
        assertArrayEquals(new int[]{2, 0}, VoiceMatch.two("Mở hai app YouTube với Vietmap nhé", n, false));
        assertArrayEquals(new int[]{0, 2}, VoiceMatch.two("chia đôi màn hình Vietmap và you tube", n, false));
        assertNull(VoiceMatch.two("mở Vietmap và Zalo", n, false));
        assertNull(VoiceMatch.two("mở Vietmap", n, false));
        assertNull(VoiceMatch.two("Vietmap và YouTube cái nào tốt", n, false));
    }

    @Test public void opensAppsByName() {
        List<String> n = Arrays.asList("YouTube", "Google Maps", "Cài đặt", "Nhạc USB");
        assertEquals(0, VoiceMatch.app("Mở giúp tôi app you tube lên nhé", n, true));
        assertEquals(3, VoiceMatch.app("mở nhạc USB", n, true));
        assertEquals(-1, VoiceMatch.app("mở maps", n, true));
        assertEquals(1, VoiceMatch.app("mở maps", n, false));
        assertEquals(-1, VoiceMatch.app("mở Zalo", n, false));
        assertEquals(-1, VoiceMatch.app("YouTube là gì", n, false));
        assertEquals(-1, VoiceMatch.best("mở zalo", Arrays.asList("Mở", "Xem")));
        assertEquals(0, VoiceMatch.best("mở camera", Arrays.asList("Camera", "Mở")));
    }

    private static void says(String s, VoiceIntent.Type t, Commands.Kind k, int v) {
        VoiceIntent i = VoiceIntent.parse(s);
        assertEquals(s, t + " " + k + " " + v, i.type + " " + i.kind + " " + i.value);
    }

    @Test public void newVoiceSwitches() {
        VoiceIntent.Type c = VoiceIntent.Type.COMMAND, no = VoiceIntent.Type.UNKNOWN;
        says("tắt đèn viền", c, Commands.Kind.AMBIENT, 0);
        says("bật sạc không dây", c, Commands.Kind.WIRELESS, 1);
        says("đừng bật sạc không dây", no, null, 0);
        says("tắt auto hold", c, Commands.Kind.AUTO_HOLD, 0);
        says("bật chờ khi rời xe 30 phút", c, Commands.Kind.LINGER, 1);
        says("bật chờ khi rời xe hai giờ", c, Commands.Kind.LINGER, 4);
        says("tắt chờ khi rời xe", c, Commands.Kind.LINGER, 0);
        says("bật chờ khi rời xe", no, null, 0);
        says("rời xe", VoiceIntent.Type.LEAVE, null, 0);
        says("độ sáng 50", VoiceIntent.Type.BRIGHT, null, 50);
        says("giảm độ sáng", VoiceIntent.Type.BRIGHT_STEP, null, -15);
        assertTrue(Talk.needsConfirm(VoiceIntent.parse("bật chờ khi rời xe 1 giờ")));
        says("thủ đô của nước Úc là gì", no, null, 0);
        says("20 đô la bằng bao nhiêu tiền", no, null, 0);
        says("thời tiết lúc 5 giờ chiều", no, null, 0);
        says("quạt mức 5", c, Commands.Kind.FAN, 5);
    }

    @Test public void wheelIgnoresOldValue() {
        HoldKey h = new HoldKey();
        h.expectReplay();
        assertTrue(h.replayed());
        assertFalse(h.replayed());
        assertTrue(h.press(0));
    }

    @Test public void autoEqSkipsAddedApps() {
        String d = "             21    yes   1500     441      12 A  0x000\n             22    yes   1501     449      13 A  0x000\n";
        assertArrayEquals(new int[]{449}, Sound.playing(d, new HashSet<>(Arrays.asList(1500, 9))));
        assertFalse(Route.isCar(Route.AUTO));
        assertEquals(Route.CAR_REOPEN_MODE, Route.car(Route.AUTO));
        assertEquals("Tự động", Route.NAMES[Route.AUTO]);
        assertEquals(Route.AUTO, Backup.route(""));
    }

    @Test public void songsAreNotPlayCommands() {
        assertEquals("nhạc sơn tùng", Songs.wanted("Mở nhạc của Sơn Tùng"));
        assertEquals("anh không muốn nó dễ dàng", Songs.wanted("phát bài hát Anh Không Muốn Nó Dễ Dàng."));
        assertEquals("nhạc trẻ", Songs.wanted("cho tôi nghe nhạc trẻ"));
        for (String s : new String[]{"mở nhạc", "phát nhạc", "phát nhạc lên", "mở bài tiếp theo", "phát bài sau", "dừng nhạc", "đừng mở nhạc", "mở nhạc trên Spotify", "bật nhạc to lên", "bật điều hòa"}) assertNull(s, Songs.wanted(s));
        assertEquals("SONG:0", v("mở nhạc của Sơn Tùng"));
        assertEquals("2eY7-8U4ug8", Songs.first("x{\"videoRenderer\":{\"videoId\":\"2eY7-8U4ug8\",\"a\":1}}"));
        assertNull(Songs.first("trống"));
    }

    @Test public void onlySilentHiddenAppsAreStopped() {
        java.util.Map<String, Integer> now = new java.util.HashMap<String, Integer>();
        now.put("tiktok", 400); now.put("video", 100); now.put("nhac", 400); now.put("moi", 400);
        java.util.Set<String> before = new java.util.TreeSet<String>(java.util.Arrays.asList("tiktok", "video", "nhac"));
        assertEquals(java.util.Collections.singleton("tiktok"), Smooth.stale(before, now, java.util.Collections.singleton("nhac")));
        assertTrue(Smooth.spared("vn.vietmap.live", "") && Smooth.spared("com.google.android.tts", "") && Smooth.spared("ban.phim", "ban.phim/.Ime"));
        assertFalse(Smooth.spared("com.zhiliaoapp.musically", "null null null"));
    }

    @Test public void newestAppOnGitHub() {
        assertEquals("r/download/32.99s/SmartTube_stable_32.99_arm64-v8a.apk", Shop.latest("r/", "https://github.com/a/b/releases/tag/32.99s", "SmartTube_stable_{v}_arm64-v8a.apk"));
        assertEquals("r/download/v32.1/app-release.apk", Shop.latest("r/", "https://github.com/a/b/releases/tag/v32.1", "app-release.apk"));
    }

    @Test public void reportsCarryNoPrivateText() {
        String s = Report.trace(new RuntimeException("iPhone của A", new java.io.IOException("/storage/anh")));
        assertTrue(s.startsWith("java.lang.RuntimeException\n") && s.contains("do java.io.IOException\n") && s.contains("reportsCarryNoPrivateText"));
        assertFalse(s.contains("iPhone") || s.contains("storage"));
        assertEquals("ok", Report.outcome(Commands.DONE)); assertEquals("khong-doi", Report.outcome(Commands.UNCHANGED));
        assertEquals("tu-choi", Report.outcome(Commands.REFUSED + "x")); assertNull(Report.outcome("Chưa gửi: xe phải ở số P và đứng yên"));
    }

    @Test public void carsAreCountedOncePerPeriod() {
        long day = 86400000L, thu = 20818 * day; // Thứ Năm 31/12/2026, giờ UTC.
        assertEquals(Arrays.asList("ngay", "tuan", "thang", "moi"), Report.turns(0, thu));
        assertEquals(java.util.Collections.<String>emptyList(), Report.turns(thu, thu + day - 1));
        assertEquals(Arrays.asList("ngay", "thang"), Report.turns(thu, thu + day));
        assertEquals(Arrays.asList("ngay"), Report.turns(thu + day, thu + 3 * day));
        assertEquals(Arrays.asList("ngay", "tuan"), Report.turns(thu + 3 * day, thu + 4 * day));
    }

    @Test public void reconnectsTheLastPhoneFirst() {
        java.util.List<String> all = Arrays.asList("A", "B");
        assertEquals("B", WirelessCarPlay.next(all, "B", 0));
        assertEquals("A", WirelessCarPlay.next(all, "", 0));
        assertEquals("B", WirelessCarPlay.next(all, "A", 1));
        assertNull(WirelessCarPlay.next(new java.util.ArrayList<String>(), "A", 0));
    }

    @Test public void homeButtonFollowsTheScreen() {
        assertEquals(QuickBar.Item.CARPLAY, QuickBar.target(true, false, false, true));
        assertEquals(QuickBar.Item.HOME, QuickBar.target(true, false, false, false));
        assertEquals(QuickBar.Item.OPEN, QuickBar.target(false, false, true, true));
        assertEquals(QuickBar.Item.OPEN, QuickBar.target(false, true, false, true));
        assertEquals(QuickBar.Item.HOME, QuickBar.target(false, false, false, true));
    }

    @Test public void phoneAlreadyOnBluetoothBeatsTheLastOne() {
        assertEquals("B", WirelessCarPlay.prefer("", "B", "A", ""));
        assertEquals("A", WirelessCarPlay.prefer("", null, "A", ""));
        assertEquals("C", WirelessCarPlay.prefer("C", "B", "A", ""));
        assertEquals("", WirelessCarPlay.prefer("", "B", "A", "B"));
    }

    @Test public void onlyAnAnsweredPhoneIsPicked() {
        assertNull(WirelessCarPlay.pick(new java.util.ArrayList<String>(), "A", ""));
        assertNull(WirelessCarPlay.pick(Arrays.asList("B"), "A", ""));
        assertEquals("B", WirelessCarPlay.pick(Arrays.asList("A", "B"), "", "A"));
        assertEquals("A", WirelessCarPlay.pick(Arrays.asList("A"), "", "A"));
    }

    @Test public void preferredPhoneIsCalledEveryOtherTime() {
        java.util.List<String> all = Arrays.asList("A", "B", "C");
        assertEquals("C", WirelessCarPlay.next(all, "C", "B", 0));
        assertEquals("C", WirelessCarPlay.next(all, "C", "B", 2));
        assertEquals(WirelessCarPlay.next(all, "B", 1), WirelessCarPlay.next(all, "C", "B", 3));
        assertEquals("B", WirelessCarPlay.next(all, "", "B", 0));
        // Máy ưu tiên đã bị gỡ khỏi Bluetooth.
        assertEquals("B", WirelessCarPlay.next(all, "X", "B", 0));
    }

    @Test public void rememberedPhonesSurviveOddNames() {
        java.util.Map<String, String> m = Memory.phones("AA:1|iPhone|của A\nhỏng\nBB:2|\n");
        assertEquals(2, m.size()); assertEquals("iPhone|của A", m.get("AA:1")); assertEquals("", m.get("BB:2"));
    }

    @Test public void newChoiceStopsTheOldConnection() {
        int first = WirelessCarPlay.cancel();
        assertTrue(WirelessCarPlay.current(first));
        int second = WirelessCarPlay.cancel();
        assertFalse(WirelessCarPlay.current(first)); assertTrue(WirelessCarPlay.current(second));
    }

    @Test public void videoColours() {
        assertEquals(0xFF000000, Film.rgb(16, 128, 128)); assertEquals(0xFFFFFFFF, Film.rgb(235, 128, 128));
        assertTrue((Film.rgb(81, 90, 240) >> 16 & 255) > 240);
    }

    @Test public void loadIsAPercentage() {
        assertEquals("25%", Load.percent(1, 4));
        assertEquals("100%", Load.percent(5, 4));
        // Chưa có lần đo trước, hoặc bộ đếm vừa về 0.
        assertEquals(Snapshot.NONE, Load.percent(0, 0));
        assertEquals(Snapshot.NONE, Load.percent(-3, 10));
    }

    @Test public void tripShowsDistanceTimeAndBattery() {
        assertArrayEquals(new String[]{"12,3 km", "59 phút", "4,1%"}, Trip.text(1348.1f, 68.7f, 1360.4, 64.6, 59 * 60000 + 5));
        // Sạc giữa chuyến không hiện số âm; chưa có mốc đầu thì để trống.
        assertArrayEquals(new String[]{"0,0 km", "1:05", "0,0%"}, Trip.text(10f, 50f, 10.0, 70.0, 65 * 60000));
        assertArrayEquals(new String[]{Snapshot.NONE, "0 phút", Snapshot.NONE}, Trip.text(null, null, 10.0, 70.0, 0));
    }

    @Test public void copyKeepsEveryByte() throws Exception {
        java.io.File a = java.io.File.createTempFile("chep", ".a"), b = java.io.File.createTempFile("chep", ".b");
        byte[] data = new byte[150001];
        new Random(1).nextBytes(data);
        java.nio.file.Files.write(a.toPath(), data);
        java.nio.file.Files.write(b.toPath(), new byte[200000]);
        Files.copy(a, b);
        assertArrayEquals(data, java.nio.file.Files.readAllBytes(b.toPath()));
        a.delete();
        b.delete();
    }

    @Test public void otherWaysToSayIt() {
        String[][] same = {{"cho mát tí", "nóng quá"}, {"trời nóng lắm", "nóng quá"}, {"rét quá", "lạnh quá"}, {"cho ấm lên", "lạnh quá"}, {"mở quạt", "bật điều hòa"},
            {"quạt to lên", "tăng quạt"}, {"gió to quá", "giảm quạt"}, {"mùi quá", "bật gió trong"}, {"kính bị mờ", "bật sấy kính trước"}, {"ngột ngạt quá", "hé kính"},
            {"ồn quá", "nhỏ lại"}, {"đổi bài khác đi", "bài tiếp theo"}, {"nghe nhạc đi", "phát nhạc"}, {"chói mắt quá", "giảm độ sáng"}, {"còn chạy được bao xa", "pin còn bao nhiêu"}};
        for (String[] s : same) {
            VoiceIntent a = VoiceIntent.parse(s[0]), b = VoiceIntent.parse(s[1]);
            assertNotEquals(s[1], VoiceIntent.Type.UNKNOWN, b.type);
            assertEquals(s[0], b.type + " " + b.kind + " " + b.value, a.type + " " + a.kind + " " + a.value);
        }
        assertEquals(Commands.Kind.FAN, VoiceIntent.parse("bật quạt mức 3").kind);
        assertEquals(Commands.Kind.WINDOWS, VoiceIntent.parse("mở kính").kind);
        for (String s : new String[]{"hôm nay nóng thế nào", "đừng cho mát", "tôi qua nhà", "cho âm thanh", "bí quyết nấu ăn"}) assertEquals(s, VoiceIntent.Type.UNKNOWN, VoiceIntent.parse(s).type);
    }

    @Test public void nearMissesAreGuessedOrAsked() {
        for (String p : VoiceGuess.PHRASES) assertNotEquals(p, VoiceIntent.Type.UNKNOWN, VoiceIntent.parse(p).type);
        String[][] near = {{"mở kính bên lãi", "mở kính bên lái"}, {"đóng kín", "đóng kính"}, {"bậc điều hoa", "bật điều hòa"}, {"bật đèn viên", "bật đèn viền"}, {"tắc đèn viền", "tắt đèn viền"}, {"bật sấy kín", "bật sấy kính sau"}, {"mở cốt sau", "mở cốp sau"}};
        for (String[] n : near) {
            VoiceGuess.Found f = VoiceGuess.find(n[0]);
            assertNotNull(n[0], f);
            if (!n[0].equals("bật sấy kín")) assertEquals(n[0], n[1], f.phrase);
        }
        // Kính, cốp, rời xe luôn phải hỏi lại khi nghe không đúng hẳn.
        for (String s : new String[]{"đóng kín", "mở cốt sau", "dời xe", "đóng hết kín"}) assertFalse(s, VoiceGuess.find(s) != null && VoiceGuess.find(s).sure);
        for (String s : new String[]{"đừng mở kín", "không đóng kín", "giá vàng hôm nay", "mấy giờ rồi", "thủ đô nước Pháp", "kể chuyện cười", "mở zalo", "mở tiktok", "thời tiết ngày mai"}) assertNull(s, VoiceGuess.find(s));
    }

    @Test public void yesMeansThePhraseJustAsked() {
        for (String s : new String[]{"đúng", "Đúng rồi", "ừ", "ok", "có"}) assertTrue(s, VoiceGuess.yes(s));
        for (String s : new String[]{"không", "dừng nhạc", "đúng không", ""}) assertFalse(s, VoiceGuess.yes(s));
    }

    @Test public void lingerCodes() {
        int[][] codes = {{0, 0}, {0x201B0102, 1}, {0x201B0104, 2}, {0x201B0106, 4}, {0x201B0112, 16}, {0x201B0114, -1}};
        for (int[] c : codes) assertEquals(Integer.valueOf(c[1]), new Snapshot(java.util.Collections.singletonMap(Signals.LINGER, Reading.of(c[0], 0))).linger());
        assertEquals("1 giờ", Snapshot.lingerName(2));
    }

    @Test public void reopeningOneOfThePairBringsTheOtherBack() {
        Tasks.Task video = window(1, "yt", Tasks.FREEFORM), list = window(2, "yt", Tasks.FREEFORM), map = window(3, "map", Tasks.FREEFORM),
            home = window(4, "home", Tasks.FULLSCREEN);
        assertEquals(3, SplitWindows.partner(java.util.Arrays.asList(video, list, home, map), 1, "map", "yt"));
        assertEquals(-1, SplitWindows.partner(java.util.Arrays.asList(video, list, map, home), 1, "map", "yt"));
        assertEquals(-1, SplitWindows.partner(java.util.Arrays.asList(home, video, map), 4, "map", "yt"));
        assertEquals(-1, SplitWindows.partner(java.util.Arrays.asList(video, home), 1, "map", "yt"));
    }

    /** Chữ phải đọc được trên mọi nền: nền tối không quá sáng, nền sáng không quá tối. */
    @Test public void backdropKeepsTextReadable() {
        assertEquals(Look.BACKS.length, Backdrop.SCENES.length + 2);
        int[] white = new int[480 * 224], black = new int[480 * 224];
        java.util.Arrays.fill(white, 0xFFFFFFFF);
        java.util.List<int[]> dark = new java.util.ArrayList<int[]>(), light = new java.util.ArrayList<int[]>();
        for (int i = 0; i < Backdrop.SCENES.length; i++) {
            dark.add(Backdrop.scene(i, false));
            light.add(Backdrop.scene(i, true));
        }
        dark.add(Backdrop.soft(Backdrop.average(white, 480, 224), false));
        light.add(Backdrop.soft(Backdrop.average(black, 480, 224), true));
        assertEquals(480 * 224, Backdrop.soft(null, false).length);
        assertEquals(60 * 28, Backdrop.average(new int[30 * 10], 30, 10).length);
        for (int[] all : dark) for (int p : all) assertTrue(grey(p) < 0.47);
        for (int[] all : light) for (int p : all) assertTrue(grey(p) > 0.6);
    }

    private static double grey(int p) { return (0.299 * (p >> 16 & 255) + 0.587 * (p >> 8 & 255) + 0.114 * (p & 255)) / 255; }

    @Test public void updateNeedsTheAuthorsSignature() throws Exception {
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("EC");
        g.initialize(256);
        java.security.KeyPair mine = g.generateKeyPair(), other = g.generateKeyPair();
        java.io.File f = java.io.File.createTempFile("apk", ""), sig = java.io.File.createTempFile("sig", "");
        java.nio.file.Files.write(f.toPath(), new byte[200000]);
        java.security.Signature s = java.security.Signature.getInstance("SHA256withECDSA");
        s.initSign(mine.getPrivate());
        s.update(new byte[200000]);
        java.nio.file.Files.write(sig.toPath(), s.sign());
        String key = new java.math.BigInteger(1, mine.getPublic().getEncoded()).toString(16);
        assertTrue(Updater.signed(f, sig, key));
        assertFalse(Updater.signed(f, sig, new java.math.BigInteger(1, other.getPublic().getEncoded()).toString(16)));
        java.nio.file.Files.write(f.toPath(), new byte[200001]);
        assertFalse(Updater.signed(f, sig, key));
        java.nio.file.Files.write(sig.toPath(), new byte[0]);
        assertFalse(Updater.signed(f, sig, key));
        f.delete();
        sig.delete();
    }

    @Test public void lockedAutoHoldIsNotSent() {
        Real r = new Real();
        r.put(Signals.AUTO_HOLD, false, 1);
        assertEquals(Commands.HOLD_LOCKED, cmd(r).send(Commands.Kind.AUTO_HOLD, 1));
        assertEquals(0, r.writes);
        r.put(Signals.AUTO_HOLD, 0, 0);
        assertEquals(Commands.DONE, cmd(r).send(Commands.Kind.AUTO_HOLD, 1));
    }
}
