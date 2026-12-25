package app.nexplay.core
import android.content.Context
object Feed {
    private fun <T> mix(lists: List<List<T>>): List<T> = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    fun forYou(c: Context, music: Boolean, refresh: Boolean, done: (Result<List<Item>>) -> Unit) {
        val prefs = Prefs(c)
        val store = Store(c)
        val kind = if (music) "music" else "video"
        val taste = (store.queries(kind).take(3) + store.list(if (music) "songs" else "videos").map { it.by }.filter { it.isNotEmpty() && it != "Link" }.take(2)).distinct().take(3)
        val sign = "$kind|${taste.joinToString("|")}"
        val fresh = prefs.s("feed_sign_$kind") == sign && System.currentTimeMillis() - prefs.sp.getLong("feed_time_$kind", 0) < 3_600_000
        val cached = store.list("feed_$kind")
        if (!refresh && fresh && cached.isNotEmpty()) return done(Result.success(cached))
        val key = prefs.s("apikey")
        Net.run({
            val lists = taste.mapNotNull { q -> runCatching { if (music) Audius.search(q) else YouTube.search(key, q) }.getOrNull() }
            val base = if (music) Audius.trending() else YouTube.popular(key)
            mix(lists + listOf(base)).distinctBy { it.id }.take(30)
        }) { result ->
            result.onSuccess {
                store.save("feed_$kind", it)
                prefs.set("feed_sign_$kind", sign)
                prefs.sp.edit().putLong("feed_time_$kind", System.currentTimeMillis()).apply()
            }
            done(result)
        }
    }
}
