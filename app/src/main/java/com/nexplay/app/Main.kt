package com.nexplay.app

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.LruCache
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val Context.prefs: SharedPreferences get() = getSharedPreferences("n", 0)
fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()
fun Context.round(color: Int, r: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

object Vault {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("nx", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("nx", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(c: Context, v: String) {
        val x = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        c.prefs.edit().putString("k", Base64.encodeToString(x.iv + x.doFinal(v.toByteArray()), 0)).apply()
    }
    fun load(c: Context): String? = try {
        val b = Base64.decode(c.prefs.getString("k", null)!!, 0)
        val x = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        String(x.doFinal(b, 12, b.size - 12))
    } catch (e: Exception) { null }
}

class Main : Activity() {
    private lateinit var box: LinearLayout
    private var home = true
    private val images = object : LruCache<String, Bitmap>(8 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    private val music get() = prefs.getString("mode", null) == "music"
    private val cats = listOf("Para você", "Memes", "Futebol", "Jogos", "Humor", "Entretenimento", "Tecnologia", "Música", "Esportes", "Notícias")

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        start()
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); start() }
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (home) finish() else start() }

    private fun page(title: String) {
        home = false
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(if (music) Color.rgb(24, 24, 28) else Color.BLACK); addView(box) })
        text(title, 24f)
    }
    private fun text(t: String, size: Float = 15f): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size; v.setTextColor(Color.WHITE); v.setPadding(0, dp(6), 0, dp(6))
        box.addView(v)
        return v
    }
    private fun button(t: String, parent: LinearLayout = box, f: () -> Unit): Button {
        val b = Button(this)
        b.text = t; b.isAllCaps = false; b.setTextColor(Color.WHITE); b.background = round(Color.rgb(48, 48, 52)); b.setOnClickListener { f() }
        parent.addView(b, LinearLayout.LayoutParams(if (parent === box) -1 else -2, -2).apply { setMargins(0, dp(4), dp(8), dp(4)) })
        return b
    }
    private fun row(): LinearLayout {
        val r = LinearLayout(this)
        box.addView(HorizontalScrollView(this).apply { addView(r) })
        return r
    }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
    private fun open(u: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))

    private fun start() {
        if (prefs.getString("mode", null) == null) {
            page("Bem-vindo ao NEXPLAY")
            text("Descubra conteúdos, encontre suas músicas e continue aproveitando tudo enquanto utiliza outros aplicativos.")
            button("Modo Normal: vídeos") { setMode("video") }
            button("Modo Música: seus arquivos de áudio") { setMode("music") }
        } else if (music) musicHome() else videoHome()
    }
    private fun setMode(m: String) {
        stopService(Intent(this, Music::class.java)); stopService(Intent(this, Bubble::class.java))
        prefs.edit().putString("mode", m).apply()
        if (m == "video" && !prefs.contains("interests")) interests() else start()
    }
    private fun interests() {
        page("Seus interesses")
        val chosen = prefs.getStringSet("interests", setOf("Memes", "Futebol", "Jogos", "Humor", "Entretenimento"))!!.toMutableSet()
        cats.drop(1).forEach { c ->
            val check = CheckBox(this)
            check.text = c; check.setTextColor(Color.WHITE); check.isChecked = c in chosen
            check.setOnCheckedChangeListener { _, on -> if (on) chosen.add(c) else chosen.remove(c) }
            box.addView(check)
        }
        button("Continuar") { prefs.edit().putStringSet("interests", chosen).apply(); start() }
    }
    private fun header() {
        val r = row()
        button("⚙ Configurações", r) { settings() }
        button("Bolinha flutuante", r) { bubble() }
    }
    private fun searchBar(go: (String) -> Unit) {
        val e = EditText(this)
        e.hint = "🔍 Pesquisar"; e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY); e.isSingleLine = true; e.imeOptions = 3
        e.setOnEditorActionListener { _, _, _ -> if (e.text.isNotBlank()) go(e.text.toString().trim()); true }
        box.addView(e)
    }
    private fun bubble() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Autorize a sobreposição e toque novamente.")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else startForegroundService(Intent(this, Bubble::class.java))
    }

    private fun videoHome() {
        page("NEXPLAY"); home = true
        header()
        searchBar { search(it) }
        val history = prefs.getString("history", "")!!.split('\n').filter { it.isNotBlank() }
        if (history.isNotEmpty()) {
            val h = row()
            history.forEach { q -> button(q, h) { search(q) } }
        }
        val r = row()
        cats.forEach { c -> button(c, r) { prefs.edit().putInt("c_$c", prefs.getInt("c_$c", 0) + 1).apply(); feed(c) } }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        button("Atualizar feed") { load(list, forYou(), "", true) }
        box.addView(list)
        load(list, forYou(), "", false)
    }
    // Regra local: os 3 interesses mais acessados + última pesquisa.
    private fun forYou(): String {
        val top = prefs.getStringSet("interests", setOf("Memes", "Futebol", "Jogos"))!!.sortedByDescending { prefs.getInt("c_$it", 0) }.take(3)
        return (top + prefs.getString("history", "")!!.substringBefore('\n')).filter { it.isNotBlank() }.joinToString("|").ifBlank { "vídeos populares" }
    }
    private fun feed(c: String) {
        page(c); button("Voltar") { start() }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(list)
        load(list, if (c == "Para você") forYou() else c, "", false)
    }
    private fun search(q: String) {
        val h = (listOf(q) + prefs.getString("history", "")!!.split('\n')).filter { it.isNotBlank() }.distinct().take(8)
        prefs.edit().putString("history", h.joinToString("\n")).apply()
        feed(q)
    }

    private fun api(path: String, key: String): Pair<Int, String> {
        val c = URL("https://www.googleapis.com/youtube/v3/$path").openConnection() as HttpURLConnection
        c.setRequestProperty("X-goog-api-key", key)
        c.connectTimeout = 10000; c.readTimeout = 10000
        try {
            val code = c.responseCode
            val stream = if (code == 200) c.inputStream else c.errorStream
            return Pair(code, stream.bufferedReader().readText())
        } finally { c.disconnect() }
    }
    private fun problem(code: Int, body: String) = when {
        body.contains("quota", true) -> "Limite de utilização atingido."
        body.contains("accessNotConfigured") || body.contains("SERVICE_DISABLED") -> "API não ativada."
        body.contains("API_KEY_INVALID") || body.contains("keyInvalid") || body.contains("API key not valid") -> "Chave inválida."
        else -> "Erro da API ($code). Verifique as restrições da chave."
    }

    private fun load(list: LinearLayout, q: String, token: String, force: Boolean) {
        val key = Vault.load(this)
        if (token.isEmpty()) list.removeAllViews()
        if (key == null) { button("Feed e pesquisa precisam de uma API Key. Configurar", list) { apiScreen() }; return }
        val status = TextView(this)
        status.text = "Carregando…"; status.setTextColor(Color.GRAY)
        list.addView(status)
        val cache = getSharedPreferences("cache", 0)
        val id = "$q#$token"
        Thread {
            try {
                var body = cache.getString(id, null)
                if (force || body == null || System.currentTimeMillis() - cache.getLong("t$id", 0) > 6 * 3600000) {
                    val (code, b) = api("search?part=snippet&type=video&videoEmbeddable=true&maxResults=12&regionCode=BR&pageToken=$token&q=" + URLEncoder.encode(q, "UTF-8"), key)
                    if (code != 200) { runOnUiThread { status.text = problem(code, b) }; return@Thread }
                    if (cache.all.size > 40) cache.edit().clear().apply()
                    cache.edit().putString(id, b).putLong("t$id", System.currentTimeMillis()).apply()
                    body = b
                }
                val json = JSONObject(body!!)
                runOnUiThread { list.removeView(status); cards(list, q, json) }
            } catch (e: java.io.IOException) { runOnUiThread { status.text = "Sem conexão com a internet." } }
            catch (e: Exception) { runOnUiThread { status.text = "Não foi possível carregar." } }
        }.start()
    }
    private fun cards(list: LinearLayout, q: String, json: JSONObject) {
        val items = json.optJSONArray("items") ?: JSONArray()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val video = o.getJSONObject("id").optString("videoId")
            val s = o.getJSONObject("snippet")
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL; card.background = round(Color.rgb(28, 28, 30)); card.setPadding(dp(8), dp(8), dp(8), dp(8))
            card.setOnClickListener { play(video) }
            val img = ImageView(this)
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            card.addView(img, -1, dp(190))
            val info = TextView(this)
            info.text = android.text.Html.fromHtml(s.getString("title"), 0).toString() + "\n" + s.getString("channelTitle") + " · " + s.optString("publishedAt").take(10)
            info.setTextColor(Color.WHITE)
            card.addView(info)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(8), 0, dp(8)) })
            thumb(img, s.getJSONObject("thumbnails").getJSONObject("medium").getString("url"))
        }
        val next = json.optString("nextPageToken")
        if (next.isNotEmpty()) {
            lateinit var more: Button
            more = button("Carregar mais", list) { list.removeView(more); load(list, q, next, false) }
        }
    }
    private fun thumb(v: ImageView, url: String) {
        val cached = images.get(url)
        if (cached != null) { v.setImageBitmap(cached); return }
        Thread {
            try {
                val b = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                if (b != null) { images.put(url, b); runOnUiThread { v.setImageBitmap(b) } }
            } catch (_: Exception) {}
        }.start()
    }
    private fun play(id: String) {
        stopService(Intent(this, Music::class.java))
        prefs.edit().putString("last", id).apply()
        startActivity(Intent(this, Player::class.java).putExtra("id", id))
    }

    private fun tracks() = prefs.getString("tracks", "")!!.split('\n').filter { it.isNotBlank() }
    private fun name(u: String): String = try {
        contentResolver.query(Uri.parse(u), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }
    } catch (e: Exception) { "Arquivo indisponível" }
    private fun musicHome() {
        page("NEXPLAY Música"); home = true
        header()
        button("Adicionar músicas do aparelho") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 2)
        }
        button("Tocando agora") { nowPlaying() }
        val names = tracks().map { name(it) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun show(filter: String) {
            list.removeAllViews()
            names.forEachIndexed { i, n ->
                if (n.contains(filter, true)) button(n, list) { startForegroundService(Intent(this, Music::class.java).setAction("play").putExtra("index", i)); nowPlaying() }
            }
        }
        searchBar { show(it) }
        box.addView(list); show("")
    }
    private fun nowPlaying() {
        page("Tocando agora"); button("Voltar") { start() }
        text("♫", 96f)
        val name = text("", 18f)
        val time = text("")
        val bar = SeekBar(this)
        box.addView(bar)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) Music.instance?.seek(p) }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        val r = row()
        button("⏮", r) { Music.instance?.skip(-1) }
        button("⏯", r) { Music.instance?.toggle() }
        button("⏭", r) { Music.instance?.skip(1) }
        button("Aleatório", r) { Music.instance?.let { it.shuffle = !it.shuffle; toast(if (it.shuffle) "Aleatório ligado" else "Aleatório desligado") } }
        button("Repetir", r) { Music.instance?.let { it.repeat = !it.repeat; toast(if (it.repeat) "Repetição ligada" else "Repetição desligada") } }
        name.post(object : Runnable {
            override fun run() {
                if (!name.isAttachedToWindow) return
                val m = Music.instance
                if (m != null) { name.text = m.title; bar.max = m.duration; bar.progress = m.position; time.text = m.time() }
                name.postDelayed(this, 1000)
            }
        })
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != 2 || resultCode != RESULT_OK || data == null) return
        val clip = data.clipData
        val uris = if (clip != null) (0 until clip.itemCount).map { clip.getItemAt(it).uri } else listOfNotNull(data.data)
        uris.forEach { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.edit().putString("tracks", (tracks() + uris.map { it.toString() }).distinct().joinToString("\n")).apply()
        start()
    }

    private fun settings() {
        page("Configurações"); button("Voltar") { start() }
        button(if (music) "Mudar para Modo Normal" else "Mudar para Modo Música") {
            AlertDialog.Builder(this).setMessage("A reprodução atual será encerrada.")
                .setPositiveButton("Mudar") { _, _ -> setMode(if (music) "video" else "music") }.setNegativeButton("Cancelar", null).show()
        }
        button("Interesses") { interests() }
        button("Configurar integração com YouTube") { apiScreen() }
        button("PiP automático: " + if (prefs.getBoolean("pip", true)) "ligado" else "desligado") { prefs.edit().putBoolean("pip", !prefs.getBoolean("pip", true)).apply(); settings() }
        button("Tamanho da bolinha: ${prefs.getInt("size", 56)}") { prefs.edit().putInt("size", if (prefs.getInt("size", 56) >= 72) 40 else prefs.getInt("size", 56) + 16).apply(); stopService(Intent(this, Bubble::class.java)); settings() }
        button("Fechar bolinha") { stopService(Intent(this, Bubble::class.java)) }
        button("Limpar histórico e cache") { prefs.edit().remove("history").apply(); getSharedPreferences("cache", 0).edit().clear().apply(); toast("Limpo") }
        text("Versão 0.1. Histórico e preferências ficam só no aparelho. Vídeos usam o player oficial do YouTube.")
    }
    private fun apiScreen() {
        page("Configurar integração com YouTube"); button("Voltar") { start() }
        text("1. Entre com sua conta Google.")
        button("Abrir Google Cloud Console") { open("https://console.cloud.google.com/") }
        text("2. Crie um projeto chamado NEXPLAY e confirme.")
        text("3. Abra a página abaixo (YouTube Data API v3) e toque em Ativar.")
        button("Ativar a API") { open("https://console.cloud.google.com/apis/library/youtube.googleapis.com") }
        text("4. Em Credenciais, toque em Criar credenciais > Chave de API e copie.")
        button("Abrir Credenciais") { open("https://console.cloud.google.com/apis/credentials") }
        text("5. Em Restrições de API, escolha só YouTube Data API v3 e acompanhe as cotas. Uma chave usada em um app nunca é totalmente secreta.")
        text("6. Cole a chave:")
        val e = EditText(this)
        e.setTextColor(Color.WHITE); e.inputType = 0x81
        box.addView(e)
        val state = text(if (Vault.load(this) != null) "Há uma chave salva." else "Nenhuma chave salva.")
        button("Salvar chave") { if (e.text.isNotBlank()) { Vault.save(this, e.text.toString().trim()); e.setText(""); state.text = "Chave salva. Agora teste." } }
        button("Testar conexão") {
            val key = Vault.load(this)
            if (key == null) state.text = "Salve uma chave primeiro." else {
                state.text = "Testando…"
                Thread {
                    val msg = try {
                        val (code, b) = api("videos?part=id&chart=mostPopular&maxResults=1", key)
                        if (code == 200) "Conexão funcionando. YouTube conectado com sucesso!" else problem(code, b)
                    } catch (x: Exception) { "Sem conexão com a internet." }
                    runOnUiThread { state.text = msg }
                }.start()
            }
        }
        button("Remover chave") { prefs.edit().remove("k").apply(); state.text = "Chave removida." }
    }
}
