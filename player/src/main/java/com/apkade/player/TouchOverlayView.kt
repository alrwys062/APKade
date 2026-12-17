package com.apkade.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

interface TouchInputListener {
    fun onDirectionChanged(up: Boolean, down: Boolean, left: Boolean, right: Boolean, xAxis: Float, yAxis: Float)
    fun onRightStickChanged(xAxis: Float, yAxis: Float) {}
    fun onButtonChanged(buttonId: String, pressed: Boolean)
    fun onAnyTouchDown() {}
}

/**
 * Multi-touch virtual gamepad overlay styled to match APKade's neon cyan & violet identity.
 * Renders and enforces every persisted ControlLayoutConfig option from assets/apkade/config.json.
 */
class TouchOverlayView(
    context: Context,
    private var config: PlayerControls,
    private val listener: TouchInputListener,
    private var isLandscape: Boolean = true,
) : View(context) {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val tmpRect = RectF()
    private val tmpPath = Path()

    private val handler = Handler(Looper.getMainLooper())
    private val turboRunnables = HashMap<String, Runnable>()
    private val turboStates = HashMap<String, Boolean>()

    private var stickPointerId = MotionEvent.INVALID_POINTER_ID
    private var stickDx = 0f
    private var stickDy = 0f
    private var floatingAnchorX: Float? = null
    private var floatingAnchorY: Float? = null
    private var dirUp = false
    private var dirDown = false
    private var dirLeft = false
    private var dirRight = false

    private var rightStickPointerId = MotionEvent.INVALID_POINTER_ID
    private var rightStickDx = 0f
    private var rightStickDy = 0f

    private val pointerToButton = HashMap<Int, String>()
    private val pressedButtons = HashSet<String>()
    private var visibleControls: List<PlayerTouchSpec> = computeVisibleControls()
    private var specById: Map<String, PlayerTouchSpec> = visibleControls.associateBy { it.id }
    private var useAnalogStick: Boolean = config.useAnalogStick

    private val pillIds = setOf(
        "START", "SELECT", "L", "R", "L2", "R2", "L3", "R3", "FAST_FORWARD", "SAVE", "MENU",
    )
    private val wideShoulderIds = setOf("L", "R", "L2", "R2")
    private val faceIds = setOf("A", "B", "X", "Y")
    private val nonTurboIds = setOf("STICK_OR_DPAD", "RIGHT_STICK", "MENU", "SAVE", "FAST_FORWARD")

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    private fun computeVisibleControls(): List<PlayerTouchSpec> {
        val source = if (!isLandscape && config.portraitControls.isNotEmpty()) {
            config.portraitControls
        } else {
            config.controls
        }
        return source.filter { it.visible }
    }

    fun updateLayout(newConfig: PlayerControls, landscape: Boolean) {
        releaseAllInputs()
        config = newConfig
        isLandscape = landscape
        useAnalogStick = newConfig.useAnalogStick
        visibleControls = computeVisibleControls()
        specById = visibleControls.associateBy { it.id }
        invalidate()
    }

    fun setAnalogStickMode(enabled: Boolean) {
        if (useAnalogStick != enabled) {
            useAnalogStick = enabled
            invalidate()
        }
    }

    fun releaseAllInputs() {
        releaseStick()
        releaseRightStick()
        val old = pressedButtons.toList()
        pointerToButton.clear()
        pressedButtons.clear()
        turboRunnables.values.forEach { handler.removeCallbacks(it) }
        turboRunnables.clear()
        turboStates.clear()
        old.forEach { listener.onButtonChanged(it, false) }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        turboRunnables.values.forEach { handler.removeCallbacks(it) }
        turboRunnables.clear()
        turboStates.clear()
        super.onDetachedFromWindow()
    }

    private fun baseUnit(): Float = min(width, height).coerceAtLeast(1) * 0.088f

    private fun accentColor(): Int = config.buttonColorArgb?.toInt() ?: Color.rgb(0, 229, 255)

    private fun secondaryAccentColor(): Int {
        val custom = config.buttonColorArgb?.toInt() ?: return Color.rgb(124, 77, 255)
        return Color.rgb(
            (Color.red(custom) * 0.72f).toInt(),
            (Color.green(custom) * 0.72f).toInt(),
            (Color.blue(custom) * 0.72f).toInt(),
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun isLightColor(color: Int): Boolean {
        val lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        return lum > 165.0
    }

    private fun centerX(spec: PlayerTouchSpec): Float {
        if (spec.id == "STICK_OR_DPAD") {
            val anchor = floatingAnchorX
            if (anchor != null) return anchor
        }
        val frac = if (config.leftHanded) 1f - spec.xFraction else spec.xFraction
        return frac * width
    }

    private fun centerY(spec: PlayerTouchSpec): Float {
        if (spec.id == "STICK_OR_DPAD") {
            val anchor = floatingAnchorY
            if (anchor != null) return anchor
        }
        return spec.yFraction * height
    }

    private fun effectiveScale(spec: PlayerTouchSpec): Float =
        (spec.scale * config.globalScale).coerceIn(0.45f, 2.2f)

    private fun effectiveAlpha(spec: PlayerTouchSpec): Int =
        ((spec.alpha * config.globalOpacity).coerceIn(0.15f, 1f) * 255f).toInt()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val unit = baseUnit()
        val accent = accentColor()
        val secondary = secondaryAccentColor()
        val style = config.buttonStyle

        for (spec in visibleControls) {
            val cx = centerX(spec)
            val cy = centerY(spec)
            val scale = effectiveScale(spec)
            val alpha = effectiveAlpha(spec)
            when (spec.id) {
                "STICK_OR_DPAD" -> drawPad(
                    canvas = canvas,
                    cx = cx,
                    cy = cy,
                    radius = unit * 1.90f * scale,
                    alpha = alpha,
                    accent = accent,
                    secondary = secondary,
                    style = style,
                    analog = useAnalogStick,
                    dx = stickDx,
                    dy = stickDy,
                    isRight = false,
                )
                "RIGHT_STICK" -> drawPad(
                    canvas = canvas,
                    cx = cx,
                    cy = cy,
                    radius = unit * 1.52f * scale,
                    alpha = alpha,
                    accent = accent,
                    secondary = secondary,
                    style = style,
                    analog = true,
                    dx = rightStickDx,
                    dy = rightStickDy,
                    isRight = true,
                )
                else -> {
                    val pressed = spec.id in pressedButtons
                    if (spec.id in pillIds) {
                        drawPillButton(canvas, spec, cx, cy, unit * scale, alpha, accent, style, pressed)
                    } else {
                        drawActionButton(canvas, spec, cx, cy, unit * 0.78f * scale, alpha, accent, style, pressed)
                    }
                }
            }
        }
    }

    private fun drawPad(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Int,
        accent: Int,
        secondary: Int,
        style: String,
        analog: Boolean,
        dx: Float,
        dy: Float,
        isRight: Boolean,
    ) {
        fillPaint.color = when (style) {
            "solid" -> withAlpha(accent, (alpha * 0.28f).toInt())
            "glass" -> Color.argb((alpha * 0.14f).toInt(), 255, 255, 255)
            "neon" -> withAlpha(accent, (alpha * 0.10f).toInt())
            else -> Color.argb((alpha * 0.18f).toInt(), 22, 26, 43)
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val strokeW = radius * 0.055f
        if (style == "neon") {
            glowPaint.color = withAlpha(accent, (alpha * 0.30f).toInt())
            glowPaint.strokeWidth = strokeW * 2.8f
            canvas.drawCircle(cx, cy, radius, glowPaint)
        }
        strokePaint.color = withAlpha(accent, if (style == "glass") (alpha * 0.72f).toInt() else alpha)
        strokePaint.strokeWidth = strokeW
        canvas.drawCircle(cx, cy, radius, strokePaint)

        if (analog) {
            val thumbR = radius * if (isRight) 0.46f else 0.42f
            val tx = cx + dx * (radius - thumbR * 0.65f)
            val ty = cy + dy * (radius - thumbR * 0.65f)
            thumbPaint.shader = LinearGradient(
                tx - thumbR, ty, tx + thumbR, ty,
                withAlpha(secondary, alpha),
                withAlpha(accent, alpha),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(tx, ty, thumbR, thumbPaint)
            if (isRight) {
                strokePaint.color = Color.argb((alpha * 0.55f).toInt(), 255, 255, 255)
                strokePaint.strokeWidth = thumbR * 0.10f
                canvas.drawCircle(tx, ty, thumbR * 0.46f, strokePaint)
            }
        } else {
            val arm = radius * 0.72f
            val thick = radius * 0.28f
            thumbPaint.shader = LinearGradient(
                cx - arm, cy, cx + arm, cy,
                withAlpha(secondary, (alpha * 0.88f).toInt()),
                withAlpha(accent, (alpha * 0.88f).toInt()),
                Shader.TileMode.CLAMP,
            )
            tmpRect.set(cx - thick, cy - arm, cx + thick, cy + arm)
            canvas.drawRoundRect(tmpRect, thick * 0.45f, thick * 0.45f, thumbPaint)
            tmpRect.set(cx - arm, cy - thick, cx + arm, cy + thick)
            canvas.drawRoundRect(tmpRect, thick * 0.45f, thick * 0.45f, thumbPaint)
        }
    }

    private fun buttonFillColor(style: String, accent: Int, alpha: Int, pressed: Boolean): Int = when (style) {
        "solid" -> withAlpha(accent, (alpha * if (pressed) 0.90f else 0.56f).toInt())
        "glass" -> if (pressed) withAlpha(accent, (alpha * 0.48f).toInt()) else Color.argb((alpha * 0.16f).toInt(), 255, 255, 255)
        "neon" -> withAlpha(accent, (alpha * if (pressed) 0.46f else 0.12f).toInt())
        else -> if (pressed) withAlpha(secondaryAccentColor(), (alpha * 0.62f).toInt()) else Color.argb((alpha * 0.24f).toInt(), 22, 26, 43)
    }

    private fun drawActionButton(
        canvas: Canvas,
        spec: PlayerTouchSpec,
        cx: Float,
        cy: Float,
        r: Float,
        alpha: Int,
        accent: Int,
        style: String,
        pressed: Boolean,
    ) {
        fillPaint.color = buttonFillColor(style, accent, alpha, pressed)
        val strokeW = r * if (style == "neon") 0.12f else 0.10f
        strokePaint.color = withAlpha(accent, if (style == "glass") (alpha * 0.72f).toInt() else alpha)
        strokePaint.strokeWidth = strokeW
        val drawGlow = style == "neon"
        if (drawGlow) {
            glowPaint.color = withAlpha(accent, (alpha * if (pressed) 0.48f else 0.28f).toInt())
            glowPaint.strokeWidth = strokeW * 2.8f
        }

        when (config.buttonShape) {
            "diamond" -> {
                val d = r * 1.10f
                tmpPath.reset()
                tmpPath.moveTo(cx, cy - d)
                tmpPath.lineTo(cx + d, cy)
                tmpPath.lineTo(cx, cy + d)
                tmpPath.lineTo(cx - d, cy)
                tmpPath.close()
                if (drawGlow) canvas.drawPath(tmpPath, glowPaint)
                canvas.drawPath(tmpPath, fillPaint)
                canvas.drawPath(tmpPath, strokePaint)
            }
            "rounded_square" -> {
                tmpRect.set(cx - r, cy - r, cx + r, cy + r)
                val cr = r * 0.36f
                if (drawGlow) canvas.drawRoundRect(tmpRect, cr, cr, glowPaint)
                canvas.drawRoundRect(tmpRect, cr, cr, fillPaint)
                canvas.drawRoundRect(tmpRect, cr, cr, strokePaint)
            }
            "square" -> {
                tmpRect.set(cx - r, cy - r, cx + r, cy + r)
                val cr = r * 0.12f
                if (drawGlow) canvas.drawRoundRect(tmpRect, cr, cr, glowPaint)
                canvas.drawRoundRect(tmpRect, cr, cr, fillPaint)
                canvas.drawRoundRect(tmpRect, cr, cr, strokePaint)
            }
            else -> {
                if (drawGlow) canvas.drawCircle(cx, cy, r, glowPaint)
                canvas.drawCircle(cx, cy, r, fillPaint)
                canvas.drawCircle(cx, cy, r, strokePaint)
            }
        }

        val label = if (spec.turbo) "${spec.id}⚡" else spec.id
        textPaint.color = if (style == "solid" && isLightColor(accent)) {
            Color.argb(alpha, 17, 21, 38)
        } else {
            Color.argb(alpha, 248, 250, 252)
        }
        textPaint.textSize = r * if (spec.turbo) 0.64f else 0.80f
        val fm = textPaint.fontMetrics
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawPillButton(
        canvas: Canvas,
        spec: PlayerTouchSpec,
        cx: Float,
        cy: Float,
        unit: Float,
        alpha: Int,
        accent: Int,
        style: String,
        pressed: Boolean,
    ) {
        val baseLabel = when (spec.id) {
            "FAST_FORWARD" -> "FF"
            "SELECT" -> "SEL"
            "START" -> "STA"
            "MENU" -> "•••"
            else -> spec.id
        }
        val label = if (spec.turbo) "$baseLabel⚡" else baseLabel
        val halfW = unit * if (spec.id in wideShoulderIds) 0.86f else 0.78f
        val halfH = unit * 0.42f
        val cr = when (config.buttonShape) {
            "square" -> halfH * 0.22f
            "rounded_square" -> halfH * 0.55f
            else -> halfH
        }
        tmpRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
        fillPaint.color = buttonFillColor(style, accent, alpha, pressed)
        val strokeW = halfH * 0.14f
        if (style == "neon") {
            glowPaint.color = withAlpha(accent, (alpha * if (pressed) 0.44f else 0.26f).toInt())
            glowPaint.strokeWidth = strokeW * 2.6f
            canvas.drawRoundRect(tmpRect, cr, cr, glowPaint)
        }
        canvas.drawRoundRect(tmpRect, cr, cr, fillPaint)
        strokePaint.color = withAlpha(accent, if (style == "glass") (alpha * 0.72f).toInt() else (alpha * 0.92f).toInt())
        strokePaint.strokeWidth = strokeW
        canvas.drawRoundRect(tmpRect, cr, cr, strokePaint)

        textPaint.color = if (style == "solid" && isLightColor(accent)) {
            Color.argb(alpha, 17, 21, 38)
        } else {
            Color.argb(alpha, 248, 250, 252)
        }
        textPaint.textSize = halfH * 0.86f
        val fm = textPaint.fontMetrics
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        val pointerId = event.getPointerId(index)
        val unit = baseUnit()

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                listener.onAnyTouchDown()
                val x = event.getX(index)
                val y = event.getY(index)
                val hit = findClosestHit(x, y, unit)

                if (hit == null && config.floatingStick &&
                    stickPointerId == MotionEvent.INVALID_POINTER_ID &&
                    specById.containsKey("STICK_OR_DPAD") &&
                    isInFloatingPadZone(x)
                ) {
                    floatingAnchorX = x
                    floatingAnchorY = y
                    stickPointerId = pointerId
                    updateStick(x, y, unit)
                    triggerHaptic()
                    return true
                }

                if (action == MotionEvent.ACTION_DOWN && hit == null) {
                    // Let touches outside virtual buttons reach GLRetroView (DS/3DS stylus touch).
                    return false
                }

                when (hit) {
                    "STICK_OR_DPAD" -> {
                        stickPointerId = pointerId
                        floatingAnchorX = null
                        floatingAnchorY = null
                        updateStick(x, y, unit)
                        triggerHaptic()
                    }
                    "RIGHT_STICK" -> {
                        rightStickPointerId = pointerId
                        updateRightStick(x, y, unit)
                        triggerHaptic()
                    }
                    null -> Unit
                    else -> {
                        pointerToButton[pointerId] = hit
                        pressButtonIfNeeded(hit)
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (stickPointerId != MotionEvent.INVALID_POINTER_ID) {
                    val sIdx = event.findPointerIndex(stickPointerId)
                    if (sIdx >= 0) updateStick(event.getX(sIdx), event.getY(sIdx), unit)
                }
                if (rightStickPointerId != MotionEvent.INVALID_POINTER_ID) {
                    val rIdx = event.findPointerIndex(rightStickPointerId)
                    if (rIdx >= 0) updateRightStick(event.getX(rIdx), event.getY(rIdx), unit)
                }
                if (config.slideBetweenButtons && pointerToButton.isNotEmpty()) {
                    var changed = false
                    for (pid in pointerToButton.keys.toList()) {
                        val currentBtn = pointerToButton[pid] ?: continue
                        if (currentBtn !in faceIds) continue
                        val pIdx = event.findPointerIndex(pid)
                        if (pIdx < 0) continue
                        val nextFace = findClosestHit(event.getX(pIdx), event.getY(pIdx), unit, onlyIds = faceIds)
                        if (nextFace != null && nextFace != currentBtn) {
                            pointerToButton[pid] = nextFace
                            releaseButtonIfUnheld(currentBtn)
                            pressButtonIfNeeded(nextFace)
                            changed = true
                        }
                    }
                    if (changed) invalidate()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                when (pointerId) {
                    stickPointerId -> releaseStick()
                    rightStickPointerId -> releaseRightStick()
                    else -> {
                        val btn = pointerToButton.remove(pointerId)
                        if (btn != null) {
                            releaseButtonIfUnheld(btn)
                            invalidate()
                        }
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> releaseAllInputs()
        }
        return true
    }

    private fun isInFloatingPadZone(x: Float): Boolean {
        if (width <= 0) return false
        return if (config.leftHanded) x > width * 0.55f else x < width * 0.45f
    }

    private fun findClosestHit(x: Float, y: Float, unit: Float, onlyIds: Set<String>? = null): String? {
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE
        for (spec in visibleControls) {
            if (onlyIds != null && spec.id !in onlyIds) continue
            val cx = centerX(spec)
            val cy = centerY(spec)
            val scale = effectiveScale(spec)
            val hitR = when {
                spec.id == "STICK_OR_DPAD" -> unit * 2.25f * scale
                spec.id == "RIGHT_STICK" -> unit * 1.85f * scale
                spec.id in pillIds -> unit * 1.12f * scale
                else -> unit * 1.04f * scale
            }
            val d = hypot(x - cx, y - cy)
            if (d <= hitR && d < bestDist) {
                bestDist = d
                bestId = spec.id
            }
        }
        return bestId
    }

    private fun pressButtonIfNeeded(id: String) {
        if (!pressedButtons.add(id)) return
        triggerHaptic()
        val spec = specById[id]
        if (spec != null && spec.turbo && id !in nonTurboIds) {
            val intervalMs = (1000L / (config.turboSpeedHz.coerceIn(4, 24) * 2)).coerceAtLeast(20L)
            turboStates[id] = true
            listener.onButtonChanged(id, true)
            val runnable = object : Runnable {
                override fun run() {
                    if (id !in pressedButtons) {
                        turboRunnables.remove(id)
                        turboStates.remove(id)
                        return
                    }
                    val next = !(turboStates[id] ?: false)
                    turboStates[id] = next
                    listener.onButtonChanged(id, next)
                    handler.postDelayed(this, intervalMs)
                }
            }
            turboRunnables[id] = runnable
            handler.postDelayed(runnable, intervalMs)
        } else {
            listener.onButtonChanged(id, true)
        }
    }

    private fun releaseButtonIfUnheld(id: String) {
        if (pointerToButton.containsValue(id)) return
        if (!pressedButtons.remove(id)) return
        turboRunnables.remove(id)?.let { handler.removeCallbacks(it) }
        turboStates.remove(id)
        listener.onButtonChanged(id, false)
    }

    private fun updateStick(x: Float, y: Float, unit: Float) {
        val spec = specById["STICK_OR_DPAD"] ?: return
        val cx = centerX(spec)
        val cy = centerY(spec)
        val maxR = (unit * 1.90f * effectiveScale(spec)).coerceAtLeast(1f)
        var dx = ((x - cx) / maxR) * config.sensitivity.coerceIn(0.5f, 2.0f)
        var dy = ((y - cy) / maxR) * config.sensitivity.coerceIn(0.5f, 2.0f)
        var mag = hypot(dx, dy)
        if (mag > 1f) {
            dx /= mag
            dy /= mag
            mag = 1f
        }
        stickDx = dx
        stickDy = dy

        val dz = config.deadzone.coerceIn(0.05f, 0.6f)
        var outX = 0f
        var outY = 0f
        if (mag >= dz) {
            val scaled = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
            outX = (dx / mag) * scaled
            outY = (dy / mag) * scaled
        }

        val newUp: Boolean
        val newDown: Boolean
        val newLeft: Boolean
        val newRight: Boolean
        if (mag < dz) {
            newUp = false; newDown = false; newLeft = false; newRight = false
        } else if (config.allowDiagonals) {
            newUp = dy < -dz
            newDown = dy > dz
            newLeft = dx < -dz
            newRight = dx > dz
        } else if (abs(dx) >= abs(dy)) {
            newLeft = dx < 0f
            newRight = dx > 0f
            newUp = false
            newDown = false
            if (!useAnalogStick) outY = 0f
        } else {
            newUp = dy < 0f
            newDown = dy > 0f
            newLeft = false
            newRight = false
            if (!useAnalogStick) outX = 0f
        }

        dirUp = newUp; dirDown = newDown; dirLeft = newLeft; dirRight = newRight
        listener.onDirectionChanged(dirUp, dirDown, dirLeft, dirRight, outX, outY)
        invalidate()
    }

    private fun updateRightStick(x: Float, y: Float, unit: Float) {
        val spec = specById["RIGHT_STICK"] ?: return
        val cx = centerX(spec)
        val cy = centerY(spec)
        val maxR = (unit * 1.52f * effectiveScale(spec)).coerceAtLeast(1f)
        var dx = ((x - cx) / maxR) * config.sensitivity.coerceIn(0.5f, 2.0f)
        var dy = ((y - cy) / maxR) * config.sensitivity.coerceIn(0.5f, 2.0f)
        var mag = hypot(dx, dy)
        if (mag > 1f) {
            dx /= mag
            dy /= mag
            mag = 1f
        }
        rightStickDx = dx
        rightStickDy = dy

        val dz = config.deadzone.coerceIn(0.05f, 0.6f)
        var outX = 0f
        var outY = 0f
        if (mag >= dz) {
            val scaled = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
            outX = (dx / mag) * scaled
            outY = (dy / mag) * scaled
        }
        listener.onRightStickChanged(outX, outY)
        invalidate()
    }

    private fun releaseStick() {
        stickPointerId = MotionEvent.INVALID_POINTER_ID
        floatingAnchorX = null
        floatingAnchorY = null
        stickDx = 0f
        stickDy = 0f
        dirUp = false; dirDown = false; dirLeft = false; dirRight = false
        listener.onDirectionChanged(false, false, false, false, 0f, 0f)
        invalidate()
    }

    private fun releaseRightStick() {
        rightStickPointerId = MotionEvent.INVALID_POINTER_ID
        rightStickDx = 0f
        rightStickDy = 0f
        listener.onRightStickChanged(0f, 0f)
        invalidate()
    }

    private fun triggerHaptic() {
        if (!config.hapticsEnabled) return
        val (durationMs, amplitude) = when (config.hapticStrength) {
            "light" -> 12L to 45
            "strong" -> 30L to 220
            else -> 20L to 115
        }
        val vibrated = runCatching {
            val v = vibrator
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(durationMs)
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!vibrated) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }
}
