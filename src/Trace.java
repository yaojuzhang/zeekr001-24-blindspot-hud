package com.zeekrview.parked;

import android.content.*;
import android.os.SystemClock;
import java.util.Date;
import java.util.Locale;
import java.text.SimpleDateFormat;

/** One small local report per route. No image bytes and no telemetry. Main thread only. */
final class Trace {
    static String now(){return new SimpleDateFormat("MM-dd HH:mm:ss",Locale.US).format(new Date());}
    final SharedPreferences db;
    final int target;
    final String prefix;
    static String prefix(int t){return "trace."+Policy.CODE[t]+".";}
    Trace(Context c,int t){
        target=t;prefix=prefix(t);db=c.getSharedPreferences("001.reports",Context.MODE_PRIVATE);
    }
    String get(String key){return db.getString(prefix+key,"");}
    String or(String key,String other){String v=get(key);return v.isEmpty()?other:v;}
    void put(String key,String value){
        if(!value.equals(get(key)))db.edit().putString(prefix+key,value).apply();
    }
    void begin(boolean auto,boolean real,int side){
        String mode=auto?"打灯联动":(target==Policy.PREVIEW?"手动":"试显 15 秒")+" · "+Policy.SIDE[side];
        db.edit().putString(prefix+"start",now()).putString(prefix+"mode",mode+"   /   "+(real?"8 号实拍":"测试图"))
            .putString(prefix+"latest","检查启动条件").putString(prefix+"window","尚未建窗")
            .putString(prefix+"camera",real?"等待请求相机 8":"测试图，无需相机")
            .putString(prefix+"lamp",auto?"等待启动":"手动测试，不读取车灯").putString(prefix+"history","")
            .putString(prefix+"events","").putString(prefix+"failure","").putString(prefix+"screen","")
            .putString(prefix+"flow","").apply();
        event("开始");
    }
    void event(String what){
        String s=get("events");
        if(s.length()>540)s=s.substring(s.length()-540);
        put("events",s+(s.isEmpty()?"":"\n")+now()+"   "+what);
    }
    void progress(String s){put("latest",s);event(s);}
    void lamp(Lamp reader){
        if(reader==null)return;
        TurnLogic t=reader.logic;long n=SystemClock.elapsedRealtime();
        synchronized(t){
            put("lamp",t.state(n)+"    "+t.counts());
            put("history",t.history()+(t.error().isEmpty()?"":"    最近异常 "+t.error()));
        }
    }
    void error(String part,String why){
        String id=Policy.CODE[target]+"-"+part;
        String fault=id+"    "+Hardware.clean(why,240);
        String time=now();
        db.edit().putString(prefix+"latest","本次未完成").putString(prefix+"failure",fault)
          .putString(prefix+"when",time).putString(prefix+"last",fault).putString(prefix+"lastMode",get("mode"))
          .putString(prefix+"lastContext",get("screen")+"\n"+get("window")+"\n"+get("lamp")+"\n"+get("camera")).apply();
        event(fault);
    }
    void entry(String s){put("entry",now()+"    "+s);}
    void permissionError(String part,String why){
        String now=now(),s=Policy.CODE[target]+"-"+part+"    "+Hardware.clean(why,240);
        db.edit().putString(prefix+"failure",s).putString(prefix+"when",now).putString(prefix+"last",s)
          .putString(prefix+"latest","权限检查未通过").putString(prefix+"lastMode","权限设置")
          .putString(prefix+"lastContext",get("entry")).apply();
        event(s);
    }
    String more(){
        return "上次尝试    "+get("start")+"    "+get("mode")+"\n"+get("events")+"\n\n灯态历史    "+or("history","—")+
            "\n\n最近失败    "+or("when","无")+"    "+get("lastMode")+"\n"+get("last")+"\n"+get("lastContext")+
            "\n\n授权页    "+or("entry","尚未打开");
    }
}
