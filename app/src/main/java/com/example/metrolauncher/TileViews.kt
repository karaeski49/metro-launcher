package com.example.metrolauncher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tek bir Metro kutucuğu. app == null ise saat kutucuğudur. */
class TileView(ctx: Context, val tile: Tile, val app: AppInfo?) : FrameLayout(ctx) {

    var laidOnce = false
    var flipped = false
        private set
    var editing = false
        private set

    var onUnpin: (() -> Unit)? = null
    var onResize: (() -> Unit)? = null
    var onColor: (() -> Unit)? = null

    private var badgeCount = 0
    private var batteryPct = -1
    private var batteryCharging = false

    private val icon = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val label = TextView(ctx)
    private val backLabel = TextView(ctx)
    private val clockTime = TextView(ctx)
    private val clockDate = TextView(ctx)
    private val btnUnpin: TextView
    private val btnResize: TextView
    private val btnColor: TextView
    private val badge: TextView

    init {
        cameraDistance = 9000f * resources.displayMetrics.density
        isClickable = true

        app?.let { icon.setImageDrawable(it.newIcon()) }
        addView(icon, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))

        label.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Metro.LIGHT
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = (app?.label ?: "").lowercase(Locale.getDefault())
        }
        addView(
            label,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply {
                setMargins(dp(8), 0, dp(6), dp(6))
            }
        )

        backLabel.apply {
            setTextColor(Color.WHITE)
            typeface = Metro.LIGHT
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            text = app?.label ?: ""
            visibility = View.GONE
        }
        addView(
            backLabel,
            FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER).apply {
                setMargins(dp(8), 0, dp(8), 0)
            }
        )

        clockTime.apply {
            setTextColor(Color.WHITE)
            typeface = Metro.LIGHT
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        addView(clockTime, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        clockDate.apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Metro.LIGHT
            maxLines = 1
        }
        addView(
            clockDate,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply {
                setMargins(dp(8), 0, dp(6), dp(6))
            }
        )

        btnUnpin = makeButton("✕") { onUnpin?.invoke() }
        addView(btnUnpin, buttonParams(Gravity.TOP or Gravity.END))
        btnResize = makeButton("↔") { onResize?.invoke() }
        addView(btnResize, buttonParams(Gravity.BOTTOM or Gravity.END))
        btnColor = makeButton("●") { onColor?.invoke() }
        addView(btnColor, buttonParams(Gravity.TOP or Gravity.START))

        badge = TextView(context).apply {
            setTextColor(Color.WHITE)
            typeface = Metro.LIGHT
            visibility = View.GONE
        }
        addView(
            badge,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                setMargins(dp(6), dp(4), dp(8), 0)
            }
        )

        updateClock()
        refreshContent()
    }

    fun setBadge(n: Int) {
        badgeCount = n
        refreshBadge()
    }

    private fun refreshBadge() {
        if (badgeCount > 0 && !editing && app != null) {
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tile.size == 0) 11f else 18f)
            badge.text = if (badgeCount > 99) "99+" else badgeCount.toString()
            badge.visibility = View.VISIBLE
        } else {
            badge.visibility = View.GONE
        }
    }

    private fun buttonParams(g: Int) =
        FrameLayout.LayoutParams(dp(26), dp(26), g).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }

    private fun makeButton(glyph: String, action: () -> Unit): TextView = TextView(context).apply {
        text = glyph
        setTextColor(Color.BLACK)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        visibility = View.GONE
        isClickable = true
        setOnClickListener { action() }
    }

    fun bind(accent: Int) {
        val c = if (tile.color != 0) tile.color else accent
        setBackgroundColor(if (Metro.translucent) (c and 0x00FFFFFF) or 0xE0000000.toInt() else c)
    }

    fun refreshContent() {
        val isClock = app == null // yerleşik kutucuk: saat, tarih, pil
        val back = flipped && tile.size > 0 && !isClock
        icon.visibility = if (isClock || back) View.GONE else View.VISIBLE
        label.visibility = if (isClock || back || tile.size == 0) View.GONE else View.VISIBLE
        backLabel.visibility = if (back) View.VISIBLE else View.GONE
        clockTime.visibility = if (isClock) View.VISIBLE else View.GONE
        clockDate.visibility = if (isClock && tile.size > 0) View.VISIBLE else View.GONE
        refreshBadge()
    }

    fun setBattery(pct: Int, charging: Boolean) {
        batteryPct = pct
        batteryCharging = charging
        updateClock()
    }

    /** Yerleşik kutucukların (saat, tarih, pil) metinlerini günceller. */
    fun updateClock() {
        val now = Date()
        val loc = Locale.getDefault()
        when (tile.key) {
            Metro.CLOCK -> {
                clockTime.text = SimpleDateFormat("HH:mm", loc).format(now)
                clockDate.text = SimpleDateFormat("EEEE, d MMMM", loc).format(now)
            }
            Metro.DATE -> {
                clockTime.text = SimpleDateFormat("d", loc).format(now)
                clockDate.text = SimpleDateFormat("EEEE, MMMM", loc).format(now)
            }
            Metro.BATTERY -> {
                clockTime.text = if (batteryPct >= 0) "%$batteryPct" else "--"
                clockDate.text = if (batteryCharging) "şarj oluyor" else "pil"
            }
        }
    }

    fun setEditing(e: Boolean, selected: Boolean) {
        editing = e
        val vis = if (e && selected) View.VISIBLE else View.GONE
        btnUnpin.visibility = vis
        btnResize.visibility = vis
        btnColor.visibility = vis
        alpha = if (e && !selected) 0.55f else 1f
        refreshBadge()
    }

    /** Kutucuğu çevirir: simge <-> uygulama adı */
    fun flip() {
        if (app == null || tile.size == 0) return
        animate().rotationX(90f).setStartDelay(0).setDuration(170)
            .setInterpolator(AccelerateInterpolator()).withEndAction {
                flipped = !flipped
                refreshContent()
                rotationX = -90f
                animate().rotationX(0f).setStartDelay(0).setDuration(170)
                    .setInterpolator(DecelerateInterpolator()).start()
            }.start()
    }

    private fun applySizes() {
        val m = minOf(width, height)
        if (m <= 0) return
        val s = (m * (if (app?.adaptive == true) 0.74f else 0.5f)).toInt()
        val lp = icon.layoutParams as FrameLayout.LayoutParams
        if (lp.width != s) {
            lp.width = s
            lp.height = s
            icon.layoutParams = lp
        }
        val timeScale = when (tile.key) {
            Metro.DATE -> 0.5f
            Metro.BATTERY -> 0.28f
            else -> 0.32f
        }
        clockTime.setTextSize(TypedValue.COMPLEX_UNIT_PX, m * timeScale)
        backLabel.setTextSize(TypedValue.COMPLEX_UNIT_PX, m * 0.17f)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        post { applySizes() }
    }

    /** Dokunma sırasında hafif 3B eğilme (Metro "tilt" efekti) */
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!editing && width > 0 && height > 0) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val nx = (e.x / width - 0.5f).coerceIn(-0.5f, 0.5f)
                    val ny = (e.y / height - 0.5f).coerceIn(-0.5f, 0.5f)
                    rotationY = nx * 16f
                    rotationX = -ny * 16f
                    scaleX = 0.96f
                    scaleY = 0.96f
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f)
                        .setStartDelay(0).setDuration(260)
                        .setInterpolator(OvershootInterpolator(2.2f)).start()
            }
        }
        return super.onTouchEvent(e)
    }
}

/**
 * Metro yerleşimi: 6 sütun. Küçük = 1x1, orta = 2x2, geniş = 4x2.
 * Kutucuklar sırayla ilk boş yere dizilir (4 küçük kutucuk bir orta kutucuk yeri doldurur).
 */
class TileGrid(ctx: Context) : ViewGroup(ctx) {

    val order = ArrayList<TileView>()
    var dragging: TileView? = null
    var scroller: ScrollView? = null
    var onOrderChanged: (() -> Unit)? = null

    private val cols = 6
    private val gap = dp(4)
    private val pos = ArrayList<IntArray>()

    init {
        setOnDragListener { _, ev -> handleDrag(ev) }
    }

    fun addTile(v: TileView) {
        order.add(v)
        addView(v)
    }

    fun removeTile(v: TileView) {
        order.remove(v)
        removeView(v)
    }

    fun clearTiles() {
        order.clear()
        removeAllViews()
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val width = MeasureSpec.getSize(ws)
        val inner = width - paddingLeft - paddingRight
        val cell = (inner - gap * (cols - 1)) / cols
        val occ = ArrayList<BooleanArray>()
        pos.clear()
        var rowsUsed = 0

        for (v in order) {
            val w = v.tile.cols
            val h = v.tile.rows
            var r = 0
            var cc = 0
            search@ while (true) {
                while (occ.size < r + h) occ.add(BooleanArray(cols))
                for (c in 0..(cols - w)) {
                    var ok = true
                    for (rr in r until r + h) for (c2 in c until c + w) if (occ[rr][c2]) ok = false
                    if (ok) {
                        cc = c
                        break@search
                    }
                }
                r++
            }
            for (rr in r until r + h) for (c2 in cc until cc + w) occ[rr][c2] = true
            rowsUsed = maxOf(rowsUsed, r + h)

            val px = paddingLeft + cc * (cell + gap)
            val py = paddingTop + r * (cell + gap)
            val pw = w * cell + (w - 1) * gap
            val ph = h * cell + (h - 1) * gap
            pos.add(intArrayOf(px, py, pw, ph))
            v.measure(
                MeasureSpec.makeMeasureSpec(pw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ph, MeasureSpec.EXACTLY)
            )
        }
        val contentH = if (rowsUsed > 0) rowsUsed * (cell + gap) - gap else 0
        setMeasuredDimension(width, paddingTop + paddingBottom + contentH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for ((i, v) in order.withIndex()) {
            val p = pos.getOrNull(i) ?: continue
            val oldL = v.left
            val oldT = v.top
            v.layout(p[0], p[1], p[0] + p[2], p[1] + p[3])
            if (v.laidOnce && (oldL != p[0] || oldT != p[1])) {
                v.translationX = (oldL - p[0]).toFloat()
                v.translationY = (oldT - p[1]).toFloat()
                v.animate().translationX(0f).translationY(0f).setStartDelay(0).setDuration(240)
                    .setInterpolator(DecelerateInterpolator(1.5f)).start()
            }
            v.laidOnce = true
        }
    }

    private fun handleDrag(ev: DragEvent): Boolean {
        when (ev.action) {
            DragEvent.ACTION_DRAG_STARTED -> return dragging != null
            DragEvent.ACTION_DRAG_LOCATION -> {
                val dv = dragging ?: return true
                val x = ev.x
                val y = ev.y
                val target = order.firstOrNull {
                    it !== dv && x >= it.left && x < it.right && y >= it.top && y < it.bottom
                }
                if (target != null) {
                    val to = order.indexOf(target)
                    order.remove(dv)
                    order.add(to, dv)
                    requestLayout()
                }
                val sv = scroller
                if (sv != null) {
                    val vy = y + top - sv.scrollY
                    if (vy < dp(120)) {
                        sv.scrollBy(0, -dp(14))
                    } else if (vy > sv.height - dp(140)) {
                        sv.scrollBy(0, dp(14))
                    }
                }
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                dragging = null
                onOrderChanged?.invoke()
            }
        }
        return true
    }
}
