package com.example.absen_android.utils

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.absen_android.network.RetrofitClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class AbsenForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Agar timer tetap jalan saat layar mati / CPU tidur
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "absen:checkloop").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Wajib dipanggil cepat setelah startForegroundService(); dilindungi karena Android 12+
        // bisa menolak start foreground dari background.
        try {
            startAsForeground()
        } catch (e: Exception) {
            Log.e(TAG, "Gagal startForeground, watchdog akan mencoba lagi", e)
            AbsenScheduler.scheduleWatchdog(this)
            stopSelf()
            return START_NOT_STICKY
        }

        // Intent null = service di-restart sistem (START_STICKY) -> ambil dari prefs
        val employeeId = intent?.getIntExtra(EXTRA_EMPLOYEE_ID, -1)?.takeIf { it > 0 }
            ?: getSharedPreferences(PREFS, MODE_PRIVATE).getInt(EXTRA_EMPLOYEE_ID, -1)

        if (employeeId <= 0) {
            stopSelf()
            return START_NOT_STICKY
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putInt(EXTRA_EMPLOYEE_ID, employeeId).apply()

        loopJob?.cancel()
        loopJob = scope.launch {
            while (isActive) {
                val startedAt = SystemClock.elapsedRealtime()

                // Pengaman: kalau service dimatikan paksa, alarm ini yang menghidupkannya lagi.
                // Selama service hidup, alarm ini terus diundur sehingga tidak pernah menyala.
                AbsenScheduler.scheduleWatchdog(applicationContext)

                checkAndAlert(employeeId)

                // total siklus = 60 detik (termasuk durasi alert ±15 detik)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                delay((INTERVAL_MS - elapsed).coerceAtLeast(5_000L))
            }
        }
        return START_STICKY
    }

    // Dipanggil saat app di-swipe dari recent apps (service tetap jalan karena stopWithTask=false)
    override fun onTaskRemoved(rootIntent: Intent?) {
        AbsenScheduler.scheduleWatchdog(applicationContext)
        super.onTaskRemoved(rootIntent)
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun debugToast(msg: String) {
        mainHandler.post {
            android.widget.Toast.makeText(applicationContext, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun checkAndAlert(employeeId: Int) {
        try {
            val resp = RetrofitClient.instance.checkAlreadyAbsen(
                employeeId = employeeId,
                dateNow = today()
            )
            if (resp.isSuccessful) {
                val data = resp.body()?.data
                Log.d(TAG, "perlu_getar=${data?.perlu_getar}, alasan=${data?.alasan}")
                debugToast("DEBUG ok: perlu_getar=${data?.perlu_getar} alasan=${data?.alasan}")
                if (data != null && data.perlu_getar) {
                    AbsenAlert.fire(applicationContext, data.alasan)
                }
            } else {
                Log.w(TAG, "check_already_absen HTTP ${resp.code()}")
                debugToast("DEBUG HTTP ${resp.code()}: ${resp.errorBody()?.string()?.take(120)}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gagal cek absen", e)
            debugToast("DEBUG error: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    FGS_CHANNEL_ID, "Layanan Pengingat Absen",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Menjaga pengingat absen tetap aktif" }
            )
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }

        val notif: Notification = NotificationCompat.Builder(this, FGS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Pengingat absen aktif")
            .setContentText("Mengecek status absen setiap 5 menit")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(FGS_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(FGS_NOTIF_ID, notif)
        }
    }

    override fun onDestroy() {
        loopJob?.cancel()
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    // date_now dalam WIB, format yyyy-MM-dd
    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }.format(Date())

    companion object {
        const val EXTRA_EMPLOYEE_ID = "employee_id"
        const val PREFS = "absen_service_prefs"
        private const val TAG = "AbsenFgService"
        private const val INTERVAL_MS = 60_000L
        private const val FGS_CHANNEL_ID = "absen_fgs_v1"
        private const val FGS_NOTIF_ID = 1000
    }
}