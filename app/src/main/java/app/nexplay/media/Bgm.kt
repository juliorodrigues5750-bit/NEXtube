package app.nexplay.media
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import app.nexplay.core.Prefs
object Bgm {
    private val tracks = listOf("bgm/copper_and_linen.m4a", "bgm/open_window_morning.m4a")
    private var player: MediaPlayer? = null
    private var next = 0
    fun sync(c: Context, allowed: Boolean) {
        val prefs = Prefs(c)
        val p = player
        if (!allowed || !prefs.b("bgm", true)) { if (p?.isPlaying == true) p.pause(); return }
        val level = prefs.i("bgmvol", 12) / 100f
        if (p != null) p.setVolume(level, level)
        if (p?.isPlaying == true || (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive) return
        if (p != null) p.start() else load(c.applicationContext, level)
    }
    private fun load(c: Context, level: Float) {
        runCatching {
            val file = c.assets.openFd(tracks[next % tracks.size])
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(file.fileDescriptor, file.startOffset, file.length)
                setVolume(level, level)
                setOnCompletionListener { release(); next++ }
                prepare()
                start()
            }
            file.close()
        }
    }
    fun release() {
        player?.release()
        player = null
    }
}
