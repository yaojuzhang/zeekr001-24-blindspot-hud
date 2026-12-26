package com.zeekrview.parked;
import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraManager;
import android.os.*;
import android.widget.FrameLayout;

/** Both local and external hosts drive one feed. No target change is possible here. */
final class Playback {
    interface Host {
        FrameLayout mount(int side);
        void labelSide(int side);
        void unmount();
        void ended(String message);
        default float[] crop(){return new float[]{0f,0f,1f,1f};}
        default int radius(){return 28;}
        default void onSourceAspect(float tileAspect){}
    }
    final Context app;
    final Host host;
    final Trace trace;
    final boolean auto,real;
    final Handler main=new Handler(Looper.getMainLooper());
    Lamp lamp;
    int side,token,testSide=1;
    boolean testOverride;
    private FrameLayout box;
    private Video video;
    private Guide chart;
    private SurfaceTexture hudSt;
    private int hudW,hudH;
    private boolean first,closed;
    private long missing=-1,opened;
    String state="正在准备";
    Playback(Context c,Host h,Trace t,boolean a,boolean r,int s){
        app=c;host=h;trace=t;auto=a;real=r;side=a?0:s;
    }
    void start(){
        try{
            if(auto){
                lamp=new Lamp(app);trace.progress("正在监听打灯");
            }else display(side);
            if(!closed)tick.run();
        }catch(RuntimeException|LinkageError e){fail(auto?"L1":"W1",Hardware.explain(e));}
    }
    void setTestOverride(boolean on,int s){
        testOverride=on;testSide=s==2?2:1;
        if(closed)return;
        if(auto){
            if(testOverride){
                if(box==null)display(testSide);
                else if(side!=testSide)select(testSide);
            }else{
                long now=SystemClock.elapsedRealtime();
                int next=lamp!=null?lamp.logic.decision(now):0;
                if(next<=0&&box!=null){capture();hide();trace.progress("退出测试画面 · "+signal());state=signal();}
                else if(next>0&&next!=side)select(next);
            }
        }else if(on){
            if(box==null)display(testSide);
            else if(side!=testSide)select(testSide);
        }
    }
    String signal(){return testOverride?("测试画面 · "+Policy.SIDE[testSide]):lamp==null?"":lamp.logic.state(SystemClock.elapsedRealtime());}
    private final Runnable tick=new Runnable(){
        public void run(){
            if(closed)return;
            try{
                long now=SystemClock.elapsedRealtime();
                if(auto){
                    if(testOverride){
                        if(box==null)display(testSide);
                        else if(side!=testSide)select(testSide);
                    }else{
                        int next=lamp.logic.decision(now);
                        if(next<0){
                            if(missing<0)missing=now;
                            if(now-missing>=6500){
                                fail("L2",lamp.stage+" · "+signal());return;
                            }
                        }else missing=-1;
                        if(next<=0){
                            if(box!=null){capture();hide();trace.progress("收起画面 · "+signal());}
                            state=signal();
                        }else if(box==null)display(next);
                        else if(next!=side)select(next);
                    }
                }
                if(closed)return;
                if(box!=null){
                    if(now-opened>1000&&(!box.isAttachedToWindow()||!box.isShown()||box.getWindowVisibility()!=0)){
                        fail("W3","窗口不可见 · attached="+box.isAttachedToWindow()+" shown="+box.isShown()+" vis="+box.getWindowVisibility());
                        return;
                    }
                    if(video!=null){
                        String err=video.error(SystemClock.elapsedRealtime());
                        if(!err.isEmpty()){fail("C4",err);return;}
                        if(!first&&video.ready()){
                            first=true;trace.put("camera",video.summary());trace.progress("已绘制首帧 · "+Policy.SIDE[side]);
                        }
                        state="8 号 · "+Policy.SIDE[side]+"    "+video.summary();
                    }else if(chart!=null)state="测试图 · "+Policy.SIDE[side];
                }
                if(!closed)main.postDelayed(this,auto?55:120);
            }catch(RuntimeException|LinkageError e){fail("R1",Hardware.explain(e));}
        }
    };
    private void display(int value){
        side=value;int id=++token;first=false;opened=SystemClock.elapsedRealtime();
        try{
            trace.lamp(lamp);
            trace.put("window","准备建窗 · "+Policy.SIDE[side]);
            box=host.mount(side);
            trace.progress("已创建窗口 · "+Policy.SIDE[side]);
            trace.put("window","已建窗 · "+Policy.SIDE[side]+" · 等待布局");
        }catch(RuntimeException|LinkageError e){fail("W2","创建窗口 · "+Hardware.explain(e));return;}
        try{
            if(real){
                trace.put("camera","正在启动相机 8");
                CameraManager cm=app.getSystemService(CameraManager.class);
                if(cm==null)throw new IllegalStateException("CameraManager 不可用");
                video=new Video(box.getContext(),cm,side,profile(),reason->main.post(()->{
                    if(!closed&&id==token)fail("C3",reason);
                }));
                video.onAspect=host::onSourceAspect;
                video.configureViews(Hardware.centerEffective(app,false),Hardware.centerEffective(app,true),
                    Hardware.hudEffective(app,false),Hardware.hudEffective(app,true),Hardware.hudBox(app)[5]);
                video.setView(host.crop(),host.radius());
                if(hudSt!=null)video.setHudSurface(hudSt,hudW,hudH);
                box.addView(video,0,new FrameLayout.LayoutParams(-1,-1));
            }else{
                chart=new Guide(box.getContext(),side);
                chart.setView(host.crop(),host.radius(),trace.target==Policy.DASH?null:Policy.stripCrop(Hardware.centerEffective(app,side==2),side==2),0);
                box.addView(chart,0,new FrameLayout.LayoutParams(-1,-1));
            }
            host.labelSide(side);
            FrameLayout mounted=box;
            mounted.post(()->{if(!closed&&id==token&&box==mounted)windowInfo();});
        }catch(RuntimeException|LinkageError e){fail("C2","初始化画面 · "+Hardware.explain(e));}
    }
    private int[] profile(){
        if(trace.target==Policy.DASH)return Hardware.dash(app);
        return new int[]{0,0,0,0,Hardware.zoom(app),-15,-20,15,-20};
    }
    void setHudSurface(SurfaceTexture st,int w,int h){
        hudSt=st;hudW=w;hudH=h;
        if(video!=null)video.setHudSurface(st,w,h);
    }
    void configure(){
        if(video!=null){
            video.configure(profile());
            video.configureViews(Hardware.centerEffective(app,false),Hardware.centerEffective(app,true),
                Hardware.hudEffective(app,false),Hardware.hudEffective(app,true),Hardware.hudBox(app)[5]);
            video.setView(host.crop(),host.radius());
        }
        if(chart!=null)chart.setView(host.crop(),host.radius(),trace.target==Policy.DASH?null:Policy.stripCrop(Hardware.centerEffective(app,side==2),side==2),0);
    }
    void select(int next){
        if(closed||next<0||next>2)return;
        side=next;
        if(box!=null)host.labelSide(side);
        if(video!=null){video.setSide(next);video.setView(host.crop(),host.radius());}
        if(chart!=null){chart.side=next;chart.setView(host.crop(),host.radius(),trace.target==Policy.DASH?null:Policy.stripCrop(Hardware.centerEffective(app,side==2),side==2),0);}
        if(box!=null)windowInfo();
    }
    private void windowInfo(){
        if(box==null)return;
        try{
            int[] xy=new int[2];box.getLocationOnScreen(xy);
            trace.put("window",Policy.SIDE[side]+"   "+box.getWidth()+"×"+box.getHeight()+"  @ "+xy[0]+","+xy[1]+
             "    attached="+(box.isAttachedToWindow()?1:0)+"  shown="+(box.isShown()?1:0)+"  vis="+box.getWindowVisibility());
        }catch(RuntimeException ex){trace.put("window",Hardware.explain(ex));}
    }
    void capture(){
        windowInfo();trace.lamp(lamp);
        if(video!=null)trace.put("camera",video.summary()+(video.ready()?"":" · 尚无首帧"));
    }
    private void hide(){
        token++;
        hudSt=null;hudW=0;hudH=0;
        if(video!=null)video.stop();
        host.unmount();video=null;box=null;chart=null;
    }
    void fail(String code,String problem){finish(code,problem);}
    void stop(String why){finish("",why);}
    // Pause playback and release camera/popup without tearing down the host service (keeps floating ball alive).
    void pause(String why){
        if(closed)return;
        closed=true;main.removeCallbacksAndMessages(null);capture();
        if(!why.isEmpty())trace.progress(why);
        if(lamp!=null)lamp.close();
        hide();
    }
    private void finish(String code,String why){
        if(closed)return;
        closed=true;main.removeCallbacksAndMessages(null);capture();
        if(code.isEmpty())trace.progress(why);else trace.error(code,why);
        if(lamp!=null)lamp.close();
        hide();host.ended(why);
    }
}
