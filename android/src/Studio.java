package studio.miaopu.play;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.UUID;
import org.json.JSONObject;

final class Studio {
    final PlayActivity activity;
    final WebView game;
    final FrameLayout root;
    final File base;
    final SharedPreferences prefs;
    volatile Capture current;
    TextureView preview;
    boolean active,waiting,locked,showResult;
    volatile boolean destroyed;
    volatile Thread exporting;
    volatile Uri lastOutput;
    @JavascriptInterface public void play(){
        activity.runOnUiThread(()->{
            if(lastOutput==null)return;
            try{
                activity.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(lastOutput,"video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }catch(Exception e){message("请到相册或文件管理中打开视频");}
        });
    }
    String targetName;
    int pendingMode;
    Studio(PlayActivity a,WebView v){
        activity=a;game=v;
        base=new File(a.getNoBackupFilesDir(),"filming");base.mkdirs();
        prefs=a.getSharedPreferences("studio",0);
        File[] files=base.listFiles();
        if(files!=null)for(File f:files)if(!f.equals(saved()))discard(f);
        root=new FrameLayout(a);root.addView(v);
        game.addJavascriptInterface(this,"MiaopuStudio");
    }
    File saved(){
        String id=prefs.getString("last",null);
        return id==null?null:new File(base,id);
    }
    void discard(File d){
        if(d==null||!base.equals(d.getParentFile()))return;
        File[] children=d.listFiles();if(children!=null)for(File f:children)f.delete();d.delete();
    }
    void inject(){
        try(InputStream in=activity.getResources().openRawResource(activity.getResources().getIdentifier("studio","raw",activity.getPackageName()))){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1)out.write(b,0,n);
            game.evaluateJavascript(out.toString("UTF-8"),null);
        }catch(Exception e){Log.e("Miaopu","Studio UI",e);}
    }
    void run(String js){
        activity.runOnUiThread(()->{if(!destroyed)game.evaluateJavascript("window.studioUI && studioUI."+js,null);});
    }
    void message(String s){
        if(!s.isEmpty()&&!destroyed)Toast.makeText(activity,s,Toast.LENGTH_LONG).show();
    }
    void lock(boolean yes){
        if(locked==yes||destroyed)return;locked=yes;
        activity.setRequestedOrientation(yes?ActivityInfo.SCREEN_ORIENTATION_LOCKED:ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }
    @JavascriptInterface public boolean hasClip(){return saved()!=null;}
    @JavascriptInterface public void request(){
        activity.runOnUiThread(()->{
            if(!active||waiting||current!=null||exporting!=null)return;
            if(activity.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
                waiting=true;
                activity.requestPermissions(new String[]{Manifest.permission.CAMERA},111);
            }else allowed(true);
        });
    }
    void allowed(boolean yes){
        waiting=false;
        if(!yes){run("denied()");return;}
        lock(true);run("viewfinder()");
    }
    @JavascriptInterface public void mount(double left,double top,double width,double height){
        activity.runOnUiThread(()->{
            if(!active||!locked||preview!=null||current!=null||exporting!=null)return;
            TextureView view=new TextureView(activity);preview=view;
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams((int)(game.getWidth()*width),(int)(game.getHeight()*height));
            lp.leftMargin=(int)(left*game.getWidth());lp.topMargin=(int)(top*game.getHeight());
            view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
                public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){
                    if(preview!=view||!active)return;
                    File dir=new File(base,UUID.randomUUID().toString());dir.mkdirs();
                    current=new Capture(Studio.this,new Surface(t),w,h,dir);current.open();
                }
                public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
                public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
                    if(view==preview&&current!=null)current.stop("");return true;
                }
                public void onSurfaceTextureUpdated(SurfaceTexture t){}
            });
            root.addView(view,lp);
        });
    }
    void removeView(){
        TextureView v=preview;preview=null;if(v!=null)root.removeView(v);
    }
    void ready(Capture c){if(c==current)run("ready()");}
    void began(Capture c){
        activity.runOnUiThread(()->{
            if(c!=current||!active||c.requestedStop)return;
            removeView();run("begin()");
        });
    }
    @JavascriptInterface public void rotate(){Capture c=current;if(c!=null)c.rotate();}
    @JavascriptInterface public void flip(boolean mirror){Capture c=current;if(c!=null)c.mirror=mirror;}
    @JavascriptInterface public void start(){Capture c=current;if(c!=null)c.start();}
    @JavascriptInterface public void arm(){Capture c=current;if(c!=null)c.arm();}
    @JavascriptInterface public void audio(String data,double at){Capture c=current;if(c!=null)c.audio(data,at);}
    @JavascriptInterface public void stop(){
        activity.runOnUiThread(()->{
            if(current!=null)current.stop("");
            else{removeView();lock(false);}
        });
    }
    void ended(Capture c,boolean good,String msg){
        activity.runOnUiThread(()->{
            if(c!=current)return;
            current=null;removeView();lock(false);
            if(good){
                File old=saved();
                prefs.edit().putString("last",c.dir.getName()).apply();
                discard(old);
            }else discard(c.dir);
            if(destroyed)return;
            message(msg);
            showResult=good&&!active;
            run("ended("+(good&&active)+")");
        });
    }
    void pause(){
        active=false;
        if(current!=null)current.stop("");
        else if(preview!=null){removeView();lock(false);run("ended(false)");}
    }
    void resume(){
        active=true;
        if(showResult){showResult=false;run("ended(true)");}
    }
    void destroy(){
        destroyed=true;
        if(current!=null)current.stop("");
        cancelExport();
    }
    @JavascriptInterface public void erase(){
        activity.runOnUiThread(()->{
            if(exporting!=null||current!=null)return;
            File d=saved();prefs.edit().remove("last").apply();discard(d);run("close()");
        });
    }
    @JavascriptInterface public void poster(){
        File d=saved();if(d==null)return;
        new Thread(()->{
            android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
            try{
                Movie.Layout l=new Movie.Layout(new File(d,"layout"));
                r.setDataSource(new File(d,"original.mp4").getPath());
                Bitmap b=r.getFrameAtTime(1000000,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG,83,out);b.recycle();
                String data=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
                String dur=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                if(d.equals(saved()))run("poster('"+data+"',"+l.cat.right+","+l.cat.bottom+","+dur+")");
            }catch(Exception e){Log.e("Miaopu","Thumbnail",e);}
            finally{try{r.release();}catch(Exception ignored){}}
        },"Miaopu-poster").start();
    }
    @JavascriptInterface public void save(int mode){
        activity.runOnUiThread(()->{
            if(mode<0||mode>2||saved()==null||exporting!=null||current!=null)return;
            pendingMode=mode;
            targetName="Miaopu-"+new String[]{"Split","Inset","Cat"}[mode]+"-"+System.currentTimeMillis()+".mp4";
            if(Build.VERSION.SDK_INT>=29)export(null);
            else try{
                activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("video/mp4")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,targetName),112);
            }catch(Exception e){run("done('设备没有文件选择器',false)");}
        });
    }
    void export(Uri chosen){
        File d=saved();
        if(d==null||targetName==null){run("done('请重新选择模板',false)");return;}
        int mode=pendingMode;
        String name=targetName;
        game.setKeepScreenOn(true);
        exporting=new Thread(()->{
            Uri destination=chosen;
            File temp=new File(activity.getCacheDir(),name);
            ContentResolver resolver=activity.getContentResolver();
            String hint="已保存至相册 · Movies/Miaopu";
            boolean success=false;
            try{
                if(activity.getCacheDir().getUsableSpace()<new File(d,"original.mp4").length()*2+32000000L)
                    throw new IOException("storage");
                Movie.export(d,temp,mode,p->run("progress("+p+")"));
                ContentValues values=new ContentValues();
                if(chosen==null){
                    values.put("_display_name",name);values.put("mime_type","video/mp4");
                    values.put("relative_path","Movies/Miaopu");values.put("is_pending",1);
                    destination=resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
                    if(destination==null)throw new IOException("MediaStore");
                }else hint="已保存到你选择的位置";
                try(InputStream in=new FileInputStream(temp);OutputStream out=resolver.openOutputStream(destination,"w")){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                        out.write(buf,0,n);
                    }
                }
                if(chosen==null){
                    values.clear();values.put("is_pending",0);
                    if(resolver.update(destination,values,null,null)<1)throw new IOException("publish");
                }
                lastOutput=destination;success=true;
            }catch(Exception e){
                Log.e("Miaopu","Export",e);
                hint=e instanceof InterruptedException?"已取消，原片仍保留":
                    ("storage".equals(e.getMessage())?"存储空间不足，请清理后重试":"导出失败，原片仍保留，请检查可用空间与编码支持");
                if(chosen==null&&destination!=null)try{resolver.delete(destination,null,null);}catch(Exception ignored){}
            }finally{
                temp.delete();
                String result=hint;boolean ok=success;
                activity.runOnUiThread(()->{
                    exporting=null;if(!destroyed)game.setKeepScreenOn(false);
                    run("done("+JSONObject.quote(result)+","+ok+")");
                });
            }
        },"Miaopu-export");
        exporting.start();
    }
    @JavascriptInterface public void cancelExport(){Thread t=exporting;if(t!=null)t.interrupt();}
}
