package com.skray9403.voltpulse.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import com.skray9403.voltpulse.data.BatteryAnalyticsCalculator
import com.skray9403.voltpulse.data.BatterySnapshot

class FloatingOverlayController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var pillView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    @SuppressLint("ClickableViewAccessibility")
    fun showOrUpdate(snap: BatterySnapshot, useFahrenheit: Boolean) {
        if (!Settings.canDrawOverlays(context)) {
            hide()
            return
        }
        val sign = if (snap.currentNowMa > 0) "+" else ""
        val text = "${snap.level}% • ${sign}${"%.0f".format(snap.currentNowMa)}mA • ${"%.1f".format(snap.powerWatts)}W • ${BatteryAnalyticsCalculator.formatTemperature(snap.temperatureC, useFahrenheit)}"

        val existing = pillView
        if (existing != null) {
            existing.text = text
            return
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 140
        }

        val density = context.resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            setColor(Color.argb(232, 18, 28, 24))
            cornerRadius = 24f * density
            setStroke((1f * density).toInt(), Color.argb(140, 110, 231, 183))
        }

        val tv = TextView(context).apply {
            this.text = text
            setTextColor(Color.rgb(232, 245, 239))
            textSize = 11.5f
            background = bg
            val hPad = (12 * density).toInt()
            val vPad = (6 * density).toInt()
            setPadding(hPad, vPad, hPad, vPad)

            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        runCatching { windowManager.updateViewLayout(this, params) }
                        true
                    }
                    else -> false
                }
            }
        }

        runCatching {
            windowManager.addView(tv, params)
            pillView = tv
            layoutParams = params
        }
    }

    fun hide() {
        val view = pillView ?: return
        runCatching { windowManager.removeView(view) }
        pillView = null
        layoutParams = null
    }
}
