package com.example.billing

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.example.BuildConfig
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.IabResult
import ir.myket.billingclient.util.Purchase
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.atomic.AtomicBoolean

data class MyketPurchaseInfo(
    val productId: String,
    val purchaseToken: String,
    val orderId: String,
    val payload: String,
    val purchaseTime: Long,
    val itemType: String
)

sealed interface MyketSubscribeOutcome {
    data class Success(val purchaseInfo: MyketPurchaseInfo) : MyketSubscribeOutcome
    data object Canceled : MyketSubscribeOutcome
    data class MyketMissing(val message: String) : MyketSubscribeOutcome
    data class Error(val message: String) : MyketSubscribeOutcome
}

class MyketBillingManager(private val context: Context) {

    companion object {
        const val MYKET_PACKAGE = "ir.mservices.market"

        fun isMyketInstalled(context: Context): Boolean {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        MYKET_PACKAGE,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(MYKET_PACKAGE, 0)
                }
                true
            }.getOrDefault(false)
        }

        fun openMyketDownloadPage(context: Context) {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://myket.ir")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        fun openMyketAccountPage(context: Context) {
            val myketUriIntent = Intent(Intent.ACTION_VIEW, Uri.parse("myket://")).apply {
                setPackage(MYKET_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launchIntent = context.packageManager.getLaunchIntentForPackage(MYKET_PACKAGE)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val targetIntent = when {
                runCatching { context.packageManager.resolveActivity(myketUriIntent, 0) != null }.getOrDefault(false) -> myketUriIntent
                launchIntent != null -> launchIntent
                else -> null
            }
            if (targetIntent != null) {
                val opened = runCatching { context.startActivity(targetIntent) }.isSuccess
                if (!opened) openMyketDownloadPage(context)
            } else {
                openMyketDownloadPage(context)
            }
        }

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

    private var activeHelper: IabHelper? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    /** کلید RSA معتبر برای راستی‌آزمایی محلی؛ null یعنی امضای محلی غیرفعال است. */
    private fun localSecurityKey(): String? {
        val key = normalizeRsaPublicKey(BuildConfig.MYKET_RSA_PUBLIC_KEY)
        if (key.length <= 32 || key.startsWith("CHANGE_ME")) return null
        return try {
            val decoded = Base64.decode(key, Base64.DEFAULT)
            val factory = KeyFactory.getInstance("RSA")
            factory.generatePublic(X509EncodedKeySpec(decoded))
            key
        } catch (_: Throwable) {
            null
        }
    }

    private fun createHelper(): IabHelper {
        return IabHelper(context.applicationContext, localSecurityKey().orEmpty())
    }

    private fun Purchase.toMyketPurchaseInfo(): MyketPurchaseInfo {
        return MyketPurchaseInfo(
            productId = sku.orEmpty(),
            purchaseToken = token.orEmpty(),
            orderId = orderId.orEmpty(),
            payload = developerPayload.orEmpty(),
            purchaseTime = purchaseTime,
            itemType = itemType.orEmpty()
        )
    }

    fun subscribe(
        activity: Activity,
        sku: String,
        developerPayload: String,
        onOutcome: (MyketSubscribeOutcome) -> Unit
    ) {
        if (!isMyketInstalled(context)) {
            onOutcome(
                MyketSubscribeOutcome.MyketMissing(
                    "اپلیکیشن «مایکت» روی این دستگاه نصب نیست. برای خرید امن اشتراک، ابتدا مایکت را نصب کنید."
                )
            )
            return
        }

        launchPurchaseAttempt(
            activity = activity,
            sku = sku,
            developerPayload = developerPayload,
            preferSubscription = true,
            onOutcome = onOutcome
        )
    }

    private fun launchPurchaseAttempt(
        activity: Activity,
        sku: String,
        developerPayload: String,
        preferSubscription: Boolean,
        onOutcome: (MyketSubscribeOutcome) -> Unit
    ) {
        disconnect()
        val helper = createHelper()
        activeHelper = helper
        val finished = AtomicBoolean(false)

        fun disposeHelperSafely() {
            if (activeHelper === helper) {
                activeHelper = null
            }
            runCatching { helper.dispose() }
        }

        fun finish(outcome: MyketSubscribeOutcome, recoverOwnedPurchase: Boolean) {
            if (finished.compareAndSet(false, true)) {
                disposeHelperSafely()
                if (!recoverOwnedPurchase) {
                    onOutcome(outcome)
                    return
                }
                recoverOwnedPurchaseAfterFlow(sku, outcome, onOutcome)
            }
        }

        runCatching {
            helper.startSetup { setupResult: IabResult ->
                if (finished.get()) return@startSetup
                if (!setupResult.isSuccess) {
                    val missing = !isMyketInstalled(context)
                    if (missing) {
                        finish(
                            MyketSubscribeOutcome.MyketMissing(
                                "اپلیکیشن «مایکت» روی این دستگاه نصب نیست. برای خرید امن اشتراک، ابتدا مایکت را نصب کنید."
                            ),
                            recoverOwnedPurchase = false
                        )
                    } else {
                        finish(
                            MyketSubscribeOutcome.Error(
                                "ارتباط با برنامه مایکت برقرار نشد. لطفاً از نصب و به‌روز بودن مایکت مطمئن شوید."
                            ),
                            recoverOwnedPurchase = false
                        )
                    }
                    return@startSetup
                }

                val itemType = if (preferSubscription && helper.subscriptionsSupported()) {
                    IabHelper.ITEM_TYPE_SUBS
                } else {
                    IabHelper.ITEM_TYPE_INAPP
                }

                val listener = IabHelper.OnIabPurchaseFinishedListener { purchaseResult, purchase ->
                    if (finished.get()) return@OnIabPurchaseFinishedListener
                    if (purchaseResult.isSuccess && purchase != null) {
                        finish(
                            MyketSubscribeOutcome.Success(purchase.toMyketPurchaseInfo()),
                            recoverOwnedPurchase = false
                        )
                        return@OnIabPurchaseFinishedListener
                    }

                    val respCode = purchaseResult.response
                    // اگر محصول در مایکت به‌جای اشتراک به‌صورت درون‌برنامه‌ای ثبت شده باشد، خودکار با inapp تلاش می‌کنیم
                    if (itemType == IabHelper.ITEM_TYPE_SUBS &&
                        (respCode == IabHelper.BILLING_RESPONSE_RESULT_ITEM_UNAVAILABLE ||
                            respCode == IabHelper.IABHELPER_SUBSCRIPTIONS_NOT_AVAILABLE)
                    ) {
                        if (finished.compareAndSet(false, true)) {
                            disposeHelperSafely()
                            mainHandler.post {
                                launchPurchaseAttempt(
                                    activity = activity,
                                    sku = sku,
                                    developerPayload = developerPayload,
                                    preferSubscription = false,
                                    onOutcome = onOutcome
                                )
                            }
                        }
                        return@OnIabPurchaseFinishedListener
                    }

                    when (respCode) {
                        IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED,
                        IabHelper.IABHELPER_USER_CANCELLED -> {
                            finish(MyketSubscribeOutcome.Canceled, recoverOwnedPurchase = true)
                        }
                        IabHelper.BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED -> {
                            finish(
                                MyketSubscribeOutcome.Error(
                                    "شما این اشتراک را قبلاً در مایکت خریداری کرده‌اید؛ در حال بازیابی..."
                                ),
                                recoverOwnedPurchase = true
                            )
                        }
                        else -> {
                            finish(
                                MyketSubscribeOutcome.Error(
                                    "پرداخت در مایکت ناموفق بود. لطفاً دوباره تلاش کنید."
                                ),
                                recoverOwnedPurchase = true
                            )
                        }
                    }
                }

                runCatching {
                    if (itemType == IabHelper.ITEM_TYPE_SUBS) {
                        helper.launchSubscriptionPurchaseFlow(activity, sku, listener, developerPayload)
                    } else {
                        helper.launchPurchaseFlow(activity, sku, IabHelper.ITEM_TYPE_INAPP, listener, developerPayload)
                    }
                }.onFailure {
                    finish(
                        MyketSubscribeOutcome.Error(
                            "امکان باز کردن درگاه پرداخت مایکت وجود ندارد. لطفاً دوباره تلاش کنید."
                        ),
                        recoverOwnedPurchase = false
                    )
                }
            }
        }.onFailure {
            finish(
                MyketSubscribeOutcome.Error(
                    "ارتباط با سرویس پرداخت مایکت برقرار نشد. لطفاً دوباره تلاش کنید."
                ),
                recoverOwnedPurchase = false
            )
        }
    }

    private fun recoverOwnedPurchaseAfterFlow(
        sku: String,
        fallback: MyketSubscribeOutcome,
        onOutcome: (MyketSubscribeOutcome) -> Unit
    ) {
        if (!isMyketInstalled(context)) {
            onOutcome(fallback)
            return
        }
        queryPurchasesOnce { result ->
            val match = result.getOrNull()
                ?.firstOrNull { it.productId == sku }
            if (match != null) {
                onOutcome(MyketSubscribeOutcome.Success(match))
            } else {
                onOutcome(fallback)
            }
        }
    }

    fun queryAllMyketPurchases(
        onSuccess: (List<MyketPurchaseInfo>) -> Unit,
        onFailure: (String) -> Unit
    ) {
        queryPurchasesOnce { result ->
            result
                .onSuccess { list -> onSuccess(list) }
                .onFailure { err ->
                    onFailure(
                        err.message?.takeIf { it.isNotBlank() }
                            ?: "خطا در بازیابی خریدهای مایکت. لطفاً دوباره تلاش کنید."
                    )
                }
        }
    }

    private fun queryPurchasesOnce(
        callback: (Result<List<MyketPurchaseInfo>>) -> Unit
    ) {
        if (!isMyketInstalled(context)) {
            callback(Result.failure(IllegalStateException("مایکت روی این دستگاه نصب نیست.")))
            return
        }
        disconnect()
        val helper = createHelper()
        activeHelper = helper
        val finished = AtomicBoolean(false)

        fun done(result: Result<List<MyketPurchaseInfo>>) {
            if (finished.compareAndSet(false, true)) {
                if (activeHelper === helper) {
                    activeHelper = null
                }
                runCatching { helper.dispose() }
                callback(result)
            }
        }

        runCatching {
            helper.startSetup { setupResult ->
                if (finished.get()) return@startSetup
                if (!setupResult.isSuccess) {
                    done(
                        Result.failure(
                            IllegalStateException("ارتباط با برنامه مایکت برقرار نشد. لطفاً از نصب و به‌روز بودن مایکت مطمئن شوید.")
                        )
                    )
                    return@startSetup
                }
                runCatching {
                    helper.queryInventoryAsync(false) { invResult, inventory ->
                        if (finished.get()) return@queryInventoryAsync
                        if (invResult.isSuccess && inventory != null) {
                            val seen = HashSet<String>()
                            val active = inventory.allPurchases
                                .orEmpty()
                                .filter { it.purchaseState == 0 }
                                .map { it.toMyketPurchaseInfo() }
                                .filter { it.purchaseToken.isNotBlank() && seen.add(it.purchaseToken) }
                                .sortedBy { it.purchaseTime }
                            done(Result.success(active))
                        } else {
                            done(
                                Result.failure(
                                    IllegalStateException("خطا در دریافت سوابق خرید از مایکت. لطفاً دوباره تلاش کنید.")
                                )
                            )
                        }
                    }
                }.onFailure {
                    done(Result.failure(IllegalStateException("خطا در دریافت سوابق خرید از مایکت. لطفاً دوباره تلاش کنید.")))
                }
            }
        }.onFailure {
            done(Result.failure(IllegalStateException("ارتباط با سرویس مایکت قطع شد؛ لطفاً دوباره تلاش کنید.")))
        }
    }

    fun disconnect() {
        runCatching { activeHelper?.dispose() }
        activeHelper = null
    }
}
