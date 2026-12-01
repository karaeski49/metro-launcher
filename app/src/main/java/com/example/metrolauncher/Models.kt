package com.example.metrolauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import org.json.JSONArray
import org.json.JSONObject

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun View.dp(v: Int): Int = context.dp(v)

object Metro {
    const val CLOCK = "__clock__"
    const val DATE = "__date__"
    const val BATTERY = "__battery__"

    /** Duvar kâğıdı açıkken kutucuklar hafif saydam olur */
    var translucent = false

    val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)

    /** Windows Phone vurgu renkleri */
    val palette: IntArray = intArrayOf(
        0xFFA4C400.toInt(), // lime
        0xFF60A917.toInt(), // green
        0xFF008A00.toInt(), // emerald
        0xFF00ABA9.toInt(), // teal
        0xFF1BA1E2.toInt(), // cyan
        0xFF0050EF.toInt(), // cobalt
        0xFF6A00FF.toInt(), // indigo
        0xFFAA00FF.toInt(), // violet
        0xFFF472D0.toInt(), // pink
        0xFFD80073.toInt(), // magenta
        0xFFA20025.toInt(), // crimson
        0xFFE51400.toInt(), // red
        0xFFFA6800.toInt(), // orange
        0xFFF0A30A.toInt(), // amber
        0xFFE3C800.toInt(), // yellow
        0xFF825A2C.toInt(), // brown
        0xFF6D8764.toInt(), // olive
        0xFF647687.toInt(), // steel
        0xFF76608A.toInt(), // mauve
        0xFF87794E.toInt()  // taupe
    )
}

class AppInfo(val label: String, val component: ComponentName, private val icon: Drawable) {
    val key: String = component.flattenToString()
    val adaptive: Boolean = icon is AdaptiveIconDrawable

    /** Her görünüm için ayrı bir Drawable kopyası. Adaptif ikonlarda sadece ön katman (düz Metro görünümü). */
    fun newIcon(): Drawable {
        val copy = icon.constantState?.newDrawable()?.mutate() ?: icon
        return if (copy is AdaptiveIconDrawable) (copy.foreground ?: copy) else copy
    }
}

/** size: 0 = küçük (1x1), 1 = orta (2x2), 2 = geniş (4x2). color: 0 = vurgu rengi */
class Tile(val key: String, var size: Int, var color: Int) {
    val cols: Int get() = when (size) { 0 -> 1; 1 -> 2; else -> 4 }
    val rows: Int get() = if (size == 0) 1 else 2
}

sealed class Row {
    class Header(val letter: String) : Row()
    class App(val app: AppInfo) : Row()
}

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("metro", Context.MODE_PRIVATE)

    var accent: Int
        get() = p.getInt("accent", Metro.palette[4])
        set(v) { p.edit().putInt("accent", v).apply() }

    var wallpaper: Boolean
        get() = p.getBoolean("wallpaper", false)
        set(v) { p.edit().putBoolean("wallpaper", v).apply() }

    fun loadTiles(): MutableList<Tile>? {
        val s = p.getString("tiles", null) ?: return null
        return try {
            val a = JSONArray(s)
            MutableList(a.length()) {
                val o = a.getJSONObject(it)
                Tile(o.getString("k"), o.getInt("s"), o.getInt("c"))
            }
        } catch (e: Exception) {
            null
        }
    }

    fun saveTiles(list: List<Tile>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("k", it.key).put("s", it.size).put("c", it.color)) }
        p.edit().putString("tiles", a.toString()).apply()
    }
}
