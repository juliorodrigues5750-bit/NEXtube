package app.nexplay.core
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
data class Item(val id: String, val title: String, val by: String = "", val thumb: String = "", val duration: String = "") {
    fun json(): JSONObject = JSONObject().put("i", id).put("t", title).put("b", by).put("h", thumb).put("d", duration)
    companion object { fun of(o: JSONObject) = Item(o.getString("i"), o.getString("t"), o.optString("b"), o.optString("h"), o.optString("d")) }
}
class Store(c: Context) {
    private val p = Prefs(c)
    fun list(key: String): List<Item> = JSONArray(p.s(key, "[]")).let { a -> List(a.length()) { Item.of(a.getJSONObject(it)) } }
    fun save(key: String, items: List<Item>) = p.set(key, JSONArray(items.map { it.json() }).toString())
    fun addHistory(key: String, item: Item) = save(key, (listOf(item) + list(key).filter { it.id != item.id }).take(30))
    fun queries(kind: String): List<String> = JSONArray(p.s("q_$kind", "[]")).let { a -> List(a.length()) { a.getString(it) } }
    fun addQuery(kind: String, query: String) = p.set("q_$kind", JSONArray((listOf(query) + queries(kind).filter { !it.equals(query, true) }).take(8)).toString())
    fun clearTaste() = p.sp.edit().remove("q_video").remove("q_music").remove("feed_video").remove("feed_music").remove("videos").remove("songs").apply()
    fun playlists(): List<String> = JSONArray(p.s("playlists", "[]")).let { a -> List(a.length()) { a.getString(it) } }
    fun addToPlaylist(name: String, item: Item) {
        if (name !in playlists()) p.set("playlists", JSONArray(playlists() + name).toString())
        save("pl_$name", list("pl_$name").filter { it.id != item.id } + item)
    }
    fun deletePlaylist(name: String) {
        p.set("playlists", JSONArray(playlists() - name).toString())
        p.sp.edit().remove("pl_$name").apply()
    }
}
