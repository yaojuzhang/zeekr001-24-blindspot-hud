package com.zeekrview.parked;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.hardware.display.DisplayManager;
import android.car.Car;
import static com.zeekrview.parked.Policy.*;
import static com.zeekrview.parked.DisplayService.running;

/** Drive the real activity click listeners, session, service and diagnostics against small doubles. */
public class Flow {
    static Main a;
    static void init(){a=new Main();a.onCreate(null);a.onResume();a.resize();}
    static void redraw(){a.ui.removeCallbacks(a.loop);a.loop.run();}
    static String all(){
        StringBuilder s=new StringBuilder();
        for(View v:a.page.children)if(v instanceof TextView t)s.append(t.text).append('\n');
        return s.toString();
    }
    static void tap(String key){
        redraw();
        for(View v:a.page.children){
            if(v instanceof TextView t&&t.click!=null&&t.enabled&&t.visibility==0&&t.text.trim().startsWith(key)){
                t.click.onClick(t);redraw();return;
            }
        }
        throw new AssertionError("Cannot tap "+key+"\n"+all());
    }
    static void issue(String code){assert a.trace.get("failure").startsWith(code):a.trace.get("failure");}
    static void quiet(){assert WindowManager.overlay==0&&WindowManager.hudOverlay==0&&Presentation.count==0&&Video.current==0;}
    static void off(){quiet();assert running==null;}
    static void light(int code,long ms){Car.code=code;Handler.advance(ms);}
    public static void main(String[] args){
        init();assert a.target==FLOAT;
        // Verify V8 pruned buttons are removed and left-narrow / right-wide cards are applied
        String homeUi=all();
        for(String removed:new String[]{"转向灯诊断","中控预览","试显 15 秒","测试图","扫副屏","返回桌面","应用设置"}){
            assert !homeUi.contains(removed):"Removed button still present: "+removed;
        }
        boolean foundLeft=false,foundRight=false;
        for(View v:a.page.children){
            if(v.layout instanceof FrameLayout.LayoutParams lp&&lp.topMargin==121&&lp.height==625){
                if(lp.leftMargin==46&&lp.width==480)foundLeft=true;
                if(lp.leftMargin==546&&lp.width==1040)foundRight=true;
            }
        }
        assert foundLeft&&foundRight:"Expected left=480px and right=1040px cards";
        // Upgrade guard: legacy PREVIEW target saved in SharedPreferences falls back safely to FLOAT
        Hardware.prefs(a).edit().putInt("target",PREVIEW).apply();
        a.onPause();a.onDestroy();init();
        assert a.target==FLOAT;
        Policy.Box defBox=Hardware.box(a);
        assert defBox.width==681&&defBox.height==619&&defBox.x==152&&defBox.y==340&&defBox.locked&&defBox.adaptive;
        assert Hardware.hudEnabled(a)&&Hardware.hudDisplay(a)==2;
        assert java.util.Arrays.equals(Hardware.hudBox(a),HUD_DEFAULT);
        assert !Hardware.baselineReady(a)&&!Hardware.splitMode(a);
        assert java.util.Arrays.equals(Hardware.centerEffective(a,false),BASE_VIEW_DEFAULT);
        assert java.util.Arrays.equals(Hardware.centerEffective(a,true),BASE_VIEW_DEFAULT);
        assert java.util.Arrays.equals(Hardware.hudEffective(a,false),BASE_VIEW_DEFAULT);
        assert java.util.Arrays.equals(Hardware.hudEffective(a,true),BASE_VIEW_DEFAULT);
        tap("悬浮权限");issue("F-A3");off();
        tap("开启打灯联动");issue("F-A1");off();
        assert Presentation.calls==0&&DisplayManager.reads==0&&WindowManager.calls==0;
        tap("悬浮诊断");assert all().contains("INTERNAL_SYSTEM_WINDOW")&&all().contains("SYSTEM_ALERT_WINDOW")&&all().contains("F-A1")&&all().contains("极氪权限页");
        tap("返回");tap("仪表显示");off();
        assert java.util.Arrays.equals(a.dash,new int[]{952,536,0,0,170,-25,-20,20,-20});
        tap("开启打灯联动");assert running.target==DASH;quiet();
        a.onPause();light(1,320);assert Presentation.count==1&&Video.current==1&&WindowManager.calls==0&&running.side==1;
        light(0,380);assert Presentation.count==1;Handler.advance(600);quiet();
        light(2,320);assert Presentation.count==1&&running.side==2;
        light(3,200);quiet();a.onResume();DisplayManager.dashboard=false;Handler.advance(600);off();
        issue("D-D2");tap("仪表诊断");assert all().contains("D-D2")&&all().contains("左右双")&&!all().contains("F-A1"):all();
        assert new Trace(a,FLOAT).get("last").startsWith("F-A1");
        tap("返回");tap("开启打灯联动");issue("D-D1");off();assert WindowManager.calls==0;
        tap("中控悬浮");issue("F-A1");AppOpsManager.op=0;DisplayManager.dashboard=true;Car.code=0;
        assert DisplayManager.mainReads==0;
        // Test window error paths via standalone 测试画面
        DisplayManager.center=false;
        tap("测试画面：关");issue("F-W1");off();assert WindowManager.calls==0;
        DisplayManager.center=true;WindowManager.reject=true;
        tap("HUD 投屏：开");assert !Hardware.hudEnabled(a);
        int pc=Presentation.calls,dc=DisplayManager.reads;
        tap("测试画面：关");issue("F-W2");off();assert Presentation.calls==pc&&DisplayManager.reads==dc;
        WindowManager.reject=false;tap("测试画面：关");assert WindowManager.overlay==1&&Video.current==1;
        assert Hardware.box(a).locked;tap("解锁调整");assert !Hardware.box(a).locked;
        tap("锁定位置");assert Hardware.box(a).locked;
        tap("测试画面：开");off();assert a.trace.get("last").startsWith("F-W2")&&a.trace.get("failure").isEmpty();
        tap("测试画面：关");View.visible=false;Handler.advance(1300);View.visible=true;issue("F-W3");off();
        // Turn-signal linked mode + gestures + lock
        tap("开启打灯联动");quiet();
        light(1,260);assert WindowManager.overlay==1&&Video.current==1&&running.side==1;
        assert (running.lp.flags&WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)==0;
        assert running.lock.visibility==View.GONE&&running.corner.visibility==View.GONE;
        assert running.tagL.visibility==View.VISIBLE&&running.tagR.visibility==View.GONE&&running.tagL.text.equals("◀ 左后");
        assert ((FrameLayout.LayoutParams)running.tagL.layout).gravity==(Gravity.TOP|Gravity.LEFT);
        assert running.lp.alpha==1f&&running.root.alpha==1f;
        light(0,400);assert WindowManager.overlay==1;light(1,250);assert WindowManager.overlay==1;
        light(0,920);quiet();light(2,300);assert WindowManager.overlay==1&&Video.current==1&&running.side==2;
        assert running.tagL.visibility==View.GONE&&running.tagR.visibility==View.VISIBLE&&running.tagR.text.equals("右后 ▶");
        assert ((FrameLayout.LayoutParams)running.tagR.layout).gravity==(Gravity.TOP|Gravity.RIGHT);
        assert running.lp.alpha==1f&&running.root.alpha==1f;
        tap("解锁调整");assert !Hardware.box(a).locked&&(running.lp.flags&WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)==0;
        assert running.lock.visibility==View.VISIBLE&&running.corner.visibility==View.VISIBLE&&running.root.clipOutline;
        int rx=running.box.x+running.box.width;
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,running.box.x+8,running.box.y+120,8,120));
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_MOVE,running.box.x+168,running.box.y+120,168,120));
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_UP,running.box.x+168,running.box.y+120,168,120));
        assert !running.box.adaptive&&running.crop()[0]>.1f&&running.box.cropFor(1)[2]<.9f&&running.box.x+running.box.width==rx;
        int wBeforeTap=running.box.width;
        float cx=running.box.width/2f,cy=running.box.height/2f;
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,500,500,cx,cy));
        Handler.advance(40);
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_UP,500,500,cx,cy));
        Handler.advance(80);
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,502,502,cx,cy));
        Handler.advance(40);
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_UP,502,502,cx,cy));
        assert running.box.width!=wBeforeTap&&!running.box.adaptive;
        Handler.advance(400);
        cx=running.box.width/2f;cy=running.box.height/2f;
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,500,500,cx,cy));
        Handler.advance(530);
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_UP,500,500,cx,cy));
        assert running.box.adaptive&&running.box.cropL==0f&&running.box.cropR==1f;
        running.lock.click.onClick(running.lock);
        assert Hardware.box(a).locked&&(running.lp.flags&WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)==0;
        assert running.lock.visibility==View.GONE&&running.corner.visibility==View.GONE&&running.border.visibility==View.GONE;
        int lx=running.box.x,ly=running.box.y,lw=running.box.width;
        assert !running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,lx+80,ly+80,80,80));
        assert !running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_MOVE,lx+240,ly+160,240,160));
        assert running.box.x==lx&&running.box.y==ly&&running.box.width==lw;
        AppOpsManager.op=2;Handler.advance(600);issue("F-A2");off();
        assert Presentation.calls==pc&&DisplayManager.reads==dc;
        // Dashboard test display & Presentation.reject -> D-W2 + target isolation
        tap("仪表显示");issue("D-D1");off();
        tap("HUD 调节");
        Presentation.reject=true;tap("测试画面：关");issue("D-W2");off();
        Presentation.reject=false;tap("测试画面：关");assert Presentation.count==1;
        int wc=WindowManager.calls;tap("中控悬浮");off();Handler.advance(8000);off();assert WindowManager.calls==wc;
        android.content.Context.camera=false;Handler.advance(1100);
        tap("获取相机权限");a.onRequestPermissionsResult(51,new String[0],new int[0]);issue("F-C1");off();
        AppOpsManager.op=3;android.content.Context.camera=true;Handler.advance(900);
        tap("开启打灯联动");off();issue("F-A1");assert a.trace.get("flow").contains("INTERNAL_SYSTEM_WINDOW");
        tap("悬浮诊断");assert all().contains("UID 10307")&&all().contains("制作者：@姚菊长");tap("返回");
        // Verify HUD, continuous test display, paired baseline/offset, and two-tier default lifecycle
        DisplayManager.hud=true;android.content.Context.camera=true;AppOpsManager.op=0;Car.code=0;
        assert all().contains("制作者：@姚菊长");
        assert Hardware.hudDisplay(a)==2&&!Hardware.hudLeftMirror(a)&&!Hardware.fabEnabled(a);
        tap("HUD 投屏：关");
        assert Hardware.hudEnabled(a)&&all().contains("HUD 投屏：开");
        // Standalone continuous blind-spot test display (no turn signal, no 15s auto-timeout, L/R switching)
        tap("测试画面：关");
        assert running!=null&&running.testMode&&running.isTestShowing()&&WindowManager.overlay==1&&Presentation.count==1;
        assert running.side==1&&Video.lastSide==1&&running.tagL.visibility==View.VISIBLE&&running.hudTagL.visibility==View.VISIBLE;
        Handler.advance(25000);
        assert running!=null&&running.isTestShowing()&&WindowManager.overlay==1&&Presentation.count==1;
        tap("右后 ▶");
        assert a.testSide==2&&running.side==2&&Video.lastSide==2&&running.tagR.visibility==View.VISIBLE&&running.hudTagR.visibility==View.VISIBLE;
        tap("◀ 左后");
        assert a.testSide==1&&running.side==1&&Video.lastSide==1;
        tap("测试画面：开");
        off();
        // Test display overlay while 打灯联动 is active, then seamless return to turn-signal listening
        tap("开启打灯联动");quiet();
        tap("测试画面：关");
        assert running!=null&&running.auto&&running.testOverride&&WindowManager.overlay==1&&Presentation.count==1&&running.side==1;
        tap("右后 ▶");
        assert running.side==2&&Video.lastSide==2;
        tap("测试画面：开");
        assert running!=null&&running.auto&&!running.testOverride;quiet();
        tap("◀ 左后");
        light(1,260);assert WindowManager.overlay==1&&Presentation.count==1&&running.hudDisplayId==2;
        assert running.hudRoot.bgColor==android.graphics.Color.TRANSPARENT&&running.hudBox.clipOutline;
        FrameLayout.LayoutParams hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==643&&hlp.topMargin==182&&hlp.width==249&&hlp.height==197;
        FrameLayout.LayoutParams tagLp=(FrameLayout.LayoutParams)running.hudTagL.layout;
        assert tagLp.height==24&&tagLp.gravity==(Gravity.TOP|Gravity.LEFT);
        assert running.hudTagL.visibility==View.VISIBLE&&running.hudTagR.visibility==View.GONE;
        // HUD box non-proportional height, fitMode, compact tag & per-row 默认
        tap("HUD 调节");
        int wBefore=hlp.width,hBefore=hlp.height,tagHBefore=tagLp.height;
        for(int k=0;k<10;k++)a.hudUp[1].click.onClick(a.hudUp[1]);
        redraw();
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        tagLp=(FrameLayout.LayoutParams)running.hudTagL.layout;
        assert a.hudBox[1]==55&&hlp.width==wBefore&&hlp.height>hBefore&&tagLp.height==tagHBefore;
        assert Video.lastFit==0;
        a.hudFitBtn.click.onClick(a.hudFitBtn);redraw();
        assert a.hudBox[5]==1&&Video.lastFit==1&&all().contains("拉伸填满");
        a.hudTagDec.click.onClick(a.hudTagDec);redraw();
        tagLp=(FrameLayout.LayoutParams)running.hudTagL.layout;
        assert a.hudBox[4]==55&&tagLp.height==Policy.hudTagHeight(55);
        assert a.hudReset[1].enabled&&a.hudTagReset.enabled;
        a.hudReset[1].click.onClick(a.hudReset[1]);
        a.hudTagReset.click.onClick(a.hudTagReset);
        redraw();
        assert a.hudBox[1]==HUD_DEFAULT[1]&&a.hudBox[4]==HUD_DEFAULT[4]&&!a.hudReset[1].enabled&&!a.hudTagReset.enabled;
        for(int k=0;k<10;k++)a.hudUp[1].click.onClick(a.hudUp[1]);
        a.hudTagDec.click.onClick(a.hudTagDec);redraw();
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        // Paired baseline & independent Center/HUD offsets
        tap("位置缩放");
        int wFull=hlp.width,hFull=hlp.height;
        a.viewUp[0].click.onClick(a.viewUp[0]);redraw();
        assert Video.lastHudL[0]==36&&Video.lastHudR[0]==36&&Video.lastCenterL[0]==35&&Video.lastCenterR[0]==35;
        a.viewDown[0].click.onClick(a.viewDown[0]);redraw();
        assert Video.lastHudL[0]==35&&Video.lastHudR[0]==35;
        tap("同步锁定");assert a.splitMode&&all().contains("拆分模式");
        tap("右后 ▶");
        a.viewUp[0].click.onClick(a.viewUp[0]);redraw();
        assert Video.lastHudL[0]==35&&Video.lastHudR[0]==36&&a.viewVal[0].text.equals("右+1% (36)");
        tap("设为基线");
        assert a.baselineReady&&Hardware.baselineReady(a);
        assert Video.lastHudL[0]==35&&Video.lastHudR[0]==36&&Video.lastCenterL[0]==35&&Video.lastCenterR[0]==36;
        assert a.hOffL[0]==0&&a.hOffR[0]==0&&a.cOffL[0]==0&&a.cOffR[0]==0;
        tap("拆分模式");assert !a.splitMode;
        tap("◀ 左后");
        assert a.viewVal[0].text.equals("0% (35/36)");
        a.viewUp[0].click.onClick(a.viewUp[0]);a.viewUp[0].click.onClick(a.viewUp[0]);
        a.viewDown[2].click.onClick(a.viewDown[2]);
        a.hudScaleDown.click.onClick(a.hudScaleDown);
        redraw();
        assert Video.lastHudL[0]==37&&Video.lastHudR[0]==38&&Video.lastCenterL[0]==35&&Video.lastCenterR[0]==36;
        assert Video.lastHudL[2]==139&&Video.lastHudR[2]==139&&a.hudBox[6]==75&&a.viewVal[0].text.equals("+2% (37/38)");
        for(int k=0;k<79;k++)a.viewDown[2].click.onClick(a.viewDown[2]);
        for(int k=0;k<15;k++)a.hudScaleDown.click.onClick(a.hudScaleDown);
        redraw();
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert Video.lastHudL[2]==60&&Video.lastHudR[2]==60&&a.hudBox[6]==60&&hlp.width<wFull&&hlp.height<hFull;
        assert Math.abs((hlp.width/(float)hlp.height)-(wFull/(float)hFull))<.03f;
        assert ((FrameLayout.LayoutParams)running.hudTagL.layout).height==Policy.hudTagHeight(55);
        assert a.hudScaleReset.enabled&&a.viewReset[0].enabled;
        a.hudScaleReset.click.onClick(a.hudScaleReset);redraw();
        assert a.hudBox[6]==HUD_DEFAULT[6]&&!a.hudScaleReset.enabled;
        tap("恢复基线");
        assert a.hOffL[0]==0&&a.hOffR[0]==0&&Video.lastHudL[0]==35&&Video.lastHudR[0]==36&&Video.lastHudL[2]==140;
        tap("旋转鱼眼");
        a.viewUp[3].click.onClick(a.viewUp[3]);a.viewDown[6].click.onClick(a.viewDown[6]);redraw();
        assert Video.lastHudL[3]==26&&Video.lastHudR[3]==26&&Video.lastHudL[6]==99&&Video.lastCenterL[3]==25&&Video.lastCenterL[6]==100;
        tap("画面裁切");
        a.viewDown[8].click.onClick(a.viewDown[8]);a.viewDown[10].click.onClick(a.viewDown[10]);redraw();
        assert Video.lastHudL[8]==99&&Video.lastHudL[10]==49&&Video.lastCenterL[8]==100&&Video.lastCenterL[10]==50;
        assert ((FrameLayout.LayoutParams)running.hudTagL.layout).gravity==(Gravity.TOP|Gravity.LEFT);
        tap("中控调节");tap("位置缩放");
        for(int k=0;k<15;k++)a.viewDown[0].click.onClick(a.viewDown[0]);
        redraw();
        assert Video.lastCenterL[0]==20&&Video.lastCenterR[0]==21&&Video.lastHudL[0]==35&&Video.lastHudR[0]==36;
        tap("设为基线");
        assert a.cBaseL[0]==20&&a.cBaseR[0]==21&&a.cOffL[0]==0&&a.hBaseL[0]==35&&a.hBaseR[0]==36;
        // Two-tier default lifecycle
        tap("解锁调整");
        running.box.size(520);running.sync(true);a.redraw();
        assert !Hardware.hasUserDefault(a);
        tap("设为默认");
        assert Hardware.hasUserDefault(a)&&!a.sizeResetBtn.enabled&&!a.viewReset[0].enabled;
        for(int k=0;k<8;k++)a.viewUp[0].click.onClick(a.viewUp[0]);
        running.box.size(600);running.sync(true);a.redraw();
        assert Video.lastCenterL[0]==28&&Video.lastCenterR[0]==29&&running.box.width==600;
        assert a.viewReset[0].enabled&&a.sizeResetBtn.enabled;
        a.viewReset[0].click.onClick(a.viewReset[0]);
        a.sizeResetBtn.click.onClick(a.sizeResetBtn);redraw();
        assert Video.lastCenterL[0]==20&&Video.lastCenterR[0]==21&&running.box.width==520;
        assert !a.viewReset[0].enabled&&!a.sizeResetBtn.enabled;
        tap("恢复初始默认");
        assert Hardware.hasUserDefault(a)&&!a.baselineReady;
        assert Video.lastCenterL[0]==35&&Video.lastCenterR[0]==35&&Video.lastHudL[0]==35&&Video.lastHudR[0]==35;
        assert running.box.width==681&&java.util.Arrays.equals(a.hudBox,HUD_DEFAULT);
        tap("恢复默认");
        assert a.baselineReady&&Video.lastCenterL[0]==20&&Video.lastCenterR[0]==21&&Video.lastHudL[0]==35&&Video.lastHudR[0]==36;
        assert running.box.width==520;
        tap("恢复初始默认");
        assert !a.baselineReady&&running.box.width==681&&java.util.Arrays.equals(a.hudBox,HUD_DEFAULT);
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        int hudWFixed=hlp.width,hudHFixed=hlp.height;
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_DOWN,running.box.x+8,running.box.y+120,8,120));
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_MOVE,running.box.x+208,running.box.y+120,208,120));
        running.gestures.onTouch(running.root,new MotionEvent(MotionEvent.ACTION_UP,running.box.x+208,running.box.y+120,208,120));
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.width==hudWFixed&&hlp.height==hudHFixed;
        tap("恢复初始默认");
        assert java.util.Arrays.equals(a.hudBox,HUD_DEFAULT)&&java.util.Arrays.equals(Hardware.hudBox(a),HUD_DEFAULT);
        light(0,920);quiet();light(2,300);assert WindowManager.overlay==1&&Presentation.count==1&&running.hudDisplayId==2;
        assert running.hudTagL.visibility==View.GONE&&running.hudTagR.visibility==View.VISIBLE;
        running.hudRoot.layoutListener.onLayoutChange(running.hudRoot,0,0,1280,720,0,0,1024,576);
        int[] exp=Policy.hudRect(1280,720,HUD_DEFAULT);
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==exp[0]&&hlp.topMargin==exp[1]&&hlp.width==exp[2]&&hlp.height==exp[3];
        // V10 Feature 2: HUD left-turn centerline symmetry switch (default OFF -> ON mirrors left turn across HUD midline, right turn stays right)
        running.hudRoot.layoutListener.onLayoutChange(running.hudRoot,0,0,1024,576,0,0,1280,720);
        light(0,920);quiet();light(1,300);assert running.side==1;
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==643&&hlp.width==249&&hlp.height==197;
        assert all().contains("（HUD覆盖不完美）");
        tap("左转对称左显：关");assert Hardware.hudLeftMirror(a)&&all().contains("左转对称左显：开")&&all().contains("（HUD覆盖不完美）");
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==132&&hlp.topMargin==182&&hlp.width==249&&hlp.height==197;
        // Local adjustment to HUD X on car dynamically mirrors left-turn HUD position across centerline
        tap("HUD 调节");tap("框与标签");
        a.hudDown[2].click.onClick(a.hudDown[2]);redraw(); // X 83% -> 82%
        int[] expMir=Policy.hudRect(1024,576,a.hudBox,true);
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==expMir[0]&&hlp.topMargin==expMir[1];
        // Switch to right turn -> HUD displays on right side at user's local position
        light(0,920);quiet();light(2,300);assert running.side==2;
        int[] expR=Policy.hudRect(1024,576,a.hudBox,false);
        hlp=(FrameLayout.LayoutParams)running.hudBox.layout;
        assert hlp.leftMargin==expR[0]&&hlp.width==expR[2];
        // Turn OFF left mirror & restore HUD X (HUD back to classic Presentation layer)
        a.hudReset[2].click.onClick(a.hudReset[2]);
        tap("左转对称左显：开");assert !Hardware.hudLeftMirror(a);
        tap("HUD 投屏：开");assert !Hardware.hudEnabled(a)&&Presentation.count==0&&WindowManager.overlay==1;
        tap("停止联动");off();
        // V10 Feature 1: Floating circular button (double-tap lock/unlock, move, proportional resize, single-tap Tesla fullscreen, close -> home desktop)
        tap("悬浮圆球：关");
        assert Hardware.fabEnabled(a)&&running!=null&&running.fabOnly&&running.fabRoot!=null&&running.fab.locked;
        assert running.fabHandle.visibility==View.GONE&&WindowManager.overlay==1&&Video.current==0;
        int fx0=running.fab.x,fy0=running.fab.y,fd0=running.fab.size;
        // Drag while locked does NOT move floating ball
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,fx0+30,fy0+30,30,30));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_MOVE,fx0-80,fy0-60,-80,-60));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,fx0-80,fy0-60,-80,-60));
        assert running.fab.x==fx0&&running.fab.y==fy0&&!running.teslaOpen;
        // Double-tap unlocks floating ball (does NOT open fullscreen)
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,fx0+30,fy0+30,30,30));
        Handler.advance(40);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,fx0+30,fy0+30,30,30));
        Handler.advance(90);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,fx0+32,fy0+31,32,31));
        Handler.advance(40);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,fx0+32,fy0+31,32,31));
        Handler.advance(350);
        assert !running.fab.locked&&running.fabHandle.visibility==View.VISIBLE&&!running.teslaOpen;
        // Move unlocked circular button
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,fx0+30,fy0+30,30,30));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_MOVE,fx0-120,fy0-90,-120,-90));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,fx0-120,fy0-90,-120,-90));
        assert running.fab.x<fx0&&running.fab.y<fy0;
        // Proportional resize via bottom-right handle
        int movedX=running.fab.x,movedY=running.fab.y;
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,movedX+fd0-5,movedY+fd0-5,fd0-5,fd0-5));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_MOVE,movedX+fd0+35,movedY+fd0+35,fd0+35,fd0+35));
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,movedX+fd0+35,movedY+fd0+35,fd0+35,fd0+35));
        assert running.fab.size>fd0&&running.fabLp.width==running.fab.size&&running.fabLp.height==running.fab.size;
        // Double-tap locks circular button again
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,movedX+40,movedY+40,40,40));
        Handler.advance(40);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,movedX+40,movedY+40,40,40));
        Handler.advance(90);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,movedX+41,movedY+41,41,41));
        Handler.advance(40);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,movedX+41,movedY+41,41,41));
        Handler.advance(350);
        assert running.fab.locked&&running.fabHandle.visibility==View.GONE&&!running.teslaOpen;
        // Single-tap opens in-app RearActivity (NOT an overlay window!), hides floating ball
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_DOWN,movedX+40,movedY+40,40,40));
        Handler.advance(40);
        running.fabGesture.onTouch(running.fabRoot,new MotionEvent(MotionEvent.ACTION_UP,movedX+40,movedY+40,40,40));
        Handler.advance(320);
        assert running.teslaOpen&&RearActivity.active!=null&&RearActivity.active.video!=null&&RearActivity.active.video.teslaMode&&Video.current==1;
        assert WindowManager.overlay==1&&running.fabRoot.visibility==View.GONE; // only hidden fab overlay; rearview is native Activity!
        // v3.10.9: In-app RearActivity fills horizontal width edge-to-edge (0 left/right insets), with WRAP_CONTENT pills
        RearActivity ra=RearActivity.active;
        assert ra.root.bgColor==Panel.BG&&ra.stageInsets[0]==0&&ra.stageInsets[2]==0&&ra.stageW==2560;
        FrameLayout.LayoutParams clp=(FrameLayout.LayoutParams)ra.closeBtn.layout;
        FrameLayout.LayoutParams rlp=(FrameLayout.LayoutParams)ra.rearTag.layout;
        assert clp.gravity==(Gravity.TOP|Gravity.LEFT)&&clp.height>=96&&clp.width==FrameLayout.LayoutParams.WRAP_CONTENT&&ra.closeBtn.minWidth>=260;
        assert rlp.gravity==(Gravity.TOP|Gravity.RIGHT)&&rlp.height>=96&&rlp.width==FrameLayout.LayoutParams.WRAP_CONTENT&&ra.rearTag.minWidth>=400;
        ra.rearTag.click.onClick(ra.rearTag);
        assert ra.video.forceRearTile8&&ra.rearTag.text.contains("8 号");
        ra.rearTag.click.onClick(ra.rearTag);
        assert !ra.video.forceRearTile8&&ra.rearTag.text.contains("3 号");
        // Tap close button -> closes RearActivity cleanly via finish() (NO removeTask), keeps DisplayService & floating ball alive, returns to desktop
        int homesBefore=android.content.Context.homeStarts;
        ra.closeBtn.click.onClick(ra.closeBtn);redraw();
        assert RearActivity.active==null&&!ra.removedTask&&DisplayService.running==running&&!running.teslaOpen&&Video.current==0&&running.fabRoot.visibility==View.VISIBLE;
        assert android.content.Context.homeStarts==homesBefore+1;
        // Transition from fabOnly -> 打灯联动 -> open RearActivity -> Car Home dock tap (onPause) exits cleanly without killing DisplayService!
        tap("开启打灯联动");assert running.auto&&!running.fabOnly&&running.fabRoot.visibility==View.VISIBLE;
        running.openTesla();redraw();
        RearActivity ra2=RearActivity.active;
        assert running.teslaOpen&&ra2!=null&&ra2.video.teslaMode;
        ra2.onPause();redraw();
        assert RearActivity.active==null&&!ra2.removedTask&&DisplayService.running==running&&!running.teslaOpen&&running.auto&&!running.fabOnly&&Video.current==0&&running.fabRoot.visibility==View.VISIBLE;
        assert android.content.Context.homeStarts==homesBefore+1; // onPause does not hijack other dock app taps
        tap("停止联动");assert running!=null&&running.fabOnly&&running.fabRoot.visibility==View.VISIBLE&&Video.current==0;
        tap("悬浮圆球：开");assert !Hardware.fabEnabled(a);off();
        // Direct launch from Main「全屏后视」without service running -> close still returns straight to desktop
        tap("全屏后视");
        assert RearActivity.active!=null&&RearActivity.active.video.teslaMode&&Video.current==1;
        RearActivity.active.closeBtn.click.onClick(RearActivity.active.closeBtn);
        assert RearActivity.active==null&&Video.current==0&&android.content.Context.homeStarts==homesBefore+2;
        System.out.println("JVM activity / service simulation OK: V10 floating ball, RearActivity 3-cam, HUD Presentation & left-mirror, baseline/offsets and defaults.");
    }
}
