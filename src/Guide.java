package com.zeekrview.parked;
import android.graphics.*;
import android.content.Context;
import android.view.View;

final class Guide extends View{
    int side,radius=28,fitMode;
    float[] crop={0f,0f,1f,1f},strip={0f,0f,1f,1f};
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip=new Path();
    Guide(Context c,int side){super(c);this.side=side;setContentDescription("补盲定位测试图");}
    void setView(float[] c,int r){setView(c,r,null,0);}
    void setView(float[] c,int r,float[] st,int fit){
        if(c!=null&&c.length==4)crop=c.clone();
        strip=(st!=null&&st.length==4)?st.clone():new float[]{0f,0f,1f,1f};
        fitMode=fit==1?1:0;radius=r;invalidate();
    }
    protected void onDraw(Canvas canvas){
        int w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        float cr=Math.min(Math.min(w,h)*.5f,Math.max(0f,radius));
        clip.reset();clip.addRoundRect(0,0,w,h,cr,cr,Path.Direction.CW);
        canvas.save();canvas.clipPath(clip);
        canvas.drawColor(0xff0c131c);
        float sL=strip[0],sT=strip[1],sR=strip[2],sB=strip[3];
        float cL=crop[0],cT=crop[1],cR=crop[2],cB=crop[3];
        if(fitMode==1){
            float bx=Math.max(.02f,cR-cL),by=Math.max(.02f,cB-cT);
            cL+=bx*sL;cR=crop[0]+bx*sR;cT+=by*sT;cB=crop[1]+by*sB;
        }else if(sL>0f||sT>0f||sR<1f||sB<1f){
            canvas.clipRect(sL*w,sT*h,sR*w,sB*h);
        }
        int fw=Math.max(2,Math.round(w/Math.max(.02f,cR-cL))),fh=Math.max(2,Math.round(h/Math.max(.02f,cB-cT)));
        canvas.translate(-cL*fw,-cT*fh);
        if(side!=2)tile(canvas,0,side==0?fw/2-1:fw,fh,true);
        if(side!=1)tile(canvas,side==0?fw/2+1:0,fw,fh,false);
        canvas.restore();
    }
    void tile(Canvas c,int x,int end,int h,boolean left){
        int w=end-x,fg=left?0xff66e4cc:0xffffac73;
        float u=Math.min(h,w),cx=w/2f,cy=h*.41f,dir=left?-1:1;
        c.save();c.translate(x,0);c.clipRect(0,0,w,h);
        Paint p=paint;p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,0,w*.5f,h,left?0xff164441:0xff542f20,0xff151e29,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);p.setShader(null);p.setColor(0x20cce6fa);p.setStrokeWidth(1);
        for(int i=0;i<22;i++){float k=i*u/9;c.drawLine(k,0,k,h,p);c.drawLine(0,k,w,k,p);}
        p.setColor(fg);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u*.008f);
        float b=u*.05f;
        for(float a:new float[]{b,w-b})for(float y:new float[]{b,h-b}){
            c.drawLine(a,y,a+(a>cx?-b:b),y,p);c.drawLine(a,y,a,y+(y>h/2f?-b:b),p);
        }
        c.drawCircle(cx,cy,.14f*u,p);p.setStrokeWidth(u*.022f);p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx-.07f*u,cy,cx+.07f*u,cy,p);
        for(int k:new int[]{-1,1})c.drawLine(cx+dir*.07f*u,cy,cx,cy+k*.063f*u,p);
        p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(u*.10f);p.setColor(Color.WHITE);
        c.drawText(left?"左后":"右后",cx,h*.71f,p);
        p.setColor(fg);p.setTextSize(u*.068f);
        c.drawText(left?"测试图  ·  第 3 格":"测试图  ·  第 4 格",cx,h*.85f,p);c.restore();
    }
}
