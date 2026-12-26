package com.zeekrview.parked;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import static com.zeekrview.parked.Policy.*;

public final class Main extends Panel {
    static final int HOME=0, REPORT=1;
    int tab=HOME,target=FLOAT,dashTab,panelSide,subTab,testSide=1,uBoxW=681;
    boolean live,denied,pendingCamera,pendingTest,pendingTesla,panelIsHud,baselineReady,splitMode,hasUserDef;
    int requestTarget=-1;
    int[] dash,hudBox,cBaseL,cBaseR,cOffL,cOffR,hBaseL,hBaseR,hOffL,hOffR,
        uDash,uHudBox,uCBaseL,uCBaseR,uCOffL,uCOffR,uHBaseL,uHBaseR,uHOffL,uHOffR;
    Box saved;
    Trace trace;
    private TextView cameraButton,overlayButton,diagnose,screenState,primary,status,
        activeRule,summary,details,lock,size,minus,plus,quick,hudSwitch,hudPick,hudLeftBtn,fabSwitch,teslaBtn,panelInfo;
    TextView saveDefBtn,restoreDefBtn,resetInitBtn,
        hudTagDec,hudTagVal,hudTagInc,hudTagReset,hudFitBtn,hudScaleDown,hudScaleVal,hudScaleUp,hudScaleReset,
        sizeResetBtn,testSwitch,testLeftBtn,testRightBtn,modeSwitch,setBaseBtn,restoreBaseBtn,resetBaseBtn;
    private final TextView[] views=new TextView[2],measure=new TextView[9],down=new TextView[9],up=new TextView[9];
    final TextView[] dashReset=new TextView[9],hudVal=new TextView[4],hudDown=new TextView[4],hudUp=new TextView[4],hudReset=new TextView[4],
        viewVal=new TextView[11],viewDown=new TextView[11],viewUp=new TextView[11],viewReset=new TextView[11];
    private final SeekBar[] bars=new SeekBar[9],hudBars=new SeekBar[4],viewBars=new SeekBar[11];
    private SeekBar width,hudScaleBar;
    private String info="";
    private int cycle;
    private Hardware.Overlay overlay;
    private boolean camera;
    private SharedPreferences store;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);store=Hardware.prefs(this);
        target=store.getInt("target",FLOAT);if(target!=FLOAT&&target!=DASH)target=FLOAT;
        if(state!=null){
            tab=state.getInt("tab",HOME)==REPORT?REPORT:HOME;
            dashTab=state.getInt("dashTab",0);panelSide=state.getInt("panelSide",0);subTab=state.getInt("subTab",0);
            testSide=state.getInt("testSide",1)==2?2:1;
            requestTarget=state.getInt("req",-1);pendingCamera=state.getBoolean("asking");pendingTest=state.getBoolean("askingTest");pendingTesla=state.getBoolean("askingTesla");
        }
        DisplayService f=DisplayService.running;
        if(f!=null){
            target=f.target==DASH?DASH:FLOAT;tab=HOME;
            if(f.testMode||f.testOverride)testSide=f.side==2?2:1;
        }
        trace=new Trace(this,target);reload();
    }
    void reload(){
        overlay=new Hardware.Overlay(this);camera=Hardware.camera(this);
        dash=Hardware.dash(this);hudBox=Hardware.hudBox(this);
        baselineReady=Hardware.baselineReady(this);splitMode=Hardware.splitMode(this);
        cBaseL=Hardware.centerBase(this,false);cBaseR=Hardware.centerBase(this,true);
        cOffL=Hardware.centerOff(this,false);cOffR=Hardware.centerOff(this,true);
        hBaseL=Hardware.hudBase(this,false);hBaseR=Hardware.hudBase(this,true);
        hOffL=Hardware.hudOff(this,false);hOffR=Hardware.hudOff(this,true);
        reloadUserDefaults();
        saved=Hardware.box(this);
    }
    private void reloadUserDefaults(){
        hasUserDef=Hardware.hasUserDefault(this);
        uBoxW=Hardware.userBoxWidth(this,681);
        uDash=Hardware.userDash(this);uHudBox=Hardware.userHudBox(this);
        uCBaseL=Hardware.userCenterBase(this,false);uCBaseR=Hardware.userCenterBase(this,true);
        uCOffL=Hardware.userCenterOff(this,false);uCOffR=Hardware.userCenterOff(this,true);
        uHBaseL=Hardware.userHudBase(this,false);uHBaseR=Hardware.userHudBase(this,true);
        uHOffL=Hardware.userHudOff(this,false);uHOffR=Hardware.userHudOff(this,true);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("tab",tab);out.putInt("dashTab",dashTab);out.putInt("panelSide",panelSide);
        out.putInt("subTab",subTab);out.putInt("testSide",testSide);
        out.putInt("req",requestTarget);out.putBoolean("asking",pendingCamera);out.putBoolean("askingTest",pendingTest);out.putBoolean("askingTesla",pendingTesla);
        super.onSaveInstanceState(out);
    }
    @Override protected void onResume(){
        super.onResume();live=true;reload();resumeCamera();
        if(tab==REPORT&&scale>0)redraw();
        ui.removeCallbacks(loop);ui.post(loop);
    }
    @Override protected void onPause(){
        live=false;ui.removeCallbacks(loop);super.onPause();
    }
    @Override protected void onDestroy(){
        ui.removeCallbacksAndMessages(null);super.onDestroy();
    }
    @Override public void onBackPressed(){if(tab!=HOME)back();else super.onBackPressed();}
    final Runnable loop=new Runnable(){
        public void run(){
            if(!live)return;
            if(scale>0&&tab==HOME){
                if(++cycle%4==0){overlay=new Hardware.Overlay(Main.this);camera=Hardware.camera(Main.this);}
                refresh();
            }
            ui.postDelayed(this,tab==HOME?190:600);
        }
    };
    private Playback current(){
        DisplayService f=DisplayService.running;return f==null?null:f.engine;
    }
    private boolean waiting(){return DisplayService.waiting>=0;}
    private boolean busy(){
        DisplayService f=DisplayService.running;
        return waiting()||current()!=null||(f!=null&&f.teslaOpen);
    }
    private Box box(){
        DisplayService f=DisplayService.running;
        if(f!=null&&f.target==FLOAT&&f.box!=null)saved=f.box;
        return saved;
    }
    void stopAll(String msg){
        DisplayService f=DisplayService.running;if(f!=null)f.stop(msg);
    }
    private void route(int t){
        if((t!=FLOAT&&t!=DASH)||target==t||waiting())return;
        stopAll("手动切换，原显示已停止");
        target=t;store.edit().putInt("target",t).apply();
        trace=new Trace(this,t);info="";dashTab=0;panelSide=0;subTab=0;pendingCamera=false;
        reload();redraw();
    }
    void redraw(){
        if(scale<=0||isDestroyed()||isFinishing())return;
        page.removeAllViews();
        summary=null;quick=null;panelInfo=null;hudSwitch=null;hudPick=null;hudLeftBtn=null;fabSwitch=null;teslaBtn=null;
        saveDefBtn=null;restoreDefBtn=null;resetInitBtn=null;
        hudTagDec=null;hudTagVal=null;hudTagInc=null;hudTagReset=null;hudFitBtn=null;
        hudScaleDown=null;hudScaleVal=null;hudScaleUp=null;hudScaleBar=null;hudScaleReset=null;sizeResetBtn=null;
        testSwitch=null;testLeftBtn=null;testRightBtn=null;modeSwitch=null;
        setBaseBtn=null;restoreBaseBtn=null;resetBaseBtn=null;
        for(int i=0;i<9;i++)dashReset[i]=null;
        for(int i=0;i<4;i++){hudBars[i]=null;hudVal[i]=null;hudDown[i]=null;hudUp[i]=null;hudReset[i]=null;}
        for(int i=0;i<11;i++){viewBars[i]=null;viewVal[i]=null;viewDown[i]=null;viewUp[i]=null;viewReset[i]=null;}
        if(tab==REPORT){makeReport();return;}
        title("24款001补盲","极氪 001  /  中控与 HUD 独立偏移  ·  v3.10.11");
        screenState=label(616,23,216,74,"",24,SEA,true);screenState.setGravity(Gravity.CENTER);
        cameraButton=button(846,23,246,74,"获取相机权限",25,this::askCamera);
        overlayButton=button(1106,23,224,74,"悬浮权限",25,this::overlaySettings);
        diagnose=button(1344,23,242,74,SHORT[target]+"诊断   ›",26,this::openReport);
        // Narrow left control card (480px) + widened right settings card (1040px) for easier touch adjustment.
        block(46,121,480,625,CARD,27,LINE);block(546,121,1040,625,CARD,27,LINE);
        label(70,140,170,42,"显示位置",28,WHITE,true);
        label(240,142,262,38,"手动选择，失败不切屏",19,MUTED,false).setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        for(int i=0;i<2;i++){int n=i;views[i]=button(70+224*i,194,208,76,NAME[i],26,()->route(n));tone(views[i],target==i?1:0);}
        label(70,286,432,34,"触发与来源   ·   打灯联动  /  8 号实拍",20,MUTED,false);
        activeRule=lines(70,330,432,86,"",23,SEA,2);
        activeRule.setTypeface(Typeface.DEFAULT_BOLD);
        activeRule.setGravity(Gravity.CENTER);
        activeRule.setBackground(shape(0xff142f30,16,0xff27504d));
        block(70,436,432,2,LINE,0,0);
        if(target==DASH)makeDash();else makeCenter();
        status=lines(53,750,1240,63,"",23,SEA,2);status.setOnClickListener(v->openReport());
        watermark(752);
        primary=button(46,817,364,74,"开启打灯联动",27,this::toggle);
        lock=button(426,817,282,74,"",25,this::contextAction);
        saveDefBtn=button(724,817,256,74,"设为默认",25,this::saveAsUserDefault);
        restoreDefBtn=button(996,817,268,74,"恢复默认",25,this::restoreUserDefaults);
        resetInitBtn=button(1280,817,306,74,"恢复初始默认",25,this::restoreInitialDefaults);
        refresh();
    }
    private void makeCenter(){
        label(70,456,200,42,"悬浮窗口大小",25,WHITE,true);
        size=label(270,456,232,42,"",24,SEA,true);size.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        minus=button(70,512,60,76,"−",34,()->adjust(amount()-step()));
        width=slider(136,502,216,96,"调整大小",high()-low(),amount()-low(),n->adjust(n+low()));
        plus=button(358,512,60,76,"＋",32,()->adjust(amount()+step()));
        sizeResetBtn=button(424,512,78,76,"默认",21,()->adjust(uBoxW));
        details=lines(70,598,432,60,"",19,MUTED,2);
        fabSwitch=button(70,666,272,62,"",22,this::toggleFab);
        teslaBtn=button(354,666,148,62,"全屏后视",21,this::openTeslaScreen);
        tone(button(572,137,486,56,"中控调节",25,()->{if(panelSide!=0){panelSide=0;subTab=0;redraw();}}),panelSide==0?1:0);
        tone(button(1074,137,486,56,"HUD 调节",25,()->{if(panelSide!=1){panelSide=1;subTab=0;redraw();}}),panelSide==1?1:0);
        String[] subs=panelSide==0?new String[]{"概览","位置缩放","旋转鱼眼","画面裁切"}:new String[]{"框与标签","位置缩放","旋转鱼眼","画面裁切"};
        for(int i=0;i<4;i++){
            int n=i;
            tone(button(572+250*i,203,238,50,subs[i],22,()->{if(subTab!=n){subTab=n;redraw();}}),subTab==i?1:0);
        }
        makeTestBar(572,263,988,50);
        if(panelSide==0&&subTab==0){
            block(572,325,988,324,0xff0d141e,18,LINE);
            summary=lines(596,344,940,194,"",26,MUTED,5);summary.setGravity(Gravity.CENTER);
            quick=button(826,558,480,68,"",25,()->{if(!busy())openReport();});
        }else if(panelSide==1&&subTab==0){
            makeHudBoxControls(572,325,988,66,58);
        }else{
            makeViewControls(572,325,988,66,58,panelSide==1,subTab);
        }
        makeHudBar(572,663,988,66);
    }
    private void makeTestBar(int x,int y,int w,int h){
        int gap=12,w1=300,w2=192,w3=192,w4=w-w1-w2-w3-gap*3;
        testSwitch=button(x,y,w1,h,"",22,this::toggleTestDisplay);
        testLeftBtn=button(x+w1+gap,y,w2,h,"◀ 左后",22,()->selectTestSide(1));
        testRightBtn=button(x+w1+w2+gap*2,y,w3,h,"右后 ▶",22,()->selectTestSide(2));
        modeSwitch=button(x+w1+w2+w3+gap*3,y,w4,h,"",22,this::toggleSplitMode);
    }
    private void makeHudBoxControls(int x,int y0,int w,int gap,int h){
        String[] dec={"−","−","◀","▲"},inc={"＋","＋","▶","▼"};
        int barW=w-494;
        for(int i=0;i<4;i++){
            int k=i,y=y0+i*gap;
            label(x,y,120,h,HUD_PARAM[i],23,WHITE,true);
            hudDown[i]=button(x+126,y,64,h,dec[i],25,()->setHudBox(k,hudBox[k]-HUD_STEP[k]));
            hudBars[i]=slider(x+196,y-2,barW,h+4,HUD_PARAM[i],HUD_MAX[i]-HUD_MIN[i],hudBox[i]-HUD_MIN[i],n->setHudBox(k,HUD_MIN[k]+n));
            hudUp[i]=button(x+w-292,y,64,h,inc[i],25,()->setHudBox(k,hudBox[k]+HUD_STEP[k]));
            hudVal[i]=label(x+w-222,y,104,h,"",23,SEA,true);hudVal[i].setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            hudReset[i]=button(x+w-110,y,110,h,"默认",21,()->setHudBox(k,uHudBox[k]));
        }
        int by=y0+4*gap;
        label(x,by,68,h,"标签",22,WHITE,true);
        hudTagDec=button(x+72,by,58,h,"−",26,()->setHudBox(4,hudBox[4]-HUD_STEP[4]));
        hudTagVal=label(x+134,by,76,h,"",22,SEA,true);hudTagVal.setGravity(Gravity.CENTER);
        hudTagInc=button(x+214,by,58,h,"＋",24,()->setHudBox(4,hudBox[4]+HUD_STEP[4]));
        hudTagReset=button(x+280,by,92,h,"默认",20,()->setHudBox(4,uHudBox[4]));
        hudFitBtn=button(x+388,by,388,h,"",22,()->setHudBox(5,hudBox[5]==0?1:0));
        button(x+792,by,w-792,h,"重置 HUD",22,()->{System.arraycopy(uHudBox,0,hudBox,0,uHudBox.length);setHudBox(-1,0);});
    }
    private void makeViewControls(int x,int y0,int w,int gap,int h,boolean isHud,int group){
        panelIsHud=isHud;
        int start=group==1?0:group==2?3:7,end=group==1?3:group==2?7:11;
        boolean hudPos=isHud&&group==1;
        int rg=(group==1&&!hudPos)?gap+16:gap,rh=(group==1&&!hudPos)?h+8:h;
        int barW=w-566;
        int[] initOff=isHud?(testSide==2?hOffR:hOffL):(testSide==2?cOffR:cOffL);
        for(int i=start;i<end;i++){
            int k=i,y=y0+(i-start)*rg;
            label(x,y,120,rh,VIEW_PARAM[i],23,WHITE,true);
            viewDown[i]=button(x+126,y,64,rh,"−",27,()->stepViewParam(isHud,k,-VIEW_STEP[k]));
            viewBars[i]=slider(x+196,y-2,barW,rh+4,VIEW_PARAM[i],(VIEW_OFF_MAX[i]*2)/VIEW_STEP[i],
                (initOff[i]+VIEW_OFF_MAX[i])/VIEW_STEP[i],n->slideViewParam(isHud,k,n*VIEW_STEP[k]-VIEW_OFF_MAX[k]));
            viewUp[i]=button(x+w-364,y,64,rh,"＋",25,()->stepViewParam(isHud,k,VIEW_STEP[k]));
            viewVal[i]=label(x+w-294,y,182,rh,"",21,SEA,true);viewVal[i].setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            viewReset[i]=button(x+w-104,y,104,rh,"默认",20,()->resetSingleViewParam(isHud,k));
        }
        if(hudPos){
            int sy=y0+3*rg;
            label(x,sy,120,rh,HUD_PARAM[6],23,WHITE,true);
            hudScaleDown=button(x+126,sy,64,rh,"−",27,()->setHudBox(6,hudBox[6]-HUD_STEP[6]));
            hudScaleBar=slider(x+196,sy-2,barW,rh+4,HUD_PARAM[6],(HUD_MAX[6]-HUD_MIN[6])/HUD_STEP[6],
                (hudBox[6]-HUD_MIN[6])/HUD_STEP[6],n->setHudBox(6,HUD_MIN[6]+n*HUD_STEP[6]));
            hudScaleUp=button(x+w-364,sy,64,rh,"＋",25,()->setHudBox(6,hudBox[6]+HUD_STEP[6]));
            hudScaleVal=label(x+w-294,sy,182,rh,"",21,SEA,true);hudScaleVal.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            hudScaleReset=button(x+w-104,sy,104,rh,"默认",20,()->setHudBox(6,uHudBox[6]));
        }
        int by=y0+4*gap;
        panelInfo=lines(x,by,w-536,h,"",19,MUTED,2);
        setBaseBtn=button(x+w-524,by,166,h,"设为基线",22,()->commitChannelBaseline(isHud));
        restoreBaseBtn=button(x+w-346,by,166,h,"恢复基线",22,()->restoreChannelBaseline(isHud));
        resetBaseBtn=button(x+w-168,by,168,h,"重置基线",22,this::resetUnifiedBaseline);
    }
    private void makeHudBar(int x,int y,int w,int h){
        if(w>600){
            int gap=14,w1=310,w2=410,w3=w-gap*2-w1-w2;
            hudSwitch=button(x,y,w1,h,"",23,this::toggleHud);
            hudLeftBtn=button(x+w1+gap,y,w2,h,"",19,this::toggleHudLeftMirror);
            hudLeftBtn.setSingleLine(false);hudLeftBtn.setMaxLines(2);hudLeftBtn.setLineSpacing(0,1.02f);
            hudPick=button(x+w1+w2+gap*2,y,w3,h,"",23,()->pickHud(false));
        }else{
            int gap=12,w1=Math.round((w-gap)*.54f),w2=w-gap-w1;
            hudSwitch=button(x,y,w1,h,"",21,this::toggleHud);
            hudPick=button(x+w1+gap,y,w2,h,"",21,()->pickHud(false));
        }
    }
    private void makeDash(){
        tone(button(572,137,320,56,"布局",25,()->{if(dashTab!=0){dashTab=0;redraw();}}),dashTab==0?1:0);
        tone(button(906,137,320,56,"取景",25,()->{if(dashTab!=1){dashTab=1;redraw();}}),dashTab==1?1:0);
        tone(button(1240,137,320,56,"HUD 调节",25,()->{if(dashTab!=2){dashTab=2;subTab=0;redraw();}}),dashTab==2?1:0);
        if(dashTab==2){
            String[] subs={"框与标签","位置缩放","旋转鱼眼","画面裁切"};
            for(int i=0;i<4;i++){
                int n=i;
                tone(button(572+250*i,203,238,50,subs[i],22,()->{if(subTab!=n){subTab=n;redraw();}}),subTab==i?1:0);
            }
            makeTestBar(572,263,988,50);
            if(subTab==0)makeHudBoxControls(572,325,988,66,58);
            else makeViewControls(572,325,988,66,58,true,subTab);
            lines(572,663,564,66,"开启「测试画面」无需打灯即可直调；校准左右摄像头后点「设为基线」，中控与 HUD 各自保留独立偏移。",20,MUTED,2);
            hudLeftBtn=button(1150,663,410,66,"",19,this::toggleHudLeftMirror);
            hudLeftBtn.setSingleLine(false);hudLeftBtn.setMaxLines(2);hudLeftBtn.setLineSpacing(0,1.02f);
        }else{
            boolean c=dashTab==1;
            for(int i=c?4:0;i<(c?9:4);i++){
                int k=i,y=216+(i-(c?4:0))*96;
                label(572,y,128,78,PARAM[i],25,WHITE,true);
                down[i]=button(706,y,68,78,"−",34,()->setDash(k,dash[k]-STEP[k]));
                bars[i]=slider(780,y-3,474,84,PARAM[i],(MAX[i]-MIN[i])/STEP[i],(dash[i]-MIN[i])/STEP[i],n->setDash(k,MIN[k]+STEP[k]*n));
                up[i]=button(1260,y,68,78,"＋",32,()->setDash(k,dash[k]+STEP[k]));
                measure[i]=label(1334,y,116,78,"",24,WHITE,true);measure[i].setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
                dashReset[i]=button(1458,y,102,78,"默认",22,()->setDash(k,uDash[k]));
            }
            if(!c)lines(576,616,980,90,"设置自动保存。仪表画面限于中间区域，移动到边缘时会相应收窄。",23,MUTED,3);
        }
        summary=label(70,456,432,46,"",24,SEA,true);
        details=lines(70,508,432,118,"",20,MUTED,4);
        makeHudBar(70,642,432,78);
    }
    private void setHudBox(int k,int value){
        if(k>=0)Policy.setHud(hudBox,k,value);
        Hardware.saveHudBox(this,hudBox);
        DisplayService f=DisplayService.running;if(f!=null)f.syncHud();
        refresh();
    }
    private void stepViewParam(boolean isHud,int k,int delta){
        int[] bL=isHud?hBaseL:cBaseL,bR=isHud?hBaseR:cBaseR;
        int[] oL=isHud?hOffL:cOffL,oR=isHud?hOffR:cOffR;
        if(splitMode){
            if(testSide==2)applySplitOffset(bR,oR,k,oR[k]+delta);
            else applySplitOffset(bL,oL,k,oL[k]+delta);
        }else{
            applySyncDelta(bL,oL,bR,oR,k,delta);
        }
        persistChannel(isHud);
    }
    private void slideViewParam(boolean isHud,int k,int targetOff){
        int[] bL=isHud?hBaseL:cBaseL,bR=isHud?hBaseR:cBaseR;
        int[] oL=isHud?hOffL:cOffL,oR=isHud?hOffR:cOffR;
        if(splitMode){
            if(testSide==2)applySplitOffset(bR,oR,k,targetOff);
            else applySplitOffset(bL,oL,k,targetOff);
        }else{
            int ref=testSide==2?oR[k]:oL[k];
            applySyncDelta(bL,oL,bR,oR,k,targetOff-ref);
        }
        persistChannel(isHud);
    }
    private void resetSingleViewParam(boolean isHud,int k){
        int[] bL=isHud?hBaseL:cBaseL,bR=isHud?hBaseR:cBaseR;
        int[] oL=isHud?hOffL:cOffL,oR=isHud?hOffR:cOffR;
        int[] uBL=isHud?uHBaseL:uCBaseL,uBR=isHud?uHBaseR:uCBaseR;
        int[] uOL=isHud?uHOffL:uCOffL,uOR=isHud?uHOffR:uCOffR;
        if(splitMode){
            if(testSide==2){bR[k]=uBR[k];oR[k]=uOR[k];}
            else{bL[k]=uBL[k];oL[k]=uOL[k];}
            info=VIEW_PARAM[k]+"（"+SIDE[testSide]+"）已恢复为"+(hasUserDef?"我的默认值":"初始默认值");
        }else{
            bL[k]=uBL[k];oL[k]=uOL[k];bR[k]=uBR[k];oR[k]=uOR[k];
            info=VIEW_PARAM[k]+" 已恢复为"+(hasUserDef?"我的默认值":"初始默认值");
        }
        persistChannel(isHud);
    }
    private void persistChannel(boolean isHud){
        if(isHud){
            Hardware.saveHudCal(this,hBaseL,hBaseR,hOffL,hOffR);
            DisplayService f=DisplayService.running;if(f!=null)f.syncHud();
        }else{
            Hardware.saveCenterCal(this,cBaseL,cBaseR,cOffL,cOffR);
            DisplayService f=DisplayService.running;if(f!=null)f.sync(false);
        }
        refresh();
    }
    private void commitChannelBaseline(boolean isHud){
        int[] bL=isHud?hBaseL:cBaseL,bR=isHud?hBaseR:cBaseR;
        int[] oL=isHud?hOffL:cOffL,oR=isHud?hOffR:cOffR;
        if(!baselineReady){
            int[] effL=effectiveAll(bL,oL),effR=effectiveAll(bR,oR);
            System.arraycopy(effL,0,cBaseL,0,effL.length);System.arraycopy(effR,0,cBaseR,0,effR.length);
            System.arraycopy(effL,0,hBaseL,0,effL.length);System.arraycopy(effR,0,hBaseR,0,effR.length);
            clearOffsets(cOffL,cOffR);clearOffsets(hOffL,hOffR);
            baselineReady=true;Hardware.setBaselineReady(this,true);
            Hardware.saveCenterCal(this,cBaseL,cBaseR,cOffL,cOffR);
            Hardware.saveHudCal(this,hBaseL,hBaseR,hOffL,hOffR);
            DisplayService f=DisplayService.running;
            if(f!=null){f.sync(false);f.syncHud();}
            info="已设为中控与 HUD 统一基线（偏移已归零），现在可分别独立调节偏移";
        }else{
            commitBaseline(bL,oL,bR,oR);
            persistChannel(isHud);
            info=(isHud?"HUD":"中控")+"当前左右参数已设为新基线，偏移已归零";
        }
        Toast.makeText(this,info,Toast.LENGTH_SHORT).show();
        refresh();
    }
    private void restoreChannelBaseline(boolean isHud){
        if(isHud)clearOffsets(hOffL,hOffR);
        else clearOffsets(cOffL,cOffR);
        persistChannel(isHud);
        info=(isHud?"HUD":"中控")+"偏移已清零，已恢复至基线画面";
        refresh();
    }
    private void resetUnifiedBaseline(){
        System.arraycopy(BASE_VIEW_DEFAULT,0,cBaseL,0,BASE_VIEW_DEFAULT.length);
        System.arraycopy(BASE_VIEW_DEFAULT,0,cBaseR,0,BASE_VIEW_DEFAULT.length);
        System.arraycopy(BASE_VIEW_DEFAULT,0,hBaseL,0,BASE_VIEW_DEFAULT.length);
        System.arraycopy(BASE_VIEW_DEFAULT,0,hBaseR,0,BASE_VIEW_DEFAULT.length);
        clearOffsets(cOffL,cOffR);clearOffsets(hOffL,hOffR);
        baselineReady=false;Hardware.setBaselineReady(this,false);
        Hardware.saveCenterCal(this,cBaseL,cBaseR,cOffL,cOffR);
        Hardware.saveHudCal(this,hBaseL,hBaseR,hOffL,hOffR);
        DisplayService f=DisplayService.running;
        if(f!=null){f.sync(false);f.syncHud();}
        info="已恢复初始统一基准（中控与 HUD 一致，偏移已归零）";
        refresh();
    }
    private void toggleSplitMode(){
        splitMode=!splitMode;Hardware.setSplitMode(this,splitMode);
        info=splitMode?"已切换为拆分模式：左右偏移独立调节（补偿镜头安装差异）":"已切换为同步锁定模式：左右偏移同步增减（保持两者相对关系）";
        refresh();
    }
    private void selectTestSide(int s){
        testSide=s==2?2:1;
        DisplayService f=DisplayService.running;
        if(f!=null&&f.isTestShowing())f.setTestDisplay(true,testSide);
        info="当前调试侧："+SIDE[testSide]+(splitMode?"（拆分模式：仅调该侧）":"（同步锁定：左右联动）");
        refresh();
    }
    private void toggleTestDisplay(){
        if(!live||tab!=HOME||waiting())return;
        DisplayService f=DisplayService.running;
        if(f!=null){
            if(f.fabOnly&&!camera){pendingCamera=true;pendingTest=true;askCamera();return;}
            boolean nextOn=!f.isTestShowing();
            f.setTestDisplay(nextOn,testSide);
            info=nextOn?("已开启盲区测试画面 · "+SIDE[testSide]+"（无需打灯，可直接左右切换）"):
                (DisplayService.running!=null&&!DisplayService.running.fabOnly?"已关闭测试画面，恢复打灯监听":"已关闭盲区测试画面");
            refresh();return;
        }
        reload();info="";
        trace.begin(false,true,testSide);
        if(!camera){pendingCamera=true;pendingTest=true;askCamera();return;}
        if(target==FLOAT){
            trace.put("screen","主屏 #0   ·   TYPE_APPLICATION_OVERLAY 2038");
            trace.put("flow",overlay.report()+"    UID "+android.os.Process.myUid()+"\n"+
                "SYSTEM_ALERT_WINDOW    "+Hardware.permission(this,Hardware.SAW)+"\n"+
                "INTERNAL_SYSTEM_WINDOW    "+Hardware.permission(this,Hardware.ISW));
            if(!overlay.allowed){
                trace.error("A1","悬浮检查未通过 · "+overlay.report());refresh();return;
            }
            launch(0,true);
            info="已开启盲区测试画面 · "+SIDE[testSide]+"（无需打灯，可直接左右切换）";
        }else if(target==DASH){
            pick(true,true);
        }
        refresh();
    }
    private void toggleHud(){
        if(Hardware.hudEnabled(this)){
            Hardware.setHudEnabled(this,false);
            info="HUD 投屏已关闭";
            DisplayService f=DisplayService.running;if(f!=null)f.refreshHud();
            refresh();return;
        }
        int id=Hardware.hudDisplay(this);
        Display d=Hardware.findDisplay(this,id);
        if(id>0&&d!=null){
            Hardware.setHudEnabled(this,true);
            info="HUD 右侧投屏已开启 · 屏 #"+id+" · "+Hardware.hudBoxInfo(this,d);
            DisplayService f=DisplayService.running;if(f!=null)f.refreshHud();
            refresh();return;
        }
        pickHud(true);
    }
    private void toggleHudLeftMirror(){
        boolean next=!Hardware.hudLeftMirror(this);
        Hardware.setHudLeftMirror(this,next);
        info=next?"已开启左转 HUD 左侧对称（HUD覆盖不完美）：左转向按当前 HUD 位置沿中线对称显示在左侧":"已关闭左转对称：左右转向均显示在当前 HUD 位置";
        DisplayService f=DisplayService.running;if(f!=null)f.syncHud();
        refresh();
    }
    private void toggleFab(){
        if(!live||tab!=HOME||waiting())return;
        reload();info="";
        boolean next=!Hardware.fabEnabled(this);
        if(next){
            if(!overlay.allowed){
                trace.error("A1","悬浮检查未通过 · "+overlay.report());refresh();return;
            }
            Hardware.setFabEnabled(this,true);
            DisplayService f=DisplayService.running;
            if(f!=null&&f.target==FLOAT)f.refreshFab();
            else if(f==null)launchSpecial(true,false);
            info="悬浮圆球已开启：单击弹出全屏后视+双侧补盲，双击解锁/固定";
        }else{
            Hardware.setFabEnabled(this,false);
            DisplayService f=DisplayService.running;if(f!=null)f.refreshFab();
            info="悬浮圆球已关闭";
        }
        refresh();
    }
    private void openTeslaScreen(){
        if(!live||tab!=HOME||waiting())return;
        reload();info="";
        if(!camera){pendingCamera=true;pendingTesla=true;askCamera();return;}
        DisplayService f=DisplayService.running;
        if(f!=null&&f.target==FLOAT){
            f.openTesla();
        }else{
            if(f!=null)f.stop("切换至全屏后视");
            try{
                startActivity(new Intent(this,RearActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_NO_ANIMATION));
            }catch(RuntimeException ex){
                trace.error("W2","全屏后视 · "+Hardware.explain(ex));refresh();return;
            }
        }
        info="已打开三视角后视界面（点左上关闭直返桌面，点车机底栏主页键亦可随时退出）";
        refresh();
    }
    private void pickHud(boolean enableAfter){
        try{
            ArrayList<Display> list=Hardware.secondaryDisplays(this);
            if(list.isEmpty()){
                info="未发现副屏，无法开启 HUD 投屏";
                Toast.makeText(this,info,Toast.LENGTH_SHORT).show();
                refresh();return;
            }
            int current=Hardware.hudDisplay(this);
            String[] entries=new String[list.size()];
            for(int i=0;i<list.size();i++){
                Display d=list.get(i);
                entries[i]=(d.getDisplayId()==current?"✓   ":"")+Hardware.detail(d)+(Hardware.matches(d)?"  (仪表)":"");
            }
            new AlertDialog.Builder(this).setTitle("选择 HUD 副屏（点「HUD 调节」可独立微调宽/高/标签/鱼眼/裁切）").setItems(entries,(dlg,idx)->{
                Display d=list.get(idx);
                Hardware.setHudDisplay(this,d.getDisplayId());
                if(enableAfter)Hardware.setHudEnabled(this,true);
                info="HUD 目标 "+Hardware.detail(d)+" · "+Hardware.hudBoxInfo(this,d);
                DisplayService f=DisplayService.running;if(f!=null)f.refreshHud();
                refresh();
            }).setNegativeButton("取消",null).show();
        }catch(RuntimeException ex){info="读取副屏失败 · "+Hardware.explain(ex);refresh();}
    }
    private void setDash(int k,int value){
        if(k>=0)Policy.set(dash,k,value);
        Hardware.save(this,dash);sync();refresh();
    }
    int low(){return box().propLow();}
    int high(){return box().propHigh();}
    int step(){return Math.max(8,box().sw/50);}
    int amount(){return box().width;}
    private void adjust(int value){
        if(target==FLOAT){box().size(value);sync();}
        refresh();
    }
    private void sync(){
        if(target==FLOAT)Hardware.save(this,box());
        DisplayService f=DisplayService.running;if(f!=null&&f.target==target)f.sync(true);
    }
    private void contextAction(){
        if(target==DASH){pick(false);return;}
        Box b=box();b.locked=!b.locked;sync();refresh();
    }
    private void saveAsUserDefault(){
        Hardware.saveUserDefaults(this,box(),dash,hudBox,baselineReady,cBaseL,cBaseR,cOffL,cOffR,hBaseL,hBaseR,hOffL,hOffR);
        reloadUserDefaults();
        info="已将当前全部参数设为我的默认值（恢复默认与单行「默认」均回到此处）";
        Toast.makeText(this,info,Toast.LENGTH_SHORT).show();
        refresh();
    }
    private void applyAllDefaults(boolean initial){
        boolean keepLock=box().locked;
        if(initial){
            dash=DEFAULT.clone();
            hudBox=HUD_DEFAULT.clone();
            baselineReady=false;
            cBaseL=BASE_VIEW_DEFAULT.clone();cBaseR=BASE_VIEW_DEFAULT.clone();
            hBaseL=BASE_VIEW_DEFAULT.clone();hBaseR=BASE_VIEW_DEFAULT.clone();
            cOffL=new int[VIEW_DEFAULT.length];cOffR=new int[VIEW_DEFAULT.length];
            hOffL=new int[VIEW_DEFAULT.length];hOffR=new int[VIEW_DEFAULT.length];
            Box b=box();b.reset();b.locked=keepLock;saved=b;
            info="已恢复全部初始默认值"+(hasUserDef?"（已保存的我的默认仍保留）":"");
        }else{
            dash=uDash.clone();
            hudBox=uHudBox.clone();
            baselineReady=Hardware.userBaselineReady(this);
            cBaseL=uCBaseL.clone();cBaseR=uCBaseR.clone();cOffL=uCOffL.clone();cOffR=uCOffR.clone();
            hBaseL=uHBaseL.clone();hBaseR=uHBaseR.clone();hOffL=uHOffL.clone();hOffR=uHOffR.clone();
            Box b=Hardware.userBox(this,keepLock);saved=b;
            DisplayService f=DisplayService.running;if(f!=null&&f.target==FLOAT)f.box=b;
            info=hasUserDef?"已恢复为你保存的默认值":"尚未自定义默认，已恢复至初始默认值";
        }
        Hardware.save(this,dash);
        Hardware.saveHudBox(this,hudBox);
        Hardware.setHudLeftMirror(this,initial?false:Hardware.userHudLeftMirror(this));
        Hardware.setBaselineReady(this,baselineReady);
        Hardware.saveCenterCal(this,cBaseL,cBaseR,cOffL,cOffR);
        Hardware.saveHudCal(this,hBaseL,hBaseR,hOffL,hOffR);
        Hardware.save(this,saved);
        DisplayService f=DisplayService.running;
        if(f!=null){f.sync(true);f.syncHud();}
        Toast.makeText(this,info,Toast.LENGTH_SHORT).show();
        refresh();
    }
    private void restoreUserDefaults(){applyAllDefaults(false);}
    private void restoreInitialDefaults(){applyAllDefaults(true);}
    private void refresh(){
        if(tab!=HOME||primary==null)return;
        Playback play=current();DisplayService runSvc=DisplayService.running;
        boolean teslaOn=runSvc!=null&&runSvc.teslaOpen,fabStandby=runSvc!=null&&runSvc.fabOnly&&!teslaOn;
        boolean active=play!=null||teslaOn,wait=waiting(),busy=wait||active,blocked=target==FLOAT&&!overlay.allowed;
        String failure=trace.get("failure");
        boolean problem=!failure.isEmpty()&&!busy;
        for(TextView v:views)enable(v,!wait);
        text(cameraButton,camera?"相机已授权  ✓":"获取相机权限");tone(cameraButton,camera?4:1);
        text(overlayButton,overlay.allowed?"悬浮已授权  ✓":"悬浮权限");tone(overlayButton,overlay.allowed?4:0);
        text(diagnose,SHORT[target]+"诊断  "+(problem?"！":"›"));tone(diagnose,problem?3:4);enable(diagnose,!wait);
        boolean testOn=runSvc!=null&&runSvc.isTestShowing();
        boolean testStand=runSvc!=null&&runSvc.testMode;
        text(screenState,wait?"正在启动":teslaOn?"●  全屏后视":testStand?"●  测试中":play!=null?(runSvc!=null&&runSvc.testOverride?"●  联动(测试)":"●  联动中"):fabStandby?"●  圆球待命":problem?"查看诊断":blocked?"悬浮未授权":!camera?"相机待授权":"准备就绪");
        screenState.setTextColor(problem?RED:!busy&&(blocked||!camera)?HOT:SEA);
        text(activeRule,teslaOn?"全屏流媒体后视  /  下方双侧补盲":play!=null?play.signal():"左灯看左后  /  右灯看右后\n双闪自动隐藏");
        if(target==DASH){
            text(summary,dash[0]+" × "+dash[1]+" px   /   放大 "+dash[4]+"%");
            text(details,problem?"仪表显示遇到问题，点「仪表诊断」拍照。":"只向所选仪表输出。打灯看对应侧，关灯约 0.8 秒后收起。切回后台继续监听。");
            if(dashTab<2){
                boolean c=dashTab==1;
                for(int i=c?4:0;i<(c?9:4);i++){
                    text(measure[i],value(dash,i));enable(down[i],dash[i]>MIN[i]);enable(up[i],dash[i]<MAX[i]);
                    if(dashReset[i]!=null)enable(dashReset[i],dash[i]!=uDash[i]);
                    if(!bars[i].isPressed())bars[i].setProgress((dash[i]-MIN[i])/STEP[i]);
                }
            }
        }else{
            if(quick!=null){
                quick.setVisibility(busy?View.GONE:View.VISIBLE);
                text(quick,"查看悬浮诊断   ›");tone(quick,problem?3:4);
            }
            if(summary!=null){
                String s=teslaOn?"全屏流媒体后视 + 双侧补盲运行中\n点画面左上「✕ 关闭」即可返回桌面":
                    play!=null?play.signal()+"\n"+play.state:wait?"正在准备":problem?failure:
                    blocked?"未检测到中控悬浮授权\n可点上方「悬浮权限」核对":
                    box().locked?"已固定在屏幕（圆角 · 100% 不透明 · 隐藏按钮防误触）\n只显示打灯侧画面，点下方「解锁调整」可修改":
                    "单指移位 · 拖四边裁剪 · 四角/双指等比缩放\n双击切换小中大 · 长按恢复自适应 · 点「固定」锁定";
                text(summary,s);summary.setTextColor(problem?RED:MUTED);
            }
            text(details,box().summary()+"\n◀ 左后在左上角，右后 ▶ 在右上角 · 100% 不透明");
            text(size,box().measure());
            if(!width.isPressed()){width.setMax(high()-low());width.setProgress(amount()-low());}
            boolean adjust=!box().locked;
            width.setEnabled(adjust);enable(minus,adjust&&amount()>low());enable(plus,adjust&&amount()<high());
            if(sizeResetBtn!=null)enable(sizeResetBtn,adjust&&amount()!=uBoxW);
        }
        if(hudTagVal!=null){
            for(int i=0;i<4;i++){
                text(hudVal[i],hudBox[i]+"%");
                enable(hudDown[i],hudBox[i]>HUD_MIN[i]);enable(hudUp[i],hudBox[i]<HUD_MAX[i]);
                if(hudReset[i]!=null)enable(hudReset[i],hudBox[i]!=uHudBox[i]);
                if(!hudBars[i].isPressed())hudBars[i].setProgress(hudBox[i]-HUD_MIN[i]);
            }
            text(hudTagVal,hudBox[4]+"%");
            enable(hudTagDec,hudBox[4]>HUD_MIN[4]);enable(hudTagInc,hudBox[4]<HUD_MAX[4]);
            if(hudTagReset!=null)enable(hudTagReset,hudBox[4]!=uHudBox[4]);
            text(hudFitBtn,"适配："+HUD_FIT_NAME[hudBox[5]]);tone(hudFitBtn,hudBox[5]==1?1:4);
        }
        if(testSwitch!=null){
            text(testSwitch,testOn?"测试画面：开  ✓":"测试画面：关");tone(testSwitch,testOn?4:0);enable(testSwitch,!wait);
            tone(testLeftBtn,testSide==1?1:0);enable(testLeftBtn,!wait);
            tone(testRightBtn,testSide==2?1:0);enable(testRightBtn,!wait);
            text(modeSwitch,splitMode?"拆分模式":"同步锁定");tone(modeSwitch,splitMode?1:4);
        }
        if(panelInfo!=null){
            int[] bL=panelIsHud?hBaseL:cBaseL,bR=panelIsHud?hBaseR:cBaseR;
            int[] oL=panelIsHud?hOffL:cOffL,oR=panelIsHud?hOffR:cOffR;
            for(int i=0;i<11;i++)if(viewBars[i]!=null){
                text(viewVal[i],offsetReadout(bL,oL,bR,oR,i,splitMode,testSide));
                int curOff,loStep,hiStep;
                if(splitMode){
                    int[] b=testSide==2?bR:bL,o=testSide==2?oR:oL;
                    int[] lim=splitOffsetBounds(b,i);
                    curOff=o[i];loStep=lim[0]-curOff;hiStep=lim[1]-curOff;
                }else{
                    int[] dLim=syncDeltaBounds(bL,oL,bR,oR,i);
                    curOff=testSide==2?oR[i]:oL[i];loStep=dLim[0];hiStep=dLim[1];
                }
                enable(viewDown[i],loStep<0);enable(viewUp[i],hiStep>0);
                if(viewReset[i]!=null){
                    int[] uBL=panelIsHud?uHBaseL:uCBaseL,uBR=panelIsHud?uHBaseR:uCBaseR;
                    int[] uOL=panelIsHud?uHOffL:uCOffL,uOR=panelIsHud?uHOffR:uCOffR;
                    boolean rowChanged=splitMode?
                        (testSide==2?(bR[i]!=uBR[i]||oR[i]!=uOR[i]):(bL[i]!=uBL[i]||oL[i]!=uOL[i])):
                        (bL[i]!=uBL[i]||oL[i]!=uOL[i]||bR[i]!=uBR[i]||oR[i]!=uOR[i]);
                    enable(viewReset[i],rowChanged);
                }
                if(!viewBars[i].isPressed())viewBars[i].setProgress((curOff+VIEW_OFF_MAX[i])/VIEW_STEP[i]);
            }
            if(hudScaleVal!=null){
                text(hudScaleVal,hudBox[6]+"%");
                enable(hudScaleDown,hudBox[6]>HUD_MIN[6]);enable(hudScaleUp,hudBox[6]<HUD_MAX[6]);
                if(hudScaleReset!=null)enable(hudScaleReset,hudBox[6]!=uHudBox[6]);
                if(!hudScaleBar.isPressed())hudScaleBar.setProgress((hudBox[6]-HUD_MIN[6])/HUD_STEP[6]);
            }
            boolean dirty=hasOffset(oL,oR);
            if(setBaseBtn!=null)tone(setBaseBtn,(!baselineReady||dirty)?1:0);
            if(restoreBaseBtn!=null){tone(restoreBaseBtn,dirty?4:0);enable(restoreBaseBtn,dirty);}
            String modeTag=splitMode?("拆分调"+SIDE[testSide]):"同步锁定";
            if(panelIsHud){
                int hid=Hardware.hudDisplay(this);Display hd=Hardware.findDisplay(this,hid);
                int cw=1024,ch=576;
                if(hd!=null){Point p=new Point();hd.getRealSize(p);if(p.x>0&&p.y>0){cw=p.x;ch=p.y;}}
                boolean mirrorL=Hardware.hudLeftMirror(this)&&testSide==1;
                int[] hr=Policy.hudRect(cw,ch,hudBox,mirrorL);
                text(panelInfo,(baselineReady?"已设基线 · HUD独立偏移":"初始统一 · 校准后设基线")+"\nHUD "+(mirrorL?"左对称 ":"")+hr[2]+"×"+hr[3]+" @"+hr[0]+","+hr[1]+" ("+hudBox[6]+"%) · "+modeTag);
            }else{
                text(panelInfo,(baselineReady?"已设基线 · 中控独立偏移":"初始统一 · 校准后设基线")+"\n"+modeTag+" · 界面展示相对偏移量");
            }
        }
        String msg=teslaOn?"全屏流媒体后视 + 双侧补盲运行中   ·   点左上「✕ 关闭」返回桌面":
          play!=null?NAME[target]+"   /   "+play.state+"    ·    打开诊断将结束本次显示":wait?"正在启动":
          problem?failure:!info.isEmpty()?info:blocked?("中控悬浮未授权   ·   "+overlay.report()):target==DASH?"仅在仪表显示   ·   无需中控悬浮权限":
          "仅在中控悬浮   ·   "+(box().locked?"已固定在屏幕（100% 不透明防误触）":"可直接拖动缩放，点固定锁定位置");
        text(status,msg);status.setTextColor(problem?RED:blocked&&!busy?HOT:SEA);
        text(primary,teslaOn?"关闭全屏":testStand?"停止测试":play!=null?"停止联动":wait?"正在启动":!camera?"获取相机权限":"开启打灯联动");
        tone(primary,active?3:2);enable(primary,!wait);
        text(lock,target==DASH?"选择仪表屏":box().locked?"解锁调整":"锁定位置");
        tone(lock,target==FLOAT&&box().locked?4:0);enable(lock,!wait&&!(target==DASH&&active));
        if(saveDefBtn!=null){tone(saveDefBtn,hasUserDef?4:1);enable(saveDefBtn,!wait);}
        if(restoreDefBtn!=null){tone(restoreDefBtn,hasUserDef?4:0);enable(restoreDefBtn,!wait);}
        if(resetInitBtn!=null)enable(resetInitBtn,!wait);
        if(hudSwitch!=null){
            boolean hudOn=Hardware.hudEnabled(this);int hudId=Hardware.hudDisplay(this);
            text(hudSwitch,hudOn?"HUD 投屏：开  ✓":"HUD 投屏：关");tone(hudSwitch,hudOn?4:0);enable(hudSwitch,!wait);
            text(hudPick,hudId>0?"HUD 屏 #"+hudId:"选 HUD 屏");tone(hudPick,hudId>0&&hudOn?1:0);enable(hudPick,!wait);
        }
        if(hudLeftBtn!=null){
            boolean leftM=Hardware.hudLeftMirror(this);
            text(hudLeftBtn,leftM?"左转对称左显：开  ✓\n（HUD覆盖不完美）":"左转对称左显：关\n（HUD覆盖不完美）");
            tone(hudLeftBtn,leftM?1:0);enable(hudLeftBtn,!wait);
        }
        if(fabSwitch!=null){
            boolean fabOn=Hardware.fabEnabled(this);
            text(fabSwitch,fabOn?"悬浮圆球：开  ✓":"悬浮圆球：关");tone(fabSwitch,fabOn?4:0);enable(fabSwitch,!wait);
        }
        if(teslaBtn!=null){tone(teslaBtn,teslaOn?3:1);enable(teslaBtn,!wait);}
    }
    void askCamera(){
        if(Hardware.camera(this)){
            camera=true;pendingCamera=false;info="相机权限已确认";
            Toast.makeText(this,info,Toast.LENGTH_SHORT).show();refresh();return;
        }
        requestTarget=target;
        if(denied&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            pendingCamera=false;trace.permissionError("C1","相机未授权，请在应用设置中允许");
            new AlertDialog.Builder(this).setTitle("相机未授权").setMessage("请在本应用的系统权限页中开启相机。")
                .setPositiveButton("应用设置",(d,i)->appSettings()).setNegativeButton("返回",null).show();return;
        }
        try{requestPermissions(new String[]{Manifest.permission.CAMERA},51);}
        catch(RuntimeException ex){pendingCamera=false;trace.permissionError("C1",Hardware.explain(ex));}
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] result){
        super.onRequestPermissionsResult(id,names,result);
        if(id!=51)return;
        camera=Hardware.camera(this);denied=!camera;
        Trace t=new Trace(this,(requestTarget==FLOAT||requestTarget==DASH)?requestTarget:target);
        if(denied){pendingCamera=false;t.permissionError("C1","相机授权被拒绝");}
        else{info="相机已授权";if(t.get("failure").startsWith(CODE[t.target]+"-C1"))t.put("failure","");}
        resumeCamera();refresh();
    }
    private void resumeCamera(){
        if(pendingCamera&&live&&Hardware.camera(this)){
            pendingCamera=false;boolean forTest=pendingTest,forTesla=pendingTesla;pendingTest=false;pendingTesla=false;int chosen=requestTarget;
            ui.post(()->{if(live&&tab==HOME&&chosen==target&&!busy()){if(forTesla)openTeslaScreen();else if(forTest)toggleTestDisplay();else toggle();}});
        }
    }
    private Uri own(){return Uri.parse("package:"+getPackageName());}
    private Intent zeekr(){
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,own()).setPackage(Hardware.CONTROLLER);
    }
    private void settings(boolean floating){
        Intent[] options=floating?new Intent[]{zeekr(),new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,own()),
            new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)}:new Intent[]{zeekr(),
            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,own()),new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)};
        String[] names=floating?new String[]{"极氪权限页","悬浮详情","悬浮列表"}:new String[]{"极氪权限页","应用详情","应用列表"};
        Trace t=floating?new Trace(this,FLOAT):trace;StringBuilder path=new StringBuilder();
        for(int i=0;i<options.length;i++){
            if(i>0)path.append("  /  ");path.append(names[i]);
            try{
                startActivity(options[i]);path.append(" 已打开");t.entry(path.toString());return;
            }catch(RuntimeException ex){path.append(" ").append(ex.getClass().getSimpleName());}
        }
        t.entry(path.toString());t.permissionError("A3","找不到授权入口 · "+path);
        Toast.makeText(this,"未打开授权页，已记录到"+SHORT[t.target]+"诊断",Toast.LENGTH_LONG).show();refresh();
    }
    private void overlaySettings(){settings(true);}
    private void appSettings(){settings(false);}
    private void toggle(){
        if(!live||tab!=HOME||waiting())return;
        DisplayService f=DisplayService.running;
        if(busy()){
            if(f!=null&&f.teslaOpen){f.closeTesla(false);info="已关闭全屏后视";}
            else if(f!=null){f.stopPlaybackOrService("已手动停止");info="已停止";}
            else{stopAll("已手动停止");info="已停止";}
            refresh();return;
        }
        reload();info="";
        trace.begin(true,true,0);
        if(!camera){pendingCamera=true;askCamera();return;}
        if(target==FLOAT){
            trace.put("screen","主屏 #0   ·   TYPE_APPLICATION_OVERLAY 2038");
            trace.put("flow",overlay.report()+"    UID "+android.os.Process.myUid()+"\n"+
                "SYSTEM_ALERT_WINDOW    "+Hardware.permission(this,Hardware.SAW)+"\n"+
                "INTERNAL_SYSTEM_WINDOW    "+Hardware.permission(this,Hardware.ISW));
            if(!overlay.allowed){
                trace.error("A1","悬浮检查未通过 · "+overlay.report());refresh();return;
            }
            if(f!=null&&f.fabOnly&&f.target==FLOAT)f.startAutoFromFab();
            else launch(0);
        }else if(target==DASH)pick(true);
        refresh();
    }
    private void pick(boolean start){pick(start,false);}
    private void pick(boolean start,boolean testOnly){
        if(target!=DASH||busy())return;
        try{
            ArrayList<Display> list=Hardware.candidates(this);
            if(list.isEmpty()){
                trace.put("screen",Hardware.screens(this));trace.error("D1","未发现 2560 × 536 仪表 · "+Hardware.screens(this));
                refresh();return;
            }
            int last=store.getInt("dashId",-1);
            if(start){
                for(Display d:list)if(d.getDisplayId()==last){launch(last,testOnly);return;}
                if(last<0&&list.size()==1){int id=list.get(0).getDisplayId();store.edit().putInt("dashId",id).apply();launch(id,testOnly);return;}
            }
            String[] entries=new String[list.size()];
            for(int j=0;j<list.size();j++)entries[j]=(list.get(j).getDisplayId()==last?"✓   ":"")+Hardware.detail(list.get(j));
            new AlertDialog.Builder(this).setTitle("手动选择 2560 × 536 仪表").setItems(entries,(dialog,index)->{
                Display d=list.get(index);if(target!=DASH||!live||tab!=HOME||busy())return;
                if(!Hardware.matches(d)){trace.error("D2","所选仪表已断开");return;}
                store.edit().putInt("dashId",d.getDisplayId()).apply();info="所选仪表   "+Hardware.detail(d);
                if(start)launch(d.getDisplayId(),testOnly);
            }).setNegativeButton("取消",null).show();
        }catch(RuntimeException ex){trace.error("D1",Hardware.explain(ex));}
    }
    private void launch(int display){launch(display,false);}
    private void launch(int display,boolean testOnly){
        if(!live||busy()||tab!=HOME)return;
        int selected=target;long token=++DisplayService.pendingToken;
        DisplayService.waiting=selected;
        Trace session=trace;
        try{
            Intent in=new Intent(this,DisplayService.class).putExtra("nonce",token)
                .putExtra("target",selected).putExtra("display",display).putExtra("side",testOnly?testSide:0)
                .putExtra("auto",!testOnly).putExtra("real",true).putExtra("test",testOnly);
            if(startForegroundService(in)==null)throw new IllegalStateException("未创建前台服务");
            new Handler(Looper.getMainLooper()).postDelayed(()->{
                if(DisplayService.waiting==selected&&DisplayService.pendingToken==token){
                    DisplayService.waiting=-1;session.error("S1","前台服务启动超时");
                }
            },6500);
        }catch(RuntimeException ex){DisplayService.waiting=-1;session.error("S1",Hardware.explain(ex));}
    }
    private void launchSpecial(boolean fabOnly,boolean openTesla){
        if(!live||waiting()||tab!=HOME)return;
        long token=++DisplayService.pendingToken;
        DisplayService.waiting=FLOAT;
        Trace session=trace;
        try{
            Intent in=new Intent(this,DisplayService.class).putExtra("nonce",token)
                .putExtra("target",FLOAT).putExtra("display",0).putExtra("side",0)
                .putExtra("auto",false).putExtra("real",true).putExtra("test",false)
                .putExtra("fabOnly",fabOnly).putExtra("openTesla",openTesla);
            if(startForegroundService(in)==null)throw new IllegalStateException("未创建前台服务");
            new Handler(Looper.getMainLooper()).postDelayed(()->{
                if(DisplayService.waiting==FLOAT&&DisplayService.pendingToken==token){
                    DisplayService.waiting=-1;session.error("S1","前台服务启动超时");
                }
            },6500);
        }catch(RuntimeException ex){DisplayService.waiting=-1;session.error("S1",Hardware.explain(ex));}
    }
    private void openReport(){
        if(waiting()||tab!=HOME)return;
        pendingCamera=false;
        Playback p=current();
        if(p!=null){p.capture();stopAll("已定格诊断，显示已停止");}
        tab=REPORT;reload();redraw();
    }
    private void back(){
        tab=HOME;reload();redraw();
    }
    private void row(int i,String key,String value,int fg){
        int y=272+i*66;
        block(46,y,1548,62,i%2==0?CARD:0xff151b26,12,0);
        label(72,y,232,62,key,24,MUTED,true);
        lines(304,y,1260,62,value,23,fg,2);
    }
    private void makeReport(){
        title(NAME[target]+"诊断","24款001补盲   /   v3.10.11   ·   "+Trace.now());
        label(620,29,454,64,"已定格   ·   请驻车拍下整屏",27,SEA,true);
        button(1094,23,286,74,"详细记录",26,this::moreReport);
        tone(button(1396,23,198,74,"返回",27,this::back),2);
        boolean f=target==FLOAT,d=target==DASH;
        String fail=trace.get("failure"),last=trace.get("last");
        String when=trace.or("when","—");
        String summary=trace.or("latest","还没有开始测试");
        boolean broken=!fail.isEmpty(),unavailable=f&&!overlay.allowed;
        int edge=broken?0xff80413d:0xff335750;
        block(46,117,1548,141,broken?0xff382427:0xff152a2b,22,edge);
        label(74,124,1350,48,broken?"本次异常     "+when:"最近状态     "+summary,26,broken?RED:SEA,true);
        String issue=broken?fail:!last.isEmpty()?"上次异常   "+when+"    "+last:
            unavailable?"当前悬浮检查未通过。请核对下方系统悬浮、AppOps 和实际显示结果。":
            trace.get("start").isEmpty()?"返回后可开启「测试画面」或「打灯联动」查看效果。":"未记录到异常。请同时核对实际屏幕是否有画面。";
        lines(74,171,1486,77,issue,26,WHITE,2);
        row(0,"测试方式",trace.or("start","尚未开始")+"     "+trace.or("mode","打灯联动    8 号实拍")+
            "     /     "+summary,WHITE);
        if(f){
            row(1,"悬浮授权",overlay.report()+"     ·     "+trace.or("entry","尚未打开授权页"),overlay.allowed?SEA:HOT);
            row(2,"清单与授权","SYSTEM_ALERT_WINDOW    "+Hardware.permission(this,Hardware.SAW)+"\nINTERNAL_SYSTEM_WINDOW    "+Hardware.permission(this,Hardware.ISW),WHITE);
        }else{
            int id=store.getInt("dashId",-1);
            row(1,"可见屏幕",Hardware.screens(this),WHITE);
            row(2,"目标仪表",(id>0?"上次选择 #"+id:"尚未选择")+"     /     "+trace.or("screen","等待 2560 × 536 副屏"),WHITE);
        }
        String hudInfo=Hardware.hudEnabled(this)?("HUD "+(Hardware.hudDisplay(this)>0?"#"+Hardware.hudDisplay(this):"未选屏")+" · "+trace.or("hud","待显示")):"HUD 已关";
        row(3,"窗口与位置",trace.or("window","尚未建窗")+"   ·   "+hudInfo+"\n"+(d?Hardware.dims(dash):saved.summary()+"   TextureView"),WHITE);
        row(4,"相机授权",(camera?"已授权    /    ":"")+Hardware.cameras(this),camera?WHITE:HOT);
        row(5,"画面与首帧",trace.or("camera","尚未启动"),WHITE);
        row(6,"打灯与采样",trace.or("lamp","尚未监听")+"\n"+trace.or("history","light_zeekr   ·   0x401B / 0x401C   ·   区 0"),WHITE);
        row(7,"车机环境","Android "+Build.VERSION.RELEASE+"     /     API "+Build.VERSION.SDK_INT+"     /     "+Build.MODEL+
          "     /     UID "+android.os.Process.myUid()+"     /     "+getPackageName(),MUTED);
        label(52,813,1240,62,"本页保留最近报错。返回后手动开启测试，切换位置不会自动显示。",25,HOT,true);
        watermark(815);
    }
    private void moreReport(){
        String s=trace.more()+"\n\n本次权限检查    "+trace.get("flow")+"\n当前悬浮    "+overlay.report()+
          "\nSYSTEM_ALERT_WINDOW    "+Hardware.permission(this,Hardware.SAW)+
          "\nINTERNAL_SYSTEM_WINDOW    "+Hardware.permission(this,Hardware.ISW)+
          "\n相机    "+Hardware.cameras(this)+"\n\n屏幕    "+Hardware.screens(this);
        if(target==DASH)s+="\n取景    "+java.util.Arrays.toString(dash);
        new AlertDialog.Builder(this).setTitle(NAME[target]+"  /  24款001补盲  ·  详细记录").setMessage(s).setPositiveButton("关闭",null).show();
    }
}
