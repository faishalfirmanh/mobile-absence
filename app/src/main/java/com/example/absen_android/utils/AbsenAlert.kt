package com.example.absen_android.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay

object AbsenAlert {

    private const val CHANNEL_ID = "absen_alert_v1"
    private const val NOTIF_ID = 1001
    private const val ALERT_DURATION_MS = 15_000L

    // diam 0 ms, getar 700 ms, jeda 500 ms, diulang selama alert
    private val VIBRATE_PATTERN = longArrayOf(0, 700, 500)

    // USAGE_ALARM: tetap bunyi/getar walau HP mode silent dan app di background
    private val ALARM_ATTRS: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Tampilkan notifikasi + getar + ringtone selama ±15 detik. */
    suspend fun fire(context: Context, alasan: List<String>) {
        showNotification(context, alasan)

        val vibrator = getVibrator(context)
        try {
            startVibration(vibrator)
            ring(context)
        } finally {
            vibrator.cancel()
        }
    }

    // ── Notifikasi ────────────────────────────────────────────────────────────
    private fun showNotification(context: Context, alasan: List<String>) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return   // izin notifikasi belum diberikan

        createChannel(context)

        val text = when {
            "check_in" in alasan && "check_out" in alasan -> "Anda belum check in dan check out hari ini."
            "check_in" in alasan -> "Anda belum check in. Segera lakukan absen masuk."
            else -> "Anda belum check out. Segera lakukan absen pulang."
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm) // ganti dengan icon app Anda
            .setContentTitle("Pengingat Absen")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            nm.notify(NOTIF_ID, notif)   // id tetap -> notifikasi diganti, tidak menumpuk
        } catch (_: SecurityException) {
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID, "Pengingat Absen", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Pengingat jika belum check in / check out"
            setSound(null, null)       // suara & getar ditangani manual (stream alarm)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    // ── Getar ─────────────────────────────────────────────────────────────────
    private fun getVibrator(context: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    @Suppress("DEPRECATION")
    private fun startVibration(vibrator: Vibrator) {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATE_PATTERN, 0), ALARM_ATTRS)
        } else {
            vibrator.vibrate(VIBRATE_PATTERN, 0, ALARM_ATTRS)
        }
    }

    // ── Ringtone ──────────────────────────────────────────────────────────────
    private suspend fun ring(context: Context) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ringtone.audioAttributes = ALARM_ATTRS
            ringtone.isLooping = true
        } else {
            @Suppress("DEPRECATION")
            ringtone.streamType = AudioManager.STREAM_ALARM
        }

        ringtone.play()
        try {
            delay(ALERT_DURATION_MS)
        } finally {
            ringtone.stop()
        }
    }
}