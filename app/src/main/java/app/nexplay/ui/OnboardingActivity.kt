package app.nexplay.ui
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ScrollView
import app.nexplay.core.Prefs
class OnboardingActivity : Activity() {
    private var step = 0
    override fun onCreate(state: Bundle?) {
        applyTheme()
        super.onCreate(state)
        step = state?.getInt("step") ?: if (intent.getBooleanExtra("permissions", false)) 1 else 0
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("step", step) }
    override fun onResume() { super.onResume(); render() }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) = render()
    private fun render() {
        val ui = Ui(this)
        val box = ui.column(20)
        if (step == 0) {
            box.addView(ui.gap(ui.text("Bem-vindo ao NEXPLAY.", 28f), 40))
            box.addView(ui.text("Sua mídia, do seu jeito.", 16f, ui.dim))
            listOf(Triple("normal", "▶  Modo Normal", "Assista a vídeos em uma janela flutuante enquanto utiliza outros aplicativos."),
                Triple("music", "♫  Modo Música", "Encontre músicas e controle sua reprodução com uma interface simples e leve.")).forEach { (mode, name, about) ->
                val card = ui.column(18).apply {
                    background = ui.shape(radius = 22)
                    ui.bouncy(this)
                    setOnClickListener { Prefs(this@OnboardingActivity).mode = mode; step = 1; render() }
                }
                card.addView(ui.text(name, 20f))
                card.addView(ui.text(about, 14f, ui.dim))
                box.addView(ui.gap(card, 20))
            }
        } else {
            box.addView(ui.gap(ui.text("Permissões", 24f), 24))
            box.addView(ui.text("Autorize só o que quiser. Dá para mudar depois nas Configurações.", 14f, ui.dim))
            fun card(title: String, about: String, granted: Boolean, ask: () -> Unit) {
                val c = ui.column(16).apply { background = ui.shape() }
                c.addView(ui.text(title, 17f))
                c.addView(ui.text(about, 13f, ui.dim))
                c.addView(ui.gap(ui.button(if (granted) "✓ Autorizado" else "Autorizar", !granted) { if (!granted) ask() }))
                box.addView(ui.gap(c, 14))
            }
            card("Sobrepor a outros apps", "Necessária para a bolinha e o mini player.", Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            if (Build.VERSION.SDK_INT >= 33) card("Notificações", "Mostra os controles de reprodução.", has(Manifest.permission.POST_NOTIFICATIONS)) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            val audio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
            card("Músicas do aparelho", "Só para o Modo Música tocar seus arquivos.", has(audio)) { requestPermissions(arrayOf(audio), 2) }
            box.addView(ui.text("A reprodução em segundo plano usa um serviço de mídia do Android e não pede autorização extra. Se o celular fechar o app sozinho, desative a otimização de bateria para o NEXPLAY.", 13f, ui.dim))
            box.addView(ui.gap(ui.button("Continuar", true) {
                Prefs(this).set("onboarded", true)
                Prefs(this).set("showTutorial", true)
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }, 24))
        }
        ui.enter(box)
        setContentView(ScrollView(this).apply { background = ui.backdrop(); fitsSystemWindows = true; addView(box) })
    }
    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
}
