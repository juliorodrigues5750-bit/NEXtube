package app.nexplay.ui
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import app.nexplay.core.Audius
import app.nexplay.core.Feed
import app.nexplay.core.Item
import app.nexplay.core.Net
import app.nexplay.core.Prefs
import app.nexplay.core.Store
import app.nexplay.core.YouTube
import app.nexplay.overlay.BubbleService
import app.nexplay.video.PipActivity
import app.nexplay.video.VideoWeb
import app.nexplay.media.Bgm
import app.nexplay.media.PlaybackService
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var store: Store
    private lateinit var ui: Ui
    private lateinit var content: LinearLayout
    private lateinit var playerBox: LinearLayout
    private lateinit var searchBox: EditText
    private var web: VideoWeb? = null
    private var music: MusicView? = null
    private var tab = 0
    private var request = 0
    private val main = Handler(Looper.getMainLooper())
    private var tick: Runnable? = null
    private var askedMode = false
    private var wantsSearch = false
    private var internal = false
    private var overlay: View? = null
    private var bigPlayer: MusicView? = null
    private lateinit var screen: FrameLayout
    private var theme0 = false
    private val ambience = object : Runnable {
        override fun run() {
            Bgm.sync(this@MainActivity, web == null && !PipActivity.active && PlaybackService.active?.isPlaying != true)
            main.postDelayed(this, 700)
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        wantsSearch = intent.getBooleanExtra("search", false)
    }
    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        if (theme0 != isLight(this)) { recreate(); return }
        main.post(ambience)
        if (wantsSearch) { wantsSearch = false; focusSearch() }
    }
    override fun onPause() {
        main.removeCallbacks(ambience)
        Bgm.sync(this, false)
        super.onPause()
    }
    override fun onDestroy() {
        Bgm.release()
        super.onDestroy()
    }
    @Deprecated("back")
    override fun onBackPressed() {
        if (overlay != null) closePlayer() else if (tab != 0) { tab = 0; build() } else moveTaskToBack(true)
    }
    private fun focusSearch() {
        if (!::searchBox.isInitialized) return
        closePlayer()
        searchBox.requestFocus()
        searchBox.postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(searchBox, InputMethodManager.SHOW_IMPLICIT) }, 250)
    }
    private fun openPlayer() {
        if (overlay != null) return
        val page = ui.column(16).apply { background = ui.backdrop(); fitsSystemWindows = true; isClickable = true }
        val bar = ui.row()
        bar.addView(ui.button("⌂ Início") { closePlayer(); if (tab != 0) { tab = 0; build() } })
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(ui.button("🔍") { focusSearch() })
        page.addView(bar)
        val big = MusicView(ui, true)
        bigPlayer = big
        page.addView(ScrollView(this).apply { addView(ui.gap(big.view, 12)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        overlay = page
        screen.addView(page)
        if (prefs.animations) {
            page.translationY = resources.displayMetrics.heightPixels.toFloat()
            page.animate().translationY(0f).setDuration(320).setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }
    private fun closePlayer() {
        val page = overlay ?: return
        overlay = null
        bigPlayer?.release()
        bigPlayer = null
        if (prefs.animations) page.animate().translationY(screen.height.toFloat()).setDuration(220).withEndAction { screen.removeView(page) }.start()
        else screen.removeView(page)
    }
    override fun onCreate(state: Bundle?) {
        applyTheme()
        super.onCreate(state)
        prefs = Prefs(this)
        store = Store(this)
        tab = state?.getInt("tab") ?: 0
        if (prefs.b("showTutorial")) { tab = 2; prefs.set("showTutorial", false) }
        wantsSearch = intent.getBooleanExtra("search", false)
        if (!prefs.b("onboarded")) { startActivity(Intent(this, OnboardingActivity::class.java)); finish(); return }
        if (state == null && prefs.b("autobubble") && Settings.canDrawOverlays(this)) BubbleService.start(this)
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }
    override fun onStart() {
        super.onStart()
        internal = false
        if (isFinishing) return
        if (!prefs.b("lastmode", true) && !askedMode) {
            askedMode = true
            AlertDialog.Builder(this).setTitle("Qual modo?").setItems(arrayOf("Normal", "Música")) { _, i -> prefs.mode = if (i == 0) "normal" else "music"; build() }
                .setOnCancelListener { build() }.show()
        } else build()
    }
    private fun build() {
        release()
        ui = Ui(this)
        theme0 = ui.light
        val root = ui.column().apply { fitsSystemWindows = true }
        val top = ui.row().apply { setPadding(ui.px(16), ui.px(10), ui.px(12), 0) }
        top.addView(ui.text("NEXPLAY", 23f).apply { letterSpacing = .06f; paint.isFakeBoldText = true }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!prefs.music) top.addView(ui.button("⧉ PiP") { float() })
        top.addView(ui.button("● Bolinha") { enableBubble(this) }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.px(6) } })
        root.addView(top)
        val modes = ui.row().apply { setPadding(ui.px(11), 0, ui.px(11), 0) }
        listOf("normal" to "▶ Vídeo", "music" to "♫ Música").forEach { (mode, name) ->
            modes.addView(ui.gap(ui.button(name, prefs.mode == mode) {
                if (prefs.mode != mode) { prefs.mode = mode; BubbleService.videoId = ""; if (BubbleService.running) BubbleService.start(this); tab = 0; build() }
            }, 8, 1f))
        }
        root.addView(modes)
        searchBox = ui.input(if (prefs.music) "🔍 Buscar música ou artista" else "🔍 Pesquisar vídeos")
        searchBox.imeOptions = EditorInfo.IME_ACTION_SEARCH
        searchBox.setOnEditorActionListener { _, _, _ -> search(searchBox.text.toString()); true }
        root.addView(ui.gap(searchBox).apply { (layoutParams as LinearLayout.LayoutParams).setMargins(ui.px(14), ui.px(8), ui.px(14), 0) })
        playerBox = ui.column()
        content = ui.column(11)
        root.addView(playerBox)
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (prefs.music) {
            val mini = MusicView(ui, false) { openPlayer() }
            music = mini
            root.addView(ui.gap(mini.view, 4))
        }
        val nav = ui.row().apply { setPadding(ui.px(8), ui.px(2), ui.px(8), ui.px(8)) }
        listOf("⌂\nInício", "≡\nBiblioteca", "?\nTutorial", "⚙\nAjustes").forEachIndexed { i, name ->
            nav.addView(ui.gap(ui.button(name, i == tab) {
                if (i == 3) { internal = true; startActivity(Intent(this, SettingsActivity::class.java)) } else { tab = i; build() }
            }.apply { textSize = 11f; setPadding(ui.px(2), ui.px(4), ui.px(2), ui.px(4)) }, 4, 1f))
        }
        root.addView(nav)
        screen = FrameLayout(this).apply { background = ui.backdrop(); addView(root) }
        setContentView(screen)
        show()
        ui.enter(content)
        if (!prefs.music && !PipActivity.active && BubbleService.videoId.isNotEmpty()) showVideo(false)
    }
    private fun show() {
        request++
        content.removeAllViews()
        when (tab) { 1 -> library(); 2 -> tutorial(); else -> home() }
    }
    private fun section(t: String) = content.addView(ui.gap(ui.text(t, 18f), 14))
    private fun note(t: String) = content.addView(ui.text(t, 14f, ui.dim))
    private fun button(t: String, action: () -> Unit) = content.addView(ui.gap(ui.button(t) { action() }))
    private fun thumbs() = !prefs.eco && prefs.b("thumbs", true)
    private fun video(item: Item) = content.addView(ui.videoCard(item, thumbs()) { play(item) })
    private fun grid(list: List<Item>) = content.addView(ui.coverGrid(list, thumbs(), { addToPlaylist(it) }) { playSong(list, it) })
    private fun playSong(list: List<Item>, i: Int) { if (music?.play(list, i) != true) toast("Player iniciando, toque de novo") else openPlayer() }
    private fun song(list: List<Item>, i: Int) = content.addView(ui.itemRow(list[i], thumbs(), false, { addToPlaylist(list[i]) }) { playSong(list, i) })
    private fun mine() {
        section("Meus MP3")
        val list = store.list("mine")
        list.forEachIndexed { i, item -> content.addView(ui.itemRow(item, true, false, { editMine(item) }) { playSong(list, i) }) }
        button("+ Escolher um MP3 do celular") {
            internal = true
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 9)
        }
        if (list.isNotEmpty()) note("Segure para renomear, remover ou pôr em playlist.")
    }
    private fun editMine(item: Item) {
        AlertDialog.Builder(this).setTitle(item.title).setItems(arrayOf("Renomear", "Remover", "Adicionar a playlist")) { _, i ->
            when (i) {
                0 -> askText("Novo nome", item.title) { name -> store.save("mine", store.list("mine").map { if (it.id == item.id) it.copy(title = name) else it }); show() }
                1 -> { store.save("mine", store.list("mine").filter { it.id != item.id }); show() }
                else -> addToPlaylist(item)
            }
        }.show()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (requestCode != 9 || resultCode != RESULT_OK || uri == null) return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val file = runCatching { contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()
        askText("Nome da música", file?.substringBeforeLast('.') ?: "Minha música") { name ->
            store.save("mine", store.list("mine").filter { it.id != uri.toString() } + Item(uri.toString(), name, "Meu MP3"))
            show()
        }
    }
    private fun chips() {
        val queries = store.queries(if (prefs.music) "music" else "video")
        val line = ui.row()
        line.addView(ui.button("✦ Para você") { searchBox.setText(""); show() })
        queries.forEach { q -> line.addView(ui.button(q) { searchBox.setText(q); search(q) }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = ui.px(6) } }) }
        content.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(line) })
    }
    private fun home() {
        chips()
        if (prefs.music && store.list("mine").isNotEmpty()) mine()
        if (!prefs.music && prefs.s("apikey").isEmpty()) {
            section("Falta um passo")
            note("Para ver vídeos, coloque sua chave gratuita do YouTube.")
            button("Ver o tutorial") { tab = 2; build() }
            return
        }
        val status = ui.text("Montando sua página…", 14f, ui.dim)
        content.addView(status)
        val mine = ++request
        fun load(refresh: Boolean): Unit = Feed.forYou(this, prefs.music, refresh) { result ->
            if (mine != request) return@forYou
            content.removeView(status)
            result.onSuccess { list ->
                section("Para você")
                if (prefs.music) grid(list) else list.forEach { video(it) }
                button("↻ Atualizar") { request++; content.removeAllViews(); chips(); content.addView(status); status.text = "Atualizando…"; load(true) }
            }.onFailure {
                note("Não carregou: ${it.message}")
                button("Tentar de novo") { show() }
            }
        }
        load(false)
    }
    private fun search(text: String) {
        val query = text.trim()
        if (query.isEmpty()) return
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(searchBox.windowToken, 0)
        val isMusic = prefs.music
        val key = prefs.s("apikey")
        if (!isMusic && key.isEmpty()) { tab = 2; build(); return }
        if (tab != 0) { tab = 0; build(); searchBox.setText(query) }
        store.addQuery(if (isMusic) "music" else "video", query)
        content.removeAllViews()
        chips()
        if (isMusic) {
            val local = deviceSongs().filter { it.title.contains(query, true) || it.by.contains(query, true) }
            if (local.isNotEmpty()) { section("No aparelho"); local.indices.take(20).forEach { song(local, it) } }
        }
        val status = ui.text("Buscando…", 14f, ui.dim)
        content.addView(status)
        val mine = ++request
        Net.run({ if (isMusic) Audius.search(query) else YouTube.search(key, query) }) { result ->
            if (mine != request) return@run
            content.removeView(status)
            result.onSuccess { list ->
                section(if (isMusic) "Online (Audius)" else "Resultados")
                if (list.isEmpty()) note("Nada encontrado.")
                if (isMusic) grid(list) else list.forEach { video(it) }
            }.onFailure { note("Falha na busca: ${it.message}") }
            if (isMusic) button("Não achou? Abrir no YouTube") { open("https://www.youtube.com/results?search_query=${Uri.encode(query)}") }
        }
    }
    private fun library() {
        if (prefs.music) {
            mine()
            section("Playlists")
            val names = store.playlists()
            if (names.isEmpty()) note("Segure uma música para adicionar a uma playlist.")
            names.forEach { name -> button("≡  $name (${store.list("pl_$name").size})") { showPlaylist(name) } }
            button("Ver fila de reprodução") { showQueue() }
            button("Tocar um link de áudio (https)") { askText("Link direto do áudio") { url ->
                if (!url.startsWith("https://")) toast("Use um link https")
                else playSong(listOf(Item(url, Uri.parse(url).lastPathSegment ?: url, "Link")), 0)
            } }
            val history = store.list("songs")
            if (history.isNotEmpty()) { section("Histórico"); history.indices.take(10).forEach { song(history, it) } }
            section("No aparelho")
            if (checkSelfPermission(audioPermission()) != PackageManager.PERMISSION_GRANTED) button("Permitir acesso às músicas") { requestPermissions(arrayOf(audioPermission()), 2) }
            else {
                val songs = deviceSongs()
                if (songs.isEmpty()) note("Nenhum arquivo de música encontrado.")
                songs.indices.take(if (prefs.eco) 40 else 150).forEach { song(songs, it) }
            }
        } else {
            section("Histórico")
            val history = store.list("videos")
            if (history.isEmpty()) note("Os vídeos que você assistir aparecem aqui.")
            history.forEach { video(it) }
            if (history.isNotEmpty()) button("Limpar histórico") { store.save("videos", emptyList()); show() }
        }
    }
    private fun tutorial() {
        fun step(n: Int, title: String, body: String) {
            val card = ui.column(16).apply { background = ui.shape(radius = 18) }
            ui.enter(card, n * 50L)
            card.addView(ui.text("$n. $title", 16f))
            card.addView(ui.text(body, 14f, ui.dim))
            content.addView(ui.gap(card, 10))
        }
        section("Primeiros passos")
        step(1, "Escolha o modo", "No topo: ▶ Vídeo ou ♫ Música.")
        step(2, "Pesquise", "Use a barra 🔍. A página Para você aprende com o que você busca e ouve.")
        step(3, "Seus MP3", "No modo Música, abra Biblioteca → + Escolher um MP3 e dê um nome.")
        step(4, "PiP", "Toque em ⧉ PiP. Toque na janelinha para ver: ⌂ início, ⏯ pausar e 🔍 pesquisar.")
        section("Como colocar sua chave do YouTube")
        step(1, "Entre no Google Cloud", "Toque no botão abaixo e entre com sua conta Google.")
        button("Abrir Google Cloud") { open("https://console.cloud.google.com/projectcreate") }
        step(2, "Crie um projeto", "Escreva o nome NEXPLAY e toque em Criar.")
        step(3, "Ative a API", "Toque no botão abaixo, confira o projeto no topo e toque em Ativar.")
        button("Abrir YouTube Data API v3") { open("https://console.cloud.google.com/apis/library/youtube.googleapis.com") }
        step(4, "Crie a chave", "Abaixo: Criar credenciais → Chave de API. Em restrições, escolha YouTube Data API v3. Copie a chave.")
        button("Abrir Credenciais") { open("https://console.cloud.google.com/apis/credentials") }
        step(5, "Cole aqui", "A chave fica só no seu celular.")
        val key = ui.input("Cole sua chave").apply { setText(prefs.s("apikey")); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        content.addView(ui.gap(key))
        button("Salvar chave") { prefs.set("apikey", key.text.toString().trim()); toast("Salva"); tab = 0; build() }
        section("Como usar a bolinha")
        step(1, "Ligar", "Toque em ● Bolinha e autorize \"Sobrepor a outros apps\".")
        step(2, "Modo Normal", "Toque na bolinha para abrir o menu Para você. Escolha um vídeo e ele vira Picture-in-Picture. Com o PiP aberto, a bolinha abre o menu para trocar.")
        step(3, "Modo Música", "A bolinha abre o player com capa, progresso e busca. Não precisa de chave.")
        step(4, "Fechar", "Arraste a bolinha até o rodapé da tela.")
        step(6, "App fechado", "Com a bolinha ligada, pode fechar o app. Se o celular matar o app, use Ajustes → Funcionar com o app fechado.")
        step(5, "Se o PiP não aparecer", "Nas configurações do Android, abra o NEXPLAY e permita Picture-in-picture.")
    }
    private fun play(item: Item) {
        store.addHistory("videos", item)
        BubbleService.videoId = item.id
        BubbleService.videoTitle = item.title
        BubbleService.position = 0
        showVideo(prefs.b("autoplay", true))
    }
    private fun showVideo(autoplay: Boolean) {
        releaseVideo()
        PipActivity.close()
        Bgm.sync(this, false)
        PlaybackService.active?.pause()
        val player = VideoWeb(this, BubbleService.videoId, BubbleService.position, autoplay)
        web = player
        val height = maxOf(ui.px(200), minOf(resources.displayMetrics.widthPixels * 9 / 16, resources.displayMetrics.heightPixels / 2))
        playerBox.addView(player, LinearLayout.LayoutParams(-1, height).apply { topMargin = ui.px(8) })
        val bar = ui.row().apply { setPadding(ui.px(12), ui.px(4), ui.px(12), 0) }
        bar.addView(ui.text(BubbleService.videoTitle, 13f, ui.fg, 2), LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(ui.button("⧉ PiP") { float() })
        bar.addView(ui.button("✕") { releaseVideo(); BubbleService.videoId = "" })
        ui.enter(playerBox)
        playerBox.addView(bar)
        val run = object : Runnable {
            override fun run() {
                web?.status { pos, _ -> BubbleService.position = pos }
                main.postDelayed(this, 1500)
            }
        }
        tick = run
        main.postDelayed(run, 3000)
    }
    private fun releaseVideo() {
        tick?.let { main.removeCallbacks(it) }
        tick = null
        web?.release()
        web = null
        if (::playerBox.isInitialized) playerBox.removeAllViews()
    }
    private fun release() {
        request++
        overlay = null
        bigPlayer?.release()
        bigPlayer = null
        releaseVideo()
        music?.release()
        music = null
    }
    private fun float() {
        releaseVideo()
        Bgm.sync(this, false)
        PipActivity.open(this)
        moveTaskToBack(true)
    }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!internal && web != null && prefs.b("floatOnLeave", true)) { releaseVideo(); PipActivity.open(this) }
    }
    override fun onStop() {
        release()
        super.onStop()
    }
    private fun audioPermission() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun deviceSongs(): List<Item> {
        if (checkSelfPermission(audioPermission()) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = ArrayList<Item>()
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        contentResolver.query(base, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE")?.use {
            while (it.moveToNext() && out.size < 500) out.add(Item(ContentUris.withAppendedId(base, it.getLong(0)).toString(), it.getString(1) ?: "Sem título", it.getString(2) ?: ""))
        }
        return out
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) { if (::content.isInitialized) show() }
    private fun showPlaylist(name: String) {
        content.removeAllViews()
        val songs = store.list("pl_$name")
        section(name)
        songs.indices.forEach { song(songs, it) }
        button("Excluir playlist") { store.deletePlaylist(name); show() }
        button("Voltar") { show() }
    }
    private fun showQueue() {
        val c = music?.controller ?: return
        val titles = Array(c.mediaItemCount) { "${if (it == c.currentMediaItemIndex) "▶ " else ""}${c.getMediaItemAt(it).mediaMetadata.title}" }
        if (titles.isEmpty()) toast("Fila vazia")
        else AlertDialog.Builder(this).setTitle("Fila").setItems(titles) { _, i -> c.seekTo(i, 0); c.play() }.show()
    }
    private fun addToPlaylist(item: Item) {
        val names = store.playlists()
        AlertDialog.Builder(this).setTitle("Adicionar a").setItems((names + "+ Nova playlist").toTypedArray()) { _, i ->
            if (i < names.size) { store.addToPlaylist(names[i], item); toast("Adicionada") }
            else askText("Nome da playlist") { store.addToPlaylist(it, item); toast("Adicionada") }
        }.show()
    }
    private fun askText(title: String, initial: String = "", done: (String) -> Unit) {
        val field = EditText(this).apply { setText(initial) }
        AlertDialog.Builder(this).setTitle(title).setView(field).setNegativeButton("Cancelar", null)
            .setPositiveButton("OK") { _, _ -> val t = field.text.toString().trim(); if (t.isNotEmpty()) done(t) }.show()
    }
    private fun open(url: String) { internal = true; runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { toast("Nenhum app para abrir o link") } }
    private fun toast(t: String) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() }
    companion object {
        fun enableBubble(a: Activity) {
            if (Settings.canDrawOverlays(a)) { BubbleService.start(a); Toast.makeText(a, "Bolinha ligada", Toast.LENGTH_SHORT).show() }
            else {
                Toast.makeText(a, "Autorize a sobreposição e toque de novo", Toast.LENGTH_LONG).show()
                a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${a.packageName}")))
            }
        }
    }
}
