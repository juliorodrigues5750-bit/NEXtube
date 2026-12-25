package app.nexplay.core
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.URL
import java.util.concurrent.Executors
object Images {
    private val io = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    fun load(view: ImageView, url: String) {
        if (!url.startsWith("https://")) return
        view.tag = url
        val hit = cache.get(url)
        if (hit != null) { view.setImageBitmap(hit); return }
        io.execute {
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            val bmp = runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it, null, options) } }.getOrNull()
            if (bmp != null) {
                cache.put(url, bmp)
                main.post { if (view.tag == url) view.setImageBitmap(bmp) }
            }
        }
    }
    fun clear() = cache.evictAll()
}
