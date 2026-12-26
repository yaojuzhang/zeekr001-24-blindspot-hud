package com.zeekrview.parked;
import java.util.Arrays;
import java.util.Random;
import static com.zeekrview.parked.Policy.*;

public final class Tests {
    public static void main(String[] a){
        int checks=0;
        for(int target=-1;target<=3;target++)for(int display=-1;display<5;display++)
          for(int op=-1;op<=4;op++)for(int bits=0;bits<16;bits++){
            boolean system=(bits&1)!=0,match=(bits&2)!=0,auto=(bits&4)!=0,real=(bits&8)!=0;
            boolean ok=allowed(op,system)||manualCheck(op,auto,real);
            int result=external(target,ok,display,match);
            assert result==-1||result==target;
            if(target==FLOAT){
                assert result==((display==0&&ok)?FLOAT:-1);
                if(op==1||op==2||op==4)assert result==-1;
                if(auto||real)assert !manualCheck(op,auto,real);
            }else if(target==DASH)assert result==(display>0&&match?DASH:-1);
            else assert result==-1;
            checks++;
        }
        assert isDash(1,true,2560,536,0,0);
        assert !isDash(0,true,2560,536,2560,536);
        assert !isDash(1,false,2560,536,2560,536);
        assert !isDash(3,true,1920,1080,2560,1440);
        assert isDash(2,true,1280,268,2560,536);
        System.out.println("PASS  "+checks+" route / display / grant combinations. No cross-display retry.");
        TurnLogic t=new TurnLogic();
        t.sample(1,0,0,"");t.sample(1,0,80,"");assert t.decision(80)==0;
        t.sample(0,0,160,"");int now=240;
        for(int dir:new int[]{1,2}){
            int starts=0,last=0;
            for(int i=0;i<50;i++,now+=80){
                int v=i%10<4?dir:0;
                t.sample(v&1,v>>1,now,"");
                int next=t.decision(now);
                assert next==(i==0?0:dir);
                if(last!=next)starts++;last=next;
            }
            assert starts==1;
            for(int i=0;i<15;i++,now+=80){
                t.sample(0,0,now,"");
                assert t.decision(now)==(i<3?dir:0);
            }
        }
        t.sample(1,0,now,"");t.sample(1,0,now+=80,"");assert t.decision(now)==1;
        t.sample(0,1,now+=80,"");assert t.decision(now)==0;
        t.sample(0,1,now+=80,"");assert t.decision(now)==2;
        t.sample(1,1,now+=80,"");assert t.decision(now)==0;
        for(int i=0;i<8;i++){t.sample(i%2,0,now+=80,"");assert t.decision(now)==0;}
        t.sample(0,0,now+=480,"");t.sample(1,0,now+=80,"");t.sample(1,0,now+=80,"");
        assert t.decision(now)==1;assert t.decision(now+501)==-1;
        t.sample(1,0,now+=600,"");assert t.decision(now)==0;
        t.sample(0,0,now+=80,"");t.sample(0,1,now+=80,"");t.sample(0,1,now+=80,"");assert t.decision(now)==2;
        t.sample(0,1,now+=80,"interrupted");assert t.decision(now)==-1;
        t.sample(88,1,now+=80,"");assert t.decision(now)==-1;
        System.out.println("PASS  left, right, double, blink gaps, idle, dropout, unknown states, anti-replay.");
        assert Arrays.equals(DEFAULT,new int[]{952,536,0,0,170,-25,-20,20,-20});
        Random r=new Random(2024);
        for(int j=0;j<10000;j++){
            int[] d=DEFAULT.clone();
            for(int k=0;k<7;k++)set(d,r.nextInt(9),r.nextInt(2300)-460);
            int x=(2560-d[0])/2+d[3];
            assert x>=776&&x+d[0]<=1784&&d[1]+d[2]<=536;
            int[] restored=DEFAULT.clone();for(int i=0;i<9;i++)set(restored,i,d[i]);
            assert Arrays.equals(restored,d);
            int w=r.nextInt(3400)+640,h=r.nextInt(1000)+400;
            Box box=new Box(w,h);box.place(r.nextInt(w),r.nextInt(h));
            if(j%2==0)box.size(r.nextInt(w));else box.corner(r.nextInt(w));
            assert box.x>=box.margin&&box.x+box.width<=w-box.margin;
            assert box.y>=box.top&&box.y+box.height<=box.limit;
            Box copy=new Box(w,h);copy.restore(box.fraction(),box.left(),box.up(),true);
            copy.place(10,10);copy.corner(30);copy.size(450);assert copy.width==box.width&&copy.x==box.x&&copy.y==box.y;
        }
        Box b=new Box(2560,1440);
        assert b.width==681&&b.height==619&&b.x==152&&b.y==340;
        assert b.adaptive&&b.cropL==0f&&b.cropR==1f&&b.cropT==0f&&b.cropB==1f;
        assert cornerRadius(b.width,b.height)>=18&&cornerRadius(b.width,b.height)<=40;
        assert tagUnit(1024,544,2560)==90&&tagUnit(282,544,2560)==42&&tagUnit(1024,158,2560)==33;
        assert Math.round(tagUnit(282,544,2560)*2.85f)<282/2;
        assert hitZone(10,10,b.width,b.height)==CORNER_TL&&hitZone(b.width-10,b.height-10,b.width,b.height)==CORNER_BR;
        assert hitZone(10,b.height/2f,b.width,b.height)==EDGE_L&&hitZone(b.width-10,b.height/2f,b.width,b.height)==EDGE_R;
        assert hitZone(b.width/2f,10,b.width,b.height)==EDGE_T&&hitZone(b.width/2f,b.height-10,b.width,b.height)==EDGE_B;
        assert hitZone(b.width/2f,b.height/2f,b.width,b.height)==MOVE;
        b.updateSource(16f/9f,1);
        assert Math.abs(b.width/(float)b.height-16f/9f)<.02f;
        int rightBefore=b.x+b.width,hBefore=b.height;
        b.dragLeft(b.snap(),240);
        assert !b.adaptive&&b.x+b.width==rightBefore&&b.height==hBefore&&b.cropL>.2f&&b.cropR==1f&&b.cropT==0f&&b.cropB==1f;
        int leftBefore=b.x;
        b.dragRight(b.snap(),-180);
        assert b.x==leftBefore&&b.cropR<.85f&&b.cropL>.2f;
        int bottomBefore=b.y+b.height;
        b.dragTop(b.snap(),90);
        assert b.y+b.height==bottomBefore&&b.cropT>.1f&&b.cropB==1f;
        int topBefore=b.y;
        b.dragBottom(b.snap(),-70);
        assert b.y==topBefore&&b.cropB<.9f;
        float croppedAspect=b.width/(float)b.height,cL=b.cropL,cR=b.cropR,cT=b.cropT,cB=b.cropB;
        b.dragCorner(b.snap(),CORNER_TL,-120,-60);
        assert Math.abs(b.width/(float)b.height-croppedAspect)<.02f&&b.cropL==cL&&b.cropR==cR&&b.cropT==cT&&b.cropB==cB;
        int t0=b.cycleTier(),w0=b.width,t1=b.cycleTier(),w1=b.width,t2=b.cycleTier(),w2=b.width;
        assert t0!=t1&&t1!=t2&&t0!=t2&&w0!=w1&&w1!=w2&&b.cropL==cL&&b.cropR==cR;
        Box saved=new Box(2560,1440);
        saved.restoreState(b.fraction(),b.heightFraction(),b.left(),b.up(),false,b.adaptive,b.tileAspect,b.tier,b.cropL,b.cropT,b.cropR,b.cropB);
        assert !saved.adaptive&&saved.width==b.width&&saved.height==b.height&&Math.abs(saved.cropL-b.cropL)<1e-4f;
        b.restoreAdaptive();
        assert b.adaptive&&b.cropL==0f&&b.cropT==0f&&b.cropR==1f&&b.cropB==1f&&Math.abs(b.width/(float)b.height-16f/9f)<.02f;
        // V6/V7 real-car calibrated defaults: HUD #2 1024x576 -> 249x197 @ (643, 182), unified initial view baseline
        int[] hrReal=hudRect(1024,576,HUD_DEFAULT);
        assert Arrays.equals(hrReal,new int[]{643,182,249,197}):Arrays.toString(hrReal);
        assert Arrays.equals(BASE_VIEW_DEFAULT,new int[]{35,-10,140,25,30,-25,100,100,100,50,50});
        assert Arrays.equals(CENTER_VIEW_DEFAULT,BASE_VIEW_DEFAULT)&&Arrays.equals(HUD_VIEW_DEFAULT,BASE_VIEW_DEFAULT);
        // V7 relative-offset baseline math: split calibration, commit paired baseline, sync-lock boundary invariant, restore baseline
        int[] bL=BASE_VIEW_DEFAULT.clone(),bR=BASE_VIEW_DEFAULT.clone();
        int[] oL=new int[VIEW_DEFAULT.length],oR=new int[VIEW_DEFAULT.length];
        applySplitOffset(bR,oR,0,1);
        assert effective(bL,oL,0)==35&&effective(bR,oR,0)==36&&offsetReadout(bL,oL,bR,oR,0,true,2).equals("右+1% (36)");
        commitBaseline(bL,oL,bR,oR);
        assert bL[0]==35&&bR[0]==36&&!hasOffset(oL,oR)&&offsetReadout(bL,oL,bR,oR,0,false,1).equals("0% (35/36)");
        applySyncDelta(bL,oL,bR,oR,0,5);
        assert effective(bL,oL,0)==40&&effective(bR,oR,0)==41&&offsetReadout(bL,oL,bR,oR,0,false,1).equals("+5% (40/41)");
        // Boundary clamping in sync-lock MUST preserve the calibrated L/R relative difference (35 vs 36 -> 59 vs 60, never 60 vs 60)
        applySyncDelta(bL,oL,bR,oR,0,999);
        assert effective(bL,oL,0)==59&&effective(bR,oR,0)==60&&(effective(bR,oR,0)-effective(bL,oL,0))==1;
        applySyncDelta(bL,oL,bR,oR,0,-10);
        assert effective(bL,oL,0)==49&&effective(bR,oR,0)==50;
        clearOffsets(oL,oR);
        assert !hasOffset(oL,oR)&&effective(bL,oL,0)==35&&effective(bR,oR,0)==36;
        int[] legacyHud={32,49,89,21,60,0,100};
        int[] hr=hudRect(1440,480,legacyHud);
        assert Arrays.equals(hr,new int[]{871,51,461,235}):Arrays.toString(hr);
        assert 1440-(hr[0]+hr[2])==108&&480-(hr[1]+hr[3])==194;
        // F3: Non-proportional height increase changes ONLY height, never width
        int[] tall=hudRect(1440,480,new int[]{32,80,89,21,60,0,100});
        assert tall[2]==hr[2]&&tall[3]==384&&tall[3]>hr[3]:Arrays.toString(tall);
        // V4: HUD overall proportional scale shrinks down to 80% / 60% / 40% preserving W:H ratio
        int[] s80=hudRect(1440,480,new int[]{32,49,89,21,60,0,80});
        int[] s60=hudRect(1440,480,new int[]{32,49,89,21,60,0,60});
        assert s80[2]==369&&s80[3]==188&&s60[2]==276&&s60[3]==141:Arrays.toString(s80)+" "+Arrays.toString(s60);
        // V4: Zoom below 100% down to 40%
        // V5: 1% scaling step granularity & symmetric left/right edge-crop mirroring
        assert HUD_STEP[6]==1&&VIEW_STEP[2]==1&&VIEW_STEP[7]==1&&VIEW_STEP[8]==1;
        Box bm=new Box(2560,1440);bm.updateSource(16f/9f,2);
        bm.dragLeft(bm.snap(),240,true);
        float[] rightView=bm.cropFor(2),leftMirror=bm.cropFor(1);
        assert rightView[0]>.2f&&rightView[2]==1f&&leftMirror[0]==0f&&leftMirror[2]<.8f;
        assert Math.abs((rightView[0]+leftMirror[2])-1f)<1e-4f;
        int[] zv=VIEW_DEFAULT.clone();setView(zv,2,60);assert zv[2]==60;
        setView(zv,2,40);assert zv[2]==40;setView(zv,2,10);assert zv[2]==40;
        // F1: Compact HUD tag height independent of box height
        assert hudTagHeight(60)==24&&hudTagHeight(30)==14&&hudTagHeight(100)==40;
        // Left/right (0..100) and top/bottom (0..100) travel bounds
        int[] tl=hudRect(1440,480,new int[]{32,49,0,0,60,0,100}),br=hudRect(1440,480,new int[]{32,49,100,100,60,0,100});
        assert tl[0]==0&&tl[1]==0&&br[0]+br[2]==1440&&br[1]+br[3]==480&&tl[2]==br[2]&&tl[3]==br[3];
        // F4 & V4: Strip crop (vertical band + opposite left/right horizontal symmetry)
        float[] full=stripCrop(VIEW_DEFAULT,false);
        assert full[0]==0f&&full[1]==0f&&full[2]==1f&&full[3]==1f;
        int[] mid=VIEW_DEFAULT.clone();mid[8]=40;mid[10]=50;
        float[] mc=stripCrop(mid,false);
        assert Math.abs(mc[1]-.30f)<1e-4f&&Math.abs(mc[3]-.70f)<1e-4f&&mc[0]==0f&&mc[2]==1f;
        mid[10]=0;float[] tc=stripCrop(mid,false);assert tc[1]==0f&&Math.abs(tc[3]-.40f)<1e-4f;
        mid[10]=100;float[] bc=stripCrop(mid,false);assert Math.abs(bc[1]-.60f)<1e-4f&&bc[3]==1f;
        int[] hx=VIEW_DEFAULT.clone();hx[7]=60;hx[9]=80;
        float[] leftStrip=stripCrop(hx,false),rightStrip=stripCrop(hx,true);
        assert Math.abs(leftStrip[0]-.32f)<1e-4f&&Math.abs(rightStrip[0]-.08f)<1e-4f;
        assert Math.abs((leftStrip[0]+rightStrip[2])-1f)<1e-4f;
        for(int[] dim:new int[][]{{1920,720},{1280,720},{800,480},{300,400},{30,20}}){
            int[] q=hudRect(dim[0],dim[1],HUD_DEFAULT);
            assert q[0]>=0&&q[1]>=0&&q[2]>=Math.min(dim[0],48)&&q[3]>=Math.min(dim[1],48);
            assert q[0]+q[2]<=dim[0]&&q[1]+q[3]<=dim[1];
            int[] ql=hudRect(dim[0],dim[1],HUD_DEFAULT,true);
            assert ql[0]+q[0]+q[2]==dim[0]&&ql[1]==q[1]&&ql[2]==q[2]&&ql[3]==q[3];
        }
        // V10: HUD left-turn centerline symmetry (1024x576: right x=643 w=249 -> left x=132 w=249)
        int[] hrR=hudRect(1024,576,HUD_DEFAULT,false),hrL=hudRect(1024,576,HUD_DEFAULT,true);
        assert hrR[0]==643&&hrL[0]==132&&hrL[1]==hrR[1]&&hrL[2]==hrR[2]&&hrL[3]==hrR[3];
        assert (hrL[0]+hrL[2]/2f)+(hrR[0]+hrR[2]/2f)==1024f;
        // V10 / v3.10.9: In-app RearActivity fills full horizontal width (0 left/right insets) with thin vertical seams
        int[] ri1600=rearStageInsets(2560,1264);
        assert ri1600[0]==0&&ri1600[2]==0&&ri1600[1]>=8&&ri1600[3]==ri1600[1];
        int[] ri1440=rearStageInsets(2560,1130);
        assert ri1440[0]==0&&ri1440[2]==0&&ri1440[1]>=8&&ri1440[3]==ri1440[1];
        // V10: Policy.Fab circular button proportional resize, move & lock invariants
        Fab fab=new Fab(2560,1440);
        assert fab.locked&&fab.size>=fab.minD&&fab.size<=fab.maxD&&fab.left>=240&&fab.top>=120&&fab.limit<=1440-160;
        int fx0=fab.x,fy0=fab.y,fd0=fab.size;
        fab.place(100,100);fab.resize(180,200,200);
        assert fab.x==fx0&&fab.y==fy0&&fab.size==fd0; // locked ignores move/resize
        fab.locked=false;
        fab.place(300,300);assert fab.x==300&&fab.y==300;
        fab.place(0,300);assert fab.x==fab.left; // cannot drag into left safe zone
        fab.place(300,0);assert fab.y==fab.top; // cannot drag under OEM top bar
        fab.place(300,1440);assert fab.y+fab.size==fab.limit; // cannot drag under OEM bottom dock
        fab.resize(160,360,380);assert fab.size==160&&fab.x>=fab.left&&fab.x+fab.size<=2560-fab.margin;
        Fab fab2=new Fab(2560,1440);fab2.restore(fab.size,fab.left(),fab.up(),true);
        assert fab2.size==fab.size&&Math.abs(fab2.x-fab.x)<=1&&Math.abs(fab2.y-fab.y)<=1&&fab2.locked;
        System.out.println("PASS  10,000 dashboard, 10,000 floating window, HUD centerline symmetry, Fab, and independent view cases.");
    }
}
