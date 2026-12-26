"""Desktop JVM integration checks. Small Android doubles model failures, never shipped."""
from pathlib import Path
import sys,subprocess
temp=Path(sys.argv[1])
app="com.zeekrview.parked."
def make(name,body):
    pkg,cs=name.rsplit(".",1)
    p=temp/("fakes/"+name.replace(".","/")+".java")
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_text("package "+pkg+";\n"+body+"\n",encoding="utf-8")
def stub(name,body='',ext=''):
    make(name,"public class "+name.split('.')[-1]+ext+" { "+body+" }")
stub("android.os.Looper","public static Looper getMainLooper(){return new Looper();}")
stub("android.os.SystemClock","public static long time=1200;public static long elapsedRealtime(){return time;}")
stub("android.os.HandlerThread","public HandlerThread(String n){}public void start(){} public Looper getLooper(){return new Looper();}public void quitSafely(){}")
stub("android.os.Handler",'''public Handler(Looper l){} public boolean post(Runnable r){r.run();return true;}
  public static java.util.List<Job> jobs=new java.util.ArrayList<>();
  record Job(Handler h,Runnable r,long at){}
  public boolean postDelayed(Runnable r,long ms){jobs.add(new Job(this,r,SystemClock.time+ms));return true;}
  public void removeCallbacksAndMessages(Object x){jobs.removeIf(j->j.h==this);}
  public void removeCallbacks(Runnable r){jobs.removeIf(j->j.r==r);}
  public static void advance(long ms){
    long stop=SystemClock.time+ms;
    while(true){
        Job next=null;
        for(Job j:jobs)if(j.at<=stop&&(next==null||j.at<next.at))next=j;
        if(next==null)break;
        jobs.remove(next);SystemClock.time=next.at;next.r.run();
    }
    SystemClock.time=stop;
  }''')
stub("android.os.Process","public static int myUid(){return 10307;}")
stub("android.os.Build",'public static String MODEL="JVM unit"; public static class VERSION{public static int SDK_INT=32;public static String RELEASE="12";}')
stub("android.os.Bundle",'''public int getInt(String k,int d){return d;} public boolean getBoolean(String k){return false;}
  public boolean getBoolean(String k,boolean d){return d;} public void putBoolean(String k,boolean v){}public void putInt(String k,int v){}''')
make("android.os.IBinder","public interface IBinder{}")
stub("android.Manifest",'public static class permission{public static String CAMERA="android.permission.CAMERA";}')
stub("android.content.SharedPreferences",'''java.util.Map<String,Object> values=new java.util.HashMap<>();
    public String getString(String k,String d){return (String)values.getOrDefault(k,d);}
    public int getInt(String k,int d){return (int)values.getOrDefault(k,d);}
    public boolean getBoolean(String k,boolean d){return (boolean)values.getOrDefault(k,d);}
    public float getFloat(String k,float d){return (float)values.getOrDefault(k,d);}
    public Editor edit(){return new Editor();}
    public class Editor{
        public Editor putInt(String k,int v){values.put(k,v);return this;}
        public Editor putFloat(String k,float v){values.put(k,v);return this;}
        public Editor putBoolean(String k,boolean v){values.put(k,v);return this;}
        public Editor putString(String k,String v){values.put(k,v);return this;}
        public void apply(){}
    }''')
stub("android.content.Intent",'''public Class<?> target;
    public Intent(Context c,Class<?> t){target=t;} public Intent(String s){action=s;} public Intent(String s,android.net.Uri u){action=s;}
    public static int FLAG_ACTIVITY_CLEAR_TOP=1,FLAG_ACTIVITY_SINGLE_TOP=2,FLAG_ACTIVITY_NEW_TASK=4,FLAG_ACTIVITY_NO_ANIMATION=8;
    public static String ACTION_MAIN="android.intent.action.MAIN",CATEGORY_HOME="android.intent.category.HOME";
    public String action="",category="";public String getAction(){return action;}
    public Intent setAction(String a){action=a;return this;}public Intent setPackage(String s){return this;}
    public Intent setFlags(int i){return this;}public Intent addFlags(int i){return this;}
    public Intent addCategory(String c){category=c;return this;}
    java.util.Map<String,Object> data=new java.util.HashMap<>();
    public Intent putExtra(String k,Object v){data.put(k,v);return this;}
    public int getIntExtra(String k,int d){return (int)data.getOrDefault(k,d);}
    public long getLongExtra(String k,long d){return (long)data.getOrDefault(k,d);}
    public boolean getBooleanExtra(String k,boolean d){return (boolean)data.getOrDefault(k,d);}
''')
stub("android.content.pm.PackageManager",'''public static int GET_PERMISSIONS=1,PERMISSION_GRANTED=0;
    public static class PackageInfo{public String[] requestedPermissions={"android.permission.SYSTEM_ALERT_WINDOW","android.permission.INTERNAL_SYSTEM_WINDOW"};}
    public PackageInfo getPackageInfo(String pkg,int f){return new PackageInfo();}
    public PermissionInfo getPermissionInfo(String key,int f){return new PermissionInfo();}''')
stub("android.content.pm.PermissionInfo","public int getProtection(){return 2;}")
stub("android.content.pm.ApplicationInfo","public int icon=1;")
stub("android.content.Context",'''public static boolean camera=true;public static int homeStarts;
    public static int MODE_PRIVATE=0;
    public int boundDisplayId=0;
    static java.util.Map<String,SharedPreferences> map=new java.util.HashMap<>();
    public SharedPreferences getSharedPreferences(String k,int m){return map.computeIfAbsent(k,s->new SharedPreferences());}
    public int checkSelfPermission(String s){return s.equals(android.Manifest.permission.CAMERA)&&camera?0:-1;}
    public String getPackageName(){return "com.zeekr.mirror.sidepanel.hud";}
    public Context getApplicationContext(){return this;}
    public Context createDisplayContext(android.view.Display d){assert d.getDisplayId()==0||d.getDisplayId()==2;Context c=new Context();c.boundDisplayId=d.getDisplayId();return c;}
    public Context createWindowContext(int type,android.os.Bundle b){if(boundDisplayId==0)assert type==2038;Context c=new Context();c.boundDisplayId=boundDisplayId;return c;}
    public android.content.pm.ApplicationInfo getApplicationInfo(){return new android.content.pm.ApplicationInfo();}
    public android.content.pm.PackageManager getPackageManager(){return new android.content.pm.PackageManager();}
    @SuppressWarnings("unchecked")
    public <T>T getSystemService(Class<T> c){
        if(c==android.view.WindowManager.class)return (T)new android.view.WindowManager(boundDisplayId);
        try{return c.getConstructor().newInstance();}catch(Exception e){throw new RuntimeException(e);}
    }
    public Object startForegroundService(Intent in){
        new com.zeekrview.parked.DisplayService().onStartCommand(in,0,1);return in;
    }
''')
stub("android.content.res.Configuration")
stub("android.content.res.ColorStateList","public static ColorStateList valueOf(int i){return new ColorStateList();}")
stub("android.net.Uri","public static Uri parse(String s){return new Uri();}")
stub("android.provider.Settings",'''public static boolean allow;
    public static boolean canDrawOverlays(android.content.Context c){return allow;}
    public static String ACTION_APPLICATION_DETAILS_SETTINGS="app",ACTION_MANAGE_APPLICATIONS_SETTINGS="apps",ACTION_MANAGE_OVERLAY_PERMISSION="overlay";''')
stub("android.app.AppOpsManager",'''public static int op=1;public static String OPSTR_SYSTEM_ALERT_WINDOW="overlay";
    public int checkOpNoThrow(String name,int uid,String pkg){return op;}''')
stub("android.hardware.camera2.CameraAccessException","public int getReason(){return 1;}"," extends Exception")
stub("android.hardware.camera2.CameraManager",'public String[] getCameraIdList(){return new String[]{"1","8"};}')
stub("android.car.Car",'''public static int code=0;public static Car createCar(android.content.Context c){return new Car();}
 public Car getCarManager(String n){assert n.equals("light_zeekr");return this;}
 public int getIntProperty(int p,int area){assert area==0;assert p==0x401B||p==0x401C;return p==0x401B?code&1:code>>1;}
 public void disconnect(){}''')
stub("android.hardware.display.DisplayManager",'''public static boolean dashboard=true,center=true,hud=false;public static int reads,mainReads;
 public android.view.Display[] getDisplays(){
  reads++;
  java.util.List<android.view.Display> l=new java.util.ArrayList<>();
  l.add(new android.view.Display(0));
  if(dashboard)l.add(new android.view.Display(4));
  if(hud)l.add(new android.view.Display(2));
  return l.toArray(new android.view.Display[0]);
 }
 public android.view.Display getDisplay(int id){if(id==0){mainReads++;return center?new android.view.Display(0):null;}reads++;if(id==4&&dashboard)return new android.view.Display(4);if(id==2&&hud)return new android.view.Display(2);return null;}''')
stub("android.view.Display",'''int id;public Display(int i){id=i;}public int getDisplayId(){return id;}
 public boolean isValid(){return id==0||(id==4&&android.hardware.display.DisplayManager.dashboard)||(id==2&&android.hardware.display.DisplayManager.hud);}
 public void getSize(android.graphics.Point p){getRealSize(p);}
 public void getRealSize(android.graphics.Point p){p.x=id==2?1024:2560;p.y=id==4?536:id==2?576:1440;}
 public Mode getMode(){return new Mode();} public String getName(){return id==2?"HUD":"test";}
 public class Mode{public int getPhysicalWidth(){return id==2?1024:2560;}public int getPhysicalHeight(){return id==4?536:id==2?576:1440;}}''')
stub("android.view.Gravity","public static int LEFT=1,RIGHT=2,TOP=4,BOTTOM=8,CENTER_HORIZONTAL=16,CENTER_VERTICAL=32,CENTER=48;")
stub("android.graphics.Point","public int x,y;")
stub("android.graphics.Outline","public void setRoundRect(int l,int t,int r,int b,float rad){}")
stub("android.graphics.SurfaceTexture","public SurfaceTexture(int id){}")
stub("android.graphics.Color","public static int TRANSPARENT=0,WHITE=-1,BLACK=0xff000000;")
stub("android.graphics.Typeface","public static Typeface DEFAULT_BOLD;")
stub("android.graphics.PixelFormat","public static int TRANSLUCENT=-3;")
stub("android.graphics.drawable.ColorDrawable","public ColorDrawable(int color){}")
stub("android.graphics.drawable.GradientDrawable","public void setColor(int i){}public void setCornerRadius(float f){}public void setStroke(int i,int c){}")
stub("android.graphics.drawable.RippleDrawable","public RippleDrawable(Object a,Object b,Object c){}")
stub("android.util.TypedValue","public static int COMPLEX_UNIT_PX=1;")
stub("android.text.TextUtils","public static boolean equals(CharSequence a,CharSequence b){return a.equals(b);} public static class TruncateAt{public static int END;}")
stub("android.view.MotionEvent",'''public static final int ACTION_DOWN=0,ACTION_POINTER_DOWN=5,ACTION_MOVE=2,ACTION_UP=1,ACTION_CANCEL=3;
 public int act;public float rx,ry,lx,ly,x1,y1;public int count=1;
 public MotionEvent(){}
 public MotionEvent(int a,float rawX,float rawY,float locX,float locY){act=a;rx=rawX;ry=rawY;lx=locX;ly=locY;}
 public int getActionMasked(){return act;} public int getPointerCount(){return count;}
 public float getX(int i){return i==0?lx:x1;}public float getY(int i){return i==0?ly:y1;}
 public float getRawX(){return rx;} public float getRawY(){return ry;}''')
stub("android.view.ViewOutlineProvider","public void getOutline(View v,android.graphics.Outline o){}")
stub("android.view.View",'''public static int VISIBLE=0,INVISIBLE=4,GONE=8;public static boolean visible=true;
 public int visibility=0,bgColor=-1;public boolean enabled=true,clipOutline;public float alpha=1f;public Object layout,tag;android.content.Context c;
 public View(android.content.Context q){c=q;}public android.content.Context getContext(){return c;}
 public Object getTag(){return tag;} public void setTag(Object o){tag=o;}
 public void setBackground(Object g){}public void setBackgroundColor(int col){bgColor=col;}public void setFocusable(boolean b){}
 public void setOutlineProvider(Object p){}public void setClipToOutline(boolean b){clipOutline=b;}public void invalidateOutline(){}
 public void setVisibility(int n){visibility=n;}public void setEnabled(boolean b){enabled=b;} public void setAlpha(float a){alpha=a;}
 public int getWidth(){return 1640;}public int getHeight(){return 900;}
 public boolean isShown(){return visible&&visibility==0;}public boolean isAttachedToWindow(){return true;}
 public int getWindowVisibility(){return visible?0:4;} public void getLocationOnScreen(int[] xy){}
 public void setPadding(int a,int b,int c,int d){}public void setContentDescription(String s){}
 public void post(Runnable r){r.run();}
 public void setLayoutParams(Object p){layout=p;}public Object getLayoutParams(){return layout;}
 public interface OnTouchListener {boolean onTouch(View v,MotionEvent e);}
 public interface OnClickListener {void onClick(View v);}
 public interface OnLayoutChangeListener{void onLayoutChange(View v,int i,int j,int k,int l,int a,int b,int c,int d);}
 public OnClickListener click;public OnLayoutChangeListener layoutListener;public void setOnClickListener(OnClickListener c){click=c;}public void setOnTouchListener(OnTouchListener t){}
 public void addOnLayoutChangeListener(OnLayoutChangeListener l){layoutListener=l;}
''')
stub("android.view.TextureView",'''public SurfaceTextureListener listener;public boolean opaque=true;
 public TextureView(android.content.Context c){super(c);}
 public void setOpaque(boolean b){opaque=b;}
 public void setSurfaceTextureListener(SurfaceTextureListener l){listener=l;}
 public interface SurfaceTextureListener{
  void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st,int w,int h);
  void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st,int w,int h);
  boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st);
  void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st);
 }
'''," extends android.view.View")
stub("android.widget.LinearLayout",'''public static int VERTICAL=1;
 public LinearLayout(android.content.Context c){super(c);}
 public void setOrientation(int o){}public void setGravity(int g){}
 public void addView(android.view.View v){}
'''," extends android.view.View")
stub("android.widget.FrameLayout",'''public java.util.List<android.view.View> children=new java.util.ArrayList<>();
 public FrameLayout(android.content.Context c){super(c);}
 public void addView(android.view.View v,LayoutParams p){children.add(v);v.layout=p;}
 public void addView(android.view.View v,int i,LayoutParams p){children.add(i,v);v.layout=p;}
 public void removeAllViews(){children.clear();}public int getChildCount(){return children.size();}
 public static class LayoutParams{
 public static final int MATCH_PARENT=-1,WRAP_CONTENT=-2;
 public int leftMargin,topMargin,width,height,gravity;public LayoutParams(int w,int h){width=w;height=h;}public LayoutParams(int w,int h,int g){this(w,h);gravity=g;}
 public void setMargins(int l,int t,int r,int b){leftMargin=l;topMargin=t;}
 }'''," extends android.view.View")
stub("android.widget.TextView",'''public String text=""; public int font,rows=1,minWidth;public TextView(android.content.Context c){super(c);}
 public String getText(){return text;}public void setText(String s){text=s;}public void setMinWidth(int w){minWidth=w;}
 public void setTextColor(int c){}public void setTextSize(int u,float f){font=(int)f;}public void setTypeface(Object o){}
 public void setIncludeFontPadding(boolean b){}public void setGravity(int g){}public void setSingleLine(boolean b){}
 public void setEllipsize(int i){}public void setMaxLines(int n){rows=n;}public void setLineSpacing(float a,float b){}
'''," extends android.view.View")
stub("android.widget.ImageView","public ImageView(android.content.Context c){super(c);} public void setImageResource(int i){}"," extends android.view.View")
stub("android.widget.SeekBar",'''public SeekBar(android.content.Context c){super(c);}
 public interface OnSeekBarChangeListener{void onProgressChanged(SeekBar s,int i,boolean b);void onStartTrackingTouch(SeekBar s);void onStopTrackingTouch(SeekBar s);}
 public void setOnSeekBarChangeListener(OnSeekBarChangeListener l){}public void setMax(int i){}public void setProgress(int i){}
 public void setSplitTrack(boolean b){}public void setProgressTintList(Object c){}public void setThumbTintList(Object c){}public boolean isPressed(){return false;}
'''," extends android.view.View")
stub("android.widget.Toast","public static int LENGTH_SHORT=0,LENGTH_LONG=1;public static Toast makeText(Object o,String s,int k){return new Toast();}public void show(){}")
stub("android.view.WindowManager",'''public static int calls,overlay,hudOverlay,lastHudType;public static boolean reject;
 public static java.util.Set<Integer> rejectHudTypes=new java.util.HashSet<>();
 final int displayId;
 public WindowManager(){this(0);} public WindowManager(int id){displayId=id;}
 public Display getDefaultDisplay(){return new Display(displayId);}
 public void addView(View v,LayoutParams lp){
  if(displayId==2){
   if(rejectHudTypes.contains(lp.type))throw new SecurityException("hud rejected "+lp.type);
   hudOverlay++;lastHudType=lp.type;return;
  }
  calls++;assert lp.type==2038;if(reject)throw new SecurityException("rejected");overlay++;
 }
 public void removeViewImmediate(View v){if(displayId==2)hudOverlay=Math.max(0,hudOverlay-1);else overlay=Math.max(0,overlay-1);}
 public void updateViewLayout(View v,LayoutParams lp){}
 public static class LayoutParams{
 public static int TYPE_APPLICATION_OVERLAY=2038,FLAG_NOT_TOUCHABLE=1,FLAG_NOT_FOCUSABLE=2,FLAG_DIM_BEHIND=4,FLAG_HARDWARE_ACCELERATED=8,FLAG_NOT_TOUCH_MODAL=16,FLAG_LAYOUT_IN_SCREEN=256,FLAG_LAYOUT_NO_LIMITS=512,FLAG_FULLSCREEN=1024,MATCH_PARENT=-1;
 public int width,height,x,y,gravity,type,flags,fitInsetsTypes=-1;public float alpha=1f,dimAmount=0f;public LayoutParams(){} public LayoutParams(int w,int h,int t,int f,int p){width=w;height=h;type=t;flags=f;}
 public void setTitle(String s){} public void setFitInsetsTypes(int t){fitInsetsTypes=t;}
 }''')
stub("android.view.Window",'''WindowManager.LayoutParams params=new WindowManager.LayoutParams();View decor=new View(null);public void setStatusBarColor(int c){}public void setNavigationBarColor(int c){}
 public void setBackgroundDrawable(Object o){}public void clearFlags(int i){}public void addFlags(int f){}public void setGravity(int i){}
 public void setLayout(int w,int h){params.width=w;params.height=h;}public View getDecorView(){return decor;}
 public WindowManager.LayoutParams getAttributes(){return params;}public void setAttributes(WindowManager.LayoutParams p){params=p;}''')
stub("android.app.Presentation",'''public static int count,calls;static public boolean reject;
 android.view.Window win=new android.view.Window();android.content.Context c;boolean open;
 public Presentation(android.content.Context q,android.view.Display d){assert d.getDisplayId()==4||d.getDisplayId()==2;c=q;}
 public android.content.Context getContext(){return c;}public android.view.Window getWindow(){return win;}
 public void setContentView(Object v){}public interface Dismiss{void run(Object o);}public void setOnDismissListener(Dismiss l){}
 public void show(){calls++;if(reject)throw new IllegalStateException("no presentation");count++;open=true;}
 public void dismiss(){if(open)count--;open=false;}''')
stub("android.app.Activity",'''public boolean finished,removedTask;
 public void setContentView(Object v){}public android.view.Window getWindow(){return new android.view.Window();}
 protected void onCreate(android.os.Bundle b){}protected void onSaveInstanceState(android.os.Bundle b){}
 protected void onResume(){}protected void onPause(){}protected void onDestroy(){}
 public boolean isFinishing(){return finished;}public boolean isDestroyed(){return finished;}public void onBackPressed(){}
 public void finish(){finished=true;onDestroy();}public void finishAndRemoveTask(){removedTask=true;finish();}
 public void overridePendingTransition(int a,int b){}
 public void onRequestPermissionsResult(int i,String[] n,int[] r){}public void requestPermissions(String[] s,int i){}
 public boolean shouldShowRequestPermissionRationale(String s){return true;}public void moveTaskToBack(boolean b){}
 public void startActivity(android.content.Intent i){
  if(i.target==com.zeekrview.parked.RearActivity.class){com.zeekrview.parked.RearLauncher.open();return;}
  if(android.content.Intent.CATEGORY_HOME.equals(i.category)){android.content.Context.homeStarts++;return;}
  throw new RuntimeException("missing");
 }'''," extends android.content.Context")
stub("android.app.Service",'''public static int START_NOT_STICKY=2,STOP_FOREGROUND_REMOVE=1;public void stopSelf(){}public void stopSelf(int id){}
 public android.os.IBinder onBind(android.content.Intent i){return null;}public int onStartCommand(android.content.Intent i,int flags,int id){return 0;}
 public void onConfigurationChanged(android.content.res.Configuration c){}public void onDestroy(){}
 public void startActivity(android.content.Intent i){
  if(i.target==com.zeekrview.parked.RearActivity.class){com.zeekrview.parked.RearLauncher.open();return;}
  if(android.content.Intent.CATEGORY_HOME.equals(i.category))android.content.Context.homeStarts++;
 }
 public void startForeground(int id,Notification n,int... other){} public void stopForeground(int flags){}
'''," extends android.content.Context")
stub("android.app.AlertDialog",'''public interface Callback{void run(Object o,int i);}
 public static class Builder{ public Builder(Object c){} public Builder setTitle(String s){return this;}public Builder setMessage(String s){return this;}
 public Builder setItems(String[] a,Callback c){return this;}public Builder setPositiveButton(String s,Callback c){return this;}
 public Builder setNegativeButton(String s,Callback c){return this;}public void show(){}
 }''')
stub("android.app.NotificationManager","public static int IMPORTANCE_LOW=1;public void createNotificationChannel(NotificationChannel n){}public void notify(int id,Notification n){}")
stub("android.app.NotificationChannel","public NotificationChannel(String s,String name,int level){}")
stub("android.app.PendingIntent",'''public static int FLAG_IMMUTABLE=1,FLAG_UPDATE_CURRENT=2;
 public static PendingIntent getService(Object c,int i,Object in,int f){return new PendingIntent();}
 public static PendingIntent getActivity(Object c,int i,Object in,int f){return new PendingIntent();}''')
stub("android.app.Notification",'''public static class Builder{public Builder(Object c,String s){}public Builder setSmallIcon(int i){return this;}
 public Builder setContentTitle(String s){return this;}public Builder setContentText(String s){return this;}public Builder setContentIntent(PendingIntent p){return this;}
 public Builder setOnlyAlertOnce(boolean b){return this;}public Builder setOngoing(boolean b){return this;}public Builder addAction(Action a){return this;}
 public Notification build(){return new Notification();}}
 public static class Action{public static class Builder{public Builder(int i,String s,PendingIntent p){}public Action build(){return new Action();}}}''')
stub("android.R","public static class drawable{public static int ic_media_pause=1;}")
stub(app+"RearLauncher","public static void open(){RearActivity r=new RearActivity();r.onCreate(null);r.layoutStage(2560,1264);}")
stub(app+"Guide","public int side,radius,fitMode;public float[] crop={0,0,1,1},strip={0,0,1,1};public Guide(android.content.Context c,int n){super(c);side=n;}public void setView(float[] c,int r){crop=c.clone();radius=r;}public void setView(float[] c,int r,float[] s,int f){crop=c.clone();strip=s==null?new float[]{0,0,1,1}:s.clone();fitMode=f;radius=r;}public void invalidate(){}"," extends android.view.View")
stub(app+"Video",'''public static boolean fail,lastTesla;public static int current,lastFit,lastSide;public static int[] lastCenterL,lastCenterR,lastHudL,lastHudR;public int radius;public boolean teslaMode,forceRearTile8;public float[] crop={0,0,1,1};
 public java.util.function.Consumer<Float> onAspect;public java.util.function.Consumer<String> onRearSource;
 public Video(android.content.Context c,Object service,int side,int[] profile,java.util.function.Consumer<String> error){super(c);current++;lastSide=side;}
 public void stop(){current--;}public void configure(int[] p){}
 public void setTeslaMode(boolean on){teslaMode=on;lastTesla=on;}
 public boolean toggleRearChannel(){forceRearTile8=!forceRearTile8;return forceRearTile8;}
 public void configureViews(int[] cL,int[] cR,int[] hL,int[] hR,int fit){lastCenterL=cL.clone();lastCenterR=cR.clone();lastHudL=hL.clone();lastHudR=hR.clone();lastFit=fit;}
 public void setView(float[] c,int r){crop=c.clone();radius=r;}public void setHudSurface(android.graphics.SurfaceTexture st,int w,int h){}public boolean ready(){return !fail;}public void setSide(int s){lastSide=s;}
 public String error(long t){return fail?"8 号未收到首帧":"";}public String summary(){return fail?"取流中":"首帧 88 ms";}
'''," extends android.view.View")
files=[str(f) for f in Path("src").glob("*.java") if f.stem not in ["Capture","Video","Guide"]]
files.extend(str(f) for f in (temp/"fakes").rglob("*.java"))
subprocess.run(["javac","-encoding","UTF-8","-d",str(temp),*files,"tests/Flow.java"],check=True)
video_src=Path("src/Video.java").read_text(encoding="utf-8")
assert "pos = vec2(1. - cropped.x, cropped.y) * 2. - 1.;" in video_src, "Video VERTEX must horizontally mirror feed"
assert "setScaleX" not in Path("src/DisplayService.java").read_text(encoding="utf-8"), "Overlay boxes/labels must not be mirrored"
subprocess.run(["java","-ea","-cp",str(temp),app+"Flow"],check=True)

