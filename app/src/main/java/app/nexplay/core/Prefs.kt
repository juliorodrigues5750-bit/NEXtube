package app.nexplay.core
import android.content.Context
import android.content.SharedPreferences
class Prefs(c: Context) {
    val sp: SharedPreferences = c.applicationContext.getSharedPreferences("nexplay", 0)
    fun b(k: String, d: Boolean = false) = sp.getBoolean(k, d)
    fun i(k: String, d: Int) = sp.getInt(k, d)
    fun s(k: String, d: String = "") = sp.getString(k, d) ?: d
    fun set(k: String, v: Any) = sp.edit().apply {
        when (v) { is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); is String -> putString(k, v) }
    }.apply()
    var mode: String
        get() = s("mode")
        set(v) = set("mode", v)
    val music get() = mode == "music"
    val eco get() = b("eco")
    val animations get() = !eco && b("anim", true)
}
