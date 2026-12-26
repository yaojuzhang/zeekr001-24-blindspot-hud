package com.zeekrview.parked;
import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.camera2.CameraManager;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static com.zeekrview.parked.Policy.*;

public final class DisplayService extends Service implements Playback.Host {
    static DisplayService running;
    static int waiting=-1;
    static long pendingToken;
    static final String END="com.zeekr.mirror.sidepanel.hud.STOP";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private Context windowContext;
    WindowManager.LayoutParams lp;
    private Presentation panel;
    Presentation hudPanel;
    FrameLayout root,hudRoot,hudBox,fabRoot;
    private Display display;
    View border;
    TextView lock,corner,tagL,tagR,close,hudTagL,hudTagR,fabCircle,fabHandle;
    TextureView hudTexture;
    Guide hudChart;
    int hudDisplayId=-1,hudCanvasW,hudCanvasH;
    int[] hudRect;
    GestureDrag gestures;
    FabDrag fabGesture;
    Box box;
    Fab fab;
    WindowManager.LayoutParams fabLp;
    Playback engine;
    Trace trace;
    int target=-1,side,teslaSavedSide=1;
    boolean auto,real,testMode,testOverride,fabOnly,teslaOpen,teslaSavedAuto,teslaSavedTest,teslaSavedOverride;
    private boolean ended,chartCheck,inForeground;
    private long until;
    @Override public IBinder onBind(Intent in){return null;}
    @Override public int onStartCommand(Intent in,int flags,int id){
        if(in==null||END.equals(in.getAction())){
            stop("已停止");return START_NOT_STICKY;
        }
        if(running!=null||ended)return START_NOT_STICKY;
        int requested=in.getIntExtra("target",-1);
        if((requested!=FLOAT&&requested!=DASH)||waiting!=requested||in.getLongExtra("nonce",-1)!=pendingToken){
            stopSelf(id);return START_NOT_STICKY;
        }
        waiting=-1;target=requested;running=this;
        trace=new Trace(this,target);
        fabOnly=in.getBooleanExtra("fabOnly",false);
        boolean openTeslaNow=in.getBooleanExtra("openTesla",false);
        testMode=!fabOnly&&!openTeslaNow&&in.getBooleanExtra("test",false);
        auto=!fabOnly&&!openTeslaNow&&!testMode&&in.getBooleanExtra("auto",true);real=in.getBooleanExtra("real",true);
        side=clamp(in.getIntExtra("side",testMode?1:0),0,2);
        int displayId=in.getIntExtra("display",-1);
        try{
            announce();trace.progress("前台服务已启动");
            if(!fabOnly&&real&&!Hardware.camera(this)){fail("C1","相机权限未授予");return START_NOT_STICKY;}
            if(target==DASH){
                display=getSystemService(DisplayManager.class).getDisplay(displayId);
                if(Policy.external(target,false,displayId,Hardware.matches(display))!=DASH){
                    fail("D1","所选仪表 #"+displayId+" 不可用");return START_NOT_STICKY;
                }
                trace.put("screen",Hardware.detail(display));
            }else{
                Hardware.Overlay a=new Hardware.Overlay(this);
                chartCheck=manualCheck(a.op,auto,real)&&!a.allowed;
                if(Policy.external(target,a.allowed||chartCheck,displayId,false)!=FLOAT){
                    fail("A1","中控悬浮未获准 · "+a.report());return START_NOT_STICKY;
                }
                trace.put("screen","主屏 #0    TYPE_APPLICATION_OVERLAY 2038");
                trace.event(a.report());
                // Bind this service's one public overlay context to the selected center screen.
                try{
                    Display mainDisplay=getSystemService(DisplayManager.class).getDisplay(0);
                    if(mainDisplay==null||!mainDisplay.isValid()||mainDisplay.getDisplayId()!=0)
                        throw new IllegalStateException("主屏 #0 不可用");
                    windowContext=this;
                    if(Build.VERSION.SDK_INT>=30){
                        windowContext=createDisplayContext(mainDisplay).createWindowContext(
                            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
                    }
                    wm=windowContext.getSystemService(WindowManager.class);
                    if(wm==null||wm.getDefaultDisplay().getDisplayId()!=0)
                        throw new IllegalStateException("悬浮窗口未绑定主屏 #0");
                    box=Hardware.box(windowContext);
                    fab=Hardware.fab(windowContext);
                    trace.event("主屏 #0 已就绪 · "+box.measure());
                }catch(RuntimeException|LinkageError ex){
                    fail("W1","主屏窗口环境 · "+Hardware.explain(ex));return START_NOT_STICKY;
                }
            }
            until=SystemClock.elapsedRealtime()+15000;
            if(target==FLOAT&&Hardware.fabEnabled(this))mountFab();
            if(openTeslaNow){
                openTesla();
            }else if(!fabOnly){
                engine=new Playback(this,this,trace,auto,real,side);engine.start();
            }
            if(!ended)ui.post(monitor);
        }catch(RuntimeException|LinkageError ex){fail("S2","启动服务 · "+Hardware.explain(ex));}
        return START_NOT_STICKY;
    }
    private void announce(){
        String channel="hud_side_view";
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(channel,"24款001补盲运行",NotificationManager.IMPORTANCE_LOW));
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent content=PendingIntent.getActivity(this,11,new Intent(this,Main.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
        PendingIntent stop=PendingIntent.getService(this,12,new Intent(this,DisplayService.class).setAction(END),flags);
        Notification n=new Notification.Builder(this,channel).setSmallIcon(getApplicationInfo().icon)
          .setContentTitle(NAME[target]+(teslaOpen?" · 全屏流媒体后视":fabOnly?" · 悬浮圆球待命":testMode?" · 盲区测试画面":auto?" · 监听转向灯":" · 驻车试显"))
          .setContentText((real?"8 号相机":"定位测试图")+"   ·   点此返回")
          .setContentIntent(content).setOnlyAlertOnce(true).setOngoing(true)
          .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"停止",stop).build()).build();
        if(!inForeground){
            if(Build.VERSION.SDK_INT>=30)startForeground(114,n,real?64:Build.VERSION.SDK_INT>=34?0x40000000:0);
            else startForeground(114,n);
            inForeground=true;
        }else{
            // Only update notification in place; calling startForeground(CAMERA) again from background onPause can fail on Android 12-14.
            try{nm.notify(114,n);}catch(RuntimeException ignored){}
        }
    }
    private final Runnable monitor=new Runnable(){
        public void run(){
            if(ended)return;
            try{
                if(!auto&&!testMode&&!fabOnly&&!teslaOpen&&SystemClock.elapsedRealtime()>=until){stop("试显已结束 · 15 秒");return;}
                if(target==FLOAT){
                    Hardware.Overlay a=new Hardware.Overlay(DisplayService.this);
                    if(!a.allowed&&!(chartCheck&&manualCheck(a.op,auto,real))){
                        fail("A2","悬浮授权不可用 · "+a.report());return;
                    }
                }
                if(target==DASH&&!Hardware.matches(display)){fail("D2","所选仪表断开");return;}
                if(!fabOnly&&real&&!Hardware.camera(DisplayService.this)){fail("C1","相机权限已关闭");return;}
                ui.postDelayed(this,500);
            }catch(RuntimeException ex){fail("S3",Hardware.explain(ex));}
        }
    };
    @Override public FrameLayout mount(int next){
        side=next;
        if(target==DASH){
            if(!Hardware.matches(display))throw new IllegalStateException("所选仪表已断开");
            Presentation p=new Presentation(this,display);
            panel=p;Window win=p.getWindow();
            if(win==null)throw new IllegalStateException("仪表无窗口");
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
            win.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
            root=new FrameLayout(p.getContext());roundClip(root);root.setAlpha(1f);p.setContentView(root);
            p.setOnDismissListener(d->{if(!ended&&panel==p)fail("D3","系统收起了仪表窗口");});
            position(win);p.show();position(win);
        }else if(target==FLOAT){
            box.updateSource(-1f,side);
            root=new FrameLayout(windowContext);roundClip(root);root.setAlpha(1f);
            lp=new WindowManager.LayoutParams(box.width,box.height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,overlayFlags(),PixelFormat.TRANSLUCENT);
            lp.setTitle("24款001补盲 · 中控");lp.gravity=Gravity.LEFT|Gravity.TOP;
            lp.x=box.x;lp.y=box.y;lp.alpha=1f;
            gestures=new GestureDrag();
            root.setOnTouchListener(gestures);
            border=new View(windowContext);
            root.addView(border,new FrameLayout.LayoutParams(-1,-1));
            lock=chip("固定",Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            bindButton(lock,EDGE_B,()->{box.locked=true;sync(true);});
            if(!auto){
                close=chip("×",Gravity.TOP|Gravity.CENTER_HORIZONTAL);
                bindButton(close,EDGE_T,()->stop("已关闭悬浮窗"));
            }
            corner=chip("↘",Gravity.BOTTOM|Gravity.RIGHT);
            trace.put("window","已请求 addView(2038) · "+box.measure());
            wm.addView(root,lp);
        }else throw new IllegalStateException("未选择输出");
        tagL=chip("◀ "+SIDE[1],Gravity.TOP|Gravity.LEFT);tagL.setTypeface(Typeface.DEFAULT_BOLD);
        tagR=chip(SIDE[2]+" ▶",Gravity.TOP|Gravity.RIGHT);tagR.setTypeface(Typeface.DEFAULT_BOLD);
        if(Hardware.hudEnabled(this))openHud();
        labelSide(side);return root;
    }
    boolean isTestShowing(){return !ended&&!teslaOpen&&(testMode||testOverride);}
    void setTestDisplay(boolean on,int nextSide){
        if(ended)return;
        int s=nextSide==2?2:1;
        if(teslaOpen)closeTesla(false);
        if(auto){
            testOverride=on;
            if(engine!=null)engine.setTestOverride(on,s);
        }else if(on){
            if(fabOnly){
                fabOnly=false;testMode=true;side=s;
                engine=new Playback(this,this,trace,false,true,s);engine.start();announce();
            }else{
                testMode=true;side=s;
                if(engine!=null)engine.setTestOverride(true,s);
            }
        }else{
            stopPlaybackOrService("已关闭盲区测试画面");
        }
    }
    void startAutoFromFab(){
        if(ended||target!=FLOAT)return;
        if(teslaOpen)closeTesla(false);
        if(engine!=null){engine.pause("切换至打灯联动");engine=null;}
        fabOnly=false;auto=true;testMode=false;testOverride=false;side=0;
        engine=new Playback(this,this,trace,true,true,0);engine.start();announce();
    }
    void stopPlaybackOrService(String why){
        if(ended)return;
        if(teslaOpen)closeTesla(false);
        if(target==FLOAT&&Hardware.fabEnabled(this)){
            if(engine!=null){engine.pause(why);engine=null;}
            auto=false;testMode=false;testOverride=false;fabOnly=true;
            if(fabRoot==null)mountFab();
            else fabRoot.setVisibility(View.VISIBLE);
            announce();
        }else{
            stop(why);
        }
    }
    void refreshFab(){
        if(ended||target!=FLOAT||wm==null)return;
        if(Hardware.fabEnabled(this)){
            if(fabRoot==null)mountFab();
            else fabRoot.setVisibility(teslaOpen?View.GONE:View.VISIBLE);
        }else{
            unmountFab();
            if(fabOnly&&!teslaOpen)ended("已关闭悬浮圆球");
        }
    }
    private void mountFab(){
        if(ended||target!=FLOAT||wm==null||fabRoot!=null)return;
        if(fab==null)fab=Hardware.fab(windowContext);
        fabRoot=new FrameLayout(windowContext);fabRoot.setAlpha(1f);
        fabCircle=new TextView(windowContext);fabCircle.setGravity(Gravity.CENTER);
        fabCircle.setText("后视");fabCircle.setTextColor(Color.WHITE);
        fabCircle.setTypeface(Typeface.DEFAULT_BOLD);fabCircle.setIncludeFontPadding(false);
        fabRoot.addView(fabCircle,new FrameLayout.LayoutParams(-1,-1));
        fabHandle=new TextView(windowContext);fabHandle.setGravity(Gravity.CENTER);
        fabHandle.setText("↘");fabHandle.setTextColor(0xff0e121a);
        fabHandle.setTypeface(Typeface.DEFAULT_BOLD);fabHandle.setIncludeFontPadding(false);
        fabRoot.addView(fabHandle,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT));
        fabLp=new WindowManager.LayoutParams(fab.size,fab.size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,overlayFlags(),PixelFormat.TRANSLUCENT);
        fabLp.setTitle("24款001补盲 · 悬浮球");fabLp.gravity=Gravity.LEFT|Gravity.TOP;
        fabLp.x=fab.x;fabLp.y=fab.y;fabLp.alpha=1f;
        fabGesture=new FabDrag();
        fabRoot.setOnTouchListener(fabGesture);
        styleFab();
        try{
            wm.addView(fabRoot,fabLp);
            if(teslaOpen)fabRoot.setVisibility(View.GONE);
        }catch(RuntimeException ex){
            fabRoot=null;fabCircle=null;fabHandle=null;fabLp=null;fabGesture=null;
            trace.error("W2","创建悬浮圆球 · "+Hardware.explain(ex));
        }
    }
    private void styleFab(){
        if(fabRoot==null||fab==null)return;
        int d=fab.size;
        if(fabCircle!=null){
            fabCircle.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.max(16f,d*.25f));
            GradientDrawable g=new GradientDrawable();
            g.setColor(fab.locked?0xd9121a23:0xe6291b14);
            g.setCornerRadius(d*.5f);
            g.setStroke(Math.max(2,d/24),fab.locked?0xcc6ce3c9:0xffffa066);
            fabCircle.setBackground(g);
        }
        if(fabHandle!=null){
            fabHandle.setVisibility(fab.locked?View.GONE:View.VISIBLE);
            int hs=clamp(Math.round(d*.34f),24,52);
            FrameLayout.LayoutParams hp=(FrameLayout.LayoutParams)fabHandle.getLayoutParams();
            hp.width=hs;hp.height=hs;fabHandle.setLayoutParams(hp);
            fabHandle.setTextSize(TypedValue.COMPLEX_UNIT_PX,hs*.56f);
            GradientDrawable hg=new GradientDrawable();
            hg.setColor(0xffffa066);hg.setCornerRadius(hs*.5f);
            fabHandle.setBackground(hg);
        }
    }
    private void updateFabLayout(boolean save){
        if(ended||fab==null||fabRoot==null||fabLp==null||wm==null)return;
        if(save)Hardware.saveFab(this,fab);
        fabLp.width=fab.size;fabLp.height=fab.size;fabLp.x=fab.x;fabLp.y=fab.y;fabLp.flags=overlayFlags();
        styleFab();
        try{wm.updateViewLayout(fabRoot,fabLp);}catch(RuntimeException ignored){}
    }
    private void unmountFab(){
        if(fabGesture!=null)ui.removeCallbacks(fabGesture.pendingTap);
        if(wm!=null&&fabRoot!=null)try{wm.removeViewImmediate(fabRoot);}catch(RuntimeException ignored){}
        fabRoot=null;fabCircle=null;fabHandle=null;fabLp=null;fabGesture=null;
    }
    void openTesla(){
        if(ended||teslaOpen||target!=FLOAT)return;
        if(!Hardware.camera(this)){
            Toast.makeText(this,"请先授予相机权限",Toast.LENGTH_SHORT).show();
            if(fabOnly&&!Hardware.fabEnabled(this))ended("相机未授权");
            return;
        }
        teslaSavedAuto=auto;teslaSavedTest=testMode;teslaSavedOverride=testOverride;teslaSavedSide=side==2?2:1;
        if(engine!=null){engine.pause("切换至全屏后视");engine=null;}
        teslaOpen=true;
        if(fabRoot!=null)fabRoot.setVisibility(View.GONE);
        try{
            startActivity(new Intent(this,RearActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION));
            announce();
        }catch(RuntimeException|LinkageError ex){
            closeTesla(false);
            trace.error("W2","全屏后视 · "+Hardware.explain(ex));
        }
    }
    void closeTesla(boolean goHome){
        if(!teslaOpen)return;
        teslaOpen=false;
        RearActivity ra=RearActivity.active;
        if(ra!=null&&!ra.closing)ra.exit(false);
        if(fabRoot!=null&&Hardware.fabEnabled(this))fabRoot.setVisibility(View.VISIBLE);
        if(!ended){
            if(teslaSavedAuto){
                auto=true;testMode=false;fabOnly=false;
                engine=new Playback(this,this,trace,true,true,0);
                if(teslaSavedOverride){engine.testOverride=true;engine.testSide=teslaSavedSide;}
                engine.start();announce();
            }else if(teslaSavedTest){
                auto=false;testMode=true;fabOnly=false;
                engine=new Playback(this,this,trace,false,true,teslaSavedSide);
                engine.start();announce();
            }else if(Hardware.fabEnabled(this)){
                fabOnly=true;auto=false;testMode=false;announce();
            }else{
                ended("已关闭全屏后视");
            }
        }
        if(goHome){
            try{
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }catch(RuntimeException ignored){}
        }
    }
    void refreshHud(){
        if(ended||root==null)return;
        if(Hardware.hudEnabled(this))openHud();
        else{closeHud();trace.put("hud","已关闭");}
        labelSide(side);
    }
    void syncHud(){
        if(ended)return;
        if(hudBox!=null&&hudCanvasW>0&&hudCanvasH>0)layoutHudBox(hudCanvasW,hudCanvasH);
        if(engine!=null)engine.configure();
    }
    private void openHud(){
        closeHud();
        int id=Hardware.hudDisplay(this);
        if(id<=0){trace.put("hud","HUD 未选屏");return;}
        if(target==DASH&&display!=null&&display.getDisplayId()==id){
            trace.put("hud","HUD 与仪表屏 ID 相同 (#"+id+")，已跳过");return;
        }
        try{
            Display d=Hardware.findDisplay(this,id);
            if(d==null){trace.put("hud","HUD #"+id+" 离线或不可用");return;}
            Presentation hp=new Presentation(this,d);
            Window hw=hp.getWindow();
            if(hw!=null){
                hw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                hw.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                hw.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
                fitHudWindow(hw);
            }
            Point dp=new Point();d.getRealSize(dp);
            int initW=dp.x>0?dp.x:1440,initH=dp.y>0?dp.y:480;
            FrameLayout hr=new FrameLayout(hp.getContext());hr.setBackgroundColor(Color.TRANSPARENT);
            FrameLayout hb=new FrameLayout(hp.getContext());roundClip(hb);
            hudRoot=hr;hudBox=hb;hudDisplayId=id;
            boolean mirrorL=Hardware.hudLeftMirror(this)&&side==1;
            int[] initRect=Policy.hudRect(initW,initH,Hardware.hudBox(this),mirrorL);
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(initRect[2],initRect[3],Gravity.LEFT|Gravity.TOP);
            bp.setMargins(initRect[0],initRect[1],0,0);
            hr.addView(hb,bp);
            if(real){
                TextureView tv=new TextureView(hp.getContext());tv.setOpaque(true);
                tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
                    public void onSurfaceTextureAvailable(SurfaceTexture st,int w,int h){
                        if(!ended&&hudTexture==tv&&engine!=null)engine.setHudSurface(st,w,h);
                    }
                    public void onSurfaceTextureSizeChanged(SurfaceTexture st,int w,int h){
                        if(!ended&&hudTexture==tv&&engine!=null)engine.setHudSurface(st,w,h);
                    }
                    public boolean onSurfaceTextureDestroyed(SurfaceTexture st){
                        if(hudTexture==tv&&engine!=null)engine.setHudSurface(null,0,0);
                        return true;
                    }
                    public void onSurfaceTextureUpdated(SurfaceTexture st){}
                });
                hudTexture=tv;
                hb.addView(tv,new FrameLayout.LayoutParams(-1,-1));
            }else{
                hudChart=new Guide(hp.getContext(),side);
                hb.addView(hudChart,new FrameLayout.LayoutParams(-1,-1));
            }
            hudTagL=chipOn(hb,"◀ "+SIDE[1],Gravity.TOP|Gravity.LEFT);hudTagL.setTypeface(Typeface.DEFAULT_BOLD);
            hudTagR=chipOn(hb,SIDE[2]+" ▶",Gravity.TOP|Gravity.RIGHT);hudTagR.setTypeface(Typeface.DEFAULT_BOLD);
            layoutHudBox(initW,initH);
            hr.addOnLayoutChangeListener((v,l,t,ri,bo,ol,ot,or,ob)->{
                int cw=ri-l,ch=bo-t;
                if(!ended&&hudRoot==hr&&cw>0&&ch>0&&(cw!=hudCanvasW||ch!=hudCanvasH)){
                    v.post(()->layoutHudBox(cw,ch));
                }
            });
            hp.setContentView(hr);
            hp.setOnDismissListener(di->{if(hudPanel==hp){closeHud();trace.put("hud","系统关闭了 HUD 窗口 #"+id);}});
            hp.show();
            if(hw!=null)fitHudWindow(hw);
            hudPanel=hp;
        }catch(RuntimeException ex){
            closeHud();trace.put("hud","HUD #"+id+" 失败 · "+Hardware.explain(ex));
        }
    }
    private void fitHudWindow(Window hw){
        hw.setGravity(Gravity.LEFT|Gravity.TOP);
        hw.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        WindowManager.LayoutParams p=hw.getAttributes();
        p.width=WindowManager.LayoutParams.MATCH_PARENT;p.height=WindowManager.LayoutParams.MATCH_PARENT;
        p.x=0;p.y=0;p.alpha=1f;
        hw.setAttributes(p);
        View decor=hw.getDecorView();
        if(decor!=null)decor.setPadding(0,0,0,0);
    }
    private void layoutHudBox(int canvasW,int canvasH){
        if(hudBox==null||canvasW<=0||canvasH<=0)return;
        int[] hb=Hardware.hudBox(this);
        boolean mirrorL=Hardware.hudLeftMirror(this)&&side==1;
        int[] r=Policy.hudRect(canvasW,canvasH,hb,mirrorL);
        hudCanvasW=canvasW;hudCanvasH=canvasH;hudRect=r;
        FrameLayout.LayoutParams bp=(FrameLayout.LayoutParams)hudBox.getLayoutParams();
        if(bp==null)bp=new FrameLayout.LayoutParams(r[2],r[3],Gravity.LEFT|Gravity.TOP);
        bp.width=r[2];bp.height=r[3];bp.gravity=Gravity.LEFT|Gravity.TOP;
        bp.setMargins(r[0],r[1],0,0);
        hudBox.setLayoutParams(bp);
        int rad=cornerRadius(r[2],r[3]);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(Color.BLACK);bg.setCornerRadius(rad);
        hudBox.setBackground(bg);
        hudBox.invalidateOutline();
        if(hudChart!=null)hudChart.setView(new float[]{0f,0f,1f,1f},rad,Policy.stripCrop(Hardware.hudEffective(this,side==2),side==2),hb[5]);
        styleHud();
        trace.put("hud","HUD #"+hudDisplayId+" "+canvasW+"×"+canvasH+" → "+r[2]+"×"+r[3]+" @"+r[0]+","+r[1]+(mirrorL?" (左对称)":"")+" ("+HUD_FIT_NAME[hb[5]]+" · 缩放"+hb[6]+"% · 标签"+hb[4]+"%)");
    }
    private void closeHud(){
        if(hudTexture!=null)hudTexture.setSurfaceTextureListener(null);
        if(engine!=null)engine.setHudSurface(null,0,0);
        Presentation hp=hudPanel;hudPanel=null;
        try{if(hp!=null){hp.setOnDismissListener(null);hp.dismiss();}}catch(RuntimeException ignored){}
        hudRoot=null;hudBox=null;hudTexture=null;hudChart=null;hudTagL=null;hudTagR=null;
        hudDisplayId=-1;hudCanvasW=0;hudCanvasH=0;hudRect=null;
    }
    private void roundClip(View v){
        v.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline out){
                int w=view.getWidth(),h=view.getHeight();
                if(w>0&&h>0)out.setRoundRect(0,0,w,h,cornerRadius(w,h));
            }
        });
        v.setClipToOutline(true);
    }
    private void bindButton(TextView btn,int dragZone,Runnable tap){
        btn.setOnClickListener(v->tap.run());
        btn.setOnTouchListener(new View.OnTouchListener(){
            float ox,oy;boolean dragging;
            public boolean onTouch(View v,MotionEvent e){
                if(ended||box==null||box.locked)return false;
                if(!auto)until=SystemClock.elapsedRealtime()+15000;
                int act=e.getActionMasked();
                if(act==MotionEvent.ACTION_DOWN){
                    ox=e.getRawX();oy=e.getRawY();dragging=false;return true;
                }
                if(act==MotionEvent.ACTION_MOVE){
                    if(!dragging&&Math.hypot(e.getRawX()-ox,e.getRawY()-oy)>=14f){
                        dragging=true;
                        if(gestures!=null)gestures.beginAt(ox,oy,dragZone);
                    }
                    if(dragging&&gestures!=null)return gestures.onTouch(root,e);
                    return true;
                }
                if(act==MotionEvent.ACTION_UP){
                    if(dragging&&gestures!=null)return gestures.onTouch(root,e);
                    tap.run();return true;
                }
                if(act==MotionEvent.ACTION_CANCEL&&dragging&&gestures!=null)return gestures.onTouch(root,e);
                return true;
            }
        });
    }
    @Override public float[] crop(){return target==FLOAT&&box!=null?box.cropFor(side):new float[]{0f,0f,1f,1f};}
    @Override public int radius(){
        if(target==FLOAT&&box!=null)return cornerRadius(box.width,box.height);
        int[] d=Hardware.dash(this);return cornerRadius(d[0],d[1]);
    }
    @Override public void onSourceAspect(float tileAspect){
        if(!ended&&target==FLOAT&&box!=null&&box.updateSource(tileAspect,side))sync(true);
    }
    // Never set FLAG_NOT_TOUCHABLE on TYPE_APPLICATION_OVERLAY: Zeekr OS / Android 12 auto-dims pass-through overlays.
    private int overlayFlags(){
        return WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|
          WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
    }
    private void position(Window win){
        int[] a=Hardware.dash(this);
        WindowManager.LayoutParams params=win.getAttributes();
        params.width=a[0];params.height=a[1];params.x=a[3];params.y=a[2];
        win.setAttributes(params);
    }
    void sync(boolean save){
        if(ended)return;
        try{
            if(target==FLOAT&&box!=null){
                if(save)Hardware.save(this,box);
                if(root==null)return;
                lp.width=box.width;lp.height=box.height;lp.x=box.x;lp.y=box.y;lp.flags=overlayFlags();
                style();root.invalidateOutline();wm.updateViewLayout(root,lp);
                if(engine!=null)engine.configure();
            }else if(target==DASH){
                if(panel!=null)position(panel.getWindow());
                if(root!=null)root.invalidateOutline();
                if(engine!=null)engine.configure();
            }
        }catch(RuntimeException ex){fail("W4",Hardware.explain(ex));}
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(!ended&&target==FLOAT&&box!=null){box=Hardware.box(windowContext);sync(false);}
    }
    private TextView chip(String text,int gravity){return chipOn(root,text,gravity);}
    private TextView chipOn(FrameLayout host,String text,int gravity){
        TextView t=new TextView(host.getContext());t.setGravity(Gravity.CENTER);t.setText(text);
        t.setTextColor(Color.WHITE);t.setIncludeFontPadding(false);
        host.addView(t,new FrameLayout.LayoutParams(-2,-2,gravity));return t;
    }
    public void labelSide(int n){
        side=n;
        boolean resized=target==FLOAT&&box!=null&&box.updateSource(-1f,n);
        boolean dual=n==0&&target!=DASH;
        if(tagL!=null)tagL.setVisibility(n==1||dual?View.VISIBLE:View.GONE);
        if(tagR!=null)tagR.setVisibility(n==2||dual?View.VISIBLE:View.GONE);
        if(hudTagL!=null)hudTagL.setVisibility(n==1||n==0?View.VISIBLE:View.GONE);
        if(hudTagR!=null)hudTagR.setVisibility(n==2||n==0?View.VISIBLE:View.GONE);
        if(hudChart!=null){
            hudChart.side=n;
            int[] hb=Hardware.hudBox(this);
            hudChart.setView(new float[]{0f,0f,1f,1f},hudRect!=null?cornerRadius(hudRect[2],hudRect[3]):28,Policy.stripCrop(Hardware.hudEffective(this,n==2),n==2),hb[5]);
        }
        if(resized&&root!=null&&lp!=null){
            lp.width=box.width;lp.height=box.height;lp.x=box.x;lp.y=box.y;
            root.invalidateOutline();wm.updateViewLayout(root,lp);
        }
        if(hudBox!=null&&hudCanvasW>0&&hudCanvasH>0)layoutHudBox(hudCanvasW,hudCanvasH);
        style();
    }
    private void style(){
        int r=target==FLOAT&&box!=null?cornerRadius(box.width,box.height):28;
        if(root!=null){
            GradientDrawable bg=new GradientDrawable();
            bg.setColor(0xff0c131c);bg.setCornerRadius(r);
            root.setBackground(bg);
        }
        int unit=target==DASH?48:tagUnit(box.width,box.height,box.sw);
        int vis=box!=null&&box.locked?View.GONE:View.VISIBLE;
        if(lock!=null){lock.setText("固定");lock.setVisibility(vis);}
        if(corner!=null)corner.setVisibility(vis);
        if(close!=null)close.setVisibility(vis);
        if(border!=null){
            border.setVisibility(vis);
            GradientDrawable bd=new GradientDrawable();
            bd.setColor(Color.TRANSPARENT);
            bd.setCornerRadius(r);
            bd.setStroke(Math.max(2,unit/22),0x886ce3c9);
            border.setBackground(bd);
        }
        int m=Math.max(unit/6,r/3);
        for(TextView t:new TextView[]{tagL,tagR,lock,corner,close})if(t!=null){
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)t.getLayoutParams();
            p.height=unit;p.width=(t==tagL||t==tagR)?Math.round(unit*2.85f):t==lock?2*unit:unit;
            p.setMargins(m,m,m,m);t.setLayoutParams(p);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX,unit*(t==close?.68f:.40f));
            GradientDrawable g=new GradientDrawable();g.setColor(0xd9121a23);g.setCornerRadius(unit*.34f);
            if(t==lock||t==corner)g.setStroke(Math.max(1,unit/20),0x996ce3c9);
            else if(t==tagL||t==tagR)g.setStroke(Math.max(2,unit/18),0xcc4ade80);
            t.setBackground(g);
        }
        styleHud();
    }
    private void styleHud(){
        int[] hb=Hardware.hudBox(this);
        int hu=Policy.hudTagHeight(hb[4]);
        int hm=Math.max(4,Math.round(hu*.18f));
        for(TextView t:new TextView[]{hudTagL,hudTagR})if(t!=null){
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)t.getLayoutParams();
            p.height=hu;p.width=Math.round(hu*2.75f);p.setMargins(hm,hm,hm,hm);t.setLayoutParams(p);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX,hu*.46f);
            GradientDrawable g=new GradientDrawable();g.setColor(0xd9121a23);g.setCornerRadius(hu*.34f);
            g.setStroke(Math.max(1,Math.round(hu/16f)),0xcc4ade80);t.setBackground(g);
        }
    }
    final class GestureDrag implements View.OnTouchListener{
        static final float SLOP=14f;
        Box.Snap snap;
        int zone=MOVE,pinchW;
        float ox,oy,span,cx,cy,lastTapX,lastTapY;
        long downAt,lastTapAt;
        boolean pinch,moved,longFired;
        final Runnable longPress=()->{
            if(ended||box==null||box.locked||moved||pinch||zone!=MOVE)return;
            longFired=true;lastTapAt=0;
            box.restoreAdaptive();sync(true);
            Toast.makeText(DisplayService.this,"已恢复自适应比例",Toast.LENGTH_SHORT).show();
        };
        void beginAt(float rawX,float rawY,int z){
            ui.removeCallbacks(longPress);
            snap=box.snap();zone=z;ox=rawX;oy=rawY;
            downAt=SystemClock.elapsedRealtime();
            pinch=false;moved=true;longFired=false;
        }
        float distance(MotionEvent e){return Math.max(1f,(float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0)));}
        public boolean onTouch(View v,MotionEvent e){
            if(ended||box==null||box.locked)return false;
            if(!auto)until=SystemClock.elapsedRealtime()+15000;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    snap=box.snap();ox=e.getRawX();oy=e.getRawY();
                    downAt=SystemClock.elapsedRealtime();
                    zone=hitZone(e.getX(0),e.getY(0),box.width,box.height);
                    pinch=false;moved=false;longFired=false;
                    ui.removeCallbacks(longPress);
                    if(zone==MOVE)ui.postDelayed(longPress,500);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    ui.removeCallbacks(longPress);
                    if(e.getPointerCount()==2){
                        pinch=true;moved=true;lastTapAt=0;
                        pinchW=box.width;cx=box.x+pinchW/2f;cy=box.y+box.height/2f;span=distance(e);
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(longFired)break;
                    if(pinch){
                        if(e.getPointerCount()==2){
                            box.scale(Math.round(pinchW*distance(e)/span),cx,cy);
                            sync(false);
                        }
                    }else if(snap!=null){
                        float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
                        if(!moved){
                            if(Math.hypot(dx,dy)<SLOP)break;
                            moved=true;ui.removeCallbacks(longPress);
                        }
                        switch(zone){
                            case EDGE_L->box.dragLeft(snap,Math.round(dx),side==2);
                            case EDGE_R->box.dragRight(snap,Math.round(dx),side==2);
                            case EDGE_T->box.dragTop(snap,Math.round(dy));
                            case EDGE_B->box.dragBottom(snap,Math.round(dy));
                            case CORNER_TL,CORNER_TR,CORNER_BL,CORNER_BR->box.dragCorner(snap,zone,dx,dy);
                            default->box.place(snap.x+Math.round(dx),snap.y+Math.round(dy));
                        }
                        sync(false);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    ui.removeCallbacks(longPress);
                    if(longFired)break;
                    long now=SystemClock.elapsedRealtime();
                    if(!moved&&!pinch&&zone==MOVE&&now-downAt<280){
                        if(now-lastTapAt<=320&&Math.hypot(ox-lastTapX,oy-lastTapY)<64){
                            lastTapAt=0;
                            int t=box.cycleTier();sync(true);
                            Toast.makeText(DisplayService.this,"尺寸："+TIER_NAME[t],Toast.LENGTH_SHORT).show();
                        }else{
                            lastTapAt=now;lastTapX=ox;lastTapY=oy;
                        }
                    }else{
                        lastTapAt=0;sync(true);
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    ui.removeCallbacks(longPress);
                    if(!longFired)sync(true);
                    break;
            }
            return true;
        }
    }
    final class FabDrag implements View.OnTouchListener{
        static final float SLOP=12f;
        float ox,oy,span,cx,cy,lastTapX,lastTapY;
        int sx,sy,sd;
        long downAt,lastTapAt;
        boolean moved,pinch,resizing;
        final Runnable pendingTap=()->{if(!ended&&!teslaOpen)openTesla();};
        float distance(MotionEvent e){return Math.max(1f,(float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0)));}
        public boolean onTouch(View v,MotionEvent e){
            if(ended||fab==null)return false;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    ox=e.getRawX();oy=e.getRawY();sx=fab.x;sy=fab.y;sd=fab.size;
                    downAt=SystemClock.elapsedRealtime();
                    moved=false;pinch=false;
                    resizing=!fab.locked&&e.getX(0)>=sd*.62f&&e.getY(0)>=sd*.62f;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    ui.removeCallbacks(pendingTap);
                    if(!fab.locked&&e.getPointerCount()==2){
                        pinch=true;moved=true;resizing=false;lastTapAt=0;
                        sd=fab.size;cx=fab.x+sd*.5f;cy=fab.y+sd*.5f;span=distance(e);
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(fab.locked){
                        if(Math.hypot(e.getRawX()-ox,e.getRawY()-oy)>=26f)moved=true;
                        break;
                    }
                    if(pinch){
                        if(e.getPointerCount()==2){
                            fab.resize(Math.round(sd*distance(e)/span),cx,cy);
                            updateFabLayout(false);
                        }
                    }else{
                        float dx=e.getRawX()-ox,dy=e.getRawY()-oy;
                        if(!moved&&Math.hypot(dx,dy)>=SLOP){moved=true;ui.removeCallbacks(pendingTap);}
                        if(moved){
                            if(resizing){
                                int delta=Math.round(Math.abs(dx)>=Math.abs(dy)?dx:dy);
                                fab.resize(sd+delta,sx+(sd+delta)*.5f,sy+(sd+delta)*.5f);
                                fab.place(sx,sy);
                            }else{
                                fab.place(sx+Math.round(dx),sy+Math.round(dy));
                            }
                            updateFabLayout(false);
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    long now=SystemClock.elapsedRealtime();
                    if(moved||pinch){
                        ui.removeCallbacks(pendingTap);lastTapAt=0;
                        if(!fab.locked)updateFabLayout(true);
                    }else if(now-downAt<320){
                        if(now-lastTapAt<=320&&Math.hypot(ox-lastTapX,oy-lastTapY)<72){
                            ui.removeCallbacks(pendingTap);lastTapAt=0;
                            fab.locked=!fab.locked;updateFabLayout(true);
                            Toast.makeText(DisplayService.this,fab.locked?"悬浮圆球已固定：单击打开全屏，双击解锁":"悬浮圆球已解锁：可移动和等比缩放，双击固定",Toast.LENGTH_SHORT).show();
                        }else{
                            lastTapAt=now;lastTapX=ox;lastTapY=oy;
                            ui.removeCallbacks(pendingTap);
                            ui.postDelayed(pendingTap,280);
                        }
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    ui.removeCallbacks(pendingTap);
                    if(!fab.locked&&(moved||pinch))updateFabLayout(true);
                    break;
            }
            return true;
        }
    }
    public void unmount(){
        if(gestures!=null)ui.removeCallbacks(gestures.longPress);
        closeHud();
        if(target==FLOAT&&box!=null)Hardware.save(this,box);
        Presentation p=panel;panel=null;
        try{
            if(p!=null){p.setOnDismissListener(null);p.dismiss();}
            else if(wm!=null&&root!=null)wm.removeViewImmediate(root);
        }catch(RuntimeException ignored){}
        tagL=tagR=lock=corner=close=null;border=null;gestures=null;root=null;lp=null;
    }
    void fail(String code,String msg){
        if(ended)return;
        if(engine!=null)engine.fail(code,msg);else{if(trace!=null)trace.error(code,msg);ended(msg);}
    }
    void stop(String why){
        if(ended)return;
        if(engine!=null)engine.stop(why);else ended(why);
    }
    public void ended(String why){
        if(ended)return;
        ended=true;ui.removeCallbacksAndMessages(null);closeTesla(false);unmountFab();unmount();
        if(running==this)running=null;
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){if(!ended)fail("S4","前台服务意外结束");super.onDestroy();}
}
