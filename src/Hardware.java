package com.zeekrview.parked;
import android.app.AppOpsManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.hardware.camera2.*;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.view.*;
import android.os.Process;
import java.util.ArrayList;

final class Hardware {
    static final String CONTROLLER="com.zeekr.android.permissioncontroller";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("001.hud24",Context.MODE_PRIVATE);}
    static boolean camera(Context c){
        return c.checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }
    static final String SAW="android.permission.SYSTEM_ALERT_WINDOW", ISW="android.permission.INTERNAL_SYSTEM_WINDOW";
    static String permission(Context c,String key){
        boolean listed=false,checked=false;String level="未知";
        try{
            String[] items=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_PERMISSIONS).requestedPermissions;
            if(items!=null)for(String s:items)if(s.equals(key))listed=true;
            checked=true;
        }catch(Exception ignored){}
        try{
            android.content.pm.PermissionInfo p=c.getPackageManager().getPermissionInfo(key,0);
            int n=p.getProtection();
            level=n==2?"签名级":n==1?"运行时":n==0?"普通":"级别 "+n;
        }catch(Exception ignored){}
        String actual=c.checkSelfPermission(key)==0?"已授予":"未授予";
        String declaration=checked?(listed?"已声明":"未声明"):"声明未知";
        if(SAW.equals(key))return declaration+"  /  包权限"+actual+"  /  悬浮另查 AppOps";
        return declaration+"  /  "+actual+"  /  "+level;
    }
    static final class Overlay {
        final int op;
        final boolean system,allowed;
        String extra="";
        Overlay(Context c){
            boolean yes=false;int mode=-1;
            try{yes=Settings.canDrawOverlays(c);}catch(RuntimeException ex){extra=" "+ex.getClass().getSimpleName();}
            try{
                AppOpsManager a=c.getSystemService(AppOpsManager.class);
                mode=a.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,Process.myUid(),c.getPackageName());
            }catch(RuntimeException ex){extra+=" "+ex.getClass().getSimpleName();}
            op=mode;system=yes;allowed=Policy.allowed(op,system);
        }
        String report(){
            String word=op==0?"允许":op==1?"忽略":op==2?"拒绝":op==3?"默认":op==4?"仅前台":"未知";
            return "系统悬浮 "+(system?"允许":"否")+"   AppOps "+op+" ("+word+")"+extra;
        }
    }
    static String clean(String s,int n){
        if(s==null)return "";
        s=s.replace('\n',' ').replace('\r',' ').replaceAll("(?i)\\b[A-Z0-9]{17}\\b","…");
        return s.length()>n?s.substring(0,n)+"…":s;
    }
    static String explain(Throwable t){
        for(int i=0;i<6&&t.getCause()!=null&&t.getCause()!=t;i++)t=t.getCause();
        String code=t instanceof CameraAccessException?" reason="+((CameraAccessException)t).getReason():"";
        return t.getClass().getSimpleName()+code+" "+clean(t.getMessage(),180);
    }
    static String cameras(Context c){
        if(!camera(c))return "相机未授权";
        try{
            String[] list=c.getSystemService(CameraManager.class).getCameraIdList();
            boolean ok=false;for(String s:list)ok|=s.equals("8");
            return (ok?"已列出 8 号":"未列出 8 号")+"    ID "+String.join("  ",list);
        }catch(Exception ex){return explain(ex);}
    }
    static boolean matches(Display d){
        if(d==null||!d.isValid()||d.getDisplayId()==0)return false;
        Point p=new Point();d.getRealSize(p);Display.Mode m=d.getMode();
        return Policy.isDash(d.getDisplayId(),true,p.x,p.y,m.getPhysicalWidth(),m.getPhysicalHeight());
    }
    static ArrayList<Display> candidates(Context c){
        ArrayList<Display> list=new ArrayList<>();
        for(Display d:c.getSystemService(DisplayManager.class).getDisplays())if(matches(d))list.add(d);
        return list;
    }
    static ArrayList<Display> secondaryDisplays(Context c){
        ArrayList<Display> list=new ArrayList<>();
        for(Display d:c.getSystemService(DisplayManager.class).getDisplays()){
            if(d!=null&&d.isValid()&&d.getDisplayId()!=0&&!"视界手机预览".equals(d.getName()))list.add(d);
        }
        list.sort((a,b)->Integer.compare(a.getDisplayId(),b.getDisplayId()));
        return list;
    }
    static Display findDisplay(Context c,int id){
        if(id<=0)return null;
        for(Display d:c.getSystemService(DisplayManager.class).getDisplays()){
            if(d!=null&&d.isValid()&&d.getDisplayId()==id)return d;
        }
        return null;
    }
    static boolean hudEnabled(Context c){return prefs(c).getBoolean("hud_enabled",true);}
    static void setHudEnabled(Context c,boolean on){prefs(c).edit().putBoolean("hud_enabled",on).apply();}
    static boolean hudLeftMirror(Context c){return prefs(c).getBoolean("hud_left_mirror",false);}
    static void setHudLeftMirror(Context c,boolean on){prefs(c).edit().putBoolean("hud_left_mirror",on).apply();}
    static boolean fabEnabled(Context c){return prefs(c).getBoolean("fab_enabled",false);}
    static void setFabEnabled(Context c,boolean on){prefs(c).edit().putBoolean("fab_enabled",on).apply();}
    static Policy.Fab fab(Context c){
        Point p=new Point();c.getSystemService(WindowManager.class).getDefaultDisplay().getSize(p);
        Policy.Fab f=new Policy.Fab(p.x,p.y);SharedPreferences a=prefs(c);
        int sz=a.getInt("fab_d",-1);
        if(sz<=0)return f;
        f.restore(sz,a.getFloat("fab_x",f.left()),a.getFloat("fab_y",f.up()),a.getBoolean("fab_lock",true));
        return f;
    }
    static void saveFab(Context c,Policy.Fab f){
        prefs(c).edit().putInt("fab_d",f.size).putFloat("fab_x",f.left()).putFloat("fab_y",f.up()).putBoolean("fab_lock",f.locked).apply();
    }
    static int hudDisplay(Context c){return prefs(c).getInt("hud_display",2);}
    static void setHudDisplay(Context c,int id){prefs(c).edit().putInt("hud_display",id).apply();}
    static int[] hudBox(Context c){
        int[] a=Policy.HUD_DEFAULT.clone();SharedPreferences p=prefs(c);
        for(int i=0;i<a.length;i++)Policy.setHud(a,i,p.getInt("hb"+i,a[i]));
        return a;
    }
    static void saveHudBox(Context c,int[] a){
        SharedPreferences.Editor e=prefs(c).edit();for(int i=0;i<Policy.HUD_DEFAULT.length;i++)e.putInt("hb"+i,a[i]);e.apply();
    }
    static boolean baselineReady(Context c){return prefs(c).getBoolean("base_ready",false);}
    static void setBaselineReady(Context c,boolean on){prefs(c).edit().putBoolean("base_ready",on).apply();}
    static boolean splitMode(Context c){return prefs(c).getBoolean("view_split",false);}
    static void setSplitMode(Context c,boolean on){prefs(c).edit().putBoolean("view_split",on).apply();}
    private static int[] loadBase(Context c,String prefix){
        int[] a=Policy.BASE_VIEW_DEFAULT.clone();SharedPreferences p=prefs(c);
        for(int i=0;i<a.length;i++)Policy.setView(a,i,p.getInt(prefix+i,a[i]));
        return a;
    }
    private static int[] loadOff(Context c,String prefix,int[] base){
        int[] a=new int[Policy.VIEW_DEFAULT.length];SharedPreferences p=prefs(c);
        for(int i=0;i<a.length;i++)Policy.applySplitOffset(base,a,i,p.getInt(prefix+i,0));
        return a;
    }
    static int[] centerBase(Context c,boolean right){return loadBase(c,right?"cbR":"cbL");}
    static int[] centerOff(Context c,boolean right){return loadOff(c,right?"coR":"coL",centerBase(c,right));}
    static int[] hudBase(Context c,boolean right){return loadBase(c,right?"hbR":"hbL");}
    static int[] hudOff(Context c,boolean right){return loadOff(c,right?"hoR":"hoL",hudBase(c,right));}
    static void saveCenterCal(Context c,int[] baseL,int[] baseR,int[] offL,int[] offR){
        SharedPreferences.Editor e=prefs(c).edit();
        for(int i=0;i<Policy.VIEW_DEFAULT.length;i++){
            e.putInt("cbL"+i,baseL[i]).putInt("cbR"+i,baseR[i]).putInt("coL"+i,offL[i]).putInt("coR"+i,offR[i]);
        }
        e.putInt("zoom",Policy.effective(baseL,offL,2));
        e.apply();
    }
    static void saveHudCal(Context c,int[] baseL,int[] baseR,int[] offL,int[] offR){
        SharedPreferences.Editor e=prefs(c).edit();
        for(int i=0;i<Policy.VIEW_DEFAULT.length;i++){
            e.putInt("hbL"+i,baseL[i]).putInt("hbR"+i,baseR[i]).putInt("hoL"+i,offL[i]).putInt("hoR"+i,offR[i]);
        }
        e.apply();
    }
    static int[] centerEffective(Context c,boolean right){
        int[] b=centerBase(c,right);return Policy.effectiveAll(b,loadOff(c,right?"coR":"coL",b));
    }
    static int[] hudEffective(Context c,boolean right){
        int[] b=hudBase(c,right);return Policy.effectiveAll(b,loadOff(c,right?"hoR":"hoL",b));
    }
    static int[] centerView(Context c){return centerEffective(c,false);}
    static int[] hudView(Context c){return hudEffective(c,false);}
    // User-saved custom defaults ("我的默认值"); falls back cleanly to initial factory defaults until saved.
    static boolean hasUserDefault(Context c){return prefs(c).getBoolean("ud_saved",false);}
    static boolean userBaselineReady(Context c){return prefs(c).getBoolean("ud_br",false);}
    static boolean userHudLeftMirror(Context c){return prefs(c).getBoolean("ud_hlm",false);}
    static int[] userHudBox(Context c){
        int[] a=Policy.HUD_DEFAULT.clone();SharedPreferences p=prefs(c);
        for(int i=0;i<a.length;i++)Policy.setHud(a,i,p.getInt("ud_hb"+i,a[i]));
        return a;
    }
    static int[] userDash(Context c){
        int[] a=Policy.DEFAULT.clone();SharedPreferences p=prefs(c);
        for(int i=0;i<a.length;i++)Policy.set(a,i,p.getInt("ud_d"+i,a[i]));
        return a;
    }
    static int[] userCenterBase(Context c,boolean right){return loadBase(c,right?"ud_cbR":"ud_cbL");}
    static int[] userCenterOff(Context c,boolean right){return loadOff(c,right?"ud_coR":"ud_coL",userCenterBase(c,right));}
    static int[] userHudBase(Context c,boolean right){return loadBase(c,right?"ud_hbR":"ud_hbL");}
    static int[] userHudOff(Context c,boolean right){return loadOff(c,right?"ud_hoR":"ud_hoL",userHudBase(c,right));}
    static int userBoxWidth(Context c,int fallback){return prefs(c).getInt("ud_bw",fallback);}
    static Policy.Box userBox(Context c,boolean keepLock){
        Point p=new Point();c.getSystemService(WindowManager.class).getDefaultDisplay().getSize(p);
        Policy.Box b=new Policy.Box(p.x,p.y);SharedPreferences a=prefs(c);
        float wF=a.getFloat("ud_size",-1f);
        if(!a.getBoolean("ud_saved",false)||wF<=0f){b.locked=keepLock;return b;}
        b.restoreState(wF,a.getFloat("ud_hsize",-1f),a.getFloat("ud_x",b.left()),a.getFloat("ud_y",b.up()),
            keepLock,a.getBoolean("ud_adapt",true),a.getFloat("ud_ta",1.1f),a.getInt("ud_tier",1),
            a.getFloat("ud_cL",0f),a.getFloat("ud_cT",0f),a.getFloat("ud_cR",1f),a.getFloat("ud_cB",1f));
        return b;
    }
    static void saveUserDefaults(Context c,Policy.Box b,int[] dash,int[] hudBox,boolean baseReady,
        int[] cBL,int[] cBR,int[] cOL,int[] cOR,int[] hBL,int[] hBR,int[] hOL,int[] hOR){
        SharedPreferences.Editor e=prefs(c).edit();
        e.putBoolean("ud_saved",true).putBoolean("ud_br",baseReady).putBoolean("ud_hlm",hudLeftMirror(c)).putInt("ud_bw",b.width)
            .putFloat("ud_size",b.fraction()).putFloat("ud_hsize",b.heightFraction())
            .putFloat("ud_x",b.left()).putFloat("ud_y",b.up())
            .putBoolean("ud_adapt",b.adaptive).putFloat("ud_ta",b.tileAspect).putInt("ud_tier",b.tier)
            .putFloat("ud_cL",b.cropL).putFloat("ud_cT",b.cropT).putFloat("ud_cR",b.cropR).putFloat("ud_cB",b.cropB);
        for(int i=0;i<Policy.DEFAULT.length;i++)e.putInt("ud_d"+i,dash[i]);
        for(int i=0;i<Policy.HUD_DEFAULT.length;i++)e.putInt("ud_hb"+i,hudBox[i]);
        for(int i=0;i<Policy.VIEW_DEFAULT.length;i++){
            e.putInt("ud_cbL"+i,cBL[i]).putInt("ud_cbR"+i,cBR[i]).putInt("ud_coL"+i,cOL[i]).putInt("ud_coR"+i,cOR[i]);
            e.putInt("ud_hbL"+i,hBL[i]).putInt("ud_hbR"+i,hBR[i]).putInt("ud_hoL"+i,hOL[i]).putInt("ud_hoR"+i,hOR[i]);
        }
        e.apply();
    }
    static String hudBoxInfo(Context c,Display d){
        Point p=new Point();d.getRealSize(p);
        int[] r=Policy.hudRect(p.x>0?p.x:1440,p.y>0?p.y:480,hudBox(c));
        return "HUD 框 "+r[2]+"×"+r[3]+" @"+r[0]+","+r[1];
    }
    static String detail(Display d){
        Point p=new Point();d.getRealSize(p);
        return "#"+d.getDisplayId()+"  "+p.x+"×"+p.y+"  "+clean(d.getName(),45);
    }
    static String screens(Context c){
        try{
            ArrayList<String> list=new ArrayList<>();
            for(Display d:c.getSystemService(DisplayManager.class).getDisplays()){
                Point p=new Point();d.getRealSize(p);
                String key="#"+d.getDisplayId()+" "+p.x+"×"+p.y;
                if(matches(d))list.add(0,key+" 仪表候选");else list.add(key);
            }
            return list.isEmpty()?"未发现显示屏":String.join("    ",list);
        }catch(RuntimeException ex){return explain(ex);}
    }
    static Policy.Box box(Context c){
        Point p=new Point();c.getSystemService(WindowManager.class).getDefaultDisplay().getSize(p);
        Policy.Box b=new Policy.Box(p.x,p.y);SharedPreferences a=prefs(c);
        float wF=a.getFloat("size",-1f);
        if(wF<=0f){b.locked=a.getBoolean("lock",true);return b;}
        b.restoreState(wF,a.getFloat("hsize",-1f),a.getFloat("x",b.left()),a.getFloat("y",b.up()),
            a.getBoolean("lock",true),a.getBoolean("adaptive",true),a.getFloat("tileAspect",1.1f),a.getInt("tier",1),
            a.getFloat("cL",0f),a.getFloat("cT",0f),a.getFloat("cR",1f),a.getFloat("cB",1f));
        return b;
    }
    static void save(Context c,Policy.Box b){
        prefs(c).edit().putFloat("size",b.fraction()).putFloat("hsize",b.heightFraction())
            .putFloat("x",b.left()).putFloat("y",b.up()).putBoolean("lock",b.locked)
            .putBoolean("adaptive",b.adaptive).putFloat("tileAspect",b.tileAspect).putInt("tier",b.tier)
            .putFloat("cL",b.cropL).putFloat("cT",b.cropT).putFloat("cR",b.cropR).putFloat("cB",b.cropB).apply();
    }
    static int[] dash(Context c){
        int[] a=Policy.DEFAULT.clone();
        for(int i=0;i<a.length;i++)Policy.set(a,i,prefs(c).getInt("d"+i,a[i]));
        return a;
    }
    static void save(Context c,int[] a){
        SharedPreferences.Editor e=prefs(c).edit();for(int i=0;i<a.length;i++)e.putInt("d"+i,a[i]);e.apply();
    }
    static String dims(int[] a){
        return a[0]+" × "+a[1]+"   X "+((2560-a[0])/2+a[3])+"   Y "+(536-a[1]-a[2])+"   放大 "+a[4]+"%";
    }
    static int zoom(Context c){return centerEffective(c,false)[2];}
}
