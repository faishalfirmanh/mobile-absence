package com.example.absen_android.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Menyalakan ulang service pengingat setelah:
 *  - HP restart (BOOT_COMPLETED)
 *  - app di-update (MY_PACKAGE_REPLACED)
 *  - alarm watchdog menyala (service sempat dimatikan sistem)
 */
class AbsenRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val employeeId = context
            .getSharedPreferences(AbsenForegroundService.PREFS, Context.MODE_PRIVATE)
            .getInt(AbsenForegroundService.EXTRA_EMPLOYEE_ID, -1)

        if (employeeId <= 0) return   // sudah logout -> jangan dinyalakan

        AbsenScheduler.start(context, employeeId)
    }
}