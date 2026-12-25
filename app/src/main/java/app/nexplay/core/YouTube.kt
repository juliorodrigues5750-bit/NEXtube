package app.nexplay.core
import android.net.Uri
import android.text.Html
import org.json.JSONObject
object YouTube {
    private const val BASE = "https://www.googleapis.com/youtube/v3/"
    fun search(key: String, query: String): List<Item> {
        val found = Net.json("${BASE}search?part=snippet&type=video&videoEmbeddable=true&maxResults=15&q=${Uri.encode(query)}&key=${Uri.encode(key)}").getJSONArray("items")
        val ids = (0 until found.length()).joinToString(",") { found.getJSONObject(it).getJSONObject("id").getString("videoId") }
        return if (ids.isEmpty()) emptyList() else parse(Net.json("${BASE}videos?part=snippet,contentDetails&id=$ids&key=${Uri.encode(key)}"))
    }
    fun popular(key: String): List<Item> = parse(Net.json("${BASE}videos?part=snippet,contentDetails&chart=mostPopular&regionCode=BR&maxResults=20&key=${Uri.encode(key)}"))
    private fun parse(o: JSONObject): List<Item> {
        val a = o.getJSONArray("items")
        return List(a.length()) {
            val v = a.getJSONObject(it)
            val s = v.getJSONObject("snippet")
            Item(v.getString("id"), text(s.getString("title")), text(s.getString("channelTitle")),
                s.getJSONObject("thumbnails").optJSONObject("medium")?.optString("url").orEmpty(),
                duration(v.optJSONObject("contentDetails")?.optString("duration").orEmpty()))
        }
    }
    private fun text(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
    private fun duration(iso: String): String {
        val m = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matchEntire(iso) ?: return ""
        val (h, min, sec) = m.destructured
        return clock((h.toIntOrNull() ?: 0) * 3600 + (min.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0))
    }
}
