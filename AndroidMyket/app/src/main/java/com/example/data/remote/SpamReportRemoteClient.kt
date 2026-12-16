package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.SpamReportEntity
import com.example.security.SecurityLockHelper
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class SpamReportPayload(
    val sender: String,
    val normalizedSender: String,
    val sampleBody: String,
    val originalCategory: String,
    val reportReasonFa: String,
    val reportedAtEpochMs: Long,
    val appVersion: String
)

sealed interface SpamReportUploadResult {
    data object EndpointNotConfigured : SpamReportUploadResult
    data class Uploaded(
        val httpCode: Int,
        val alreadyRegistered: Boolean = false,
        val serverMessage: String? = null
    ) : SpamReportUploadResult
    data class Failed(val httpCode: Int?, val errorMessage: String) : SpamReportUploadResult
}

@JsonClass(generateAdapter = true)
data class SpamReportServerAckDto(
    val ok: Boolean? = null,
    val status: String? = null,
    val duplicate: Boolean? = null,
    val already_registered: Boolean? = null,
    val message: String? = null,
    val error: String? = null
)

/**
 * Real HTTPS JSON uploader for reporting confirmed ad/spam senders and shortcodes
 * to the backend database once a secure server endpoint URL is configured.
 * If no endpoint URL is configured yet, reports stay queued in local Room `spam_reports`.
 */
class SpamReportRemoteClient {

    private val moshi: Moshi by lazy {
        Moshi.Builder().build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(SpamReportPayload::class.java)
    }

    // مشترک بین نمونه‌ها — جلوگیری از ساخت استخر ارتباطات/ترد جدید به ازای هر گزارش
    private val okHttp: OkHttpClient get() = sharedOkHttp

    suspend fun submitReport(
        serverEndpointUrl: String,
        report: SpamReportEntity
    ): SpamReportUploadResult = withContext(Dispatchers.IO) {
        val raw = serverEndpointUrl.trim()
        if (raw.isBlank()) {
            return@withContext SpamReportUploadResult.EndpointNotConfigured
        }
        val validated = SecurityLockHelper.validateHttpsEndpointUrl(raw)
        val cleanUrl = validated.getOrElse { err ->
            return@withContext SpamReportUploadResult.Failed(
                httpCode = null,
                errorMessage = err.message ?: "آدرس سرور نامعتبر است (فقط نشانی عمومی https:// مجاز است)."
            )
        }

        val payload = SpamReportPayload(
            sender = report.sender,
            normalizedSender = report.normalizedSender,
            sampleBody = report.sampleBody.trim().take(600),
            originalCategory = report.originalCategory,
            reportReasonFa = report.reportReasonFa,
            reportedAtEpochMs = report.createdAt,
            appVersion = BuildConfig.VERSION_NAME
        )

        try {
            val json = payloadAdapter.toJson(payload)
            val reqBody = json.toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(cleanUrl)
                .post(reqBody)
                .build()

            okHttp.newCall(request).execute().use { response ->
                val rawResp = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val parsed = parseSpamReportServerResponse(rawResp)
                    SpamReportUploadResult.Uploaded(
                        httpCode = response.code,
                        alreadyRegistered = parsed.first,
                        serverMessage = parsed.second
                    )
                } else {
                    val errMsg = runCatching {
                        ackAdapter.fromJson(rawResp)?.error?.takeIf { it.isNotBlank() }
                    }.getOrNull() ?: "خطای سرور (کد ${response.code})"
                    SpamReportUploadResult.Failed(
                        httpCode = response.code,
                        errorMessage = errMsg
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SpamReportUploadResult.Failed(
                httpCode = null,
                errorMessage = "عدم اتصال به سرور گزارش تبلیغات"
            )
        } catch (e: Exception) {
            SpamReportUploadResult.Failed(
                httpCode = null,
                errorMessage = e.localizedMessage ?: "خطا در ارسال گزارش"
            )
        }
    }

    companion object {
        internal val sharedOkHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .addNetworkInterceptor { chain ->
                    val req = chain.request()
                    if (!req.url.isHttps) {
                        throw IOException("Insecure redirect blocked")
                    }
                    chain.proceed(req)
                }
                .build()
        }

        private val ackAdapter by lazy {
            Moshi.Builder()
                .build()
                .adapter(SpamReportServerAckDto::class.java)
        }

        fun parseSpamReportServerResponse(rawBody: String): Pair<Boolean, String?> {
            if (rawBody.isBlank()) return false to null
            val dto = runCatching { ackAdapter.fromJson(rawBody) }.getOrNull() ?: return false to null
            val already = (dto.already_registered == true) || (dto.duplicate == true)
            val msg = dto.message?.takeIf { it.isNotBlank() && it != "null" }
            return already to msg
        }
    }
}
