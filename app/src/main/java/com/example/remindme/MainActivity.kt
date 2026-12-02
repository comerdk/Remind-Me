package com.example.remindme

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.app.usage.UsageStatsManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("remindme", Context.MODE_PRIVATE) }
    private lateinit var message: EditText
    private lateinit var status: TextView
    private lateinit var startTimeButton: Button
    private lateinit var endTimeButton: Button
    private val dayChecks = mutableMapOf<Int, CheckBox>()
    private var startMinute = 9 * 60
    private var endMinute = 21 * 60

    private val dayLabels = listOf(
        Calendar.MONDAY to "Пн", Calendar.TUESDAY to "Вт",
        Calendar.WEDNESDAY to "Ср", Calendar.THURSDAY to "Чт",
        Calendar.FRIDAY to "Пт", Calendar.SATURDAY to "Сб",
        Calendar.SUNDAY to "Вс"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startMinute = prefs.getInt("startMinute", 9 * 60)
        endMinute = prefs.getInt("endMinute", 21 * 60)

        val pad = (20 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val title = TextView(this).apply {
            text = "REMIND ME"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        val hint = TextView(this).apply {
            text = "Напоминание появляется на рабочем столе каждые 5 минут в выбранные дни и часы."
            textSize = 15f
            setPadding(0, pad, 0, pad)
        }
        message = EditText(this).apply {
            hint = "Напиши напоминание…"
            minLines = 2
            gravity = Gravity.TOP
            setText(prefs.getString("message", ""))
        }

        val scheduleTitle = TextView(this).apply {
            text = "РАСПИСАНИЕ"
            textSize = 16f
            setPadding(0, pad, 0, pad / 2)
        }
        startTimeButton = Button(this).apply {
            setOnClickListener { chooseTime(true) }
        }
        endTimeButton = Button(this).apply {
            setOnClickListener { chooseTime(false) }
        }
        updateTimeButtons()

        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        dayLabels.forEach { (day, label) ->
            val check = CheckBox(this).apply {
                text = label
                textSize = 12f
                isChecked = prefs.getBoolean("day_$day", true)
                setPadding(0, 0, 0, 0)
            }
            dayChecks[day] = check
            daysRow.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
        }

        status = TextView(this).apply {
            textSize = 13f
            setPadding(0, pad, 0, pad)
        }
        val save = Button(this).apply {
            text = "Сохранить"
            setOnClickListener {
                saveSettings()
                Toast.makeText(this@MainActivity, "Настройки сохранены", Toast.LENGTH_SHORT).show()
            }
        }
        val permissions = Button(this).apply {
            text = "Разрешения"
            setOnClickListener { requestNeededPermissions() }
        }
        val start = Button(this).apply {
            text = "Запустить напоминания"
            setOnClickListener {
                saveSettings()
                if (!Settings.canDrawOverlays(this@MainActivity) || !hasUsageAccess()) {
                    requestNeededPermissions()
                    return@setOnClickListener
                }
                val intent = Intent(this@MainActivity, ReminderService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
                status.text = "Активно • каждые 5 минут по расписанию"
            }
        }
        val stop = Button(this).apply {
            text = "Остановить"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ReminderService::class.java))
                status.text = "Напоминания остановлены"
            }
        }

        layout.addView(title)
        layout.addView(hint)
        layout.addView(message, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(scheduleTitle)
        layout.addView(startTimeButton, LinearLayout.LayoutParams(-1, -2))
        layout.addView(endTimeButton, LinearLayout.LayoutParams(-1, -2))
        layout.addView(TextView(this).apply { text = "Дни недели:"; textSize = 14f })
        layout.addView(daysRow)
        layout.addView(save, LinearLayout.LayoutParams(-1, -2))
        layout.addView(permissions, LinearLayout.LayoutParams(-1, -2))
        layout.addView(start, LinearLayout.LayoutParams(-1, -2))
        layout.addView(stop, LinearLayout.LayoutParams(-1, -2))
        layout.addView(status)
        setContentView(layout)
    }

    private fun chooseTime(isStart: Boolean) {
        val value = if (isStart) startMinute else endMinute
        TimePickerDialog(this, { _, hour, minute ->
            if (isStart) startMinute = hour * 60 + minute else endMinute = hour * 60 + minute
            updateTimeButtons()
        }, value / 60, value % 60, true).show()
    }

    private fun updateTimeButtons() {
        startTimeButton.text = "С: ${formatTime(startMinute)}"
        endTimeButton.text = "До: ${formatTime(endMinute)}"
    }

    private fun formatTime(value: Int) = String.format(Locale.getDefault(), "%02d:%02d", value / 60, value % 60)

    private fun saveSettings() {
        val editor = prefs.edit()
            .putString("message", message.text.toString().trim())
            .putInt("startMinute", startMinute)
            .putInt("endMinute", endMinute)
        dayChecks.forEach { (day, check) -> editor.putBoolean("day_$day", check.isChecked) }
        editor.apply()
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun requestNeededPermissions() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (!hasUsageAccess()) {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        } else {
            Toast.makeText(this, "Разрешения выданы", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) {
            status.text = if (Settings.canDrawOverlays(this) && hasUsageAccess()) {
                "Разрешения готовы"
            } else {
                "Нужно выдать разрешения для показа только на рабочем столе"
            }
        }
    }
}
