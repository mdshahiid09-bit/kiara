package com.flexiblesoftware.kiara.automation

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import com.flexiblesoftware.kiara.MainActivity
import com.flexiblesoftware.kiara.security.DiagnosticLogger

class FloatingAssistantService : Service() {
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            DiagnosticLogger.warn("FloatingOrb", "Overlay permission not granted; stopping service.")
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 260
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xDD101827.toInt())
            setPadding(16, 12, 16, 12)
        }

        val analyzeBtn = Button(this).apply {
            text = "KIARA Scan"
            textSize = 11f
            setTextColor(0xFF22D3EE.toInt())
            setBackgroundColor(0xFF172236.toInt())
            setOnClickListener {
                KiaraAccessibilityService.instance?.captureScreenSnapshot()
                val i = Intent(this@FloatingAssistantService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("open_route", "screen_assistant")
                    putExtra("auto_analyze", true)
                }
                startActivity(i)
            }
        }

        val closeBtn = Button(this).apply {
            text = "Hide"
            textSize = 10f
            setTextColor(0xFF94A3B8.toInt())
            setBackgroundColor(0x00000000)
            setOnClickListener { stopSelf() }
        }

        var initialY = 0
        var initialTouchY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { windowManager?.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        container.addView(analyzeBtn)
        container.addView(closeBtn)
        rootView = container
        runCatching { windowManager?.addView(container, params) }
        DiagnosticLogger.info("FloatingOrb", "Floating Screen Assistant overlay active.")
    }

    override fun onDestroy() {
        super.onDestroy()
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
    }
}
