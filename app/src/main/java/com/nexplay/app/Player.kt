package com.nexplay.app

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Bundle
import android.util.Rational
import android.webkit.WebView

class Player : Activity() {
    private lateinit var web: WebView
    private fun pip() { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.setBackgroundColor(0xFF000000.toInt())
        setContentView(web)
        show(intent)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); show(i) }
    private fun show(i: Intent) {
        val id = i.getStringExtra("id")?.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (id == null) { finish(); return }
        val origin = "https://$packageName"
        val html = "<body style='margin:0;background:#000'><iframe width='100%' height='100%' frameborder='0' allow='autoplay; encrypted-media' referrerpolicy='strict-origin-when-cross-origin' src='https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&origin=$origin'></iframe></body>"
        web.loadDataWithBaseURL(origin, html, "text/html", "utf-8", null)
        if (i.getBooleanExtra("pip", false)) web.postDelayed({ if (!isFinishing) pip() }, 800)
    }
    override fun onUserLeaveHint() { if (prefs.getBoolean("pip", true)) pip() }
    // Saiu da tela sem PiP (ou fechou o PiP): encerra, sem reprodução oculta.
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }
    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
