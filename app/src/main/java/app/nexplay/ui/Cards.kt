package app.nexplay.ui
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.nexplay.core.Images
import app.nexplay.core.Item
fun Ui.picture(url: String, radius: Int) = ImageView(c).apply {
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(78, 120, 176), Color.rgb(96, 70, 130))).apply { cornerRadius = px(radius).toFloat() }
    outlineProvider = ViewOutlineProvider.BACKGROUND
    clipToOutline = true
    Images.load(this, url)
}
fun Ui.videoCard(item: Item, images: Boolean, onClick: () -> Unit): View {
    val card = column(8).apply { background = shape(radius = 18); bouncy(this); setOnClickListener { onClick() } }
    if (images) {
        val frame = FrameLayout(c)
        frame.addView(picture(item.thumb, 14), FrameLayout.LayoutParams(-1, (c.resources.displayMetrics.widthPixels - px(50)) * 9 / 16))
        if (item.duration.isNotEmpty()) frame.addView(TextView(c).apply {
            text = item.duration; textSize = 12f; setTextColor(Color.WHITE); setPadding(px(7), px(2), px(7), px(2))
            background = shape(Color.argb(200, 0, 0, 0), 8)
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, px(8), px(8)) })
        card.addView(frame)
    }
    val line = row().apply { setPadding(px(4), px(8), px(4), px(2)); gravity = Gravity.TOP }
    line.addView(TextView(c).apply {
        text = item.by.take(1).uppercase(); gravity = Gravity.CENTER; setTextColor(fg); textSize = 15f; background = shape(solid, 19)
    }, LinearLayout.LayoutParams(px(38), px(38)).apply { rightMargin = px(10) })
    val info = column()
    info.addView(text(item.title, 15f, fg, 2))
    info.addView(text(listOf(item.by, if (images) "" else item.duration).filter { it.isNotEmpty() }.joinToString(" • "), 12f, dim, 1))
    line.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
    card.addView(line)
    return gap(card, 10)
}
fun Ui.coverGrid(items: List<Item>, images: Boolean, onLong: (Item) -> Unit, onClick: (Int) -> Unit): View {
    val grid = column()
    val size = (c.resources.displayMetrics.widthPixels - px(28)) / 2 - px(22)
    items.indices.chunked(2).forEach { pair ->
        val line = row().apply { gravity = Gravity.TOP }
        pair.forEach { i ->
            val item = items[i]
            val card = column(8).apply {
                background = shape(radius = 18); bouncy(this)
                setOnClickListener { onClick(i) }
                setOnLongClickListener { onLong(item); true }
            }
            card.addView(picture(if (images) item.thumb else "", 14), LinearLayout.LayoutParams(-1, size))
            card.addView(text(item.title, 14f, fg, 1))
            card.addView(text(item.by, 12f, dim, 1))
            line.addView(gap(card, 8, 1f))
        }
        if (pair.size == 1) line.addView(View(c), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(px(3), 0, px(3), 0) })
        grid.addView(line)
    }
    return grid
}
fun Ui.itemRow(item: Item, images: Boolean, wide: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit): View {
    val line = row().apply {
        background = shape(radius = 14)
        setPadding(px(8), px(8), px(10), px(8))
        bouncy(this)
        setOnClickListener { onClick() }
        if (onLong != null) setOnLongClickListener { onLong(); true }
    }
    if (images) line.addView(picture(item.thumb, 10), LinearLayout.LayoutParams(px(if (wide) 96 else 48), px(if (wide) 54 else 48)).apply { rightMargin = px(10) })
    val info = column()
    info.addView(text(item.title, 14f, fg, if (wide) 2 else 1))
    info.addView(text(listOf(item.by, item.duration).filter { it.isNotEmpty() }.joinToString(" • "), 12f, dim, 1))
    line.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
    return gap(line, 6)
}
