package com.example.absen_android.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

// ── Auth ──────────────────────────────────────────────────────────────────────
data class UserLokasi(
    val location_id: Int,
    val location_name: String,
    val latitude: String,
    val longitude: String,
    val radius_meters: String,
    val address: String,
    val is_active: Boolean
)


data class Jadwal(
    val shif_id: Int? = null,
    val shif_name: String? = null,
    val start_time: String,                 // "07:30:00"
    val end_time: String,                   // "16:30:00"
    val check_in_sebelum_menit: Int,
    val check_in_sesudah_menit: Int,
    val check_out_sebelum_menit: Int,
    val check_out_sesudah_menit: Int
)
data class UserData(
    val id: Int,
    val fullname: String,
    val role: String,
    val username_machine: String,
    val lokasi: UserLokasi? = null,
    val is_location_dinamis: Any? = null,
    val jadwal: Jadwal? = null
)

data class LoginResponse(
    val success: Boolean,
    val message: String,
    val user: UserData? = null,
    val token: String? = null,
    val token_type: String? = null
)

// ── Get User (validate token) ─────────────────────────────────────────────────
data class GetUserData(
    val id: Int,
    val username: String? = null,
    val fullname: String,
    val role: String,
    val username_machine: String,
    val is_login_device: Int? = null,
    val location: Int? = null,
    val location_name: String? = null,
    val get_location: UserLokasi? = null,
    val is_location_dinamis: Any? = null
)

data class GetUserResponse(
    val status: Boolean,
    val message: String,
    val data: GetUserData? = null
)

// ── Validate Token ────────────────────────────────────────────────────────────
data class ValidateTokenResponse(
    val success: Boolean,
    val message: String? = null
)

// ── Attendance ────────────────────────────────────────────────────────────────
data class AttendanceData(
    val attendance_id: Int,
    val employee_id: Int,
    val location_id: Int,
    val attendance_type: String,
    val attendance_date: String,
    val submitted_latitude: String,
    val submitted_longitude: String,
    val distance_meters: String?,
    val device_id: String,
    val device_model: String,
    val status: String
)

data class AttendanceResponse(
    val success: Boolean,
    val message: String,
    val data: AttendanceData? = null,
    val distance_meters: Double? = null,
    val location_name: String? = null,     // ← TAMBAH
    val bypass_lokasi: Boolean? = null
)

// ── Izin ──────────────────────────────────────────────────────────────────────
data class IzinData(
    val id: Int,
    val user_id: Int,
    val nama_custom: String,
    val jenis: String,
    val tgl_mulai: String,
    val tgl_selesai: String,
    val alasan: String,
    val bukti_sakit: String?,
    val status: String,
    val divisi_custom: String?,
    val jabatan_custom: String?,
    val kota_surat: String?,
    val created_at: String,
    val updated_at: String
)

data class IzinSubmitData(
    val id: Int,
    val jenis: String,
    val tgl_mulai: String,
    val tgl_selesai: String,
    val alasan: String,
    val bukti_sakit: String?,
    val user_id: Int,
    val nama_custom: String,
    val status: String? = null,
    val created_at: String,
    val updated_at: String
)

data class IzinSubmitResponse(
    val success: Boolean,
    val message: String,
    val data: IzinSubmitData? = null
)

data class IzinListData(
    val current_page: Int,
    val data: List<IzinData>,
    val last_page: Int,
    val total: Int,
    val next_page_url: String?,
    val prev_page_url: String?
)

data class IzinListResponse(
    val status: Boolean,
    val message: String,
    val data: IzinListData? = null
)

data class IzinDetailResponse(
    val status: Boolean,
    val message: String,
    val data: IzinData? = null
)

data class UpdateIzinResponse(
    val status: Boolean,
    val message: String,
    val data: IzinData? = null
)

data class SavePasswordResponse(
    val success: Boolean,
    val message: String
)

// ── Reports ──────────────────────────────────────────────────────────────────
data class ReportItem(
    val id_user: Any?, // Can be String or Int from API
    val nama_karyawan: String,
    val hadir_mesin: Int,
    val total_jam_masuk: Any?, // Can be Int or String
    val tidak_hadir_mesin: Int?,
    val sakit: Int,
    val izin: Int,
    val cuti: Int,
    val total_masuk_kurangi_izin: Int,
    val total_tidak_masuk: Int,
    val hari_efektif: Int
)

data class MonthlyReportResponse(
    val success: Boolean,
    val message: String,
    val periode: String?,
    val data: List<ReportItem>?
)

data class YearlyReportResponse(
    val success: Boolean,
    val message: String,
    val periode: String?,
    val data: List<ReportItem>?
)

// ── Check Already Absen (public, pakai key) ───────────────────────────────────
data class AbsenTypeStatus(
    val status: String,                 // "sudah" | "belum" | "menunggu"
    val waktu_absen: String? = null,
    val jendela_mulai: String? = null,
    val jendela_selesai: String? = null
)

data class CheckAbsenData(
    val employee_id: Int,
    val tanggal: String,
    val perlu_getar: Boolean,
    val alasan: List<String> = emptyList(),
    val check_in: AbsenTypeStatus,
    val check_out: AbsenTypeStatus,
    val jadwal: Jadwal? = null
)

data class CheckAbsenResponse(
    val status: Boolean,
    val message: String,
    val data: CheckAbsenData? = null
)

// ── Work Location (public, pakai key) ─────────────────────────────────────────
data class WorkLocationItem(
    val location_id: Int,
    val location_name: String,
    val latitude: String? = null,
    val longitude: String? = null,
    val radius_meters: String? = null,
    val address: String? = null,
    val is_active: Boolean? = null
)

data class WorkLocationListResponse(
    val status: Boolean,
    val message: String,
    val data: List<WorkLocationItem>? = null
)

data class WorkLocationDetailResponse(
    val status: Boolean,
    val message: String,
    val data: WorkLocationItem? = null
)

// ════════════════════════════════════════════════════════════════════════════
// TAMBAHKAN KE FILE: ApiService.kt  (com.example.absen_android.network)
// ════════════════════════════════════════════════════════════════════════════

// ── 1. DATA CLASS (tambahkan di bawah blok "// ── Reports" yang sudah ada) ──

data class AttendanceDetailItem(
    val attendance_id    : Int,
    val employee_id      : Int,
    val location_id      : Int,
    val attendance_type  : String,   // "check_in" | "check_out"
    val attendance_date  : String,   // ISO 8601 UTC
    val attendance_time  : String,   // ISO 8601 UTC
    val submitted_latitude : String,
    val submitted_longitude: String,
    val distance_meters  : String?,
    val device_model     : String?,
    val status           : String,   // "approved" | "pending" | "rejected"
    val work_location    : UserLokasi?,   // reuse data class yang sudah ada
    val employee         : GetUserData?   // reuse data class yang sudah ada
)

data class AttendanceDetailResponse(
    val status  : Boolean,
    val message : String,
    val data    : List<AttendanceDetailItem>?
)


// ── 2. ENDPOINT (tambahkan di dalam interface ApiService, setelah getYearlyReport) ──

// Endpoint ini TANPA Bearer Token, cukup pakai query param "key"

// ── API Interface ─────────────────────────────────────────────────────────────
interface ApiService {


    @GET("detail-absen/{employee_id}")
    suspend fun getAttendanceDetail(
        @Path("employee_id") employeeId : Int,
        @Query("key")        key        : String = "namiroh123"
    ): Response<AttendanceDetailResponse>


    @FormUrlEncoded
    @POST("login")
    suspend fun login(
        @Field("username_machine") username_machine: String,
        @Field("password_machine") password_machine: String
    ): Response<LoginResponse>

    // Validate token & get fresh user data
    @GET("get_user")
    suspend fun getUser(
        @Header("Authorization") token: String
    ): Response<GetUserResponse>

    @GET("user")
    suspend fun validateToken(
        @Header("Authorization") token: String
    ): Response<ValidateTokenResponse>

    @Multipart
    @POST("attendance")
    suspend fun submitAttendance(
        @Header("Authorization") token: String,
        @Part("location_id") locationId: RequestBody,
        @Part("attendance_type") attendanceType: RequestBody,
        @Part("submitted_latitude") latitude: RequestBody,
        @Part("submitted_longitude") longitude: RequestBody,
        @Part("device_id") deviceId: RequestBody,
        @Part("device_model") deviceModel: RequestBody,
        @Part("device_brand") deviceBrand: RequestBody,
        @Part("android_version") androidVersion: RequestBody,
        @Part("app_version") appVersion: RequestBody,
        @Part("gps_accuracy") gpsAccuracy: RequestBody
    ): Response<AttendanceResponse>

    @Multipart
    @POST("izin-absen")
    suspend fun submitIzin(
        @Header("Authorization") token: String,
        @Part("jenis") jenis: RequestBody,
        @Part("tgl_mulai") tglMulai: RequestBody,
        @Part("tgl_selesai") tglSelesai: RequestBody,
        @Part("alasan") alasan: RequestBody,
        @Part buktiSakit: MultipartBody.Part?
    ): Response<IzinSubmitResponse>

    @GET("list_izin")
    suspend fun getListIzin(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 1,
        @Query("keyword") keyword: String = "",
        @Query("kolom_name") kolomName: String = "nama_custom",
        @Query("limit") limit: Int = 10
    ): Response<IzinListResponse>

    @GET("findizin")
    suspend fun findIzin(
        @Header("Authorization") token: String,
        @Query("id") id: Int
    ): Response<IzinDetailResponse>

    @FormUrlEncoded
    @POST("update-izin")
    suspend fun updateIzin(
        @Header("Authorization") token: String,
        @Field("id") id: Int,
        @Field("status") status: String
    ): Response<UpdateIzinResponse>

    @FormUrlEncoded
    @POST("save_new_password")
    suspend fun saveNewPassword(
        @Header("Authorization") token: String,
        @Field("old_password") oldPass: String,
        @Field("new_password") newPass: String
    ): Response<SavePasswordResponse>

    @GET("report_bulan")
    suspend fun getMonthlyReport(
        @Header("Authorization") token: String,
        @Query("month") month: String,
        @Query("year") year: String
    ): Response<MonthlyReportResponse>

    @GET("report_tahun")
    suspend fun getYearlyReport(
        @Header("Authorization") token: String,
        @Query("year") year: String
    ): Response<YearlyReportResponse>


    @FormUrlEncoded
    @POST("public-access/check_already_absen")
    suspend fun checkAlreadyAbsen(
        @Field("employee_id") employeeId: Int,
        @Field("date_now") dateNow: String,
        @Field("key") key: String = "namiroh123"   // tanpa @, sama dengan yang berhasil di curl
    ): Response<CheckAbsenResponse>


    @GET("public-access/get_working_location")
    suspend fun getWorkingLocations(
        @Query("key") key: String = "namiroh123"
    ): Response<WorkLocationListResponse>

    @GET("public-access/get_working_location_byId/{id}")
    suspend fun getWorkingLocationById(
        @Path("id") id: Int,
        @Query("key") key: String = "namiroh123"
    ): Response<WorkLocationDetailResponse>
}
