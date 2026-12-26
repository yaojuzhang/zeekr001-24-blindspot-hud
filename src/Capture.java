package com.zeekrview.parked;

import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.os.*;
import android.util.Size;
import android.view.Surface;
import java.util.*;
import java.util.function.Consumer;

/** Serialize Camera2 callbacks and shutdown on one worker. Exactly one channel. */
final class Capture {
    private final String id;
    private final boolean preferVertical;
    private final CameraManager manager;
    private final Consumer<String> failure;
    private final HandlerThread thread;
    private final Handler io;
    private Surface target;
    private CameraDevice device;
    private CameraCaptureSession session;
    private volatile boolean closed;
    volatile Size size;
    volatile String state="读取相机尺寸";
    private final Runnable timeout;
    Capture(CameraManager m,Consumer<String> f){this(m,"8",true,f);}
    Capture(CameraManager m,String cameraId,boolean verticalMode,Consumer<String> f){
        id=cameraId;preferVertical=verticalMode;manager=m;failure=f;
        timeout=()->fail("相机 "+id+" 启动超时 · "+state);
        thread=new HandlerThread("SideCamera"+id);thread.start();io=new Handler(thread.getLooper());
    }
    private static long area(Size s){return (long)s.getWidth()*s.getHeight();}
    private static boolean vertical(Size s){return s.getHeight()>=s.getWidth()*2;}
    Size choose(Size[] list){
        Size best=null;
        if(preferVertical){
            for(Size s:list)if(best==null||vertical(s)&&!vertical(best)||vertical(s)==vertical(best)&&area(s)>area(best))best=s;
        }else{
            for(Size s:list){
                boolean ok=s.getWidth()>=s.getHeight()&&s.getWidth()<=1920&&s.getHeight()<=1080;
                boolean bestOk=best!=null&&best.getWidth()>=best.getHeight()&&best.getWidth()<=1920&&best.getHeight()<=1080;
                if(best==null||(ok&&!bestOk)||(ok==bestOk&&area(s)>area(best)))best=s;
            }
        }
        if(best==null)throw new IllegalStateException("未提供 "+id+" 号预览尺寸");
        return best;
    }
    void start(SurfaceTexture texture){
        io.post(()->{
            if(closed)return;
            try{
                StreamConfigurationMap map=manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size[] choices=map==null?null:map.getOutputSizes(SurfaceTexture.class);
                if(choices==null)throw new IllegalStateException(id+" 号无 SurfaceTexture 输出");
                size=choose(choices);
                texture.setDefaultBufferSize(size.getWidth(),size.getHeight());
                target=new Surface(texture);
                state="openCamera("+id+")";
                io.postDelayed(timeout,7000);
                if(!closed)manager.openCamera(id,new CameraDevice.StateCallback(){
                    public void onOpened(CameraDevice d){
                        if(closed){d.close();return;}
                        device=d;state="配置会话";
                        try{configure();}catch(Exception e){fail(state+" · "+Hardware.explain(e));}
                    }
                    public void onDisconnected(CameraDevice d){d.close();fail("CameraDevice "+id+" 已断开");}
                    public void onError(CameraDevice d,int code){
                        d.close();String[] details={"","占用","相机数量上限","已禁用","设备错误","服务错误"};
                        fail("CameraDevice "+id+" · onError "+code+(code>=1&&code<details.length?" "+details[code]:""));
                    }
                },io);
            }catch(Exception e){fail(id+" 号 "+state+" · "+Hardware.explain(e));}
        });
    }
    private void configure()throws CameraAccessException{
        CameraCaptureSession.StateCallback cb=new CameraCaptureSession.StateCallback(){
            public void onConfigured(CameraCaptureSession ses){
                if(closed){ses.close();return;}
                session=ses;state="开始取流";
                try{
                    CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                    b.addTarget(target);
                    ses.setRepeatingRequest(b.build(),null,io);io.removeCallbacks(timeout);state="已取流，等待首帧";
                }catch(Exception e){fail(state+" · "+Hardware.explain(e));}
            }
            public void onConfigureFailed(CameraCaptureSession ses){ses.close();fail(id+" 号 onConfigureFailed · "+size);}
        };
        device.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
              Collections.singletonList(new OutputConfiguration(target)),io::post,cb));
    }
    private void fail(String msg){
        if(closed)return;
        closed=true;release();failure.accept(msg);
    }
    private void release(){
        io.removeCallbacks(timeout);
        if(session!=null)try{session.close();}catch(RuntimeException ignored){}
        if(device!=null)try{device.close();}catch(RuntimeException ignored){}
        if(target!=null)target.release();
        session=null;device=null;target=null;
    }
    void close(Runnable done){
        closed=true;
        if(!io.post(()->{release();done.run();io.postDelayed(thread::quitSafely,1200);}))done.run();
    }
}
