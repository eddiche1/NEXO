package com.nexo.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.animation.ValueAnimator
import kotlin.math.abs

/** The round NEXO logo: draggable, listens on tap, sound waves while the mic is open. */
@SuppressLint("ViewConstructor")
class BubbleView(
    ctx: Context,
    private val onTap: () -> Unit,
    private val onLong: () -> Unit,
    private val onMoveEnd: (Int, Int) -> Unit,
    private val params: WindowManager.LayoutParams,
    private val wm: WindowManager,
) : View(ctx) {

    private val density = ctx.resources.displayMetrics.density
    val sizePx = (66 * density).toInt()
    private val logo: Bitmap = BitmapFactory.decodeResource(ctx.resources, R.drawable.nexo_bubble)
    private val logoRect = RectF()
    private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4ADE9A") }
    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val main = Handler(Looper.getMainLooper())

    private var phase = 0f
    private var animator: ValueAnimator? = null

    var listening = false
        set(v) {
            field = v
            if (v) wake()
            refreshAnim()
        }
    var reels = false
        set(v) {
            field = v
            invalidate()
        }

    private val fade = Runnable { animate().alpha(0.4f).setDuration(600).start() }

    /** Full strength now, 60% see-through again after 10 idle seconds. */
    fun wake() {
        main.removeCallbacks(fade)
        animate().cancel()
        alpha = 1f
        main.postDelayed(fade, 10_000)
    }

    private fun refreshAnim() {
        if (listening) {
            if (animator == null) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1400
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener {
                        phase = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        } else {
            animator?.cancel()
            animator = null
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val logoSize = width * 0.74f
        if (listening) {
            for (i in 0 until 3) {
                val p = (phase + i / 3f) % 1f
                val r = logoSize / 2f + p * (width / 2f - logoSize / 2f)
                wave.color = if (i % 2 == 0) Color.parseColor("#38BDF8") else Color.parseColor("#8B5CF6")
                wave.alpha = ((1f - p) * 230).toInt()
                c.drawCircle(cx, cy, r, wave)
            }
        }
        logoRect.set(cx - logoSize / 2, cy - logoSize / 2, cx + logoSize / 2, cy + logoSize / 2)
        c.drawBitmap(logo, null, logoRect, pic)
        if (reels) c.drawCircle(width - 9 * density, 9 * density, 5 * density, dot)
    }

    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var longFired = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val longPress = Runnable {
        if (!dragging) {
            longFired = true
            onLong()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX
                downY = e.rawY
                startX = params.x
                startY = params.y
                dragging = false
                longFired = false
                wake()
                main.postDelayed(longPress, 700)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                    dragging = true
                    main.removeCallbacks(longPress)
                }
                if (dragging) {
                    val dm = resources.displayMetrics
                    params.x = (startX + dx).toInt().coerceIn(0, dm.widthPixels - sizePx)
                    params.y = (startY + dy).toInt().coerceIn(0, dm.heightPixels - sizePx)
                    try {
                        wm.updateViewLayout(this, params)
                    } catch (ex: Exception) {
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                main.removeCallbacks(longPress)
                if (dragging) {
                    onMoveEnd(params.x, params.y)
                } else if (!longFired) {
                    onTap()
                }
            }
            MotionEvent.ACTION_CANCEL -> main.removeCallbacks(longPress)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacks(fade)
        main.removeCallbacks(longPress)
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}

/** Adds / removes the bubble (and the invisible "anchor" window) on top of every app. */
class BubbleHost(private val ctx: Context, private val prefs: Prefs) {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var bubble: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var anchor: View? = null
    private var awake = false

    var onTap: () -> Unit = {}
    var onLong: () -> Unit = {}

    val shown: Boolean get() = bubble != null

    private fun canDraw() = Settings.canDrawOverlays(ctx)

    private fun baseFlags(): Int {
        var f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (awake) f = f or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        return f
    }

    fun show() {
        if (bubble != null || !canDraw()) return
        val dm = ctx.resources.displayMetrics
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags(),
            PixelFormat.TRANSLUCENT,
        )
        p.gravity = Gravity.TOP or Gravity.START
        val size = (66 * dm.density).toInt()
        p.x = if (prefs.bubbleX >= 0) prefs.bubbleX.coerceIn(0, dm.widthPixels - size) else dm.widthPixels - size
        p.y = if (prefs.bubbleY >= 0) prefs.bubbleY.coerceIn(0, dm.heightPixels - size) else (dm.heightPixels * 0.4f).toInt()
        val v = BubbleView(
            ctx,
            onTap = { onTap() },
            onLong = { onLong() },
            onMoveEnd = { x, y ->
                prefs.bubbleX = x
                prefs.bubbleY = y
            },
            params = p,
            wm = wm,
        )
        try {
            wm.addView(v, p)
            bubble = v
            bubbleParams = p
            v.reels = NexoState.reels.value
            v.wake()
        } catch (e: Exception) {
            bubble = null
        }
    }

    fun hide() {
        bubble?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        bubble = null
        bubbleParams = null
    }

    fun setListening(on: Boolean) {
        bubble?.listening = on
    }

    fun setReels(on: Boolean) {
        bubble?.reels = on
    }

    /** Keeps the screen on (auto reels). */
    fun keepAwake(on: Boolean) {
        awake = on
        val b = bubble
        val p = bubbleParams
        if (b != null && p != null) {
            p.flags = baseFlags()
            try {
                wm.updateViewLayout(b, p)
            } catch (e: Exception) {
            }
            return
        }
        if (on) {
            ensureAnchor(keepMs = Long.MAX_VALUE)
        } else {
            removeAnchor()
        }
    }

    /**
     * Android only lets an app open other apps from the background while it has a window on screen.
     * When the bubble is hidden we add a 1-pixel invisible window for a few seconds.
     */
    fun ensureAnchor(keepMs: Long = 6000) {
        if (bubble != null || !canDraw()) return
        if (anchor == null) {
            val v = View(ctx)
            val p = WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                baseFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT,
            )
            p.gravity = Gravity.TOP or Gravity.START
            try {
                wm.addView(v, p)
                anchor = v
            } catch (e: Exception) {
                anchor = null
            }
        }
        if (keepMs != Long.MAX_VALUE) {
            main.removeCallbacksAndMessages(null)
            main.postDelayed({ if (!awake) removeAnchor() }, keepMs)
        }
    }

    private fun removeAnchor() {
        anchor?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        anchor = null
    }

    fun destroy() {
        hide()
        removeAnchor()
        main.removeCallbacksAndMessages(null)
    }
}
