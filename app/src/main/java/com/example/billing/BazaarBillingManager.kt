package com.example.billing

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultRegistry
import com.example.BuildConfig
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import ir.cafebazaar.poolakey.request.PurchaseRequest
import java.util.concurrent.atomic.AtomicBoolean

sealed interface BazaarSubscribeOutcome {
    data class Success(val purchaseInfo: PurchaseInfo) : BazaarSubscribeOutcome
    data object Canceled : BazaarSubscribeOutcome
    data class BazaarMissing(val message: String) : BazaarSubscribeOutcome
    data class Error(
        val message: String,
        /** فقط وقتی درگاه اصلاً باز نشده (هیچ مبلغی کسر نشده) می‌توان بدون تخفیف دوباره تلاش کرد. */
        val retryWithoutDiscount: Boolean = false
    ) : BazaarSubscribeOutcome
}

class BazaarBillingManager(private val context: Context) {

    companion object {
        const val BAZAAR_PACKAGE = "com.farsitel.bazaar"

        fun isBazaarInstalled(context: Context): Boolean {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        BAZAAR_PACKAGE,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(BAZAAR_PACKAGE, 0)
                }
                true
            }.getOrDefault(false)
        }

        fun openBazaarDownloadPage(context: Context) {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://cafebazaar.ir/install")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        /**
         * بازکردن صفحهٔ حساب کاربری کافه‌بازار.
         *
         * دلیل: کافه‌بازار در برخی حالت‌ها (به‌خصوص بعد از ری‌استارت دستگاه یا ورود با
         * حساب دیگر) تا زمانی که کاربر یک‌بار صفحهٔ حساب خودش را در برنامهٔ بازار باز
         * نکند، به getPurchases هیچ خریدی برنمی‌گرداند (باگ شناخته‌شدهٔ سرویس پرداخت
         * بازار). این متد همان کار را از داخل اپ انجام می‌دهد تا «بازیابی خرید» بدون
         * اینکه کاربر مجبور باشد برنامهٔ بازار را دستی پیدا کند، کار کند.
         */
        fun openBazaarAccountPage(context: Context) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://login")).apply {
                setPackage(BAZAAR_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = runCatching {
                context.packageManager.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            if (resolved) {
                val opened = runCatching { context.startActivity(intent) }.isSuccess
                if (!opened) openBazaarDownloadPage(context)
            } else {
                openBazaarDownloadPage(context)
            }
        }

        /**
         * کلید RSA پیشخان بازار گاهی به‌صورت PEM (با BEGIN/END و خطوط جدید) کپی می‌شود؛
         * Poolakey فقط base64 خام X.509 را می‌پذیرد. نرمال‌سازی از شکست امضای محلی
         * به‌خاطر فاصله/هدر اضافه جلوگیری می‌کند.
         */
        internal fun normalizeRsaPublicKey(raw: String): String {
            return raw
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace("-----BEGIN RSA PUBLIC KEY-----", "")
                .replace("-----END RSA PUBLIC KEY-----", "")
                .replace(Regex("\\s+"), "")
                .trim()
        }
    }

    private var activeConnection: Connection? = null
    private var payment: Payment? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    /** کلید RSA معتبر برای راستی‌آزمایی محلی؛ null یعنی امنیت محلی غیرفعال است. */
    private fun localSecurityKey(): String? {
        val key = normalizeRsaPublicKey(BuildConfig.BAZAAR_RSA_PUBLIC_KEY)
        if (key.length <= 32 || key.startsWith("CHANGE_ME")) return null
        // اگر کلید malformed باشد (مثلاً base64 ناقص یا فرمت PKCS#1)، Poolakey در
        // پرس‌وجوی خریدها استثنا می‌دهد و ممکن است کرش کند. کلید را پیش از فعال‌کردن
        // امضای محلی یک‌بار parse می‌کنیم؛ در صورت نامعتبربودن، امضای محلی غیرفعال
        // می‌شود و تایید سرور (مرجع نهایی) باقی می‌ماند.
        return try {
            val decoded = android.util.Base64.decode(key, android.util.Base64.DEFAULT)
            val factory = java.security.KeyFactory.getInstance("RSA")
            factory.generatePublic(java.security.spec.X509EncodedKeySpec(decoded))
            key
        } catch (_: Throwable) {
            null
        }
    }

    private fun createPayment(disableLocalSecurity: Boolean = false): Payment {
        val rsaKey = if (disableLocalSecurity) null else localSecurityKey()
        val securityCheck = if (rsaKey != null) {
            SecurityCheck.Enable(rsaPublicKey = rsaKey)
        } else {
            // تایید نهایی همیشه سمت سرور با API رسمی کافه‌بازار انجام می‌شود؛
            // امضای محلی فقط یک لایهٔ بهینه‌سازی/ضدفریب است.
            SecurityCheck.Disable
        }
        val config = PaymentConfiguration(localSecurityCheck = securityCheck)
        return Payment(context = context.applicationContext, config = config)
    }

    fun subscribe(
        registry: ActivityResultRegistry,
        sku: String,
        developerPayload: String,
        onOutcome: (BazaarSubscribeOutcome) -> Unit,
        dynamicPriceToken: String? = null
    ) {
        if (!isBazaarInstalled(context)) {
            onOutcome(
                BazaarSubscribeOutcome.BazaarMissing(
                    "اپلیکیشن «کافه‌بازار» روی این دستگاه نصب نیست. برای خرید امن اشتراک، ابتدا کافه‌بازار را نصب کنید."
                )
            )
            return
        }

        disconnect()
        val pay = createPayment()
        payment = pay
        val finished = AtomicBoolean(false)
        var localConnection: Connection? = null

        fun finish(outcome: BazaarSubscribeOutcome, recoverOwnedPurchase: Boolean) {
            if (finished.compareAndSet(false, true)) {
                runCatching { localConnection?.disconnect() }
                if (activeConnection === localConnection) {
                    activeConnection = null
                    payment = null
                }
                if (!recoverOwnedPurchase) {
                    onOutcome(outcome)
                    return
                }
                // اگر کاربر پول داده ولی امضای محلی رد شده باشد (کلید RSA اشتباه/ناقص)،
                // یا بازار پس از پرداخت کال‌بک را لغو/خطا اعلام کرده باشد، خرید همین
                // لحظه در حساب بازار ثبت شده است. یک پرس‌وجوی بدون امضای محلی می‌تواند
                // همان خرید را پیدا کند و به تایید سرور بفرستد؛ در غیر این صورت خطای
                // اصلی به کاربر نمایش داده می‌شود.
                recoverOwnedPurchaseAfterFlow(sku, outcome, onOutcome)
            }
        }

        localConnection = pay.connect {
            connectionSucceed {
                val request = PurchaseRequest(
                    productId = sku,
                    payload = developerPayload,
                    // تخفیف پویا: توکن امضاشدهٔ سرور، قیمت واقعی پرداختی را در درگاه بازار کم می‌کند
                    dynamicPriceToken = dynamicPriceToken?.takeIf { it.isNotBlank() }
                )
                pay.subscribeProduct(
                    registry = registry,
                    request = request
                ) {
                    purchaseFlowBegan { }
                    failedToBeginFlow {
                        finish(
                            BazaarSubscribeOutcome.Error(
                                "امکان باز کردن درگاه پرداخت کافه‌بازار وجود ندارد. لطفاً دوباره تلاش کنید.",
                                retryWithoutDiscount = true
                            ),
                            recoverOwnedPurchase = false
                        )
                    }
                    purchaseSucceed { purchaseInfo ->
                        finish(BazaarSubscribeOutcome.Success(purchaseInfo), recoverOwnedPurchase = false)
                    }
                    purchaseCanceled {
                        finish(BazaarSubscribeOutcome.Canceled, recoverOwnedPurchase = true)
                    }
                    purchaseFailed {
                        finish(
                            BazaarSubscribeOutcome.Error(
                                "پرداخت در کافه‌بازار ناموفق بود. لطفاً دوباره تلاش کنید."
                            ),
                            recoverOwnedPurchase = true
                        )
                    }
                }
            }
            connectionFailed {
                finish(
                    BazaarSubscribeOutcome.Error(
                        "ارتباط با برنامه کافه‌بازار برقرار نشد. لطفاً از نصب و به‌روز بودن کافه‌بازار مطمئن شوید."
                    ),
                    recoverOwnedPurchase = false
                )
            }
            disconnected {
                finish(
                    BazaarSubscribeOutcome.Error(
                        "ارتباط با سرویس پرداخت کافه‌بازار قطع شد. در صورت کسر وجه، از دکمه «بازیابی خرید قبلی» استفاده کنید."
                    ),
                    recoverOwnedPurchase = false
                )
            }
        }
        activeConnection = localConnection
    }

    /**
     * بعد از شکست/لغو درگاه، یک‌بار خریدهای همین SKU را بدون امضای محلی می‌پرسد.
     * اگر خریدِ تازه‌ی کاربر در بازار ثبت شده باشد، به‌جای پیام خطا با نتیجهٔ موفق
     * ادامه می‌دهیم تا کاربر مجبور به خرید دوباره نشود.
     */
    private fun recoverOwnedPurchaseAfterFlow(
        sku: String,
        fallback: BazaarSubscribeOutcome,
        onOutcome: (BazaarSubscribeOutcome) -> Unit
    ) {
        if (!isBazaarInstalled(context)) {
            onOutcome(fallback)
            return
        }
        queryPurchasesOnce(disableLocalSecurity = true) { result ->
            val match = result.getOrNull()
                ?.firstOrNull {
                    it.productId == sku && it.purchaseState == PurchaseState.PURCHASED
                }
            if (match != null) {
                onOutcome(BazaarSubscribeOutcome.Success(match))
            } else {
                onOutcome(fallback)
            }
        }
    }

    /**
     * پرس‌وجوی همهٔ خریدهای قابل بازیابی از کافه‌بازار:
     * هم اشتراک‌های فعال (subscription) و هم خریدهای درون‌برنامه‌ای (in-app) —
     * چون اگر محصول در پیشخان بازار به‌صورت «درون‌برنامه‌ای» ثبت شده باشد،
     * فقط پرس‌وجوی اشتراک آن را پیدا نمی‌کند و بازیابی خرید خالی برمی‌گشت.
     * نتیجه ادغام، بدون تکرار (بر پایه توکن خرید) و فقط خریدهای سالم است.
     *
     * نکتهٔ مهم: اگر کلید RSA محلی اشتباه/ناقص باشد، Poolakey خریدهای معتبر را
     * بی‌صدا فیلتر می‌کند و نتیجه خالی برمی‌گردد (بدون خطا). برای همین، وقتی
     * نتیجه خالی بود یک‌بار دیگر بدون امضای محلی پرس‌وجو می‌کنیم؛ تایید نهایی
     * همیشه سمت سرور با API رسمی بازار است، پس این fallback امن است.
     */
    fun queryAllBazaarPurchases(
        onSuccess: (List<PurchaseInfo>) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val hasLocalSecurity = localSecurityKey() != null
        queryPurchasesOnce(disableLocalSecurity = false) { first ->
            first.onSuccess { list ->
                if (list.isNotEmpty() || !hasLocalSecurity) {
                    onSuccess(list)
                } else {
                    mainHandler.postDelayed({
                        queryPurchasesOnce(disableLocalSecurity = true) { second ->
                            second.onSuccess { secondList ->
                                onSuccess(secondList)
                            }.onFailure {
                                onFailure("خطا در بازیابی خریدهای کافه‌بازار. لطفاً دوباره تلاش کنید.")
                            }
                        }
                    }, 160L)
                }
            }.onFailure { firstError ->
                val firstMessage = firstError.message
                    ?.takeIf { it.isNotBlank() }
                    ?: "خطا در بازیابی خریدهای کافه‌بازار. لطفاً دوباره تلاش کنید."
                if (!hasLocalSecurity) {
                    onFailure(firstMessage)
                } else {
                    mainHandler.postDelayed({
                        queryPurchasesOnce(disableLocalSecurity = true) { second ->
                            second
                                .onSuccess { list ->
                                    if (list.isNotEmpty()) {
                                        onSuccess(list)
                                    } else {
                                        onFailure(firstMessage)
                                    }
                                }
                                .onFailure { secondErr ->
                                    onFailure(secondErr.message?.takeIf { it.isNotBlank() } ?: firstMessage)
                                }
                        }
                    }, 160L)
                }
            }
        }
    }

    private fun queryPurchasesOnce(
        disableLocalSecurity: Boolean,
        callback: (Result<List<PurchaseInfo>>) -> Unit
    ) {
        if (!isBazaarInstalled(context)) {
            callback(Result.failure(IllegalStateException("کافه‌بازار روی این دستگاه نصب نیست.")))
            return
        }
        disconnect()
        val pay = createPayment(disableLocalSecurity)
        payment = pay
        val finished = AtomicBoolean(false)
        var localConnection: Connection? = null

        fun done(result: Result<List<PurchaseInfo>>) {
            if (finished.compareAndSet(false, true)) {
                runCatching { localConnection?.disconnect() }
                if (activeConnection === localConnection) {
                    activeConnection = null
                    payment = null
                }
                callback(result)
            }
        }

        fun queryInApps(subs: List<PurchaseInfo>, subsError: Throwable?) {
            pay.getPurchasedProducts {
                querySucceed { inapps ->
                    val merged = mergeActivePurchases(subs, inapps)
                    if (merged.isEmpty() && subsError != null) {
                        done(Result.failure(IllegalStateException("خطا در دریافت سوابق خرید از کافه‌بازار. لطفاً دوباره تلاش کنید.")))
                    } else {
                        done(Result.success(merged))
                    }
                }
                queryFailed {
                    val mergedSubs = mergeActivePurchases(subs, emptyList())
                    if (mergedSubs.isNotEmpty()) {
                        done(Result.success(mergedSubs))
                    } else {
                        done(Result.failure(IllegalStateException("خطا در دریافت سوابق خرید از کافه‌بازار. لطفاً دوباره تلاش کنید.")))
                    }
                }
            }
        }

        localConnection = pay.connect {
            connectionSucceed {
                pay.getSubscribedProducts {
                    querySucceed { list ->
                        queryInApps(list, subsError = null)
                    }
                    queryFailed { err ->
                        queryInApps(emptyList(), subsError = err)
                    }
                }
            }
            connectionFailed {
                done(
                    Result.failure(
                        IllegalStateException("ارتباط با برنامه کافه‌بازار برقرار نشد. لطفاً از نصب و به‌روز بودن کافه‌بازار مطمئن شوید.")
                    )
                )
            }
            disconnected {
                done(Result.failure(IllegalStateException("ارتباط با کافه‌بازار قطع شد؛ لطفاً دوباره تلاش کنید.")))
            }
        }
        activeConnection = localConnection
    }

    private fun mergeActivePurchases(
        subs: List<PurchaseInfo>,
        inapps: List<PurchaseInfo>
    ): List<PurchaseInfo> {
        val seen = HashSet<String>()
        return (subs + inapps)
            .filter { it.purchaseState == PurchaseState.PURCHASED }
            .filter { it.purchaseToken.isNotBlank() && seen.add(it.purchaseToken) }
            .sortedBy { it.purchaseTime }
    }

    fun disconnect() {
        runCatching { activeConnection?.disconnect() }
        activeConnection = null
        payment = null
    }
}
