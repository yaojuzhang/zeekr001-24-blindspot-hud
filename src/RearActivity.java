package com.zeekrview.parked;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraManager;
import android.os.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import static com.zeekrview.parked.Policy.*;

/** In-app 3-camera rearview Activity so car Home/app dock buttons always exit cleanly, while Close returns to Desktop. */
public final class RearActivity extends Activity {
    static RearActivity active;
    final Handler ui=new Handler(Looper.getMainLooper());
    FrameLayout root,stage;
    Video video;
    TextView closeBtn,rearTag,leftTag,rightTag;
    int stageW,stageH;
    int[] stageInsets={0,0,0,0};
    boolean closing;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        active=this;
        getWindow().setStatusBarColor(Panel.BG);
        getWindow().setNavigationBarColor(Panel.BG);
        root=new FrameLayout(this);
        root.setBackgroundColor(Panel.BG);
        setContentView(root);
        if(!Hardware.camera(this)){
            Toast.makeText(this,"请先授予相机权限",Toast.LENGTH_SHORT).show();
            exit(false);return;
        }
        stage=new FrameLayout(this);
        stage.setBackgroundColor(0xff080c14);
        root.addView(stage,new FrameLayout.LayoutParams(-1,-1));

        try{
            CameraManager cm=getSystemService(CameraManager.class);
            if(cm==null)throw new IllegalStateException("CameraManager 不可用");
            video=new Video(this,cm,0,new int[]{0,0,0,0,Hardware.zoom(this),-15,-20,15,-20},reason->ui.post(()->{
                if(!closing)Toast.makeText(RearActivity.this,reason,Toast.LENGTH_SHORT).show();
            }));
            video.setTeslaMode(true);
            video.configureViews(Hardware.centerEffective(this,false),Hardware.centerEffective(this,true),
                Hardware.hudEffective(this,false),Hardware.hudEffective(this,true),Hardware.hudBox(this)[5]);
            video.onRearSource=lbl->{if(rearTag!=null)rearTag.setText(lbl+" · 切换");};
            stage.addView(video,0,new FrameLayout.LayoutParams(-1,-1));
        }catch(RuntimeException|LinkageError ex){
            Toast.makeText(this,"后视启动失败 · "+Hardware.explain(ex),Toast.LENGTH_SHORT).show();
            exit(false);return;
        }

        closeBtn=makePill("✕   关闭",Gravity.TOP|Gravity.LEFT,0xffff958a,0xf2a6262c);
        closeBtn.setOnClickListener(v->exit(true));
        rearTag=makePill("流媒体后视 · 切换",Gravity.TOP|Gravity.RIGHT,0xcc6ce3c9,0xe6142330);
        rearTag.setOnClickListener(v->{
            if(video!=null){
                boolean use8=video.toggleRearChannel();
                rearTag.setText(use8?"后视全景 · 8 号 · 切换":"流媒体后视 · 3 号 · 切换");
            }
        });
        leftTag=makePill("◀ "+SIDE[1],Gravity.BOTTOM|Gravity.LEFT,0xcc4ade80,0xd9121a23);
        rightTag=makePill(SIDE[2]+" ▶",Gravity.BOTTOM|Gravity.RIGHT,0xcc4ade80,0xd9121a23);

        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int w=r-l,h=b-t;
            if(!closing&&w>0&&h>0&&(w!=or-ol||h!=ob-ot))root.post(()->layoutStage(w,h));
        });
    }

    void layoutStage(int w,int h){
        if(closing||stage==null||w<=0||h<=0)return;
        stageInsets=Policy.rearStageInsets(w,h);
        stageW=Math.max(320,w-stageInsets[0]-stageInsets[2]);
        stageH=Math.max(240,h-stageInsets[1]-stageInsets[3]);
        FrameLayout.LayoutParams slp=(FrameLayout.LayoutParams)stage.getLayoutParams();
        slp.width=stageW;slp.height=stageH;slp.gravity=Gravity.LEFT|Gravity.TOP;
        slp.setMargins(stageInsets[0],stageInsets[1],stageInsets[2],stageInsets[3]);
        stage.setLayoutParams(slp);

        int btnH=clamp(Math.round(stageH*.105f),96,132);
        int tagH=clamp(Math.round(stageH*.075f),68,96);
        int edgeM=clamp(Math.round(stageH*.025f),22,36);
        sizePill(closeBtn,btnH,Math.round(btnH*2.85f),edgeM,0xffff958a,0xf2a6262c);
        sizePill(rearTag,btnH,Math.round(btnH*4.25f),edgeM,0xcc6ce3c9,0xe6142330);
        sizePill(leftTag,tagH,Math.round(tagH*2.8f),edgeM,0xcc4ade80,0xd9121a23);
        sizePill(rightTag,tagH,Math.round(tagH*2.8f),edgeM,0xcc4ade80,0xd9121a23);
    }

    private TextView makePill(String text,int gravity,int borderCol,int bgCol){
        TextView t=new TextView(this);
        t.setText(text);t.setTextColor(Color.WHITE);t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setIncludeFontPadding(false);t.setSingleLine(true);
        stage.addView(t,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,96,gravity));
        sizePill(t,96,260,24,borderCol,bgCol);
        return t;
    }

    private void sizePill(TextView t,int h,int minW,int margin,int borderCol,int bgCol){
        if(t==null)return;
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,h*.36f);
        t.setMinWidth(minW);
        int padX=Math.max(28,Math.round(h*.32f));
        t.setPadding(padX,0,padX,0);
        GradientDrawable g=new GradientDrawable();
        g.setColor(bgCol);g.setCornerRadius(h*.32f);g.setStroke(Math.max(3,h/24),borderCol);
        t.setBackground(g);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)t.getLayoutParams();
        lp.width=FrameLayout.LayoutParams.WRAP_CONTENT;lp.height=h;
        lp.setMargins(margin,margin,margin,margin);
        t.setLayoutParams(lp);
    }

    void exit(boolean goHome){
        if(closing)return;
        closing=true;
        if(video!=null){video.stop();video=null;}
        if(active==this)active=null;
        DisplayService svc=DisplayService.running;
        if(svc!=null&&svc.teslaOpen){
            svc.closeTesla(goHome);
        }else if(goHome){
            try{
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }catch(RuntimeException ignored){}
        }
        // Use finish() (not finishAndRemoveTask) so closing rearview never triggers OEM/Android task-kill of DisplayService.
        finish();
        overridePendingTransition(0,0);
    }

    @Override public void onBackPressed(){exit(true);}
    @Override protected void onPause(){super.onPause();if(!closing)exit(false);}
    @Override protected void onDestroy(){
        if(video!=null){video.stop();video=null;}
        if(active==this)active=null;
        super.onDestroy();
    }
}
