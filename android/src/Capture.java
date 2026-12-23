package studio.miaopu.play;

import android.annotation.SuppressLint;
import android.content.*;
import android.graphics.*;
import android.hardware.camera2.*;
import android.os.*;
import android.util.*;
import android.view.*;
import java.io.*;
import java.util.Collections;

// Camera callbacks, GL operations, PixelCopy completion and encoding are serialized.
final class Capture {
    final Studio ui;
    final HandlerThread thread=new HandlerThread("Miaopu-camera");
    final Handler queue;
    final File dir;
    final Stage stage=new Stage();
    final Movie.Writer movie=new Movie.Writer();
    final int gw,gh,displayAngle;
    final Surface preview;
    final int pw,ph;
    CameraDevice device;
    CameraCaptureSession session;
    Surface cameraTarget;
    Movie.Layout layout;
    Bitmap bitmap;
    int angle,cw,ch;
    volatile boolean mirror=true,closed,requestedStop;
    boolean ready,busy,recording;
    long first,last;
    volatile long startMs;
    RandomAccessFile pcm;
    Capture(Studio ui,Surface preview,int pw,int ph,File dir){
        this.ui=ui;this.dir=dir;this.preview=preview;this.pw=pw;this.ph=ph;
        gw=ui.game.getWidth();gh=ui.game.getHeight();
        displayAngle=ui.activity.getWindowManager().getDefaultDisplay().getRotation()*90;
        thread.start();queue=new Handler(thread.getLooper());
    }
    @SuppressLint("MissingPermission")
    void open(){
        queue.post(()->{
            try{
                CameraManager cm=(CameraManager)ui.activity.getSystemService(Context.CAMERA_SERVICE);
                String id=null;CameraCharacteristics spec=null;
                for(String s:cm.getCameraIdList()){
                    CameraCharacteristics v=cm.getCameraCharacteristics(s);
                    if(Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT).equals(v.get(CameraCharacteristics.LENS_FACING))){
                        id=s;spec=v;break;
                    }
                }
                if(id==null){finish("未找到前置摄像头");return;}
                angle=(spec.get(CameraCharacteristics.SENSOR_ORIENTATION)+displayAngle)%360;
                Size best=null;double cost=Double.MAX_VALUE;
                for(Size size:spec.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(SurfaceTexture.class)){
                    double delta=Math.abs(size.getWidth()-1280)+Math.abs(size.getHeight()-720)*1.5;
                    if(delta<cost){cost=delta;best=size;}
                }
                cw=angle%180==0?best.getWidth():best.getHeight();
                ch=angle%180==0?best.getHeight():best.getWidth();
                layout=new Movie.Layout(cw,ch,gw,gh);
                stage.open(preview);
                stage.source.setDefaultBufferSize(best.getWidth(),best.getHeight());
                stage.source.setOnFrameAvailableListener(st->frame(),queue);
                cameraTarget=new Surface(stage.source);
                cm.openCamera(id,new CameraDevice.StateCallback(){
                    public void onOpened(CameraDevice d){
                        if(closed||requestedStop){d.close();releaseThread();return;}
                        device=d;
                        try{
                            d.createCaptureSession(Collections.singletonList(cameraTarget),new CameraCaptureSession.StateCallback(){
                                public void onConfigured(CameraCaptureSession s){
                                    if(closed){s.close();return;}
                                    session=s;
                                    try{
                                        CaptureRequest.Builder r=d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                                        r.addTarget(cameraTarget);
                                        s.setRepeatingRequest(r.build(),null,queue);
                                    }catch(Exception e){error(e);}
                                }
                                public void onConfigureFailed(CameraCaptureSession s){finish("相机不支持当前取景，请重新打开");}
                            },queue);
                        }catch(Exception e){error(e);}
                    }
                    public void onError(CameraDevice d,int code){d.close();finish("前摄暂时不可用，请检查相机权限或其他应用");releaseThread();}
                    public void onDisconnected(CameraDevice d){d.close();finish("前摄已断开");releaseThread();}
                    public void onClosed(CameraDevice d){releaseThread();}
                },queue);
                opening=true;
                queue.postDelayed(()->{if(!ready)finish("未收到前摄画面，请重试");},10000);
            }catch(Exception e){error(e);}
        });
    }
    boolean opening;
    void releaseThread(){if(closed)thread.quitSafely();}
    void rotate(){
        queue.post(()->{
            if(!ready||closed||movie.input!=null)return;
            angle=(angle+90)%360;
            int old=cw;cw=ch;ch=old;
            layout=new Movie.Layout(cw,ch,gw,gh);
        });
    }
    void start(){
        queue.post(()->{
            if(closed||!ready||recording)return;
            try{
                if(dir.getUsableSpace()<150000000L){finish("空间不足，请先清理存储");return;}
                layout.save(new File(dir,"layout"));
                pcm=new RandomAccessFile(new File(dir,"game.pcm"),"rw");
                pcm.setLength(0);
                bitmap=Bitmap.createBitmap(layout.game.width(),layout.game.height(),Bitmap.Config.ARGB_8888);
                movie.open(new File(dir,"original.mp4"),layout.w,layout.h,null);
                stage.redirect(movie.input);
                ui.began(this);
            }catch(Exception e){error(e);}
        });
    }
    void arm(){
        queue.post(()->{
            if(!closed && movie.input!=null&&!recording){
                recording=true;startMs=SystemClock.elapsedRealtime();
                queue.postDelayed(()->finish("已录满 5 分钟"),300000);
            }
        });
    }
    // JS supplies 24 kHz mono game sound only. Re-anchor after a long gap.
    synchronized void audio(String data,double at){
        if(closed||startMs==0||pcm==null||data==null||data.length()>24000||!(at>=0&&at<301))return;
        try{
            byte[] bytes=Base64.decode(data,Base64.DEFAULT);
            long offset=(long)(at*24000)*2;
            if(Math.abs(offset-pcm.getFilePointer())>7200)pcm.seek(offset);
            pcm.write(bytes);
        }catch(Exception e){Log.w("Miaopu","Audio",e);}
    }
    void frame(){
        if(closed||requestedStop)return;
        try{
            stage.update();
            if(movie.input==null){
                stage.begin(pw,ph);
                stage.draw(Movie.fit(cw,ch,new Rect(0,0,pw,ph)),Movie.FULL,angle,mirror,false);
                stage.present(-1);
                if(!ready){ready=true;ui.ready(this);}
                return;
            }
            long now=SystemClock.elapsedRealtimeNanos();
            if(!recording||busy||now-last<40000000L)return;
            last=now;busy=true;
            ui.activity.runOnUiThread(()->{
                if(closed||requestedStop)return;
                try{
                    if(gw!=ui.game.getWidth()||gh!=ui.game.getHeight()){stop("窗口大小已改变，结束录制");return;}
                    int[] pos=new int[2];ui.game.getLocationInWindow(pos);
                    Rect bounds=new Rect(pos[0],pos[1],pos[0]+gw,pos[1]+gh);
                    PixelCopy.request(ui.activity.getWindow(),bounds,bitmap,this::copied,queue);
                }catch(Exception e){queue.post(()->error(e));}
            });
        }catch(Exception e){error(e);}
    }
    int fails;
    void copied(int result){
        busy=false;
        if(closed||requestedStop)return;
        if(result!=PixelCopy.SUCCESS){
            if(++fails>10)finish("无法读取游戏画面");
            return;
        }
        try{
            fails=0;
            if(first==0)first=last;
            stage.upload(bitmap);
            stage.begin(layout.w,layout.h);
            stage.draw(layout.cat,Movie.FULL,angle,mirror,false);
            stage.draw(layout.game,Movie.FULL,0,false,true);
            movie.drain(false);
            stage.present(last-first);
            if(last-first>1000000000L && movie.frames%24==0 && dir.getUsableSpace()<90000000L)finish("空间不足，已提前结束录制");
        }catch(Exception e){error(e);}
    }
    void error(Exception e){
        Log.e("Miaopu","Camera / recorder",e);finish("录制异常，请检查相机或设备编码支持");
    }
    void stop(String message){requestedStop=true;queue.post(()->finish(message));}
    void finish(String msg){
        if(closed)return;
        closed=true;
        if(session!=null)try{session.close();}catch(Exception ignored){}
        if(device!=null)device.close();
        if(cameraTarget!=null)cameraTarget.release();
        synchronized(this){if(pcm!=null)try{pcm.close();}catch(IOException ignored){}}
        boolean success=false;
        try{
            if(recording && first!=0 && last-first>=500000000L){
                movie.drain(true);success=true;
            }else if(recording&&msg.isEmpty())msg="录制时间太短，请至少录制 1 秒";
        }catch(Exception e){Log.e("Miaopu","Finalizing",e);msg="录像未能完成，请重试";}
        try{stage.close();movie.close();}catch(Exception ignored){}
        preview.release();
        ui.ended(this,success,msg);
        if(!opening)releaseThread();else queue.postDelayed(this::releaseThread,10000);
    }
}
