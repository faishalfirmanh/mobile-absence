package com.example.absen_android.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay

object AbsenAlert {

    private const val TAG = "AbsenAlert"
    private const val CHANNEL_ID = "absen_alert_v1"
    private const val NOTIF_ID = 1001
    private const val ALERT_DURATION_MS = 15_000L

    // true = kalau volume alarm kecil/0, dinaikkan sementara (dikembalikan setelah alert)
    private const val FORCE_ALARM_VOLUME = true
    private const val MIN_VOLUME_PERCENT = 80

    // diam 0 ms, getar 700 ms, jeda 500 ms, diulang selama alert
    private val VIBRATE_PATTERN = longArrayOf(0, 700, 500)

    // USAGE_ALARM: tetap bunyi/getar walau HP mode silent dan app di background
    private val ALARM_ATTRS: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Tampilkan notifikasi + getar + bunyi selama ±15 detik. Ketiganya berjalan independen. */
    suspend fun fire(context: Context, alasan: List<String>) {
        logDiagnostics(context)

        // 1. Notifikasi (gagal tidak boleh menghentikan bunyi/getar)
        try {
            showNotification(context, alasan)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal tampil notifikasi", e)
        }

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val oldVolume = try {
            audio.getStreamVolume(AudioManager.STREAM_ALARM)
        } catch (e: Exception) {
            -1
        }
        val vibrator: Vibrator? = try {
            getVibrator(context)
        } catch (e: Exception) {
            Log.e(TAG, "Vibrator tidak tersedia", e)
            null
        }

        try {
            if (FORCE_ALARM_VOLUME) ensureAlarmVolume(audio)

            // 2. Getar (gagal -> tetap lanjut ke bunyi)
            if (vibrator != null) {
                try {
                    startVibration(vibrator)
                } catch (e: Exception) {
                    Log.e(TAG, "Gagal getar (cek permission VIBRATE di manifest)", e)
                }
            }

            // 3. Bunyi (MediaPlayer -> fallback ToneGenerator)
            ring(context)
        } finally {
            try {
                vibrator?.cancel()
            } catch (_: Exception) {
            }
            if (FORCE_ALARM_VOLUME && oldVolume >= 0) {
                try {
                    audio.setStreamVolume(AudioManager.STREAM_ALARM, oldVolume, 0)
                } catch (_: Exception) {
                }
            }
        }
    }

    // ── Diagnosa (lihat di logcat: adb logcat -s AbsenAlert) ──────────────────
    private fun logDiagnostics(context: Context) {
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nm = context.getSystemService(NotificationManager::class.java)
            val ringerMode = when (audio.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "SILENT"
                AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                else -> "NORMAL"
            }
            val dnd = when (nm.currentInterruptionFilter) {
                NotificationManager.INTERRUPTION_FILTER_ALL -> "OFF"
                NotificationManager.INTERRUPTION_FILTER_ALARMS -> "ALARMS_ONLY"
                NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "PRIORITY"
                NotificationManager.INTERRUPTION_FILTER_NONE -> "TOTAL_SILENCE (alarm ikut diblokir!)"
                else -> "UNKNOWN"
            }
            Log.d(
                TAG,
                "DIAG alarmVol=${audio.getStreamVolume(AudioManager.STREAM_ALARM)}/" +
                        "${audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)} " +
                        "ringer=$ringerMode dnd=$dnd " +
                        "notifOn=${NotificationManagerCompat.from(context).areNotificationsEnabled()} " +
                        "sdk=${Build.VERSION.SDK_INT} brand=${Build.MANUFACTURER}"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Diagnosa gagal", e)
        }
    }

    // ── Volume ────────────────────────────────────────────────────────────────
    private fun ensureAlarmVolume(audio: AudioManager) {
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * MIN_VOLUME_PERCENT / 100).coerceAtLeast(1)
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < target) {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Tidak bisa mengatur volume alarm", e)
        }
    }

    /** Hapus notifikasi pengingat (dipanggil saat karyawan sudah absen). */
    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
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
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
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
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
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

    // ── Bunyi ─────────────────────────────────────────────────────────────────
    /** Daftar sumber suara yang dicoba berurutan sampai ada yang berhasil. */
    private fun candidateUris(context: Context): List<Uri> {
        val list = mutableListOf<Uri?>()
        for (type in intArrayOf(
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_NOTIFICATION,
            RingtoneManager.TYPE_RINGTONE
        )) {
            try {
                list.add(RingtoneManager.getActualDefaultRingtoneUri(context, type))
            } catch (_: Exception) {
            }
            try {
                list.add(RingtoneManager.getDefaultUri(type))
            } catch (_: Exception) {
            }
        }
        return list.filterNotNull().distinct()
    }

    private fun tryStartPlayer(context: Context, uri: Uri): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(ALARM_ATTRS)
            player.setDataSource(context, uri)
            player.isLooping = true
            player.setVolume(1f, 1f)
            player.prepare()
            player.start()
            if (player.isPlaying) player else {
                player.release()
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer gagal untuk $uri : ${e.message}")
            try {
                player.release()
            } catch (_: Exception) {
            }
            null
        }
    }

    private suspend fun ring(context: Context) {
        var player: MediaPlayer? = null
        for (uri in candidateUris(context)) {
            player = tryStartPlayer(context, uri)
            if (player != null) {
                Log.d(TAG, "Bunyi via MediaPlayer, uri=$uri")
                break
            }
        }

        val active = player
        if (active != null) {
            try {
                delay(ALERT_DURATION_MS)
            } finally {
                try {
                    active.stop()
                } catch (_: Exception) {
                }
                try {
                    active.release()
                } catch (_: Exception) {
                }
            }
            return
        }

        // Semua sumber suara gagal -> beep bawaan sistem (tanpa file)
        Log.w(TAG, "Semua URI gagal, pakai ToneGenerator")
        ringWithTone()
    }

    private suspend fun ringWithTone() {
        val tone = try {
            ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (e: Exception) {
            Log.e(TAG, "ToneGenerator gagal", e)
            delay(ALERT_DURATION_MS)   // tetap tahan durasi supaya getar berjalan penuh
            return
        }

        try {
            val end = SystemClock.elapsedRealtime() + ALERT_DURATION_MS
            while (SystemClock.elapsedRealtime() < end) {
                tone.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 1_000)
                delay(1_200)
            }
        } finally {
            try {
                tone.stopTone()
            } catch (_: Exception) {
            }
            tone.release()
        }
    }
}