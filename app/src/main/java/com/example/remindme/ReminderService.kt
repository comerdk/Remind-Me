package com.example.remindme

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import java.util.Calendar

class ReminderService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var bubble: View? = null
    private var hideTask: Runnable? = null
    private lateinit var windowManager: WindowManager
    private val intervalMs = 5 * 60 * 1000L

    private val tick = object : Runnable {
        override fun run() {
            showIfHomeScreen()
            handler.postDelayed(this, intervalMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        startForeground(41, buildNotification())
        // First appearance is after five minutes, not immediately.
        handler.postDelayed(tick, intervalMs)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("remindme_service", "REMIND ME", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "remindme_service")
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("REMIND ME работает")
            .setContentText("Напоминание проверяется каждые 5 минут")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setOngoing(true)
            .build()
    }

    private fun isHomeScreenVisible(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePackage = packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName ?: return false
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = usm.queryEvents(end - 15_000, end)
        val event = UsageEvents.Event()
        var foregroundPackage: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                foregroundPackage = event.packageName
            }
        }
        return foregroundPackage == homePackage
    }

    private fun showIfHomeScreen() {
        if (!isWithinSchedule()) {
            removeBubble()
            return
        }
        if (!Settings.canDrawOverlays(this) || !isHomeScreenVisible()) {
            removeBubble()
            return
        }
        val text = getSharedPreferences("remindme", MODE_PRIVATE).getString("message", "").orEmpty()
        if (text.isBlank()) return
        removeBubble()
        val density = resources.displayMetrics.density
        val label = TextView(this).apply {
            this.text = text
            textSize = 17f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding((16*density).toInt(), (11*density).toInt(), (16*density).toInt(), (11*density).toInt())
            setBackgroundColor(0xCC20242B.toInt())
            elevation = 10f
        }
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (90 * density).toInt()
        }

        label.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var downX = 0f
            var downY = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x; startY = params.y
                        downX = e.rawX; downY = e.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (e.rawX - downX).toInt()
                        params.y = startY + (e.rawY - downY).toInt()
                        windowManager.updateViewLayout(label, params)
                        return true
                    }
                }
                return false
            }
        })
        try {
            windowManager.addView(label, params)
            bubble = label
        } catch (_: Exception) {
            bubble = null
            return
        }
        // Keep it brief; re-check the foreground app while visible.
        val started = System.currentTimeMillis()
        val checker = object : Runnable {
            override fun run() {
                if (!isHomeScreenVisible() || System.currentTimeMillis() - started >= 12_000) {
                    removeBubble()
                } else {
                    handler.postDelayed(this, 500)
                }
            }
        }
        handler.post(checker)
    }

    private fun isWithinSchedule(): Boolean {
        val prefs = getSharedPreferences("remindme", MODE_PRIVATE)
        val now = Calendar.getInstance()
        val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val today = now.get(Calendar.DAY_OF_WEEK)
        val start = prefs.getInt("startMinute", 9 * 60)
        val end = prefs.getInt("endMinute", 21 * 60)

        // Normal interval (e.g. 09:00–21:00).
        // If end is earlier than start, treat it as an overnight interval (e.g. 22:00–02:00).
        val inTimeRange = if (start <= end) {
            currentMinute in start..end
        } else {
            currentMinute >= start || currentMinute <= end
        }
        if (!inTimeRange) return false

        val activeDay = if (start <= end || currentMinute >= start) {
            today
        } else {
            val previous = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -1) }
            previous.get(Calendar.DAY_OF_WEEK)
        }
        return prefs.getBoolean("day_$activeDay", true)
    }

    private fun removeBubble() {
        hideTask?.let { handler.removeCallbacks(it) }
        val current = bubble ?: return
        try { windowManager.removeView(current) } catch (_: Exception) {}
        bubble = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        removeBubble()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
