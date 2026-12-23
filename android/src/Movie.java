package studio.miaopu.play;

import android.graphics.*;
import android.media.*;
import android.view.Surface;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.util.concurrent.*;
import static android.media.MediaCodec.*;

// The two images share a single encoded frame and presentation timestamp.
// The game never has to be replayed to create a different edit.
final class Movie {
    static final RectF FULL = new RectF(0,0,1,1);
    static int even(double v){return (int)Math.round(v/2)*2;}
    static Rect fit(int w,int h,Rect box){
        double scale=Math.min(box.width()/(double)w,box.height()/(double)h);
        int a=even(w*scale),b=even(h*scale);
        int x=box.centerX()-a/2,y=box.centerY()-b/2;
        return new Rect(x,y,x+a,y+b);
    }
    static final class Layout {
        int w,h;
        Rect cat,game;
        Layout(int cw,int ch,int gw,int gh){
            boolean wide=(double)gw/gh+cw/(double)ch>=gh/(double)gw+ch/(double)cw;
            double a=wide?ch/(double)cw:cw/(double)ch,b=wide?gh/(double)gw:gw/(double)gh;
            int common=16*(int)Math.floor(Math.min(960,1264/(a+b))/16);
            int first=even(common*a),total=16*(int)Math.round(common*(a+b)/16);
            w=wide?common:total;h=wide?total:common;
            cat=wide?new Rect(0,0,w,first):new Rect(0,0,first,h);
            game=wide?new Rect(0,first,w,h):new Rect(first,0,w,h);
        }
        Layout(File file)throws IOException{
            try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
                w=in.readInt();h=in.readInt();cat=new Rect(0,0,in.readInt(),in.readInt());
                game=cat.right==w?new Rect(0,cat.bottom,w,h):new Rect(cat.right,0,w,h);
            }
        }
        void save(File file)throws IOException{
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){
                out.writeInt(w);out.writeInt(h);out.writeInt(cat.right);out.writeInt(cat.bottom);
            }
        }
        RectF uv(Rect r){return new RectF((float)r.left/w,(float)r.top/h,(float)r.right/w,(float)r.bottom/h);}
    }

    static final class Writer implements AutoCloseable {
        MediaCodec video,audio;
        MediaMuxer mux;
        Surface input;
        int v=-1,a=-1,frames;
        boolean started,finished;
        RandomAccessFile sound;
        long samples;
        BufferInfo vi=new BufferInfo(),ai=new BufferInfo();
        void open(File file,int w,int h,File pcm)throws IOException{
            MediaFormat fmt=MediaFormat.createVideoFormat("video/avc",w,h);
            fmt.setInteger(MediaFormat.KEY_BIT_RATE,pcm==null?4800000:4000000);
            fmt.setInteger(MediaFormat.KEY_FRAME_RATE,24);
            fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            video=MediaCodec.createEncoderByType("video/avc");
            video.configure(fmt,null,null,CONFIGURE_FLAG_ENCODE);
            input=video.createInputSurface(); video.start();
            mux=new MediaMuxer(file.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            if(pcm!=null && pcm.length()>0){
                sound=new RandomAccessFile(pcm,"r");
                MediaFormat af=MediaFormat.createAudioFormat("audio/mp4a-latm",24000,1);
                af.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                af.setInteger(MediaFormat.KEY_BIT_RATE,64000);
                audio=MediaCodec.createEncoderByType("audio/mp4a-latm");
                audio.configure(af,null,null,CONFIGURE_FLAG_ENCODE);audio.start();
            }
        }
        void packet(MediaCodec codec,int index,BufferInfo info,int track){
            if(info.size>0&&(info.flags&BUFFER_FLAG_CODEC_CONFIG)==0){
                mux.writeSampleData(track,codec.getOutputBuffer(index),info);
                if(codec==video)frames++;
            }
            codec.releaseOutputBuffer(index,false);
        }
        final byte[] block=new byte[2048];
        void pumpSound(long us,boolean end)throws IOException{
            long limit=us*24000/1000000;
            boolean sent=false;
            int idle=0;
            while(true){
                if(++idle>500)throw new IOException("AAC timeout");
                if(!sent&&(samples<limit || end)){
                    int i=audio.dequeueInputBuffer(5000);
                    if(i>=0){
                        int len=(int)Math.min(1024,Math.max(0,limit-samples))*2;
                        if(len>0){
                            int read=Math.max(0,sound.read(block,0,len));
                            java.util.Arrays.fill(block,read,len,(byte)0);
                            audio.getInputBuffer(i).put(block,0,len);
                        }
                        sent=end && len==0;
                        audio.queueInputBuffer(i,0,len,samples*1000000/24000,sent?BUFFER_FLAG_END_OF_STREAM:0);
                        samples+=len/2;idle=0;
                    }
                }
                int j=audio.dequeueOutputBuffer(ai,sent?10000:0);
                if(j==INFO_OUTPUT_FORMAT_CHANGED){
                    a=mux.addTrack(audio.getOutputFormat());mux.start();started=true;
                }else if(j>=0){
                    packet(audio,j,ai,a);idle=0;
                    if((ai.flags&BUFFER_FLAG_END_OF_STREAM)!=0)return;
                }else if(samples>=limit&&!end&&started)return;
            }
        }
        long lastUs;
        void drain(boolean end)throws IOException{
            if(end)video.signalEndOfInputStream();
            int idle=0;
            for(;;){
                int i=video.dequeueOutputBuffer(vi,end?10000:0);
                if(i==INFO_TRY_AGAIN_LATER){
                    if(!end)return;
                    if(++idle>500)throw new IOException("AVC timeout");
                }else if(i==INFO_OUTPUT_FORMAT_CHANGED){
                    v=mux.addTrack(video.getOutputFormat());
                    if(audio==null){mux.start();started=true;}
                    else pumpSound(250000,false);
                }else if(i>=0){
                    idle=0;
                    if(vi.size>0&&(vi.flags&BUFFER_FLAG_CODEC_CONFIG)==0){
                        lastUs=vi.presentationTimeUs;
                        if(audio!=null)pumpSound(lastUs,false);
                    }
                    packet(video,i,vi,v);
                    if((vi.flags&BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
            }
            if(frames<2)throw new IOException("Too short");
            if(audio!=null)pumpSound(lastUs+42000,true);
            mux.stop();finished=true;
        }
        @Override public void close(){
            if(input!=null)input.release();
            if(video!=null)video.release();
            if(audio!=null)audio.release();
            if(mux!=null)try{mux.release();}catch(Exception ignored){}
            if(sound!=null)try{sound.close();}catch(IOException ignored){}
        }
    }

    interface Progress { void set(int percent); }
    static void export(File dir,File output,int mode,Progress progress)throws Exception{
        Layout l=new Layout(new File(dir,"layout"));
        Rect c=l.cat,g=l.game;
        int w,h;
        Rect cat,game=null;
        if(mode==0){
            w=720;h=1280;
            int mid=even(h*(double)c.height()/c.width()/(c.height()/(double)c.width()+g.height()/(double)g.width()));
            cat=fit(c.width(),c.height(),new Rect(0,0,w,mid-2));
            game=fit(g.width(),g.height(),new Rect(0,mid+2,w,h));
            int start=(h-cat.height()-game.height()-4)/2;
            cat.offsetTo(cat.left,start);
            game.offsetTo(game.left,cat.bottom+4);
        }else{
            Rect main=mode==1?g:c;
            w=((main.width()+7)/8)*8;h=((main.height()+7)/8)*8;
            cat=new Rect(0,0,w,h);
            if(mode==1){
                game=cat;
                int cw=even(.30*w),ch=even(cw*c.height()/(double)c.width());
                if(ch>h*.42){ch=even(h*.42);cw=even(ch*c.width()/(double)c.height());}
                cat=new Rect(16,16,16+cw,16+ch);
            }
        }
        MediaExtractor reader=new MediaExtractor();
        Surface surface=null;MediaCodec decoder=null;
        try(Writer writer=new Writer();Stage stage=new Stage()){
            reader.setDataSource(new File(dir,"original.mp4").getPath());reader.selectTrack(0);
            MediaFormat format=reader.getTrackFormat(0);
            long duration=Math.max(1,format.getLong(MediaFormat.KEY_DURATION));
            writer.open(output,w,h,new File(dir,"game.pcm"));
            stage.open(writer.input);
            Semaphore available=new Semaphore(0);
            stage.source.setOnFrameAvailableListener(st->available.release(),new Handler(Looper.getMainLooper()));
            surface=new Surface(stage.source);
            decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            decoder.configure(format,surface,null,0);decoder.start();
            BufferInfo info=new BufferInfo();
            boolean sent=false;
            long last=SystemClock.elapsedRealtime();
            int percent=-1;
            RectF gameUV=l.uv(g),catUV=l.uv(c);
            for(;;){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                if(SystemClock.elapsedRealtime()-last>12000)throw new IOException("Decoder timeout");
                int i=sent?-1:decoder.dequeueInputBuffer(2000);
                if(i>=0){
                    int n=reader.readSampleData(decoder.getInputBuffer(i),0);
                    sent=n<0;
                    decoder.queueInputBuffer(i,0,Math.max(0,n),sent?0:reader.getSampleTime(),sent?BUFFER_FLAG_END_OF_STREAM:0);
                    if(!sent)reader.advance();
                }
                int j=decoder.dequeueOutputBuffer(info,5000);
                if(j<0)continue;
                boolean show=info.size>0;
                decoder.releaseOutputBuffer(j,show);
                if(show){
                    if(!available.tryAcquire(5,TimeUnit.SECONDS))throw new IOException("No frame");
                    stage.update();stage.begin(w,h);
                    if(mode==0)stage.ambient(w,h,l.w>l.h?catUV:FULL);
                    if(game!=null)stage.draw(game,gameUV,0,false,false);
                    if(mode==1)stage.border(cat);
                    stage.draw(cat,catUV,0,false,false);
                    writer.drain(false);
                    stage.present(info.presentationTimeUs*1000);
                    int p=(int)Math.min(99,info.presentationTimeUs*100/duration);
                    if(p>percent){percent=p;progress.set(p);}
                    last=SystemClock.elapsedRealtime();
                }
                if((info.flags&BUFFER_FLAG_END_OF_STREAM)!=0)break;
            }
            decoder.release();decoder=null;writer.drain(true);
        }finally{
            if(decoder!=null)decoder.release();
            if(surface!=null)surface.release();reader.release();
        }
    }
}
