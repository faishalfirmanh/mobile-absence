package com.example.absen_android.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.work.WorkManager

object AbsenScheduler {

    // nama work lama, dipakai hanya untuk membatalkan sisa WorkManager versi sebelumnya
    private const val OLD_WORK_NAME = "absen_check_worker"

    /** Panggil setelah login sukses & saat app dibuka dengan sesi login aktif (aman dipanggil berulang). */
    fun start(context: Context, employeeId: Int) {
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)

        val intent = Intent(context, AbsenForegroundService::class.java)
            .putExtra(AbsenForegroundService.EXTRA_EMPLOYEE_ID, employeeId)
        ContextCompat.startForegroundService(context, intent)
    }

    /** Panggil saat logout. */
    fun stop(context: Context) {
        context.getSharedPreferences(AbsenForegroundService.PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
        context.stopService(Intent(context, AbsenForegroundService::class.java))
        WorkManager.getInstance(context).cancelUniqueWork(OLD_WORK_NAME)
    }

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