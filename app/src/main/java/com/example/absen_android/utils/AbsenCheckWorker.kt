package com.example.absen_android.utils

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.absen_android.network.RetrofitClient
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class AbsenCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val employeeId = inputData.getInt(KEY_EMPLOYEE_ID, -1)
        Log.d(TAG, "doWork mulai, employeeId=$employeeId")
        if (employeeId <= 0) return Result.success()

        return try {
            val resp = RetrofitClient.instance.checkAlreadyAbsen(
                employeeId = employeeId,
                dateNow = today()
            )

            when {
                resp.isSuccessful -> {
                    val data = resp.body()?.data
                    //Log.d(TAG, "perlu_getar=${data?.perlu_getar}, alasan=${data?.alasan}")
                    if (data != null && data.perlu_getar) {
                        AbsenAlert.fire(applicationContext, data.alasan)
                    }
                    Result.success()
                }
                resp.code() >= 500 -> Result.retry()
                else -> {
                    Log.w(TAG, "check_already_absen HTTP ${resp.code()}")
                    Result.success()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Tidak ada koneksi, akan dicoba lagi", e)
            Result.retry()
        } catch (e: Exception) {
            Log.e(TAG, "Gagal cek absen", e)
            Result.success()
        }
    }

    // date_now dalam WIB, format yyyy-MM-dd
    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }.format(Date())

    companion object {
        const val KEY_EMPLOYEE_ID = "employee_id"
        private const val TAG = "AbsenCheckWorker"
    }
}