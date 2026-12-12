package com.example.absen_android.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.WorkManager

object AbsenScheduler {

    private const val TAG = "AbsenScheduler"

    // nama work lama, dipakai hanya untuk membatalkan sisa WorkManager versi sebelumnya
    private const val OLD_WORK_NAME = "absen_check_worker"

    private const val WATCHDOG_REQUEST_CODE = 2001
    private const val WATCHDOG_DELAY_MS = 3 * 60_000L

    /** Panggil setelah login sukses & saat app dibuka dengan sesi login aktif (aman dipanggil berulang). */
    fun start(context: Context, employeeId: Int) {
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)

        // Simpan dulu supaya receiver (boot / watchdog) tahu siapa yang harus dicek
        context.getSharedPreferences(AbsenForegroundService.PREFS, Context.MODE_PRIVATE)
            .edit().putInt(AbsenForegroundService.EXTRA_EMPLOYEE_ID, employeeId).apply()

        // Kalau start gagal (mis. dibatasi sistem), watchdog mencoba lagi nanti
        scheduleWatchdog(context)

        try {
            val intent = Intent(context, AbsenForegroundService::class.java)
                .putExtra(AbsenForegroundService.EXTRA_EMPLOYEE_ID, employeeId)
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal start foreground service", e)
        }
    }

    /** Panggil saat logout. */
    fun stop(context: Context) {
        context.getSharedPreferences(AbsenForegroundService.PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
        cancelWatchdog(context)
        context.stopService(Intent(context, AbsenForegroundService::class.java))
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)
    }

    /**
     * Alarm pengaman: menyalakan ulang service kalau dimatikan sistem / OEM.
     * Dipanggil ulang tiap siklus service, jadi selama service hidup alarm ini tidak pernah menyala.
     */
    fun scheduleWatchdog(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + WATCHDOG_DELAY_MS,
                watchdogIntent(context)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Gagal set watchdog", e)
        }
    }

    private fun cancelWatchdog(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(watchdogIntent(context))
        } catch (_: Exception) {
        }
    }

    private fun watchdogIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            WATCHDOG_REQUEST_CODE,
            Intent(context, AbsenRestartReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Buka halaman pengaturan notifikasi app ini. */
    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Minta pengecualian hemat baterai (penting di Xiaomi/Oppo/Vivo/Samsung). */
    fun requestIgnoreBatteryOptimization(context: Context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(context.packageName)) return

        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}