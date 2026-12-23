package studio.miaopu.play;

import android.graphics.*;
import android.opengl.*;
import android.view.Surface;
import java.nio.*;
import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;

// All coordinates here use the top left of the displayed picture as their origin.
// A single EGL context samples camera/decoder surfaces and PixelCopy bitmaps.
final class Stage implements AutoCloseable {
    private EGLDisplay display;
    private EGLContext context;
    private EGLConfig config;
    private EGLSurface target;
    private int ext, flat, external, image, backdrop, height;
    private static final RectF FLIPPED=new RectF(0,1,1,0);
    private final float[] transform = new float[16], identity = new float[16];
    private final FloatBuffer coords = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final FloatBuffer corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static final int OES = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    SurfaceTexture source;

    void open(Surface output) {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        check(eglInitialize(display,new int[2],0,new int[2],0));
        EGLConfig[] configs = new EGLConfig[1];
        int[] attributes = {EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,
            EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
            0x3142,1,EGL_NONE}; // EGL_RECORDABLE_ANDROID
        check(eglChooseConfig(display,attributes,0,configs,0,1,new int[1],0) && configs[0]!=null);
        config=configs[0];
        context=eglCreateContext(display,config,EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        redirect(output);
        android.opengl.Matrix.setIdentityM(identity,0);
        corners.put(new float[]{-1,1, -1,-1, 1,1, 1,-1}).rewind();
        ext=program(true); flat=program(false);
        external=texture(OES); image=texture(GL_TEXTURE_2D);
        source=new SurfaceTexture(external);
    }
    private void check(boolean ok) {
        if(!ok) throw new IllegalStateException("EGL "+Integer.toHexString(eglGetError()));
    }
    void redirect(Surface s) {
        EGLSurface old=target;
        target=eglCreateWindowSurface(display,config,s,new int[]{EGL_NONE},0);
        check(eglMakeCurrent(display,target,target,context));
        if(old!=null)eglDestroySurface(display,old);
    }
    private int texture(int kind) {
        int[] id=new int[1];glGenTextures(1,id,0);glBindTexture(kind,id[0]);
        glTexParameteri(kind,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(kind,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(kind,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(kind,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        return id[0];
    }
    private int shader(int kind,String text) {
        int s=glCreateShader(kind);glShaderSource(s,text);glCompileShader(s);
        int[] ok=new int[1];glGetShaderiv(s,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetShaderInfoLog(s));return s;
    }
    private int program(boolean oes) {
        int p=glCreateProgram();
        int v=shader(GL_VERTEX_SHADER,"attribute vec2 a,b; uniform mat4 m; varying vec2 uv; void main(){gl_Position=vec4(a,0.,1.);uv=(m*vec4(b,0.,1.)).xy;}");
        int f=shader(GL_FRAGMENT_SHADER,(oes?"#extension GL_OES_EGL_image_external : require\n":"")
            +"precision mediump float; varying vec2 uv; uniform "+(oes?"samplerExternalOES":"sampler2D")
            +" tex; void main(){gl_FragColor=texture2D(tex,uv);}");
        glAttachShader(p,v);glAttachShader(p,f);glBindAttribLocation(p,0,"a");glBindAttribLocation(p,1,"b");
        glLinkProgram(p);glDeleteShader(v);glDeleteShader(f);
        int[] ok=new int[1];glGetProgramiv(p,GL_LINK_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetProgramInfoLog(p));return p;
    }
    void update() { source.updateTexImage(); source.getTransformMatrix(transform); }
    void upload(Bitmap b) {
        glBindTexture(GL_TEXTURE_2D,image);GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);
    }
    void begin(int w,int h){
        height=h;glClearColor(.065f,.16f,.15f,1);glClear(GL_COLOR_BUFFER_BIT);
    }
    // Sample the recording into a tiny texture, then enlarge it with bilinear
    // interpolation to fill unused space without cropping ears, paws or toys.
    void ambient(int w,int h,RectF area){
        if(backdrop==0){
            int[] id=new int[1];
            glGenFramebuffers(1,id,0);backdrop=id[0];
            glBindFramebuffer(GL_FRAMEBUFFER,backdrop);
            glBindTexture(GL_TEXTURE_2D,image);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,6,10,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,image,0);
        }else glBindFramebuffer(GL_FRAMEBUFFER,backdrop);
        height=10;
        draw(new Rect(0,0,6,10),area,0,false,false);
        glBindFramebuffer(GL_FRAMEBUFFER,0);height=h;
        glEnable(GL_BLEND);
        glBlendColor(.45f,.45f,.45f,1);
        glBlendFunc(GL_CONSTANT_COLOR,GL_ONE_MINUS_CONSTANT_COLOR);
        draw(new Rect(0,0,w,h),FLIPPED,0,false,true);
        glDisable(GL_BLEND);
    }
    void border(Rect r){
        glEnable(GL_SCISSOR_TEST);glScissor(r.left-3,height-r.bottom-3,r.width()+6,r.height()+6);
        glClearColor(1,.975f,.9f,1);glClear(GL_COLOR_BUFFER_BIT);glDisable(GL_SCISSOR_TEST);
    }
    void draw(Rect dest, RectF area, int rotation, boolean mirror, boolean bitmap) {
        int p=bitmap?flat:ext;
        glViewport(dest.left,height-dest.bottom,dest.width(),dest.height());
        glUseProgram(p);
        if(bitmap) glBindTexture(GL_TEXTURE_2D,image);else glBindTexture(OES,external);
        coords.clear();
        for(int i=0;i<4;i++){
            float x=i/2,y=i%2;
            if(mirror)x=1-x;
            for(int j=0;j<rotation;j+=90){float temp=x;x=y;y=1-temp;}
            x=area.left+area.width()*x;y=area.top+area.height()*y;
            coords.put(x).put(bitmap?y:1-y);
        }
        coords.rewind();
        glUniformMatrix4fv(glGetUniformLocation(p,"m"),1,false,bitmap?identity:transform,0);
        glEnableVertexAttribArray(0);glEnableVertexAttribArray(1);
        glVertexAttribPointer(0,2,GL_FLOAT,false,0,corners);
        glVertexAttribPointer(1,2,GL_FLOAT,false,0,coords);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    }
    void present(long nanos){
        if(nanos>=0) EGLExt.eglPresentationTimeANDROID(display,target,nanos);
        check(eglSwapBuffers(display,target));
    }
    @Override public void close(){
        if(source!=null)source.release();
        if(display!=null){
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(target!=null)eglDestroySurface(display,target);
            if(context!=null)eglDestroyContext(display,context);
            eglReleaseThread();eglTerminate(display);
        }
    }
}
