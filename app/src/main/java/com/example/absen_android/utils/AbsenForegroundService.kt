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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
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
    private val mainHandler = Handler(Looper.getMainLooper())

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
                AbsenScheduler.scheduleWatchdog(applicationContext)

                when (val keadaan = AbsenJadwal.keadaan(applicationContext)) {
                    is AbsenJadwal.Keadaan.TanpaJadwal -> {
                        // Jadwal belum diterima (mis. app baru di-update): ambil dari API,
                        // paling sering 1x per 30 menit.
                        if (AbsenJadwal.perluAmbilJadwal(applicationContext)) {
                            checkAndAlert(employeeId, null)
                        }
                    }
                    is AbsenJadwal.Keadaan.Menunggu -> {
                        // Di luar jendela: TIDAK memanggil API.
                    }
                    is AbsenJadwal.Keadaan.DalamJendela -> {
                        val selesai = checkAndAlert(employeeId, keadaan)
                        if (selesai) {
                            AbsenJadwal.tandaiSelesai(applicationContext, keadaan.tanggal, keadaan.tipe)
                        }
                    }
                }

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

    private fun debugToast(msg: String) {
        if (!DEBUG_TOAST) return
        mainHandler.post {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Panggil API, bunyikan alert kalau perlu.
     * @return true jika jendela ini sudah selesai (tidak perlu dicek lagi hari ini).
     */
    private suspend fun checkAndAlert(
        employeeId: Int,
        jendela: AbsenJadwal.Keadaan.DalamJendela?
    ): Boolean {
        return try {
            val resp = RetrofitClient.instance.checkAlreadyAbsen(
                employeeId = employeeId,
                dateNow = today()
            )

            if (resp.isSuccessful) {
                val data = resp.body()?.data
                debugToast("DEBUG ok: perlu_getar=${data?.perlu_getar} alasan=${data?.alasan}")

                if (data == null) {
                    false
                } else {
                    // segarkan jadwal shif dari server
                    AbsenJadwal.simpan(applicationContext, data.jadwal)

                    if (data.perlu_getar) {
                        AbsenAlert.fire(applicationContext, data.alasan)
                        false
                    } else {
                        AbsenAlert.clear(applicationContext)   // sudah absen -> hapus notifikasi lama
                        when (jendela?.tipe) {
                            "check_in" -> data.check_in.status == "sudah"
                            // check out hanya ditagih kalau sudah check in
                            "check_out" -> data.check_out.status == "sudah" ||
                                    data.check_in.status != "sudah"
                            else -> false
                        }
                    }
                }
            } else {
                Log.w(TAG, "check_already_absen HTTP ${resp.code()}")
                debugToast("DEBUG HTTP ${resp.code()}")
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gagal cek absen", e)
            debugToast("DEBUG error: ${e.javaClass.simpleName}: ${e.message}")
            false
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
            .setContentText("Mengecek status absen di sekitar jam masuk dan pulang")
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
        private const val DEBUG_TOAST = false    // ← ubah ke true kalau ingin lihat toast debug lagi
    }
}