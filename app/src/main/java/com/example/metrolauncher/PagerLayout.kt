package com.example.metrolauncher

import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * İki sayfalı yatay kaydırma: sayfa 0 = başlangıç ekranı, sayfa 1 = uygulama listesi.
 * Windows Phone gibi: başlangıç ekranı hafifçe sola kayarken liste sağdan girer.
 */
class PagerLayout(ctx: Context) : FrameLayout(ctx) {

    var onPageChanged: ((Int) -> Unit)? = null
    var onProgress: ((Float) -> Unit)? = null
    var page = 0
        private set

    private var progress = 0f
    private var anim: ValueAnimator? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var dragging = false
    private var velocity: VelocityTracker? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    private fun applyProgress() {
        if (childCount < 2) return
        val w = width.toFloat()
        val a = getChildAt(0)
        val b = getChildAt(1)
        a.translationX = -progress * w * 0.3f
        b.translationX = (1f - progress) * w
        a.visibility = if (progress >= 1f) View.INVISIBLE else View.VISIBLE
        b.visibility = if (progress <= 0f) View.INVISIBLE else View.VISIBLE
        onProgress?.invoke(progress)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        applyProgress()
    }

    fun goTo(p: Int, animate: Boolean = true) {
        page = p
        anim?.cancel()
        val target = p.toFloat()
        if (!animate) {
            progress = target
            applyProgress()
        } else {
            anim = ValueAnimator.ofFloat(progress, target).apply {
                duration = 320
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener {
                    progress = it.animatedValue as Float
                    applyProgress()
                }
                start()
            }
        }
        onPageChanged?.invoke(page)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; lastX = e.x
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - downX
                val dy = e.y - downY
                if (!dragging && abs(dx) > slop && abs(dx) > abs(dy) * 1.5f) {
                    dragging = true
                    lastX = e.x
                    anim?.cancel()
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return dragging
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (velocity == null) velocity = VelocityTracker.obtain()
        velocity!!.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; lastX = e.x
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) {
                    if (abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY) * 1.5f) {
                        dragging = true
                        lastX = e.x
                    } else return true
                }
                val dx = e.x - lastX
                lastX = e.x
                progress = (progress - dx / width).coerceIn(0f, 1f)
                applyProgress()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    velocity!!.computeCurrentVelocity(1000)
                    val vx = velocity!!.xVelocity
                    val target = when {
                        vx < -800f -> 1
                        vx > 800f -> 0
                        progress > 0.5f -> 1
                        else -> 0
                    }
                    goTo(target)
                }
                dragging = false
                velocity?.recycle()
                velocity = null
            }
        }
        return true
    }
}
