package com.zeekrview.parked;

/** A launch has exactly one immutable destination. Permission errors never select another. */
final class Policy {
    static final int FLOAT=0, DASH=1, PREVIEW=2;
    static final String[] NAME={"中控悬浮","仪表显示","中控预览"};
    static final String[] SHORT={"悬浮","仪表","预览"};
    static final String[] SIDE={"双侧并排","左后","右后","双闪"};
    static final String[] CODE={"F","D","P"};
    static boolean valid(int id){return id>=0 && id<=2;}
    static boolean allowed(int op,boolean system){
        return op==0||((op==3||op==-1)&&system);
    }
    static boolean manualCheck(int op,boolean automatic,boolean real){
        // Only an explicit test pattern can ask the public window manager to
        // resolve an indeterminate precheck. Never retry an explicit denial.
        return !automatic&&!real&&(op==3||op==-1);
    }
    static int external(int requested,boolean allowed,int displayId,boolean matches){
        if(requested==FLOAT && allowed && displayId==0)return FLOAT;
        if(requested==DASH && displayId>0 && matches)return DASH;
        return -1;
    }
    static boolean isDash(int id,boolean valid,int w,int h,int physicalW,int physicalH){
        return id>0 && valid && ((w==2560&&h==536)||(physicalW==2560&&physicalH==536));
    }
    static final int[] DEFAULT={952,536,0,0,170,-25,-20,20,-20};
    static final String[] PARAM={"画面总宽","画面总高","距底部","水平移动","双侧放大","左图左右","左图上下","右图左右","右图上下"};
    static final int[] MIN={480,220,0,-264,100,-60,-60,-60,-60};
    static final int[] MAX={1008,536,316,264,220,60,60,60,60};
    static final int[] STEP={8,4,4,4,5,1,1,1,1};
    static int clamp(int x,int a,int b){return Math.min(Math.max(x,a),Math.max(a,b));}
    static float clampF(float x,float a,float b){return Math.min(Math.max(x,a),Math.max(a,b));}
    static int cornerRadius(int w,int h){return clamp(Math.round(Math.min(w,h)*.08f),18,40);}
    static int tagUnit(int w,int h,int sw){return Math.max(24,Math.round(Math.min(Math.min(h*.21f,w*.15f),Math.max(38,sw*.035f))));}
    // Real-car calibrated defaults (2024 Zeekr 001 / 8295 / OS 7.2.5): HUD #2 1024x576 -> 249x197 @ X83% Y48%, tag 60%, natural crop.
    static final int[] HUD_DEFAULT={32,45,83,48,60,0,76},HUD_MIN={10,10,0,0,30,0,40},HUD_MAX={95,95,100,100,100,1,150},HUD_STEP={1,1,1,1,5,1,1};
    static final String[] HUD_PARAM={"HUD 宽度","HUD 高度","HUD 左右","HUD 上下","HUD 标签","高度适配","整体缩放"};
    static final String[] HUD_FIT_NAME={"自然裁切","拉伸填满"};
    static final int HUD_MIN_SIDE=48;
    static void setHud(int[] a,int i,int n){
        if(i>=0&&i<HUD_DEFAULT.length)a[i]=clamp(n,HUD_MIN[i],HUD_MAX[i]);
    }
    static int[] hudRect(int canvasW,int canvasH,int[] cfg){return hudRect(canvasW,canvasH,cfg,false);}
    // Mirror horizontally across the HUD vertical centerline (W/2) when left-turn left-side mode is enabled.
    static int[] hudRect(int canvasW,int canvasH,int[] cfg,boolean mirrorLeft){
        int W=Math.max(1,canvasW),H=Math.max(1,canvasH);
        int wPct=cfg!=null&&cfg.length>=1?clamp(cfg[0],HUD_MIN[0],HUD_MAX[0]):HUD_DEFAULT[0];
        int hPct=cfg!=null&&cfg.length>=2?clamp(cfg[1],HUD_MIN[1],HUD_MAX[1]):HUD_DEFAULT[1];
        int xPct=cfg!=null&&cfg.length>=3?clamp(cfg[2],HUD_MIN[2],HUD_MAX[2]):HUD_DEFAULT[2];
        int yPct=cfg!=null&&cfg.length>=4?clamp(cfg[3],HUD_MIN[3],HUD_MAX[3]):HUD_DEFAULT[3];
        float scale=(cfg!=null&&cfg.length>=7?clamp(cfg[6],HUD_MIN[6],HUD_MAX[6]):HUD_DEFAULT[6])*.01f;
        int minW=Math.min(W,HUD_MIN_SIDE),minH=Math.min(H,HUD_MIN_SIDE);
        float rawW=W*(wPct/100f),rawH=H*(hPct/100f);
        float effScale=Math.min(scale,Math.min(W/Math.max(1f,rawW),H/Math.max(1f,rawH)));
        int w=clamp(Math.round(rawW*effScale),minW,W);
        int h=clamp(Math.round(rawH*effScale),minH,H);
        int rx=Math.max(0,W-w),ry=Math.max(0,H-h);
        int x=clamp(Math.round(rx*(xPct/100f)),0,rx);
        if(mirrorLeft)x=clamp(W-w-x,0,rx);
        int y=clamp(Math.round(ry*(yPct/100f)),0,ry);
        return new int[]{x,y,w,h};
    }
    // HUD tag height depends only on user's tagScale% (never grows when HUD box height increases).
    static int hudTagHeight(int scalePct){
        return Math.max(14,Math.round(40*(clamp(scalePct,HUD_MIN[4],HUD_MAX[4])/100f)));
    }
    // Unified initial baseline (2024 Zeekr 001): Center and HUD start aligned before user commits calibrated camera baseline.
    // [0]=posX%, [1]=posY%, [2]=zoom% (40..220), [3]=roll°, [4]=yaw°, [5]=pitch°, [6]=fov°, [7]=cropW%, [8]=cropH%, [9]=cropX%, [10]=cropY%.
    static final int[] BASE_VIEW_DEFAULT={35,-10,140,25,30,-25,100,100,100,50,50};
    static final int[] CENTER_VIEW_DEFAULT=BASE_VIEW_DEFAULT;
    static final int[] HUD_VIEW_DEFAULT=BASE_VIEW_DEFAULT;
    static final int[] VIEW_DEFAULT=BASE_VIEW_DEFAULT;
    static final int[] VIEW_MIN={-60,-60,40,-90,-75,-55,45,20,20,0,0};
    static final int[] VIEW_MAX={60,60,220,90,75,55,135,100,100,100,100};
    static final int[] VIEW_OFF_MAX={60,60,100,90,75,55,60,80,80,100,100};
    static final int[] VIEW_STEP={1,1,1,1,1,1,1,1,1,1,1};
    static final String[] VIEW_PARAM={"画面左右","画面上下","画面缩放","画面旋转","水平转向","俯仰角度","鱼眼视野","裁切宽度","裁切高度","裁切左右","裁切上下"};
    static void setView(int[] a,int i,int n){
        if(i>=0&&i<VIEW_DEFAULT.length)a[i]=clamp(n,VIEW_MIN[i],VIEW_MAX[i]);
    }
    static String viewValue(int[] a,int i){
        String unit=(i>=3&&i<=6)?"°":"%";
        return (VIEW_MIN[i]<0&&a[i]>0?"+":"")+a[i]+unit;
    }
    static int effective(int[] base,int[] off,int k){
        return clamp(base[k]+off[k],VIEW_MIN[k],VIEW_MAX[k]);
    }
    static int[] effectiveAll(int[] base,int[] off){
        int[] out=new int[VIEW_DEFAULT.length];
        for(int i=0;i<out.length;i++)out[i]=effective(base,off,i);
        return out;
    }
    static int[] splitOffsetBounds(int[] base,int k){
        int lo=Math.max(-VIEW_OFF_MAX[k],VIEW_MIN[k]-base[k]);
        int hi=Math.min(VIEW_OFF_MAX[k],VIEW_MAX[k]-base[k]);
        return new int[]{lo,hi};
    }
    static int applySplitOffset(int[] base,int[] off,int k,int targetOff){
        int[] b=splitOffsetBounds(base,k);
        off[k]=clamp(targetOff,b[0],b[1]);
        return off[k];
    }
    static int[] syncDeltaBounds(int[] baseL,int[] offL,int[] baseR,int[] offR,int k){
        int eL=effective(baseL,offL,k),eR=effective(baseR,offR,k);
        int lo=Math.max(Math.max(VIEW_MIN[k]-eL,VIEW_MIN[k]-eR),Math.max(-VIEW_OFF_MAX[k]-offL[k],-VIEW_OFF_MAX[k]-offR[k]));
        int hi=Math.min(Math.min(VIEW_MAX[k]-eL,VIEW_MAX[k]-eR),Math.min(VIEW_OFF_MAX[k]-offL[k],VIEW_OFF_MAX[k]-offR[k]));
        return new int[]{Math.min(0,lo),Math.max(0,hi)};
    }
    static int applySyncDelta(int[] baseL,int[] offL,int[] baseR,int[] offR,int k,int delta){
        int[] b=syncDeltaBounds(baseL,offL,baseR,offR,k);
        int d=clamp(delta,b[0],b[1]);
        offL[k]+=d;offR[k]+=d;
        return d;
    }
    static void commitBaseline(int[] baseL,int[] offL,int[] baseR,int[] offR){
        for(int i=0;i<VIEW_DEFAULT.length;i++){
            baseL[i]=effective(baseL,offL,i);
            baseR[i]=effective(baseR,offR,i);
            offL[i]=0;offR[i]=0;
        }
    }
    static void clearOffsets(int[] offL,int[] offR){
        for(int i=0;i<VIEW_DEFAULT.length;i++){offL[i]=0;offR[i]=0;}
    }
    static boolean hasOffset(int[] offL,int[] offR){
        for(int i=0;i<VIEW_DEFAULT.length;i++)if(offL[i]!=0||offR[i]!=0)return true;
        return false;
    }
    static String offsetReadout(int[] baseL,int[] offL,int[] baseR,int[] offR,int k,boolean split,int activeSide){
        String unit=(k>=3&&k<=6)?"°":"%";
        int eL=effective(baseL,offL,k),eR=effective(baseR,offR,k);
        if(split){
            boolean r=activeSide==2;
            int o=r?offR[k]:offL[k],e=r?eR:eL;
            return (r?"右":"左")+(o>0?"+":"")+o+unit+" ("+e+")";
        }
        int o=activeSide==2?offR[k]:offL[k];
        String eff=eL==eR?String.valueOf(eL):(eL+"/"+eR);
        return (o>0?"+":"")+o+unit+" ("+eff+")";
    }
    static float[] stripCrop(int[] v){return stripCrop(v,false);}
    static float[] stripCrop(int[] v,boolean mirrorX){
        float w=(v!=null&&v.length>7?clamp(v[7],VIEW_MIN[7],VIEW_MAX[7]):100)*.01f;
        float h=(v!=null&&v.length>8?clamp(v[8],VIEW_MIN[8],VIEW_MAX[8]):100)*.01f;
        int rawX=v!=null&&v.length>9?clamp(v[9],VIEW_MIN[9],VIEW_MAX[9]):50;
        float x=(mirrorX?100-rawX:rawX)*.01f;
        float y=(v!=null&&v.length>10?clamp(v[10],VIEW_MIN[10],VIEW_MAX[10]):50)*.01f;
        float cL=(1f-w)*x,cT=(1f-h)*y;
        return new float[]{cL,cT,cL+w,cT+h};
    }
    static final int MOVE=0,EDGE_L=1,EDGE_R=2,EDGE_T=3,EDGE_B=4,CORNER_TL=5,CORNER_TR=6,CORNER_BL=7,CORNER_BR=8;
    static final float[] TIER={.26f,.40f,.56f};
    static final String[] TIER_NAME={"小","中","大"};
    static int hitZone(float lx,float ly,int w,int h){
        int m=Math.min(w,h),c=clamp(m/4,34,82),e=clamp(m/6,24,54);
        boolean cl=lx<=c,cr=lx>=w-c,ct=ly<=c,cb=ly>=h-c;
        if(cl&&ct)return CORNER_TL;
        if(cr&&ct)return CORNER_TR;
        if(cl&&cb)return CORNER_BL;
        if(cr&&cb)return CORNER_BR;
        if(lx<=e)return EDGE_L;
        if(lx>=w-e)return EDGE_R;
        if(ly<=e)return EDGE_T;
        if(ly>=h-e)return EDGE_B;
        return MOVE;
    }
    static void set(int[] a,int i,int n){
        n=clamp(n,MIN[i],MAX[i]);
        if(i==0)n=n/2*2;
        if(i==2)a[1]=Math.min(a[1],536-n);
        if(i==3)a[0]=Math.min(a[0],1008-2*Math.abs(n));
        a[i]=n;
        int room=(1008-a[0])/2;
        a[3]=clamp(a[3],-room,room);
        a[2]=clamp(a[2],0,536-a[1]);
    }
    static String value(int[] a,int i){
        return (MIN[i]<0&&a[i]>0?"+":"")+a[i]+(i<4?" px":"%");
    }
    static final class Box {
        static final class Snap {
            final int x,y,w,h;
            final float cL,cT,cR,cB,fullW,fullH,aspect;
            Snap(Box b){
                x=b.x;y=b.y;w=b.width;h=b.height;
                cL=b.cropL;cT=b.cropT;cR=b.cropR;cB=b.cropB;
                aspect=b.compositedAspect();
                fullW=w/Math.max(.05f,cR-cL);
                fullH=h/Math.max(.05f,cB-cT);
            }
        }
        final int sw,sh,margin,top,limit,availW,availH,minW,minH,maxW,maxH,low,high;
        int x,y,width,height,tier=1,sideMode=1;
        float tileAspect=1.1f,cropL=0f,cropT=0f,cropR=1f,cropB=1f;
        boolean locked,adaptive=true;
        Box(int w,int h){
            sw=Math.max(1,w);sh=Math.max(1,h);
            margin=Math.round(sw*.012f);top=Math.round(sh*.045f);limit=sh-Math.round(sh*.114f);
            availW=Math.max(1,sw-margin*2);availH=Math.max(1,limit-top);
            minW=Math.min(availW,Math.max(160,Math.round(sw*.11f)));
            minH=Math.min(availH,Math.max(110,Math.round(sh*.11f)));
            maxW=Math.max(minW,Math.min(availW,Math.round(sw*.78f)));
            maxH=Math.max(minH,availH);
            low=minW;high=maxW;
            reset();
        }
        Snap snap(){return new Snap(this);}
        float compositedAspect(){return clampF(sideMode==0?tileAspect*2f:tileAspect,.8f,3.6f);}
        float curAspect(){
            if(adaptive)return compositedAspect();
            float sx=Math.max(.05f,cropR-cropL),sy=Math.max(.05f,cropB-cropT);
            return clampF(compositedAspect()*sx/sy,.35f,6f);
        }
        int propLow(){float a=curAspect();return clamp(Math.max(minW,Math.round(minH*a)),minW,maxW);}
        int propHigh(){float a=curAspect();int lo=propLow();return Math.max(lo,Math.min(maxW,Math.round(maxH*a)));}
        void reset(){
            adaptive=true;tier=1;tileAspect=1.1f;cropL=0f;cropT=0f;cropR=1f;cropB=1f;
            locked=false;dimensions(681);place(152,340);
        }
        void restore(float widthF,float leftF,float upF,boolean lock){
            locked=false;dimensions(Math.round(sw*widthF));
            place(margin+Math.round(leftF*(sw-width-margin*2)),top+Math.round(upF*(limit-top-height)));locked=lock;
        }
        void restoreState(float wF,float hF,float xF,float yF,boolean lock,boolean adapt,float tAspect,int t,float cL,float cT,float cR,float cB){
            locked=false;tileAspect=clampF(tAspect,1.1f,2.4f);tier=clamp(t,0,2);adaptive=adapt;
            if(adapt||cR-cL<.05f||cB-cT<.05f){
                adaptive=true;cropL=0f;cropT=0f;cropR=1f;cropB=1f;
                dimensions(Math.round(sw*wF));
            }else{
                cropL=clampF(cL,0f,.95f);cropR=clampF(cR,cropL+.05f,1f);
                cropT=clampF(cT,0f,.95f);cropB=clampF(cB,cropT+.05f,1f);
                width=clamp(Math.round(sw*wF),minW,maxW);
                height=hF>0f?clamp(Math.round(sh*hF),minH,maxH):clamp(Math.round(width/curAspect()),minH,maxH);
            }
            place(margin+Math.round(xF*(sw-width-margin*2)),top+Math.round(yF*(limit-top-height)));
            locked=lock;
        }
        private void dimensions(int w){
            float a=curAspect();
            width=clamp(w,propLow(),propHigh());
            height=clamp(Math.round(width/a),minH,maxH);
        }
        void place(int left,int up){
            if(locked)return;
            x=clamp(left,margin,sw-width-margin);y=clamp(up,top,limit-height);
        }
        void size(int w){scale(w,x+width/2f,y+height/2f);}
        void scale(int w,float cx,float cy){
            if(locked)return;
            dimensions(w);place(Math.round(cx-width/2f),Math.round(cy-height/2f));
        }
        void corner(int w){
            if(!locked){dimensions(w);place(x,y);}
        }
        void dragCorner(Snap s,int zone,float dx,float dy){
            if(locked)return;
            cropL=s.cL;cropT=s.cT;cropR=s.cR;cropB=s.cB;
            float ca=s.w/(float)Math.max(1,s.h);
            boolean leftSide=zone==CORNER_TL||zone==CORNER_BL,topSide=zone==CORNER_TL||zone==CORNER_TR;
            float dwX=leftSide?-dx:dx,dwY=(topSide?-dy:dy)*ca;
            dimensions(s.w+Math.round(Math.abs(dwX)>=Math.abs(dwY)?dwX:dwY));
            place(leftSide?s.x+s.w-width:s.x,topSide?s.y+s.h-height:s.y);
        }
        void dragLeft(Snap s,int dx){dragLeft(s,dx,false);}
        void dragLeft(Snap s,int dx,boolean mirrorX){
            if(locked)return;
            adaptive=false;
            int right=s.x+s.w,loX=Math.max(margin,right-maxW),hiX=Math.max(loX,right-minW);
            x=clamp(s.x+dx,loX,hiX);width=right-x;y=s.y;height=s.h;
            float sR=mirrorX?1f-s.cL:s.cR,nL,nR;
            if(width<=s.fullW*sR){
                nR=sR;nL=clampF(sR-width/Math.max(1f,s.fullW),0f,sR-.05f);
                cropT=s.cT;cropB=s.cB;
            }else{
                nL=0f;nR=sR;
                float spanY=clampF(height/Math.max(1f,(width/Math.max(.05f,nR))/s.aspect),.05f,1f);
                float midY=(s.cT+s.cB)*.5f;
                cropT=clampF(midY-spanY*.5f,0f,1f-spanY);cropB=cropT+spanY;
            }
            if(mirrorX){cropL=1f-nR;cropR=1f-nL;}else{cropL=nL;cropR=nR;}
        }
        void dragRight(Snap s,int dx){dragRight(s,dx,false);}
        void dragRight(Snap s,int dx,boolean mirrorX){
            if(locked)return;
            adaptive=false;
            x=s.x;y=s.y;height=s.h;
            width=clamp(s.w+dx,minW,Math.max(minW,Math.min(maxW,sw-margin-s.x)));
            float sL=mirrorX?1f-s.cR:s.cL,nL,nR;
            if(width<=s.fullW*(1f-sL)){
                nL=sL;nR=clampF(sL+width/Math.max(1f,s.fullW),sL+.05f,1f);
                cropT=s.cT;cropB=s.cB;
            }else{
                nL=sL;nR=1f;
                float spanY=clampF(height/Math.max(1f,(width/Math.max(.05f,1f-nL))/s.aspect),.05f,1f);
                float midY=(s.cT+s.cB)*.5f;
                cropT=clampF(midY-spanY*.5f,0f,1f-spanY);cropB=cropT+spanY;
            }
            if(mirrorX){cropL=1f-nR;cropR=1f-nL;}else{cropL=nL;cropR=nR;}
        }
        void dragTop(Snap s,int dy){
            if(locked)return;
            adaptive=false;
            int bottom=s.y+s.h,loY=Math.max(top,bottom-maxH),hiY=Math.max(loY,bottom-minH);
            y=clamp(s.y+dy,loY,hiY);height=bottom-y;x=s.x;width=s.w;
            if(height<=s.fullH*s.cB){
                cropB=s.cB;cropT=clampF(s.cB-height/Math.max(1f,s.fullH),0f,s.cB-.05f);
                cropL=s.cL;cropR=s.cR;
            }else{
                cropT=0f;cropB=s.cB;
                float spanX=clampF(width/Math.max(1f,(height/Math.max(.05f,cropB))*s.aspect),.05f,1f);
                float midX=(s.cL+s.cR)*.5f;
                cropL=clampF(midX-spanX*.5f,0f,1f-spanX);cropR=cropL+spanX;
            }
        }
        void dragBottom(Snap s,int dy){
            if(locked)return;
            adaptive=false;
            x=s.x;y=s.y;width=s.w;
            height=clamp(s.h+dy,minH,Math.max(minH,Math.min(maxH,limit-s.y)));
            if(height<=s.fullH*(1f-s.cT)){
                cropT=s.cT;cropB=clampF(s.cT+height/Math.max(1f,s.fullH),s.cT+.05f,1f);
                cropL=s.cL;cropR=s.cR;
            }else{
                cropT=s.cT;cropB=1f;
                float spanX=clampF(width/Math.max(1f,(height/Math.max(.05f,1f-cropT))*s.aspect),.05f,1f);
                float midX=(s.cL+s.cR)*.5f;
                cropL=clampF(midX-spanX*.5f,0f,1f-spanX);cropR=cropL+spanX;
            }
        }
        int cycleTier(){
            if(locked)return tier;
            float spanX=Math.max(.05f,cropR-cropL),fullFrac=(width/spanX)/sw;
            int best=0;
            for(int i=1;i<3;i++)if(Math.abs(fullFrac-TIER[i])<Math.abs(fullFrac-TIER[best]))best=i;
            tier=(best+1)%3;
            scale(Math.round(sw*TIER[tier]*spanX),x+width/2f,y+height/2f);
            return tier;
        }
        void restoreAdaptive(){
            if(locked)return;
            float cx=x+width/2f,cy=y+height/2f;
            int fullW=clamp(Math.round(width/Math.max(.1f,cropR-cropL)),minW,maxW);
            cropL=0f;cropT=0f;cropR=1f;cropB=1f;adaptive=true;
            scale(fullW,cx,cy);
        }
        boolean updateSource(float singleAspect,int side){
            boolean changed=false;
            if(singleAspect>.4f&&singleAspect<4f){
                float cl=clampF(singleAspect,1.1f,2.4f);
                if(Math.abs(cl-tileAspect)>.01f){tileAspect=cl;changed=true;}
            }
            int m=side==0?0:1;
            if(m!=sideMode){sideMode=m;changed=true;}
            if(adaptive&&changed){
                boolean was=locked;locked=false;
                float cx=x+width/2f,cy=y+height/2f;
                cropL=0f;cropT=0f;cropR=1f;cropB=1f;
                scale(width,cx,cy);
                locked=was;
            }
            return changed;
        }
        float[] crop(){return new float[]{cropL,cropT,cropR,cropB};}
        // Mirror horizontal crop on the right-rear side so cropping one side mirrors automatically to the opposite side.
        float[] cropFor(int side){return side==2?new float[]{1f-cropR,cropT,1f-cropL,cropB}:crop();}
        float left(){return (x-margin)/(float)Math.max(1,sw-width-margin*2);}
        float up(){return (y-top)/(float)Math.max(1,limit-top-height);}
        float fraction(){return width/(float)sw;}
        float heightFraction(){return height/(float)sh;}
        String measure(){return width+" × "+height+" px";}
        String summary(){return measure()+"    "+(adaptive?"自适应":"已裁剪")+"    X "+x+"    Y "+y+"    "+(locked?"已锁定":"可调整");}
    }
    // In-app RearActivity stage insets [left, top, right, bottom]:
    // Zeekr OS hides the launcher's left sidebar inside an Activity, so fill horizontally edge-to-edge (0 left/right) with a thin top/bottom seam.
    static int[] rearStageInsets(int pageW,int pageH){
        int ph=Math.max(400,pageH);
        int padY=Math.max(8,Math.round(ph*.010f));
        return new int[]{0,padY,0,padY};
    }
    // Floating circular quick-launch button geometry (proportional diameter scaling + top/bottom/left OEM safe-area clamping).
    static final class Fab {
        final int sw,sh,margin,left,top,limit,minD,maxD;
        int x,y,size;
        boolean locked=true;
        Fab(int screenW,int screenH){
            sw=Math.max(640,screenW);sh=Math.max(400,screenH);
            margin=Math.max(16,sw/80);
            left=Math.max(margin,Math.round(sw*.095f));
            top=Math.max(margin,Math.round(sh*.095f));
            limit=sh-Math.max(margin,Math.round(sh*.13f));
            minD=clamp(Math.round(Math.min(sw,sh)*.065f),84,112);
            maxD=clamp(Math.round(Math.min(sw,sh)*.20f),196,288);
            reset();
        }
        void reset(){
            locked=true;
            size=clamp(Math.round(Math.min(sw,sh)*.095f),minD,maxD);
            restore(size,.94f,.72f,true);
        }
        void restore(int d,float fx,float fy,boolean lock){
            size=clamp(d,minD,maxD);
            int spanX=Math.max(0,sw-size-left-margin),spanY=Math.max(0,limit-top-size);
            x=left+Math.round(spanX*clampF(fx,0f,1f));
            y=top+Math.round(spanY*clampF(fy,0f,1f));
            locked=lock;
        }
        void place(int nx,int ny){
            if(locked)return;
            x=clamp(nx,left,Math.max(left,sw-size-margin));
            y=clamp(ny,top,Math.max(top,limit-size));
        }
        void resize(int nd,float cx,float cy){
            if(locked)return;
            size=clamp(nd,minD,maxD);
            place(Math.round(cx-size*.5f),Math.round(cy-size*.5f));
        }
        float left(){return (x-left)/(float)Math.max(1,sw-size-left-margin);}
        float up(){return (y-top)/(float)Math.max(1,limit-top-size);}
    }
}
