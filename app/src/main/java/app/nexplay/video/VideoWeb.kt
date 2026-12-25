package app.nexplay.video
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class VideoWeb(context: Context, videoId: String, start: Int, autoplay: Boolean) : WebView(context) {
    init {
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webChromeClient = WebChromeClient()
        webViewClient = WebViewClient()
        val id = videoId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        val auto = if (autoplay) 1 else 0
        val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#p{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script><script>var p;function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
playerVars:{autoplay:$auto,start:$start,playsinline:1,rel:0,origin:'https://app.nexplay'}})}</script></body></html>"""
        loadDataWithBaseURL("https://app.nexplay", html, "text/html", "utf-8", null)
    }
    private fun js(code: String) = evaluateJavascript("if(window.p&&p.getPlayerState){$code}", null)
    fun toggle() = js("p.getPlayerState()==1?p.pauseVideo():p.playVideo()")
    fun pause() = js("p.pauseVideo()")
    fun seek(seconds: Int) = js("p.seekTo($seconds,true)")
    fun status(done: (position: Int, duration: Int) -> Unit) = evaluateJavascript("window.p&&p.getDuration?Math.floor(p.getCurrentTime())+','+Math.floor(p.getDuration()):''") {
        val v = it.trim('"').split(",").mapNotNull(String::toIntOrNull)
        if (v.size == 2) done(v[0], v[1])
    }
    fun release() {
        (parent as? ViewGroup)?.removeView(this)
        loadUrl("about:blank")
        destroy()
    }
}
