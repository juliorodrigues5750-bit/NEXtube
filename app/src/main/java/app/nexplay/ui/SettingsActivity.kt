package app.nexplay.ui
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.webkit.WebView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import app.nexplay.core.Images
import app.nexplay.core.Prefs
import app.nexplay.core.Store
import app.nexplay.overlay.BubbleService
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var ui: Ui
    override fun onCreate(state: Bundle?) {
        applyTheme()
        super.onCreate(state)
        prefs = Prefs(this)
        render()
    }
    private fun render() {
        ui = Ui(this)
        val box = ui.column(18)
        fun section(t: String) = box.addView(ui.gap(ui.text(t.uppercase(), 13f, ui.dim), 22))
        fun toggle(t: String, key: String, default: Boolean, after: () -> Unit = {}) = box.addView(ui.gap(Switch(this).apply {
            text = t; setTextColor(ui.fg); textSize = 15f; minHeight = ui.px(48)
            isChecked = prefs.b(key, default)
            setOnCheckedChangeListener { _, on -> prefs.set(key, on); after() }
        }))
        fun slider(t: String, key: String, min: Int, max: Int, default: Int) {
            box.addView(ui.gap(ui.text(t), 10))
            box.addView(ui.slider(max - min, prefs.i(key, default) - min) { prefs.set(key, it + min); refreshBubble() })
        }
        fun button(t: String, action: () -> Unit) = box.addView(ui.gap(ui.button(t) { action() }, 10))
        box.addView(ui.text("Configurações", 26f))
        section("Geral")
        button("Modo: ${if (prefs.music) "Música" else "Normal"} (tocar para trocar)") {
            prefs.mode = if (prefs.music) "normal" else "music"
            refreshBubble()
            render()
        }
        toggle("Abrir no último modo utilizado", "lastmode", true)
        toggle("Ligar a bolinha ao abrir o app", "autobubble", false)
        val themes = listOf("system" to "Sistema", "dark" to "Escuro", "light" to "Claro")
        box.addView(ui.gap(ui.text("Tema"), 10))
        val picker = ui.row()
        themes.forEach { (value, name) -> picker.addView(ui.gap(ui.button(name, prefs.s("theme", "system") == value) { prefs.set("theme", value); refreshBubble(); recreate() }, 4, 1f)) }
        box.addView(picker)
        toggle("Música de fundo no app", "bgm", true)
        box.addView(ui.text("Volume da música de fundo", 14f, ui.dim))
        box.addView(ui.slider(40, prefs.i("bgmvol", 12)) { prefs.set("bgmvol", it) })
        button("Funcionar com o app fechado (bateria)") { runCatching { startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }.onFailure { toast("Abra as configurações de bateria do Android") } }
        box.addView(ui.text("Idioma: Português (Brasil)", 14f, ui.dim))
        button("Permissões") { startActivity(Intent(this, OnboardingActivity::class.java).putExtra("permissions", true)) }
        section("Chave da YouTube Data API v3")
        val key = ui.input("Cole sua chave aqui").apply {
            setText(prefs.s("apikey"))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(ui.gap(key))
        button("Salvar chave") { prefs.set("apikey", key.text.toString().trim()); toast("Chave salva no aparelho") }
        section("Bolinha flutuante")
        button(if (BubbleService.running) "Desativar bolinha" else "Ativar bolinha") {
            if (BubbleService.running) { BubbleService.stop(this); BubbleService.running = false } else MainActivity.enableBubble(this)
            box.postDelayed({ render() }, 400)
        }
        slider("Tamanho", "size", 40, 96, 56)
        slider("Opacidade", "alpha", 30, 100, 85)
        slider("Sensibilidade ao arrastar (menor = mais sensível)", "slop", 2, 24, 8)
        button("Redefinir posição") {
            prefs.sp.edit().remove("bx").remove("by").remove("vw").apply()
            if (BubbleService.running) { BubbleService.stop(this); box.postDelayed({ BubbleService.start(this) }, 500) }
        }
        toggle("Animações", "anim", true)
        section("Reprodução")
        box.addView(ui.text("Qualidade de vídeo: automática. O player oficial do YouTube não permite que apps fixem a resolução; ele escolhe conforme a conexão e o tamanho da janela.", 13f, ui.dim))
        toggle("Iniciar vídeo automaticamente", "autoplay", true)
        toggle("Ao sair do app, continuar em Picture-in-Picture", "floatOnLeave", true)
        toggle("Pausar ao desconectar fones (vale após reabrir o player)", "noisy", true)
        box.addView(ui.text("Controles na notificação e tela de bloqueio valem para o Modo Música. Vídeos do YouTube pausam com a tela apagada, por regra do YouTube.", 13f, ui.dim))
        button("Apagar histórico e recomendações") { Store(this).clearTaste(); toast("Apagado") }
        section("Desempenho")
        toggle("Economia de recursos (sem miniaturas, animações e pré-carregamento)", "eco", false)
        toggle("Carregar miniaturas", "thumbs", true)
        button("Limpar cache") { Images.clear(); Store(this).save("feed_video", emptyList()); Store(this).save("feed_music", emptyList()); WebView(this).apply { clearCache(true); destroy() }; toast("Cache limpo") }
        section("Sobre")
        box.addView(ui.text("NEXPLAY ${packageManager.getPackageInfo(packageName, 0).versionName}. Código aberto, licença MIT.", 14f))
        button("Privacidade e créditos") {
            AlertDialog.Builder(this).setTitle("Privacidade e créditos")
                .setMessage("Sem anúncios próprios, sem rastreio e sem servidor próprio. A chave, o histórico e as playlists ficam só no aparelho. Buscas vão direto para a API do Google, e os vídeos usam o player oficial do YouTube (com os anúncios dele), sujeitos aos Termos do YouTube (youtube.com/t/terms) e à Política de Privacidade do Google (policies.google.com/privacy).\n\nFeito com Kotlin, AndroidX e Media3.")
                .setPositiveButton("OK", null).show()
        }
        setContentView(ScrollView(this).apply { background = ui.backdrop(); fitsSystemWindows = true; addView(box) })
    }
    private fun refreshBubble() { if (BubbleService.running) BubbleService.start(this) }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
