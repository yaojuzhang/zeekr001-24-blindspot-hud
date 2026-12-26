package com.zeekrview.parked;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Fill the visible landscape content area after the OEM bars have taken their space. */
abstract class Panel extends Activity {
    static final int BG=0xff0e121a,CARD=0xff1a202c,CELL=0xff272f3d,LINE=0xff374151,
        WHITE=0xfff4f6fc,MUTED=0xffacbdd2,HOT=0xffffa066,SEA=0xff6ce3c9,RED=0xffff958a;
    final Handler ui=new Handler(Looper.getMainLooper());
    FrameLayout page;
    float scale;
    int dx,dy;
    abstract void redraw();
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        page=new FrameLayout(this);page.setBackgroundColor(BG);setContentView(page);
        page.addOnLayoutChangeListener((v,l,t,r,b,a,c,d,e)->{
            if(r-l>0&&b-t>0&&(r-l!=d-a||b-t!=e-c))page.post(this::resize);
        });
    }
    void resize(){
        if(isFinishing()||isDestroyed()||page.getWidth()<=0||page.getHeight()<=0)return;
        scale=Math.min(page.getWidth()/1640f,page.getHeight()/900f);
        dx=(page.getWidth()-px(1640))/2;dy=(page.getHeight()-px(900))/2;redraw();
    }
    int px(float n){return Math.round(scale*n);}
    void place(View v,int x,int y,int w,int h){
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(px(w),px(h));lp.leftMargin=dx+px(x);lp.topMargin=dy+px(y);
        page.addView(v,lp);
    }
    GradientDrawable shape(int color,int radius,int edge){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(px(radius));
        if(edge!=0)d.setStroke(Math.max(1,px(1.35f)),edge);return d;
    }
    void block(int x,int y,int w,int h,int bg,int radius,int stroke){
        View v=new View(this);v.setBackground(shape(bg,radius,stroke));place(v,x,y,w,h);
    }
    TextView label(int x,int y,int w,int h,String str,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(str);t.setIncludeFontPadding(false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));t.setTextColor(color);
        t.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);place(t,x,y,w,h);return t;
    }
    TextView lines(int x,int y,int w,int h,String str,int size,int color,int count){
        TextView t=label(x,y,w,h,str,size,color,false);t.setSingleLine(false);t.setMaxLines(count);
        t.setLineSpacing(0,1.06f);return t;
    }
    TextView button(int x,int y,int w,int h,String s,int n,Runnable action){
        TextView t=label(x,y,w,h,s,n,WHITE,true);t.setGravity(Gravity.CENTER);t.setOnClickListener(v->action.run());
        t.setFocusable(true);tone(t,0);return t;
    }
    void tone(TextView t,int i){
        if(Integer.valueOf(i).equals(t.getTag()))return;
        int fg=new int[]{WHITE,HOT,BG,RED,SEA}[i],bg=new int[]{CELL,0xff492e24,HOT,0xff492629,0xff173934}[i];
        int edge=i==1?0xffbd6534:i==3?0xff965452:i==4?0xff34746b:i==2?HOT:LINE;
        t.setTag(i);t.setTextColor(fg);t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(bg,16,edge),null));
    }
    void enable(TextView t,boolean yes){t.setEnabled(yes);t.setAlpha(yes?1f:.43f);}
    void text(TextView t,String s){if(!TextUtils.equals(t.getText(),s))t.setText(s);}
    void title(String s,String desc){
        ImageView icon=new ImageView(this);icon.setImageResource(getApplicationInfo().icon);place(icon,46,23,74,74);
        label(134,13,457,53,s,38,WHITE,true);label(136,65,479,35,desc,22,MUTED,false);
    }
    void watermark(int y){
        TextView w=label(1306,y,280,58,"制作者：@姚菊长",22,0x99acbdd2,false);
        w.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
    }
    SeekBar slider(int x,int y,int w,int h,String what,int max,int value,java.util.function.IntConsumer change){
        SeekBar b=new SeekBar(this);b.setContentDescription(what);b.setMax(max);b.setProgress(value);
        b.setSplitTrack(false);b.setPadding(px(19),0,px(19),0);
        b.setProgressTintList(ColorStateList.valueOf(HOT));b.setThumbTintList(ColorStateList.valueOf(HOT));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){if(user)change.accept(progress);}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });place(b,x,y,w,h);return b;
    }
}
