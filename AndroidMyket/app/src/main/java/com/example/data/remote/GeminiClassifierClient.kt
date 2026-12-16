package com.example.data.remote

import com.example.data.model.SmsCategory
import com.example.security.SecurityLockHelper
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface GeminiResult<out T> {
    data class Success<T>(val data: T) : GeminiResult<T>
    data class Error(val messageFa: String) : GeminiResult<Nothing>
}

data class GeminiBatchSmsInput(
    val id: String,
    val sender: String,
    val body: String,
    val isContact: Boolean = false
)

/**
 * Direct REST client that uses ONLY the end-user's own optional free Gemini API key
 * entered inside the app settings, ensuring zero server/quota cost to the developer.
 */
class GeminiClassifierClient {

    private companion object {
        // OkHttpClient و Retrofit بین همه نمونه‌ها مشترک است تا ساخت نمونه جدید
        // (مثلاً به‌ازای هر پیامک دریافتی) هر بار استخر ارتباطات/ترد تازه نسازد.
        private val sharedService: GeminiApiService by lazy {
            val moshi = Moshi.Builder().build()
            val okHttp = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()

            Retrofit.Builder()
                .baseUrl("https://generativelanguage.googleapis.com/")
                .client(okHttp)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GeminiApiService::class.java)
        }
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder().build()
    }

    private val verdictAdapter by lazy {
        moshi.adapter(GeminiSmsVerdict::class.java)
    }

    private val batchAdapter by lazy {
        moshi.adapter(GeminiBatchResponse::class.java)
    }

    private val service: GeminiApiService get() = sharedService

    private val verdictSchema = GeminiSchema(
        type = "OBJECT",
        properties = mapOf(
            "isAd" to GeminiPropertySchema(
                type = "BOOLEAN",
                description = "true if promotional, marketing, spam, or unsolicited commercial SMS; false if bank, OTP, bill, government, or personal."
            ),
            "category" to GeminiPropertySchema(
                type = "STRING",
                enum = listOf("AD_SPAM", "BANK_IMPORTANT", "OTP_SECURITY", "BILLS", "SERVICE_BILL", "PERSONAL")
            ),
            "confidence" to GeminiPropertySchema(
                type = "INTEGER",
                description = "Confidence score from 0 to 100"
            ),
            "reasonFa" to GeminiPropertySchema(
                type = "STRING",
                description = "Concise 1-sentence explanation in Persian."
            )
        ),
        required = listOf("isAd", "category", "confidence", "reasonFa")
    )

    private val batchVerdictSchema = GeminiSchema(
        type = "OBJECT",
        properties = mapOf(
            "results" to GeminiPropertySchema(
                type = "ARRAY",
                description = "Classification verdicts matching every input SMS id.",
                items = GeminiSchema(
                    type = "OBJECT",
                    properties = mapOf(
                        "id" to GeminiPropertySchema(type = "STRING"),
                        "isAd" to GeminiPropertySchema(type = "BOOLEAN"),
                        "category" to GeminiPropertySchema(
                            type = "STRING",
                            enum = listOf("AD_SPAM", "BANK_IMPORTANT", "OTP_SECURITY", "BILLS", "SERVICE_BILL", "PERSONAL")
                        ),
                        "confidence" to GeminiPropertySchema(type = "INTEGER"),
                        "reasonFa" to GeminiPropertySchema(type = "STRING")
                    ),
                    required = listOf("id", "isAd", "category", "confidence", "reasonFa")
                )
            )
        ),
        required = listOf("results")
    )

    private fun normalizeVerdict(raw: GeminiSmsVerdict): GeminiSmsVerdict {
        val parsedCategory = SmsCategory.fromNameOrDefault(raw.category)
        val finalIsAd = raw.isAd || parsedCategory == SmsCategory.AD_SPAM
        val finalCategory = if (finalIsAd) SmsCategory.AD_SPAM else parsedCategory
        return raw.copy(
            isAd = finalIsAd,
            category = finalCategory.name,
            confidence = raw.confidence.coerceIn(50, 100),
            reasonFa = raw.reasonFa.trim().ifBlank { "تحلیل شده توسط هوش مصنوعی Gemini" }
        )
    }

    private fun mapHttpError(code: Int, cleanModel: String): String = when (code) {
        400, 401, 403 -> "کلید API نامعتبر یا فاقد دسترسی است (کد $code)."
        404 -> "مدل انتخاب‌شده ($cleanModel) یافت نشد."
        429 -> "سقف درخواست رایگان موقتاً پر شده است؛ کمی بعد دوباره تلاش کنید."
        else -> "خطای سرویس Gemini (کد $code)."
    }

    suspend fun classifySms(
        apiKey: String,
        model: String,
        sender: String,
        body: String,
        isContact: Boolean = false
    ): GeminiResult<GeminiSmsVerdict> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return GeminiResult.Error("کلید API هوش مصنوعی وارد نشده است.")
        }

        val cleanModel = SecurityLockHelper.sanitizeGeminiModelName(model)
        val prompt = """
            شما یک متخصص تشخیص پیامک‌های تبلیغاتی، بانکی، قبوض و کلاهبرداری در ایران هستید.
            پیامک زیر را تحلیل کن و دقیق‌ترین دسته را انتخاب کن:
            - AD_SPAM: هرگونه پیامک تبلیغاتی، فروش کالا/خدمات، کد تخفیف، جشنواره، قرعه کشی، وام فوری یا بدون ضامن، تبلیغ خرید اقساطی (مثل اسنپ‌پی/دیجی‌پی)، بیمه تبلیغاتی، کلینیک، تعمیر پکیج/کولر، معرفی اپلیکیشن، یا کمپین‌های تبلیغاتی و بسته‌های تخفیفی اپراتورها (همراه اول، ایرانسل، رایتل) و برندها (مثل دیجی‌کالا/اسنپ)، حتی اگر از شماره ۰۹xx یا بدون «لغو۱۱» باشد.
            - BANK_IMPORTANT: فقط پیامک خودکار و واقعی تراکنش یا وضعیت حساب از سرشماره‌های رسمی بانک‌ها و موسسات مالی (مثل ENBank، TejaratBank، Bank Mellat، B.QMEHRIRAN، BLUBANK، BMI، SEPAH و سرشماره‌های بانکی). فرستندگان غیربانکی مثل DIGIKALA، همراه اول، ایرانسل، پلیس فتا یا پلتفرم‌های خرید/فروش طلا هرگز BANK_IMPORTANT نیستند. همچنین اگر فرستنده مخاطب ذخیره‌شده یا یک شخص با شماره ۰۹xx است که درباره پول یا بانک صحبت می‌کند (مثل «بانک ملت برات پول زدم»)، آن پیام PERSONAL است نه BANK_IMPORTANT! پیام تبلیغاتی وام یا قرعه‌کشی بانک‌ها نیز AD_SPAM است.
            - OTP_SECURITY: فقط کد تایید ورود، رمز پویا یا رمز یکبار مصرف واقعی. (کد تخفیف یا کد معرف OTP نیست!).
            - BILLS: قبض واقعی برق، آب (قبض آب / آبفا / آب‌بها)، گاز، تلفن ثابت، صورتحساب واقعی موبایل، عوارض و جریمه دارای شناسه قبض/پرداخت یا مبلغ بدهی رسمی یا از سرشماره‌های آبفا/توانیر/گاز (هرگز قبض آب را به خاطر داشتن لینک پرداخت یا سرشماره ۳۰۰۰/۵۰۰۰ در AD_SPAM قرار نده!). پیامک تعمیر تاسیسات، خرید قسطی یا تبلیغ اپلیکیشن خلافی BILLS نیستند و AD_SPAM محسوب می‌شوند.
            - SERVICE_BILL: پیامک واقعی سامانه ثنا، پلیس فتا و هشدارهای پلیسی، مرسوله پستی/تیپاکس/چاپار، وضعیت ثبت/ارسال واقعی سفارش یا رسید واقعی خرید/فروش طلای دیجیتال بدون متن تبلیغاتی، تامین اجتماعی، نوبت آزمایشگاه/پزشک یا اطلاعیه غیرتبلیغاتی پایان حجم بسته اینترنت.
            - PERSONAL: گفتگوی عادی و شخصی واقعی بین افراد (شامل گفتگوهای مالی بین مخاطبین یا شماره شخصی).

            فرستنده: $sender
            مخاطب ذخیره‌شده: ${if (isContact) "بله" else "خیر"}
            متن پیامک:
            $body
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.1,
                responseMimeType = "application/json",
                responseSchema = verdictSchema
            )
        )

        return try {
            val response = withTimeout(30_000L) {
                service.generateContent(
                    model = cleanModel,
                    apiKey = cleanKey,
                    request = request
                )
            }
            val rawJson = response.candidates
                ?.firstOrNull()
                ?.content
                ?.parts
                ?.firstOrNull()
                ?.text
                ?.trim()

            if (rawJson.isNullOrBlank()) {
                return GeminiResult.Error("پاسخ خالی از Gemini دریافت شد.")
            }

            val parsed = verdictAdapter.fromJson(rawJson)
                ?: return GeminiResult.Error("ساختار پاسخ هوش مصنوعی قابل خواندن نبود.")

            GeminiResult.Success(normalizeVerdict(parsed))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            GeminiResult.Error(mapHttpError(e.code(), cleanModel))
        } catch (e: IOException) {
            GeminiResult.Error("عدم دسترسی به اینترنت یا خطا در برقراری ارتباط با Google AI.")
        } catch (e: Exception) {
            GeminiResult.Error(e.localizedMessage ?: "خطای غیرمنتظره در تحلیل هوش مصنوعی.")
        }
    }

    suspend fun classifyBatch(
        apiKey: String,
        model: String,
        items: List<GeminiBatchSmsInput>
    ): GeminiResult<Map<String, GeminiSmsVerdict>> {
        if (items.isEmpty()) return GeminiResult.Success(emptyMap())
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return GeminiResult.Error("کلید API هوش مصنوعی وارد نشده است.")
        }

        val cleanModel = SecurityLockHelper.sanitizeGeminiModelName(model)
        val formattedItems = buildString {
            items.forEach { item ->
                val cleanBody = item.body.replace("\n", " ").trim().take(420)
                append("ID: ").append(item.id).append('\n')
                append("Sender: ").append(item.sender).append('\n')
                append("IsContact: ").append(item.isContact).append('\n')
                append("Body: ").append(cleanBody).append('\n')
                append("---\n")
            }
        }

        val prompt = """
            شما سیستم دقیق دسته‌بندی پیامک در ایران هستید. برای هر یک از پیامک‌های زیر دقیقاً با همان id، دسته‌بندی درست را در results برگردانید:
            قوانین تفکیک دقیق:
            - AD_SPAM: تبلیغات، کد تخفیف، فروش کالا/قیمت، سبد خرید، بلک فرایدی، تبلیغ قسطی/وام، کلینیک، تعمیرکار، معرفی اپ، تبلیغات و پیشنهادهای تشویقی همراه اول/ایرانسل یا برندها (حتی از شماره ۰۹xx یا بدون لغو۱۱).
            - BANK_IMPORTANT: فقط پیامک خودکار و رسمی بانک‌ها (مثل ENBank، TejaratBank، Bank Mellat، B.QMEHRIRAN و...) درباره واریز/برداشت/مانده/چک/قسط واقعی. دیجی‌کالا، همراه اول، ایرانسل، پلیس فتا و پلتفرم‌های طلا هرگز BANK_IMPORTANT نیستند! اگر IsContact=true است یا فردی با شماره شخصی ۰۹xx درباره کارت یا بانک حرف زده (مثل «بانک ملت برات پول زدم»)، حتماً PERSONAL است نه BANK_IMPORTANT.
            - OTP_SECURITY: فقط رمز پویا و کد تایید ورود واقعی (نه کد تخفیف یا کد معرف).
            - BILLS: قبض واقعی آب (قبض آب/آبفا/آب‌بها)، برق، گاز، مخابرات، صورتحساب واقعی موبایل، مالیات/جریمه با شناسه قبض/پرداخت یا مبلغ بدهی رسمی از شرکت خدمات‌رسان (قبض آب واقعی هرگز AD_SPAM نیست).
            - SERVICE_BILL: فقط ابلاغیه ثنا، هشدار پلیس فتا، پست/تیپاکس/چاپار، وضعیت واقعی سفارش یا رسید معامله طلای دیجیتال بدون تبلیغ، تامین اجتماعی، نوبت‌دهی یا اطلاعیه غیرتبلیغاتی بسته اینترنت.
            - PERSONAL: فقط گفتگوی واقعی شخصی بین افراد.

            پیامک‌ها:
            $formattedItems
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.1,
                responseMimeType = "application/json",
                responseSchema = batchVerdictSchema
            )
        )

        return try {
            val response = withTimeout(35_000L) {
                service.generateContent(
                    model = cleanModel,
                    apiKey = cleanKey,
                    request = request
                )
            }
            val rawJson = response.candidates
                ?.firstOrNull()
                ?.content
                ?.parts
                ?.firstOrNull()
                ?.text
                ?.trim()

            if (rawJson.isNullOrBlank()) {
                return GeminiResult.Error("پاسخ خالی از Gemini دریافت شد.")
            }

            val parsed = batchAdapter.fromJson(rawJson)
                ?: return GeminiResult.Error("ساختار پاسخ دسته‌ای هوش مصنوعی قابل خواندن نبود.")

            val mapped = linkedMapOf<String, GeminiSmsVerdict>()
            parsed.results.forEach { itemVerdict ->
                val normalized = normalizeVerdict(
                    GeminiSmsVerdict(
                        isAd = itemVerdict.isAd,
                        category = itemVerdict.category,
                        confidence = itemVerdict.confidence,
                        reasonFa = itemVerdict.reasonFa
                    )
                )
                mapped[itemVerdict.id] = normalized
            }
            GeminiResult.Success(mapped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            GeminiResult.Error(mapHttpError(e.code(), cleanModel))
        } catch (e: IOException) {
            GeminiResult.Error("عدم دسترسی به اینترنت یا خطا در برقراری ارتباط با Google AI.")
        } catch (e: Exception) {
            GeminiResult.Error(e.localizedMessage ?: "خطای غیرمنتظره در تحلیل دسته‌ای هوش مصنوعی.")
        }
    }

    suspend fun testApiKey(apiKey: String, model: String): GeminiResult<String> {
        val cleanModel = SecurityLockHelper.sanitizeGeminiModelName(model)
        val result = classifySms(
            apiKey = apiKey,
            model = cleanModel,
            sender = "+9830001234",
            body = "تخفیف ۵۰ درصدی ویژه امروز! لغو۱۱"
        )
        return when (result) {
            is GeminiResult.Success -> GeminiResult.Success("اتصال موفق! مدل $cleanModel با کلید شما فعال شد.")
            is GeminiResult.Error -> result
        }
    }
}
