package com.example.absen_android.utils

import android.content.Context
import android.content.SharedPreferences
import com.example.absen_android.network.Jadwal
import com.google.gson.Gson
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Jadwal shif + jendela pengecekan absen (jam WIB) yang disimpan lokal, supaya app
 * tahu kapan boleh memanggil API tanpa harus memanggil API dulu.
 */
object AbsenJadwal {

    sealed class Keadaan {
        /** Jadwal shif belum pernah diterima dari server. */
        object TanpaJadwal : Keadaan()

        /** Sedang di dalam jendela [tipe] ("check_in" / "check_out") yang belum selesai. */
        data class DalamJendela(val tipe: String, val tanggal: String) : Keadaan()

        /** Di luar semua jendela: jangan hit API. */
        data class Menunggu(val mulaiBerikutnya: Long) : Keadaan()
    }

    private class Jendela(val tipe: String, val mulai: Long, val selesai: Long, val tanggal: String)

    private const val KEY_JADWAL = "jadwal_json"
    private const val KEY_DONE = "done_"                 // done_<yyyy-MM-dd>_<tipe>
    private const val KEY_FETCH_AT = "jadwal_fetch_at"
    private const val FETCH_COOLDOWN_MS = 30 * 60_000L
    private const val MENIT_MS = 60_000L
    private const val HARI_MS = 24 * 60 * 60_000L

    private val WIB: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val gson = Gson()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext
            .getSharedPreferences(AbsenForegroundService.PREFS, Context.MODE_PRIVATE)

    // ── Simpan / baca / reset ─────────────────────────────────────────────────
    fun simpan(context: Context, jadwal: Jadwal?) {
        if (jadwal == null) return
        prefs(context).edit().putString(KEY_JADWAL, gson.toJson(jadwal)).apply()
    }

    fun baca(context: Context): Jadwal? = try {
        prefs(context).getString(KEY_JADWAL, null)?.let { gson.fromJson(it, Jadwal::class.java) }
    } catch (_: Exception) {
        null
    }

    /** Bersihkan sisa user sebelumnya (panggil saat login). */
    fun reset(context: Context) {
        val p = prefs(context)
        val e = p.edit().remove(KEY_JADWAL).remove(KEY_FETCH_AT)
        p.all.keys.filter { it.startsWith(KEY_DONE) }.forEach { e.remove(it) }
        e.apply()
    }

    /** Jadwal kosong: boleh ambil dari API paling sering 1x per 30 menit. */
    fun perluAmbilJadwal(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val p = prefs(context)
        if (nowMs - p.getLong(KEY_FETCH_AT, 0L) < FETCH_COOLDOWN_MS) return false
        p.edit().putLong(KEY_FETCH_AT, nowMs).apply()
        return true
    }

    // ── Tandai jendela hari ini sudah selesai (sudah absen) ───────────────────
    fun tandaiSelesai(context: Context, tanggal: String, tipe: String) {
        val p = prefs(context)
        val e = p.edit()
        // buang penanda hari-hari sebelumnya
        p.all.keys.filter { it.startsWith(KEY_DONE) && !it.contains(tanggal) }.forEach { e.remove(it) }
        e.putBoolean("$KEY_DONE${tanggal}_$tipe", true).apply()
    }

    private fun sudahSelesai(context: Context, tanggal: String, tipe: String): Boolean =
        prefs(context).getBoolean("$KEY_DONE${tanggal}_$tipe", false)

    // ── Hitung keadaan sekarang ───────────────────────────────────────────────
    fun keadaan(context: Context, nowMs: Long = System.currentTimeMillis()): Keadaan {
        val j = baca(context) ?: return Keadaan.TanpaJadwal

        val awalHariIni = awalHari(nowMs)
        val semua = ArrayList<Jendela>()

        // hari ini dan besok (supaya selalu ada "jendela berikutnya")
        for (offset in 0..1) {
            val awal = awalHariIni + offset * HARI_MS
            val tgl = formatTanggal(awal)
            val masuk = jamKeMs(awal, j.start_time)
            val pulang = jamKeMs(awal, j.end_time)

            semua.add(
                Jendela(
                    "check_in",
                    masuk - j.check_in_sebelum_menit * MENIT_MS,
                    masuk + j.check_in_sesudah_menit * MENIT_MS,
                    tgl
                )
            )
            semua.add(
                Jendela(
                    "check_out",
                    pulang - j.check_out_sebelum_menit * MENIT_MS,
                    pulang + j.check_out_sesudah_menit * MENIT_MS,
                    tgl
                )
            )
        }
        semua.sortBy { it.mulai }

        val aktif = semua.firstOrNull {
            nowMs in it.mulai..it.selesai && !sudahSelesai(context, it.tanggal, it.tipe)
        }
        if (aktif != null) return Keadaan.DalamJendela(aktif.tipe, aktif.tanggal)

        val berikutnya = semua.firstOrNull { it.mulai > nowMs } ?: return Keadaan.TanpaJadwal
        return Keadaan.Menunggu(berikutnya.mulai)
    }

    // ── Util waktu (WIB, tanpa DST) ───────────────────────────────────────────
    private fun awalHari(nowMs: Long): Long {
        val off = WIB.getOffset(nowMs).toLong()
        return ((nowMs + off) / HARI_MS) * HARI_MS - off
    }

    private fun formatTanggal(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB }.format(Date(ms))

    private fun jamKeMs(awalHari: Long, hhmmss: String): Long {
        val p = hhmmss.split(":")
        val h = p.getOrNull(0)?.toIntOrNull() ?: 0
        val m = p.getOrNull(1)?.toIntOrNull() ?: 0
        val s = p.getOrNull(2)?.toIntOrNull() ?: 0
        return awalHari + ((h * 60L + m) * 60L + s) * 1000L
    }
}