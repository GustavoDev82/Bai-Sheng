package com.grx.exclusive.overlay

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.grx.exclusive.bsse.BSSEConfig
import com.grx.exclusive.bsse.BSSEngine
import com.grx.exclusive.bsse.PrecisionAccumulator
import com.grx.exclusive.shizuku.ShizukuBridge
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.math.hypot

/**
 * Controlador da bolha de sensibilidade.
 *
 * Quando ativada, processa os deltas de toque atraves do motor BSSE
 * e injeta eventos corrigidos via Shizuku.
 */

private class OneEuroFilter1D(
    private val minCutoff: Double = 1.6,
    private val beta: Double = 0.035,
    private val dCutoff: Double = 1.0
) {
    private var prevValue: Double? = null
    private var prevDerivative: Double = 0.0
    private var lastTimestampNs: Long? = null

    fun reset() {
        prevValue = null
        prevDerivative = 0.0
        lastTimestampNs = null
    }

    fun filter(value: Double, timestampNs: Long): Double {
        if (!value.isFinite()) return prevValue ?: 0.0

        val prevTs = lastTimestampNs
        lastTimestampNs = timestampNs
        val xPrev = prevValue
        if (prevTs == null || xPrev == null || timestampNs <= prevTs) {
            prevValue = value
            return value
        }

        val dt = ((timestampNs - prevTs).coerceAtLeast(1L)) / 1_000_000_000.0
        val rawDerivative = (value - xPrev) / dt
        val alphaD = smoothingAlpha(dt, dCutoff)
        val dxHat = alphaD * rawDerivative + (1.0 - alphaD) * prevDerivative
        prevDerivative = dxHat

        val cutoff = minCutoff + beta * abs(dxHat)
        val alpha = smoothingAlpha(dt, cutoff)
        val xHat = alpha * value + (1.0 - alpha) * xPrev
        prevValue = xHat
        return xHat
    }

    private fun smoothingAlpha(dt: Double, cutoff: Double): Double {
        val tau = 1.0 / (2.0 * PI * cutoff.coerceAtLeast(0.01))
        return 1.0 / (1.0 + tau / dt)
    }
}

private fun applyDirectionalSnap(
    dx: Float,
    dy: Float,
    coneDegrees: Float = 20.0f, crossAttenuation: Float = 0.20f
): Pair<Float, Float> {
    if (!dx.isFinite() || !dy.isFinite()) return 0f to 0f
    val mag = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (mag < 0.001f) return dx to dy

    val angleDeg = (atan2(abs(dy).toDouble(), abs(dx).toDouble()) * 180.0 / PI).toFloat()
    val cone = coneDegrees.coerceIn(1f, 40f)
    val crossFactor = crossAttenuation.coerceIn(0f, 1f)

    if (angleDeg <= cone) {
        val weight = 1f - (angleDeg / cone)
        val scaleY = 1f - weight * (1f - crossFactor)
        return dx to (dy * scaleY)
    }

    if (angleDeg >= 90f - cone) {
        val weight = 1f - ((90f - angleDeg) / cone)
        val scaleX = 1f - weight * (1f - crossFactor)
        return (dx * scaleX) to dy
    }

    return dx to dy
}

class SensitivityOverlayController(
    private val context: Context
) {
    private val appContext = context.applicationContext
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchExecutor = Executors.newSingleThreadExecutor()
    private val touchSlop = ViewConfiguration.get(appContext).scaledTouchSlop

    @Volatile private var bubbleView: View? = null
    @Volatile private var panelView: View? = null
    @Volatile private var touchAreaView: View? = null

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var touchAreaParams: WindowManager.LayoutParams? = null

    private var touchAreaSwitch: Switch? = null
    private val injectionBreaker = InjectionFailureBreaker()

    @Volatile var sensitivityX: Float = 0.85f
        private set
    @Volatile var sensitivityY: Float = 1.15f
        private set
    @Volatile var antiTremor: Float = 0.18f
        private set
    @Volatile var precision: Float = 1.05f
        private set
    @Volatile var touchAreaVisible: Boolean = false
        private set
    @Volatile var injectionEnabled: Boolean = true
    @Volatile var aimModeEnabled: Boolean = false

    private val aimMapper = AimMapper()
    @Volatile private var aimProfile: AimProfile = AimProfile()

    @Volatile private var bsseConfig: BSSEConfig = BSSEConfig.default().copy(
        sensitivityX = sensitivityX,
        sensitivityY = sensitivityY
    )
    @Volatile private var bsseEngine: BSSEngine = BSSEngine(bsseConfig)

    private var smoothedDx = 0f
    private var smoothedDy = 0f
    private var mappedX = 0f
    private var mappedY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var activeDownTime = 0L
    private var isInjectingStroke = false

    private val accumulatorX = PrecisionAccumulator()
    private val accumulatorY = PrecisionAccumulator()
    private val oneEuroX = OneEuroFilter1D(minCutoff = 1.35, beta = 0.045, dCutoff = 1.0)
    private val oneEuroY = OneEuroFilter1D(minCutoff = 1.35, beta = 0.045, dCutoff = 1.0)

    @Volatile
    var isActive: Boolean = false
        private set

    private fun resetPcGesture() {
        smoothedDx = 0f
        smoothedDy = 0f
        accumulatorX.reset()
        accumulatorY.reset()
        oneEuroX.reset()
        oneEuroY.reset()
    }

    private fun applyPcAxisStep(
        rawDelta: Float,
        prevSmoothed: Float,
        gain: Float,
        accumulator: PrecisionAccumulator,
        coord: Float,
        minBound: Float,
        maxBound: Float,
        centerReset: Float
    ): Triple<Float, Float, Float> {
        val speed = kotlin.math.abs(rawDelta)
        val adaptiveBoost = ((speed - 2f) / 18f).coerceIn(0f, 0.30f)
        val alpha = ((1f - antiTremor * 0.75f) + adaptiveBoost).coerceIn(0.35f, 1.0f)
        val filtered = prevSmoothed + alpha * (rawDelta - prevSmoothed)

        val scaledDelta = (filtered * gain * precision).toDouble()
        val acc = try {
            accumulator.push(scaledDelta)
        } catch (_: IllegalArgumentException) {
            accumulator.reset()
            accumulator.push(scaledDelta.coerceIn(-10000.0, 10000.0))
        }

        val step = (acc.whole.toDouble() + acc.remainder).toFloat()
        val margin = 48f
        var nextCoord = coord + step

        if (nextCoord <= minBound + margin || nextCoord >= maxBound - margin) {
            nextCoord = centerReset.coerceIn(minBound + margin, maxBound - margin)
        } else {
            nextCoord = nextCoord.coerceIn(minBound, maxBound)
        }

        return Triple(filtered, step, nextCoord)
    }

    private fun dp(value: Int): Int =
        (value * appContext.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private fun baseOverlayFlags(touchable: Boolean = true): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }


    /**
     * Ativa o overlay. Retorna true se conseguiu criar a bolha.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (bubbleView != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

        if (!ShizukuBridge.isConnected()) {
            return false
        }

        ShizukuBridge.bindInputInjector()

        if (Looper.myLooper() == Looper.getMainLooper()) {
            return createBubble()
        }

        val task = FutureTask<Boolean> { createBubble() }
        mainHandler.post(task)
        return try {
            task.get(3, TimeUnit.SECONDS)
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubble(): Boolean {
        if (bubbleView != null) return true

        val size = dp(52)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseOverlayFlags(touchable = true),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(140)
        }

        val view = TextView(appContext).apply {
            text = "BS"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6134E96"))
                setStroke(dp(2), Color.parseColor("#7CC4FF"))
            }
            elevation = dp(10).toFloat()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var downTimeMs = 0L
        var movedBeyondSlop = false

        view.setOnTouchListener { v, event ->
            val metrics = appContext.resources.displayMetrics
            val maxX = (metrics.widthPixels - size).coerceAtLeast(0)
            val maxY = (metrics.heightPixels - size).coerceAtLeast(0)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    downTimeMs = System.currentTimeMillis()
                    movedBeyondSlop = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (hypot(dx.toFloat(), dy.toFloat()) > touchSlop) {
                        movedBeyondSlop = true
                    }
                    params.x = (startX + dx).coerceIn(0, maxX)
                    params.y = (startY + dy).coerceIn(0, maxY)
                    safeUpdateView(v, params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTimeMs
                    if (!movedBeyondSlop) {
                        if (elapsed >= 600L) {
                            openMainApp()
                        } else {
                            togglePanel()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }

        return try {
            windowManager.addView(view, params)
            bubbleView = view
            bubbleParams = params
            isActive = true
            true
        } catch (_: Exception) {
            bubbleView = null
            bubbleParams = null
            isActive = false
            false
        }
    }

    /**
     * Desativa o overlay e remove bolha, painel e area de toques.
     */
    fun disable() {
        val removeAll = Runnable {
            bubbleView?.let {
                try {
                    windowManager.removeView(it)
                } catch (_: Exception) {
                }
            }
            bubbleView = null
            bubbleParams = null
            removePanel()
            removeTouchArea()
            isActive = false
        }
        if (Looper.myLooper() == Looper.getMainLooper()) removeAll.run() else mainHandler.post(removeAll)
    }

    fun togglePanel() {
        if (panelView != null) {
            removePanel()
            return
        }
        if (!Settings.canDrawOverlays(appContext)) return

        val showPanel = Runnable {
            if (panelView != null) return@Runnable

            val panelWidth = dp(296)
            val params = WindowManager.LayoutParams(
                panelWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                baseOverlayFlags(touchable = true),
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(76)
                y = dp(120)
            }

            val root = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                elevation = dp(14).toFloat()
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor("#E60D1625"))
                    setStroke(dp(1), Color.parseColor("#2B4C74"))
                }
            }

            val title = TextView(appContext).apply {
                text = "BAI SHENG - CONTROLE X/Y"
                textSize = 11f
                setTextColor(Color.parseColor("#63B4FF"))
            }
            root.addView(title)

            fun addSlider(
                labelText: String,
                initial: Int,
                max: Int,
                formatter: (Int) -> String,
                onChange: (Int) -> Unit
            ) {
                val label = TextView(appContext).apply {
                    text = "$labelText: ${formatter(initial)}"
                    textSize = 11f
                    setTextColor(Color.parseColor("#F3F7FF"))
                    setPadding(0, dp(10), 0, dp(4))
                }
                val seek = SeekBar(appContext).apply {
                    this.max = max
                    progress = initial
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(seekBar: SeekBar?, progressValue: Int, fromUser: Boolean) {
                            label.text = "$labelText: ${formatter(progressValue)}"
                            onChange(progressValue)
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                    })
                }
                root.addView(label)
                root.addView(seek)
            }

            addSlider("Eixo X", (sensitivityX * 100).toInt().coerceIn(10, 300), 300, { "${it / 100f}x" }) {
                updateSensitivity((it / 100f).coerceAtLeast(0.10f), sensitivityY)
            }
            addSlider("Eixo Y", (sensitivityY * 100).toInt().coerceIn(10, 300), 300, { "${it / 100f}x" }) {
                updateSensitivity(sensitivityX, (it / 100f).coerceAtLeast(0.10f))
            }
            addSlider("Anti-tremor", (antiTremor * 100).toInt().coerceIn(0, 85), 85, { "$it%" }) {
                antiTremor = (it / 100f).coerceIn(0f, 0.85f)
            }
            addSlider("Precisao", (precision * 100).toInt().coerceIn(20, 200), 200, { "${it / 100f}" }) {
                precision = (it / 100f).coerceIn(0.20f, 2.00f)
            }

            val areaSwitch = Switch(appContext).apply {
                text = "Area de toques"
                isChecked = touchAreaVisible
                setTextColor(Color.parseColor("#DCEAFF"))
                setPadding(0, dp(12), 0, dp(6))
                setOnCheckedChangeListener { _, checked ->
                    setTouchAreaVisible(checked)
                }
            }
            touchAreaSwitch = areaSwitch
            root.addView(areaSwitch)

            val injectSwitch = Switch(appContext).apply {
                text = "Injecao Shizuku"
                isChecked = injectionEnabled
                setTextColor(Color.parseColor("#DCEAFF"))
                setPadding(0, dp(4), 0, dp(10))
                setOnCheckedChangeListener { _, checked ->
                    injectionEnabled = checked
                }
            }
            root.addView(injectSwitch)

            val aimSwitch = Switch(appContext).apply {
                text = "Modo mira (emulador)"
                isChecked = aimModeEnabled
                setTextColor(Color.parseColor("#DCEAFF"))
                setPadding(0, dp(4), 0, dp(6))
                setOnCheckedChangeListener { _, checked ->
                    aimModeEnabled = checked
                    aimMapper.reset()
                }
            }
            root.addView(aimSwitch)

            val aimSpeedLabel = TextView(appContext).apply {
                text = "Mira: ${aimProfile.fingerPxPer360.toInt()} px/360°"
                textSize = 10f
                setTextColor(Color.parseColor("#8FB7DE"))
                setPadding(0, dp(2), 0, dp(2))
            }
            val aimSpeed = SeekBar(appContext).apply {
                min = 60
                max = 800
                progress = aimProfile.fingerPxPer360.toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                        aimProfile = aimProfile.copy(fingerPxPer360 = value.toFloat())
                        aimSpeedLabel.text = "Mira: $value px/360°"
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            }
            root.addView(aimSpeedLabel)
            root.addView(aimSpeed)

            val closeBtn = Button(appContext).apply {
                text = "Fechar painel"
                textSize = 11f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#176ED0"))
                }
                setOnClickListener { removePanel() }
            }
            root.addView(closeBtn)

            try {
                windowManager.addView(root, params)
                panelView = root
                panelParams = params
            } catch (_: Exception) {
                panelView = null
                panelParams = null
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) showPanel.run() else mainHandler.post(showPanel)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun setTouchAreaVisible(visible: Boolean) {
        if (!visible) {
            val hide = Runnable {
                deactivateTouchArea()
            }
            if (Looper.myLooper() == Looper.getMainLooper()) hide.run() else mainHandler.post(hide)
            return
        }

        // Precondição: sem injetor ativo, a área em tela cheia consumiria
        // todos os toques sem reinjetá-los — travando o aparelho.
        if (!ShizukuBridge.isConnected()) {
            ShizukuBridge.bindInputInjector()
        }
        if (ShizukuBridge.getInputInjector() == null) {
            touchAreaVisible = false
            syncTouchAreaSwitch()
            Toast.makeText(
                appContext,
                "Conecte o Shizuku antes de ativar a área de toques.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        injectionBreaker.reset()

        val runOnUi = Runnable {
            if (touchAreaView != null || !Settings.canDrawOverlays(appContext)) return@Runnable

            val metrics = appContext.resources.displayMetrics
            val screenW = metrics.widthPixels
            val screenH = metrics.heightPixels

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                baseOverlayFlags(touchable = true),
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }

            val areaBox = View(appContext).apply {
                // Full-screen transparente — captura toque em qualquer lugar (estilo Raikiri)
                setBackgroundColor(Color.TRANSPARENT)
            }

            areaBox.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.rawX
                        lastY = event.rawY
                        mappedX = event.rawX
                        mappedY = event.rawY
                        resetPcGesture()
                        aimMapper.reset()
                        activeDownTime = System.currentTimeMillis()
                        isInjectingStroke = true
                        dispatchTouch(MotionEvent.ACTION_DOWN, mappedX, mappedY, activeDownTime)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (aimModeEnabled) {
                            // Modo mira: processa também as amostras históricas
                            // do MotionEvent, elevando a taxa de amostragem.
                            val history = event.historySize
                            for (i in 0 until history) {
                                processAimSample(
                                    event.getHistoricalX(i),
                                    event.getHistoricalY(i),
                                    event.getHistoricalEventTime(i)
                                )
                            }
                            processAimSample(event.x, event.y, event.eventTime)
                        } else {
                            processPanSample(event)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        val action = if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                            MotionEvent.ACTION_CANCEL
                        } else {
                            MotionEvent.ACTION_UP
                        }
                        if (isInjectingStroke) {
                            dispatchTouch(action, mappedX, mappedY, activeDownTime)
                            isInjectingStroke = false
                        }
                        resetPcGesture()
                        aimMapper.reset()
                        true
                    }
                    else -> false
                }
            }

            try {
                windowManager.addView(areaBox, params)
                touchAreaView = areaBox
                touchAreaParams = params
                touchAreaVisible = true
                raiseSystemChrome()
            } catch (_: Exception) {
                touchAreaView = null
                touchAreaParams = null
                touchAreaVisible = false
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) runOnUi.run() else mainHandler.post(runOnUi)
    }

    /**
     * Caminho do modo mira: delta do dedo → AimMapper (axis-lock + px/360°)
     * → filtro One Euro → acumulador de precisão → injeção sincronizada.
     */
    private fun processAimSample(x: Float, y: Float, eventTimeMs: Long) {
        val dx = x - lastX
        val dy = y - lastY
        lastX = x
        lastY = y

        val (aimDx, aimDy) = aimMapper.map(dx, dy)
        if (aimDx == 0f && aimDy == 0f) return

        val nowNs = System.nanoTime()
        val filteredDx = oneEuroX.filter(aimDx.toDouble(), nowNs).toFloat()
        val filteredDy = oneEuroY.filter(aimDy.toDouble(), nowNs).toFloat()

        val metrics = appContext.resources.displayMetrics
        val maxW = metrics.widthPixels.toFloat()
        val maxH = metrics.heightPixels.toFloat()

        val (nextSmoothedX, _, nextX) = applyPcAxisStep(
            rawDelta = filteredDx,
            prevSmoothed = smoothedDx,
            gain = sensitivityX,
            accumulator = accumulatorX,
            coord = mappedX,
            minBound = 0f,
            maxBound = maxW,
            centerReset = maxW * 0.5f
        )
        val (nextSmoothedY, _, nextY) = applyPcAxisStep(
            rawDelta = filteredDy,
            prevSmoothed = smoothedDy,
            gain = sensitivityY,
            accumulator = accumulatorY,
            coord = mappedY,
            minBound = 0f,
            maxBound = maxH,
            centerReset = maxH * 0.5f
        )

        smoothedDx = nextSmoothedX
        smoothedDy = nextSmoothedY
        mappedX = nextX
        mappedY = nextY

        if (isInjectingStroke) {
            dispatchTouch(
                MotionEvent.ACTION_MOVE,
                mappedX,
                mappedY,
                activeDownTime,
                eventTime = eventTimeMs,
                waitForResult = true
            )
        }
    }

    /** Caminho original (pan/arraste), sem modo mira: amostra mais recente apenas. */
    private fun processPanSample(event: MotionEvent) {
        val rawDx = event.rawX - lastX
        val rawDy = event.rawY - lastY
        val (snappedDx, snappedDy) = applyDirectionalSnap(rawDx, rawDy, coneDegrees = 20.0f, crossAttenuation = 0.20f)
        val nowNs = System.nanoTime()
        val filteredDx = oneEuroX.filter(snappedDx.toDouble(), nowNs).toFloat()
        val filteredDy = oneEuroY.filter(snappedDy.toDouble(), nowNs).toFloat()
        lastX = event.rawX
        lastY = event.rawY

        val metrics = appContext.resources.displayMetrics
        val maxW = metrics.widthPixels.toFloat()
        val maxH = metrics.heightPixels.toFloat()

        val (nextSmoothedX, _, nextX) = applyPcAxisStep(
            rawDelta = filteredDx,
            prevSmoothed = smoothedDx,
            gain = sensitivityX,
            accumulator = accumulatorX,
            coord = mappedX,
            minBound = 0f,
            maxBound = maxW,
            centerReset = maxW * 0.5f
        )
        val (nextSmoothedY, _, nextY) = applyPcAxisStep(
            rawDelta = filteredDy,
            prevSmoothed = smoothedDy,
            gain = sensitivityY,
            accumulator = accumulatorY,
            coord = mappedY,
            minBound = 0f,
            maxBound = maxH,
            centerReset = maxH * 0.5f
        )

        smoothedDx = nextSmoothedX
        smoothedDy = nextSmoothedY
        mappedX = nextX
        mappedY = nextY

        if (isInjectingStroke) {
            dispatchTouch(MotionEvent.ACTION_MOVE, mappedX, mappedY, activeDownTime)
        }
    }

    /**
     * Reinsere bolha e painel acima da área de toques. O WindowManager empilha
     * overlays do mesmo tipo pela ordem de inserção; sem isso, a área em tela
     * cheia cobriria a bolha e o painel, retirando a única rota de escape.
     */
    private fun raiseSystemChrome() {
        bubbleParams?.let { params ->
            bubbleView?.let { view ->
                try {
                    windowManager.removeView(view)
                    windowManager.addView(view, params)
                } catch (_: Exception) {
                }
            }
        }
        panelParams?.let { params ->
            panelView?.let { view ->
                try {
                    windowManager.removeView(view)
                    windowManager.addView(view, params)
                } catch (_: Exception) {
                }
            }
        }
    }

    /** Reatribui o listener preservando o estado atual do switch do painel. */
    private fun syncTouchAreaSwitch() {
        touchAreaSwitch?.let { sw ->
            val checked = touchAreaVisible
            if (sw.isChecked != checked) {
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = checked
                sw.setOnCheckedChangeListener { _, value ->
                    setTouchAreaVisible(value)
                }
            }
        }
    }

    private fun dispatchTouch(
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long = System.currentTimeMillis(),
        waitForResult: Boolean = false
    ) {
        if (!injectionEnabled) return
        val injector = ShizukuBridge.getInputInjector()
        if (injector == null) {
            handleInjectionFailure()
            return
        }
        touchExecutor.execute {
            try {
                if (waitForResult) {
                    injector.injectTouchSync(action, x, y, downTime, eventTime)
                } else {
                    injector.injectTouch(action, x, y, downTime, eventTime)
                }
                injectionBreaker.recordSuccess()
            } catch (_: Exception) {
                handleInjectionFailure()
            }
        }
    }

    /**
     * Falhas de injeção em sequência disparam o circuit breaker: a área de
     * toques é removida para devolver o toque físico ao usuário antes que
     * o aparelho fique sem resposta.
     */
    private fun handleInjectionFailure() {
        if (!injectionBreaker.recordFailure()) return
        injectionBreaker.reset()
        val escape = Runnable {
            if (touchAreaView != null) {
                deactivateTouchArea()
                Toast.makeText(
                    appContext,
                    "Injeção via Shizuku falhou. Área de toques desativada para liberar o toque.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) escape.run() else mainHandler.post(escape)
    }

    /** Remove a área de toques, sincroniza estado e reflete no switch do painel. */
    private fun deactivateTouchArea() {
        removeTouchArea()
        touchAreaVisible = false
        touchAreaSwitch?.let { sw ->
            if (sw.isChecked) {
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = false
                sw.setOnCheckedChangeListener { _, checked ->
                    setTouchAreaVisible(checked)
                }
            }
        }
    }

    /**
     * Atualiza os parametros de ajuste fino (anti-tremor e precisao).
     */
    fun updateTuning(antiTremor: Float, precision: Float) {
        if (antiTremor.isFinite()) {
            this.antiTremor = antiTremor.coerceIn(0f, 0.85f)
        }
        if (precision.isFinite()) {
            this.precision = precision.coerceIn(0.20f, 2.00f)
        }
    }

    /**
     * Atualiza a sensibilidade X/Y e reconstroi o engine.
     */
    fun updateSensitivity(x: Float, y: Float) {
        if (x.isFinite()) sensitivityX = x.coerceAtLeast(0.1f)
        if (y.isFinite()) sensitivityY = y.coerceAtLeast(0.1f)
        val updatedConfig = bsseConfig.copy(
            virtualCpi = bsseConfig.virtualCpi,
            targetCm360 = bsseConfig.targetCm360,
            sensitivityX = sensitivityX,
            sensitivityY = sensitivityY
        )
        bsseConfig = updatedConfig
        bsseEngine = BSSEngine(updatedConfig)
    }

    /**
     * Obtem a configuracao atual do BSSE.
     */
    fun getBsseConfig(): BSSEConfig = bsseConfig

    /**
     * Destroi completamente o controlador.
     */
    fun destroy() {
        disable()
        touchExecutor.shutdownNow()
    }

    private fun removePanel() {
        panelView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        panelView = null
        panelParams = null
        touchAreaSwitch = null
    }

    private fun removeTouchArea() {
        touchAreaView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        touchAreaView = null
        touchAreaParams = null
    }

    private fun safeUpdateView(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun openMainApp() {
        val intent = appContext.packageManager
            .getLaunchIntentForPackage(appContext.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (intent != null) {
            appContext.startActivity(intent)
        }
    }
}
