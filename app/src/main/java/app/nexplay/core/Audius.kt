package app.nexplay.core
import android.net.Uri
import org.json.JSONObject
object Audius {
    private const val BASE = "https://api.audius.co/v1/tracks"
    private const val APP = "app_name=NEXPLAY"
    fun search(query: String) = parse(Net.json("$BASE/search?query=${Uri.encode(query)}&$APP"))
    fun trending() = parse(Net.json("$BASE/trending?$APP"))
    private fun parse(o: JSONObject): List<Item> {
        val a = o.getJSONArray("data")
        return (0 until minOf(a.length(), 20)).map {
            val t = a.getJSONObject(it)
            Item("$BASE/${t.getString("id")}/stream?$APP", t.getString("title"), t.optJSONObject("user")?.optString("name").orEmpty(),
                t.optJSONObject("artwork")?.optString("150x150").orEmpty(), clock(t.optInt("duration")))
        }
    }
}
