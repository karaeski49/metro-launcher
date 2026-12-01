package com.example.metrolauncher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Uygulama listesindeki bir satır: vurgu renkli kare içinde simge + ad */
class AppRow(ctx: Context) : LinearLayout(ctx) {

    private val holder = FrameLayout(ctx)
    private val icon = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val label = TextView(ctx)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(6), dp(16), dp(6))

        holder.addView(icon, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
        addView(holder, LinearLayout.LayoutParams(dp(54), dp(54)))

        label.apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Metro.LIGHT
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(label, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(16) })
    }

    fun bind(app: AppInfo, accent: Int) {
        holder.setBackgroundColor(accent)
        val s = if (app.adaptive) dp(54) else dp(34)
        val lp = icon.layoutParams as FrameLayout.LayoutParams
        lp.width = s
        lp.height = s
        icon.layoutParams = lp
        icon.setImageDrawable(app.newIcon())
        label.text = app.label
    }
}

/** Alfabe başlığı: çerçeveli harf kutusu. Dokununca harf atlama ekranı açılır. */
class LetterRow(ctx: Context) : FrameLayout(ctx) {

    private val tv = TextView(ctx)

    init {
        setPadding(dp(16), dp(8), dp(16), dp(8))
        tv.apply {
            gravity = Gravity.CENTER
            textSize = 24f
            typeface = Metro.LIGHT
        }
        addView(tv, FrameLayout.LayoutParams(dp(54), dp(54)))
    }

    fun bind(letter: String, accent: Int) {
        tv.text = letter
        tv.setTextColor(accent)
        tv.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), accent)
        }
    }
}
