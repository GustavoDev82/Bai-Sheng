package com.grx.exclusive.overlay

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
import com.grx.exclusive.bsse.PrecisionAccumulator
import com.grx.exclusive.shizuku.ShizukuBridge
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.math.hypot

/**
 * Controlador da bolha de sensibilidade.
 *
 * Quando ativada, processa os deltas de toque através do motor BSSE
 * e injeta eventos corrigidos via Shizuku [IInputInjector].
 */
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

    @Volatile var sensitivityX: Float = 1.40f
        private set
    @Volatile var sensitivityY: Float = 1.70f
        private set
    @Volatile var antiTremor: Float = 0.25f
        private set
    @Volatile var precision: Float = 1.00f
        private set
    @Volatile var touchAreaVisible: Boolean = false
        private set
    @Volatile var injectionEnabled: Boolean = true
        private set

    private var smoothedDx = 0f
    private var smoothedDy = 0f
    private var mappedX = 0f
    private var mappedY = 0f
    private var activeDownTime = 0L
    private var isInjectingStroke = false

    private val accumulatorX = PrecisionAccumulator()
    private val accumulatorY = PrecisionAccumulator()

    private fun resetPcGesture() {
        smoothedDx = 0f
        smoothedDy = 0f
        accumulatorX.reset()
        accumulatorY.reset()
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
        val adaptiveBoost = ((speed - 2f) / 18f).coerceIn(0f, 0.55f)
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

/** Se a bolha está ativa (overlay visível e injetor funcionando). */
    @Volatile
    var isActive: Boolean = false
        private set

    private fun dp(value: Int): Int {
        return (value * appContext.resources.displayMetrics.density).toInt()
    }

    /**
     * Ativa o overlay. Retorna true se conseguiu criar a bolha.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun enable(): Boolean {
        if (bubble != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

        // Garante que o Shizuku esteja conectado para injeção
        if (!ShizukuBridge.isConnected()) {
            return false
        }

        // Reconecta o injetor se necessário
        ShizukuBridge.bindInputInjector()

        if (Looper.myLooper() == Looper.getMainLooper()) {
            return createBubble()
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
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        flags = if (touchable) {
            flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    fun enable(): Boolean {
        if (!Settings.canDrawOverlays(appContext)) return false
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return ensureBubbleCreated()
        }
        val task = FutureTask { ensureBubbleCreated() }
        mainHandler.post(task)
        return try {
            task.get(3, TimeUnit.SECONDS)
        } catch (_: Exception) {
            task.cancel(false)
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureBubbleCreated(): Boolean {
        if (bubbleView != null) return true
        if (!Settings.canDrawOverlays(appContext)) return false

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
            y = dp(180)
        }

        val bubble = TextView(appContext).apply {
            text = "BS"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#126FE5"))
                setStroke(dp(2), Color.parseColor("#80C8FF"))
            }
        }

            // Estado do touch
            var downRawX = 0f
            var downRawY = 0f
            var startX = 0
            var startY = 0
            var isDragging = false

            setOnTouchListener { touchedView, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = params.x
                        startY = params.y
                        isDragging = false
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val deltaX = event.rawX - downRawX
                        val deltaY = event.rawY - downRawY

                        // Se o movimento for grande (> 5px), é drag, não touch
                        if (kotlin.math.abs(deltaX) > 5 || kotlin.math.abs(deltaY) > 5) {
                            isDragging = true
                        }

                        // Drag: move a bolha
                        val metrics = appContext.resources.displayMetrics
                        val maxX = (metrics.widthPixels - size).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - size).coerceAtLeast(0)

                        params.x = (startX - deltaX.toInt()).coerceIn(0, maxX)
                        params.y = (startY + deltaY.toInt()).coerceIn(0, maxY)

                        try {
                            windowManager.updateViewLayout(touchedView, params)
                        } catch (_: Exception) {
                            return@setOnTouchListener false
                        }

                        // Se NÃO estiver arrastando, injeta o toque compensado pelo BSSE
                        if (!isDragging) {
                            injectCompensatedTouch(deltaX, deltaY, event.downTime, event.eventTime)
                        }

                        true
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        // Reset estado após soltar
                        isDragging = false
true
                    }

                    else -> true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (hypot(dx.toFloat(), dy.toFloat()) > touchSlop) {
                        movedBeyondSlop = true
                    }
                    params.x = (initialX + dx).coerceIn(0, maxX)
                    params.y = (initialY + dy).coerceIn(0, maxY)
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
            bubble = view
            isActive = true
            true
        } catch (_: Exception) {
            bubble = null
            isActive = false
            false
        }
    }

    /**
     * Processa o delta de toque através do motor BSSE e injeta no sistema.
     */
    private fun injectCompensatedTouch(
        deltaX: Float,
        deltaY: Float,
        downTime: Long,
        eventTime: Long
    ) {
        val injector = ShizukuBridge.getInputInjector() ?: return

        // Cria input BSSE com os deltas brutos
        val bsseInput = BSSEInput(
            deltaInputUnitsX = deltaX.toDouble(),
            deltaInputUnitsY = deltaY.toDouble()
        )

        // Processa através do motor BSSE
        val output = bsseEngine.process(bsseInput)

        // Injeta cada eixo separadamente como evento de toque
        try {
            injector.injectTouch(
                MotionEvent.ACTION_DOWN.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
            injector.injectTouch(
                MotionEvent.ACTION_MOVE.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
            injector.injectTouch(
                MotionEvent.ACTION_UP.value,
                output.x.distanceMillimeters.toFloat(),
                output.y.distanceMillimeters.toFloat(),
                downTime,
                eventTime
            )
        } catch (e: Exception) {
            // Falha na injeção — ignora silenciosamente para não travar o touch
        }
    }

    /**
     * Desativa o overlay e remove a bolha.
     */
    fun disable() {
        val removeBubble = Runnable {
            val current = bubble
            bubble = null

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

            isActive = false
        }

        val title = TextView(appContext).apply {
            text = "BAI SHENG · CONTROLE X/Y"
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
            sensitivityX = (it / 100f).coerceAtLeast(0.10f)
        }
        addSlider("Eixo Y", (sensitivityY * 100).toInt().coerceIn(10, 300), 300, { "${it / 100f}x" }) {
            sensitivityY = (it / 100f).coerceAtLeast(0.10f)
        }
        addSlider("Anti-tremor", (antiTremor * 100).toInt().coerceIn(0, 85), 85, { "$it%" }) {
            antiTremor = (it / 100f).coerceIn(0f, 0.85f)
        }
        addSlider("Precisão", (precision * 100).toInt().coerceIn(20, 200), 200, { "${it / 100f}" }) {
            precision = (it / 100f).coerceIn(0.20f, 2.00f)
        }

        val areaSwitch = Switch(appContext).apply {
            text = "Área de toques"
            isChecked = touchAreaVisible
            setTextColor(Color.parseColor("#DCEAFF"))
            setPadding(0, dp(12), 0, dp(6))
            setOnCheckedChangeListener { _, checked ->
                setTouchAreaVisible(checked)
            }
        }
        root.addView(areaSwitch)

        val injectSwitch = Switch(appContext).apply {
            text = "Injeção Shizuku"
            isChecked = injectionEnabled
            setTextColor(Color.parseColor("#DCEAFF"))
            setPadding(0, dp(4), 0, dp(10))
            setOnCheckedChangeListener { _, checked ->
                injectionEnabled = checked
            }
        }
        root.addView(injectSwitch)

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

    @SuppressLint("ClickableViewAccessibility")
    fun setTouchAreaVisible(visible: Boolean) {
        touchAreaVisible = visible
        val runOnUi = Runnable {
            if (!visible) {
                removeTouchArea()
                return@Runnable
            }
            if (touchAreaView != null || !Settings.canDrawOverlays(appContext)) return@Runnable

            val areaW = dp(180)
            val areaH = dp(180)
            val params = WindowManager.LayoutParams(
                areaW,
                areaH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                baseOverlayFlags(touchable = true),
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(140)
                y = dp(110)
            }

            val areaBox = TextView(appContext).apply {
                text = "ÁREA DE TOQUES"
                textSize = 10f
                setTextColor(Color.parseColor("#80C8FF"))
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#222687FF"))
                    setStroke(dp(2), Color.parseColor("#63B4FF"))
                }
            }

            var lastX = 0f
            var lastY = 0f

            areaBox.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.rawX
                        lastY = event.rawY
                        mappedX = event.rawX
                        mappedY = event.rawY
                        resetPcGesture()
                        activeDownTime = System.currentTimeMillis()
                        isInjectingStroke = true
                        dispatchTouch(MotionEvent.ACTION_DOWN, mappedX, mappedY, activeDownTime)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val rawDx = event.rawX - lastX
                        val rawDy = event.rawY - lastY
                        lastX = event.rawX
                        lastY = event.rawY

                        val metrics = appContext.resources.displayMetrics
                        val maxW = metrics.widthPixels.toFloat()
                        val maxH = metrics.heightPixels.toFloat()

                        val (nextSmoothedX, _, nextX) = applyPcAxisStep(
                            rawDelta = rawDx,
                            prevSmoothed = smoothedDx,
                            gain = sensitivityX,
                            accumulator = accumulatorX,
                            coord = mappedX,
                            minBound = 0f,
                            maxBound = maxW,
                            centerReset = maxW * 0.5f
                        )
                        val (nextSmoothedY, _, nextY) = applyPcAxisStep(
                            rawDelta = rawDy,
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
                        true
                    }
                    else -> false
                }
            }

            try {
                windowManager.addView(areaBox, params)
                touchAreaView = areaBox
                touchAreaParams = params
            } catch (_: Exception) {
                touchAreaView = null
                touchAreaParams = null
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) runOnUi.run() else mainHandler.post(runOnUi)
    }

    private fun dispatchTouch(action: Int, x: Float, y: Float, downTime: Long) {
        if (!injectionEnabled) return
        val injector = ShizukuBridge.getInputInjector() ?: return
        val now = System.currentTimeMillis()
        touchExecutor.execute {
            try {
                injector.injectTouch(action, x, y, downTime, now)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Atualiza a sensibilidade X/Y e reconstrói o engine.
     */
    fun updateSensitivity(x: Float, y: Float) {
        if (x.isFinite()) sensitivityX = x.coerceAtLeast(0.1f)
        if (y.isFinite()) sensitivityY = y.coerceAtLeast(0.1f)
virtualCpi = bsseConfig.virtualCpi,
            targetCm360 = bsseConfig.targetCm360,
            sensitivityX = sensitivityX,
            sensitivityY = sensitivityY
        )
}

    /**
     * Obtém a configuração atual do BSSE.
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
