package studio.miaopu.play;
import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;

public final class PlayActivity extends Activity {
    private WebView game; private Studio studio;
    private void immerse() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        immerse();
        game = new WebView(this);
        game.setBackgroundColor(0xffeed3b1);
        game.setOverScrollMode(View.OVER_SCROLL_NEVER);
        game.setLongClickable(false);
        game.setHapticFeedbackEnabled(false);
        game.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) {return true;} });
        WebSettings settings = game.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUserAgentString(settings.getUserAgentString()+" MiaopuApp");
        game.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView view, String title) {
                view.setKeepScreenOn("喵扑 · 追逐中".equals(title));
            }
        });
        studio=new Studio(this,game);
        game.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v,String url){
                if("file:///android_asset/index.html".equals(url)) studio.inject();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return true;
            }
        });
        setContentView(studio.root);
        game.loadUrl("file:///android_asset/index.html");
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(focus) immerse();
    }
    @Override public void onBackPressed() {
        game.evaluateJavascript("window.backGame && window.backGame()", new android.webkit.ValueCallback<String>() { public void onReceiveValue(String result) {
            if (!"true".equals(result)) finish(); }
        });
    }
    @Override protected void onPause() {
        game.evaluateJavascript("window.sleepGame && window.sleepGame()",null);
        studio.pause();game.onPause();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        game.onResume();studio.resume();
        immerse();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==111)studio.allowed(results.length>0 && results[0]==0);
    }
    @Override protected void onActivityResult(int code,int status,android.content.Intent data){
        super.onActivityResult(code,status,data);
        if(code==112){
            if(status==RESULT_OK && data!=null && data.getData()!=null)studio.export(data.getData());
            else studio.run("done('已取消，原片仍保留',false)");
        }
    }
    @Override protected void onDestroy() {
        studio.destroy();game.destroy();
        super.onDestroy();
    }
}

