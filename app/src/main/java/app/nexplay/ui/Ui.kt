package app.nexplay.ui
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import app.nexplay.R
import app.nexplay.core.Prefs
fun isLight(c: Context) = when (Prefs(c).s("theme", "system")) {
    "light" -> true
    "dark" -> false
    else -> c.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
}
fun Activity.applyTheme() = setTheme(if (isLight(this)) R.style.App_Light else R.style.App)
class Ui(val c: Context) {
    val light = isLight(c)
    private val animate = Prefs(c).animations
    val bg = if (light) Color.rgb(243, 244, 249) else Color.rgb(23, 24, 29)
    val card = if (light) Color.argb(215, 255, 255, 255) else Color.argb(20, 255, 255, 255)
    val solid = if (light) Color.rgb(250, 250, 252) else Color.rgb(36, 37, 43)
    val fg = if (light) Color.rgb(27, 27, 31) else Color.WHITE
    val dim = if (light) Color.rgb(94, 96, 104) else Color.rgb(170, 172, 182)
    val accent = if (light) Color.rgb(0, 103, 192) else Color.rgb(96, 205, 255)
    private val onAccent = if (light) Color.WHITE else Color.rgb(0, 30, 48)
    private val line = if (light) Color.argb(24, 0, 0, 0) else Color.argb(30, 255, 255, 255)
    fun px(d: Int) = (d * c.resources.displayMetrics.density).toInt()
    fun shape(color: Int = card, radius: Int = 16) = GradientDrawable().apply { setColor(color); cornerRadius = px(radius).toFloat(); setStroke(px(1), line) }
    fun backdrop() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        if (light) intArrayOf(Color.rgb(226, 236, 252), bg, Color.rgb(246, 238, 248)) else intArrayOf(Color.rgb(32, 42, 62), bg, Color.rgb(34, 28, 44)))
    fun column(pad: Int = 0) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(px(pad), px(pad), px(pad), px(pad)) }
    fun row() = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
    fun text(t: CharSequence, size: Float = 15f, color: Int = fg, lines: Int = 0) = TextView(c).apply {
        text = t; textSize = size; setTextColor(color); setPadding(0, px(3), 0, px(3))
        if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
    }
    fun bouncy(v: View) {
        v.isClickable = true
        if (!animate) return
        fun to(scale: Float) = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat(View.SCALE_X, scale), PropertyValuesHolder.ofFloat(View.SCALE_Y, scale)).setDuration(130)
        v.stateListAnimator = StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed), to(.95f))
            addState(intArrayOf(), to(1f))
        }
    }
    fun enter(v: View, delay: Long = 0) {
        if (!animate) return
        v.alpha = 0f
        v.translationY = px(18).toFloat()
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(280).setInterpolator(DecelerateInterpolator(2f)).start()
    }
    fun button(t: String, strong: Boolean = false, onClick: (View) -> Unit) = TextView(c).apply {
        text = t; textSize = 14f; gravity = Gravity.CENTER
        setTextColor(if (strong) onAccent else fg)
        background = RippleDrawable(ColorStateList.valueOf(line), shape(if (strong) accent else card, 14), null)
        minHeight = px(46); minWidth = px(46); setPadding(px(12), px(8), px(12), px(8))
        bouncy(this)
        isFocusable = true
        setOnClickListener(onClick)
    }
    fun input(hint: String) = EditText(c).apply {
        this.hint = hint; setTextColor(fg); setHintTextColor(dim); textSize = 15f; isSingleLine = true
        background = shape(card, 14); minHeight = px(48); setPadding(px(16), px(8), px(16), px(8))
    }
    fun slider(max: Int, value: Int, live: Boolean = true, onChange: (Int) -> Unit) = SeekBar(c).apply {
        this.max = max; progress = value; setPadding(px(16), px(12), px(16), px(12))
        progressTintList = ColorStateList.valueOf(accent); thumbTintList = ColorStateList.valueOf(accent)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user && live) onChange(p) }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { if (!live) onChange(s.progress) }
        })
    }
    fun <T : View> gap(v: T, top: Int = 8, weight: Float = 0f): T {
        v.layoutParams = LinearLayout.LayoutParams(if (weight > 0) 0 else LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, weight).apply { setMargins(px(3), px(top), px(3), 0) }
        return v
    }
}
