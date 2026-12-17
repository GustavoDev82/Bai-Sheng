package com.grx.exclusive.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import com.grx.exclusive.data.ProfileRepository
import com.grx.exclusive.domain.DisplayProfile
import com.grx.exclusive.shizuku.DisplayController
import com.grx.exclusive.shizuku.ShizukuBridge
import java.util.concurrent.Executors
import kotlin.math.abs

class ResolutionOverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var repository: ProfileRepository
    private lateinit var controller: DisplayController
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var bubble: TextView? = null
    private var lowIsNext = true

    override fun onCreate() {
        super.onCreate()
        repository = ProfileRepository(this)
        controller = DisplayController(repository)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        createBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun startAsForeground() {
        val channelId = "bai_sheng_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Bai Sheng · Bolha flutuante", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openApp = PendingIntent.getActivity(
            this, 810, packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP) ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, channelId)
            else Notification.Builder(this)
        val notification = builder.setContentTitle("Bai Sheng · controle ativo")
            .setContentText("Toque aqui para voltar ao aplicativo. A bolha alterna os perfis LOW e HIGH.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(81, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(81, notification)
    }

    private fun createBubble() {
        val view = TextView(this).apply {
            text = "BS"
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFF126FE5.toInt())
                setStroke(2, 0xFF80C8FF.toInt())
            }
            gravity = Gravity.CENTER
            setPadding(17, 14, 17, 14)
            elevation = 16f
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 18; y = 260 }
        var downX = 0f; var downY = 0f; var initialX = 0; var initialY = 0; var downAt = 0L
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; initialX = params.x; initialY = params.y
                    downAt = System.currentTimeMillis(); true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX - (event.rawX - downX).toInt()
                    params.y = initialY + (event.rawY - downY).toInt()
                    try { windowManager.updateViewLayout(view, params) } catch (error: Exception) {
                        android.util.Log.w("BaiSheng/Bubble", "Falha ao mover bolha: ${error.message}")
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - downX) > 10 || abs(event.rawY - downY) > 10
                    val held = System.currentTimeMillis() - downAt > 650
                    if (!moved) {
                        if (held) openMainApp() else switchProfile(view)
                    }
                    true
                }
                else -> true
            }
        }
        bubble = view
        try { windowManager.addView(view, params) } catch (error: Exception) {
            android.util.Log.w("BaiSheng/Bubble", "Falha ao criar bolha: ${error.message}")
            bubble = null; stopSelf()
        }
    }

    private fun openMainApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (intent != null) startActivity(intent)
    }

    private fun switchProfile(view: TextView) {
        if (!ShizukuBridge.isConnected()) { view.text = "!"; return }
        view.isEnabled = false; view.text = "…"
        val profile: DisplayProfile = if (lowIsNext) repository.lowProfile() else repository.highProfile()
        worker.execute {
            val result = controller.apply(profile, true)
            mainHandler.post {
                view.isEnabled = true
                if (result.success) { lowIsNext = !lowIsNext; view.text = if (lowIsNext) "LOW" else "HIGH" }
                else view.text = "!"
            }
        }
    }

    override fun onDestroy() {
        bubble?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        bubble = null
        worker.shutdownNow()
        repository.setBubbleEnabled(false)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
