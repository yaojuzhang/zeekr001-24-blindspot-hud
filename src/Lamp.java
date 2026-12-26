package com.zeekrview.parked;
import android.content.Context;
import android.os.*;
import java.lang.reflect.Method;

/** Read only the integer pair verified on the owner's DHU. No permission changes or writes. */
final class Lamp implements Runnable {
    private final Context app;
    private final HandlerThread thread=new HandlerThread("001-TurnReader");
    private final Handler work;
    final TurnLogic logic=new TurnLogic();
    private Object car,manager;
    private Method read;
    volatile String stage="启动读取";
    private volatile boolean closed;
    Lamp(Context c){
        app=c.getApplicationContext();
        thread.start();work=new Handler(thread.getLooper());work.post(this);
    }
    private void connect()throws Exception{
        stage="android.car.Car";
        Class<?> api=Class.forName("android.car.Car");
        stage="Car.createCar";
        car=api.getMethod("createCar",Context.class).invoke(null,app);
        if(car==null)throw new IllegalStateException("车辆服务未连接");
        stage="light_zeekr";
        manager=api.getMethod("getCarManager",String.class).invoke(car,"light_zeekr");
        if(manager==null)throw new IllegalStateException("车灯服务不可用");
        stage=manager.getClass().getSimpleName()+".getIntProperty";
        read=manager.getClass().getMethod("getIntProperty",int.class,int.class);
    }
    private int get(int id)throws Exception{
        stage=id==0x401B?"getIntProperty 0x401B 区 0":"getIntProperty 0x401C 区 0";
        Object value=read.invoke(manager,id,0);
        if(!(value instanceof Integer))throw new IllegalArgumentException("灯态不是整数");
        return (Integer)value;
    }
    public void run(){
        if(closed)return;
        long delay=80;
        try{
            if(read==null)connect();
            long at=SystemClock.elapsedRealtime();
            int l=get(0x401B),r=get(0x401C);
            long now=SystemClock.elapsedRealtime();
            if(!closed)logic.sample(l,r,now,now-at>TurnLogic.TTL?"读取超时 "+(now-at)+" ms":"");
        }catch(Exception|LinkageError ex){
            if(!closed)logic.sample(-1,-1,SystemClock.elapsedRealtime(),stage+" · "+Hardware.explain(ex));
            disconnect();delay=1400;
        }
        if(!closed)work.postDelayed(this,delay);
    }
    private void disconnect(){
        if(car!=null)try{car.getClass().getMethod("disconnect").invoke(car);}catch(Exception|LinkageError ignored){}
        car=null;manager=null;read=null;
    }
    void close(){
        if(closed)return;
        closed=true;work.removeCallbacksAndMessages(null);
        work.post(()->{disconnect();thread.quitSafely();});
    }
}
