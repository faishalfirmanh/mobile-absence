package com.example.absen_android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.absen_android.navigation.AppNavigation
import com.example.absen_android.ui.theme.AbsenandroidTheme
import com.example.absen_android.utils.AbsenScheduler

class MainActivity : ComponentActivity() {

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                // Notifikasi sudah aman -> lanjut minta pengecualian baterai
                AbsenScheduler.requestIgnoreBatteryOptimization(this)
            } else {
                // Ditolak (atau diblokir permanen) -> arahkan ke pengaturan
                showNotificationHintAndOpenSettings()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureNotificationEnabled()
        setContent {
            AbsenandroidTheme {
                AppNavigation()
            }
        }
    }

    private fun ensureNotificationEnabled() {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            // Aman dipanggil berulang: langsung return kalau sudah dikecualikan
            AbsenScheduler.requestIgnoreBatteryOptimization(this)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showNotificationHintAndOpenSettings()
        }
    }

    private fun showNotificationHintAndOpenSettings() {
        Toast.makeText(
            this,
            "Aktifkan notifikasi agar pengingat absen muncul",
            Toast.LENGTH_LONG
        ).show()
        AbsenScheduler.openNotificationSettings(this)
    }
}