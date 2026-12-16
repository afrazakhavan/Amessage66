package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.billing.AccountSessionUiState
import com.example.billing.BazaarBillingManager
import com.example.billing.SubscriptionPlanDto
import com.example.security.SecurityLockHelper
import com.example.ui.components.SetDialogImeResize
import com.example.ui.components.toPersianDigits
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val priceNumberFormatThreadLocal = object : ThreadLocal<NumberFormat>() {
    override fun initialValue(): NumberFormat = NumberFormat.getNumberInstance(Locale.US)
}

/**
 * قالب‌بندی مبلغ تومانی با جداکننده نقطه (۹۰.۰۰۰ / ۹۵۵.۲۰۰) — برای نمایش «سود شما».
 * جداکننده نقطه، خوانایی سود کل را در متن فارسی بهتر می‌کند.
 */
internal fun formatTomanGrouped(value: Long): String {
    if (value < 0L) return "0"
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + digits.length / 3)
    val firstGroupLen = digits.length % 3
    if (firstGroupLen > 0) {
        sb.append(digits, 0, firstGroupLen).append('.')
    }
    var i = firstGroupLen
    while (i < digits.length) {
        sb.append(digits, i, i + 3)
        if (i + 3 < digits.length) sb.append('.')
        i += 3
    }
    return sb.toString()
}

private data class VipFeatureItem(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val useTertiaryAccent: Boolean = false
)

private val UNIFIED_VIP_FEATURES = listOf(
    VipFeatureItem(
        icon = Icons.Filled.AutoDelete,
        title = "جداسازی و حذف مستقیم تبلیغات",
        description = "انتقال بی‌صدای تبلیغات به پوشه مجزا، حذف تکی و یکجای تبلیغات، حذف چندتایی و پاکسازی زمان‌بندی‌شده خودکار."
    ),
    VipFeatureItem(
        icon = Icons.Filled.NotificationsActive,
        title = "تب‌های کامل صندوق پیام و کادر گردشی خوانده‌نشده",
        description = "دسترسی کامل به تب‌های بانکی، رمز پویا، تراکنش و...، به‌همراه کادر و اعلان گردشی پیام‌های خوانده‌نشده و پین تا ۱۰ مورد (در برابر ۱ مورد رایگان).",
        useTertiaryAccent = true
    ),
    VipFeatureItem(
        icon = Icons.Filled.Bedtime,
        title = "حالت مزاحم نشوید هوشمند (DND)",
        description = "آرامش کامل در ساعات استراحت با بی‌صدا کردن پیام‌های متفرقه و حفظ زنگ مخاطبین، بانک‌ها و کدهای تایید."
    ),
    VipFeatureItem(
        icon = Icons.Filled.CloudSync,
        title = "بانک ابری اسپم، تبلیغات و کلاهبرداری",
        description = "همگام‌سازی خودکار روزانهٔ سرشماره‌های تبلیغاتی و الگوهای کلاهبرداری با سرور، در پس‌زمینه.",
        useTertiaryAccent = true
    ),
    VipFeatureItem(
        icon = Icons.Filled.Security,
        title = "بکاپ کامل و رمزنگاری‌شده AES",
        description = "پشتیبان‌گیری و بازیابی امن همه پیامک‌ها، قوانین شخصی، یادداشت‌ها و تنظیمات روی فایل رمزنگاری‌شده."
    ),
    VipFeatureItem(
        icon = Icons.Filled.Palette,
        title = "تم‌های اختصاصی، برگزیده نامحدود و بازیابی آنی",
        description = "باز شدن کامل تمام پوسته‌ها، مدیریت دسته‌جمعی پیشرفته، افزودن نامحدود گفتگوهای برگزیده و بازیابی خودکار اشتراک در کافه‌بازار.",
        useTertiaryAccent = true
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionScreen(
    state: AccountSessionUiState,
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit,
    onSubscribePlan: (SubscriptionPlanDto) -> Unit,
    onRestorePurchases: () -> Unit,
    onRetryPendingVerification: () -> Unit,
    onRedeemPromo: (String) -> Unit,
    onSyncVipBlocklist: () -> Unit,
    onRefreshBootstrap: () -> Unit,
    onClearPromoMessages: () -> Unit = {},
    onSignInWithPhone: (phone: String, password: String, fullName: String, isRegisterMode: Boolean) -> Unit = { _, _, _, _ -> },
    onOpenAccount: () -> Unit = {},
    onOpenActionUrl: ((String) -> Unit)? = null,
    onShowFeedback: (String) -> Unit = {},
    initialPromoCode: String = "",
    onConsumeInitialPromoCode: () -> Unit = {}
) {
    BackHandler(onBack = onNavigateBack)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var promoCode by rememberSaveable { mutableStateOf("") }
    var showPromoDialog by rememberSaveable { mutableStateOf(false) }
    var promoSubmittedPending by rememberSaveable { mutableStateOf(false) }
    var optionalLoginDismissed by rememberSaveable { mutableStateOf(false) }
    val hasInitialPromoCode = initialPromoCode.isNotBlank()
    val showOptionalLoginDialog = !optionalLoginDismissed &&
        !hasInitialPromoCode &&
        !state.isLoggedIn &&
        !state.isVipActive

    if (showOptionalLoginDialog) {
        OptionalSubscriptionLoginDialog(
            state = state,
            onSignInWithPhone = onSignInWithPhone,
            onContinueWithoutLogin = { optionalLoginDismissed = true }
        )
    }

    LaunchedEffect(Unit) {
        onRefreshBootstrap()
    }

    LaunchedEffect(initialPromoCode) {
        val clean = initialPromoCode.trim()
        if (clean.isNotBlank()) {
            promoCode = clean.uppercase()
            showPromoDialog = true
            optionalLoginDismissed = true
            onConsumeInitialPromoCode()
        }
    }

    // با بازشدن دیالوگ کد هدیه، پیام‌های قدیمی (مثل خطای بازیابی خرید) پاک می‌شوند تا
    // کاربر بدون اینکه چیزی زده باشد هشدار بی‌ربط نبیند.
    LaunchedEffect(showPromoDialog) {
        if (showPromoDialog) {
            onClearPromoMessages()
        }
    }

    LaunchedEffect(state.promoErrorMessage) {
        val errMsg = state.promoErrorMessage
        if (!errMsg.isNullOrBlank()) {
            promoSubmittedPending = false
        }
    }

    LaunchedEffect(state.promoStatusMessage, state.isSubscriptionBusy, state.promoErrorMessage) {
        val statusMsg = state.promoStatusMessage
        if (!state.isSubscriptionBusy &&
            state.promoErrorMessage.isNullOrBlank() &&
            !statusMsg.isNullOrBlank() &&
            promoSubmittedPending
        ) {
            promoCode = ""
            promoSubmittedPending = false
            showPromoDialog = false
            snackbarHostState.showSnackbar(
                message = statusMsg,
                duration = SnackbarDuration.Short
            )
        }
    }

    val defaultSelectedPlanCode = remember(state.plans) {
        state.plans.firstOrNull { it.isFeatured }?.code
            ?: state.plans.firstOrNull { it.code == "sub_1y" }?.code
            ?: state.plans.firstOrNull()?.code
    }
    var selectedPlanCode by remember(defaultSelectedPlanCode) {
        mutableStateOf(defaultSelectedPlanCode)
    }

    if (showPromoDialog) {
        PromoCodeDialog(
            state = state,
            promoCode = promoCode,
            onPromoCodeChange = { promoCode = it },
            onApply = {
                promoSubmittedPending = true
                onRedeemPromo(promoCode.trim())
            },
            onDismiss = { showPromoDialog = false }
        )
    }

    Scaffold(
        // این صفحه داخل Scaffold اصلی AppRoot است که اینست‌های سیستمی را اعمال می‌کند؛
        // اعمال دوباره‌ی همان اینست‌ها این‌جا باعث فاصله‌ی الکی بالای تولبار می‌شد.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = "اشتراک ویژه (VIP)",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.testTag("subscription_menu_button")
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showPromoDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("subscription_promo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = "کد هدیه",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "کد هدیه",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.isSubscriptionBusy) {
                    item {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }

                // خرید کافه‌بازار انجام شده ولی سرور هنوز نتوانسته آن را با کافه‌بازار تایید کند
                // (مثلاً تنظیمات کافه‌بازار پنل کامل نیست). کاربر باید بداند پولش رفته و
                // اشتراک به‌محض رفع تنظیمات سرور خودکار فعال می‌شود؛ تا آن موقع VIP نیست.
                if (state.hasPendingBazaarVerification) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.HourglassTop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "خرید شما ثبت شد و در انتظار تایید است",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "رسید خرید کافه‌بازار دریافت شد اما سرور در حال حاضر نمی‌تواند آن را با کافه‌بازار تایید کند. به‌محض رفع مشکل، اشتراک شما به‌صورت خودکار فعال می‌شود و نیازی به پرداخت دوباره نیست.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onRetryPendingVerification,
                                    enabled = !state.isSubscriptionBusy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("subscription_retry_pending_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تلاش مجدد تایید")
                                }
                            }
                        }
                    }
                }

                val subError = state.subscriptionErrorMessage?.takeIf { it.isNotBlank() }
                if (subError != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_error_banner")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.ErrorOutline,
                                        contentDescription = "خطا",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "خطا در تایید یا بازیابی اشتراک",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = subError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onRestorePurchases,
                                    enabled = !state.isSubscriptionBusy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("subscription_error_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("تلاش مجدد بازیابی")
                                }
                            }
                        }
                    }
                } else {
                    val subStatus = state.subscriptionStatusMessage?.takeIf { it.isNotBlank() }
                    if (subStatus != null && !state.isSubscriptionBusy) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        if (state.isVipActive) Icons.Filled.CheckCircle else Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = subStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. Hero VIP Status Card
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(
                            width = if (state.isVipActive) 1.6.dp else 1.dp,
                            color = if (state.isVipActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f),
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                    )
                                )
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (state.isVipActive) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.primaryContainer
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (state.isVipActive) Icons.Filled.WorkspacePremium else Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (state.isVipActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (state.isVipActive && state.entitlement != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (state.entitlement.tier == "TRIAL") {
                                                    "دوره هدیه ویژه فعال است"
                                                } else {
                                                    "اشتراک ویژه VIP فعال است"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.Verified,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = vipCreditBadgeText(
                                                    remainingDays = state.vipRemainingDays,
                                                    paidDays = state.vipPaidDays,
                                                    giftDays = state.vipGiftDays
                                                ) + " • تمام امکانات باز است",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "صندوق پیام پاک، بی‌صدا و امن",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "با فعال‌سازی اشتراک VIP، تبلیغات را یکجا پاک کنید و کنترل کامل پیامک‌ها را به دست بگیرید.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (!(state.isVipActive && state.entitlement != null)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                                OutlinedButton(
                                    onClick = onRestorePurchases,
                                    enabled = !state.isSubscriptionBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("free_card_restore_purchases_button")
                                ) {
                                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("بازیابی اشتراک خریداری‌شده قبلی", fontWeight = FontWeight.Bold)
                                }
                            }

                        }
                    }
                }

                // 2. VIP Features — دکمه «مشاهده امکانات» + دیالوگ (برای دیده‌شدن بهتر لیست پلن‌ها)
                item {
                    var showVipFeaturesDialog by remember { mutableStateOf(false) }
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showVipFeaturesDialog = true }
                            .testTag("vip_features_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.WorkspacePremium,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "مشاهده امکانات اشتراک ویژه (VIP)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "با خرید هر یک از پلن‌ها، تمام قابلیت‌های VIP به‌طور کامل باز می‌شوند",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronLeft,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Text(
                                    text = "امکانات پایه (ارسال و دریافت پیامک، فیلتر آفلاین، کپی رمز پویا و قفل برنامه) برای همیشه رایگان باقی می‌مانند.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    if (showVipFeaturesDialog) {
                        AlertDialog(
                            onDismissRequest = { showVipFeaturesDialog = false },
                            shape = RoundedCornerShape(24.dp),
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.WorkspacePremium,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = "امکانات اشتراک ویژه (VIP)",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "با خرید هر یک از پلن‌ها، تمام قابلیت‌های زیر به‌طور کامل باز می‌شوند:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    UNIFIED_VIP_FEATURES.forEach { feature ->
                                        VipFeatureShowcaseRow(item = feature)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(onClick = { showVipFeaturesDialog = false }) {
                                    Text("متوجه شدم")
                                }
                            }
                        )
                    }
                }

                // 3. Clean, Conversion-Focused Subscription Plan Cards (No repeated per-plan feature lists)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "پلن‌های اشتراک ویژه (VIP)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "تمام پلن‌ها دسترسی کامل و یکسان به همه امکانات VIP دارند",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(state.plans, key = { it.code }) { plan ->
                    val isSelected = plan.code == selectedPlanCode
                    SubscriptionPlanCard(
                        plan = plan,
                        isSelected = isSelected,
                        isBusy = state.isSubscriptionBusy,
                        hasActiveSubscription = state.isVipActive,
                        onSelectClick = { selectedPlanCode = plan.code },
                        onBuyClick = {
                            selectedPlanCode = plan.code
                            onSubscribePlan(plan)
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun PromoCodeDialog(
    state: AccountSessionUiState,
    promoCode: String,
    onPromoCodeChange: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = {
            if (!state.isSubscriptionBusy) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !state.isSubscriptionBusy,
            dismissOnClickOutside = !state.isSubscriptionBusy,
            usePlatformDefaultWidth = false
        )
    ) {
        SetDialogImeResize()
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .testTag("promo_code_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "کد هدیه یا تخفیف",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "کد خود را وارد کنید تا برای اشتراک اعمال شود.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = promoCode,
                    onValueChange = { onPromoCodeChange(it.uppercase()) },
                    label = { Text("کد هدیه یا تخفیف") },
                    singleLine = true,
                    enabled = !state.isSubscriptionBusy,
                    isError = !state.promoErrorMessage.isNullOrBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("promo_code_input")
                )

                if (!state.promoErrorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("promo_code_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.promoErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                } else if (!state.isSubscriptionBusy && !state.promoStatusMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("promo_code_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.promoStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !state.isSubscriptionBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("promo_code_cancel_button")
                    ) {
                        Text("انصراف", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onApply,
                        enabled = !state.isSubscriptionBusy && promoCode.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("promo_code_apply_button")
                    ) {
                        if (state.isSubscriptionBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("در حال بررسی…", fontWeight = FontWeight.Bold)
                        } else {
                            Text("اعمال کد", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VipFeatureShowcaseRow(item: VipFeatureItem) {
    val containerColor: Color
    val iconColor: Color
    if (item.useTertiaryAccent) {
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
        iconColor = MaterialTheme.colorScheme.tertiary
    } else {
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        iconColor = MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun vipCreditBadgeText(remainingDays: Int, paidDays: Int, giftDays: Int): String {
    // «۳۰ روز اشتراک + ۱۰ روز هدیه» — تفکیک اعتبار وقتی هدیه روی اشتراک تلنبار شده باشد
    val total = remainingDays.coerceAtLeast(1)
    return when {
        giftDays > 0 && paidDays > 0 ->
            "${toPersianDigits(paidDays.toString())} روز اشتراک + ${toPersianDigits(giftDays.toString())} روز هدیه"
        giftDays > 0 ->
            "${toPersianDigits(total.toString())} روز هدیه"
        else ->
            "${toPersianDigits(total.toString())} روز اعتبار باقی‌مانده"
    }
}

@Composable
private fun SubscriptionPlanCard(
    plan: SubscriptionPlanDto,
    isSelected: Boolean,
    isBusy: Boolean,
    hasActiveSubscription: Boolean,
    onSelectClick: () -> Unit,
    onBuyClick: () -> Unit
) {
    val formatter = priceNumberFormatThreadLocal.get() ?: NumberFormat.getNumberInstance(Locale.US)
    val finalFormatted = toPersianDigits(formatter.format(plan.finalPriceToman))
    val baseFormatted = toPersianDigits(formatter.format(plan.basePriceToman))
    // تمرکز روی «چقدر سود می‌کنی» به‌جای قیمت معادل ماهانه (v1.9.20):
    // سود = جمع کل تخفیفِ کل دورهٔ پلن (پلن یک‌ساله → سود کل یک سال، سه‌ماهه → سود کل سه ماه).
    // اگر پلن تخفیف نداشت، معادل ماهانه می‌آید.
    val savingsLabelText = remember(plan.durationDays, plan.finalPriceToman, plan.basePriceToman) {
        val months = (plan.durationDays / 30.0).roundToInt()
        val savings = plan.basePriceToman - plan.finalPriceToman
        when {
            savings > 0L -> "سود شما: ${toPersianDigits(formatTomanGrouped(savings))} تومان از این خرید"
            months >= 2 && plan.finalPriceToman > 0L -> {
                val perMonth = ((plan.finalPriceToman / months) / 1000L) * 1000L
                if (perMonth > 0L) "معادل حدود ${toPersianDigits(formatter.format(perMonth))} تومان در ماه" else null
            }
            else -> null
        }
    }

    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val selectedBg = lerp(surfaceLowest, MaterialTheme.colorScheme.primaryContainer, 0.24f)
    val featuredBg = lerp(surfaceLowest, MaterialTheme.colorScheme.primaryContainer, 0.12f)
    val cardContainerColor = when {
        isSelected -> selectedBg
        plan.isFeatured -> featuredBg
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        plan.isFeatured -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        onClick = onSelectClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardContainerColor,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else if (plan.isFeatured) 1.2.dp else 1.dp,
            color = cardBorderColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_plan_card_${plan.code}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
                            contentDescription = if (isSelected) "پلن انتخاب‌شده" else null,
                            tint = if (isSelected || plan.isFeatured) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = plan.titleFa,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (plan.isFeatured) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "پیشنهادی",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val durationLine = plan.subtitleFa.ifBlank {
                        "اعتبار ${toPersianDigits(plan.durationDays.toString())} روزه • تمام امکانات VIP"
                    }
                    Text(
                        text = durationLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val badge = plan.badgeText?.takeIf { it.isNotBlank() }
                    ?: if (plan.discountPercent > 0) "${toPersianDigits(plan.discountPercent.toString())}٪ تخفیف" else null
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isSelected || plan.isFeatured) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        }
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected || plan.isFeatured) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    width = 0.8.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (plan.discountPercent > 0 && plan.basePriceToman > plan.finalPriceToman) {
                            Text(
                                text = "$baseFormatted تومان",
                                style = MaterialTheme.typography.labelMedium,
                                textDecoration = TextDecoration.LineThrough,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = finalFormatted,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "تومان",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        if (savingsLabelText != null) {
                            Text(
                                text = savingsLabelText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = onBuyClick,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                hasActiveSubscription -> MaterialTheme.colorScheme.surfaceVariant
                                isSelected || plan.isFeatured -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = when {
                                hasActiveSubscription -> MaterialTheme.colorScheme.onSurfaceVariant
                                isSelected || plan.isFeatured -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("subscribe_bazaar_button_${plan.code}")
                    ) {
                        Text(
                            text = if (hasActiveSubscription) "اشتراک فعال دارید" else "خرید از کافه‌بازار",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionalSubscriptionLoginDialog(
    state: AccountSessionUiState,
    onSignInWithPhone: (phone: String, password: String, fullName: String, isRegisterMode: Boolean) -> Unit,
    onContinueWithoutLogin: () -> Unit
) {
    var isRegisterMode by rememberSaveable { mutableStateOf(false) }
    var phoneInput by rememberSaveable { mutableStateOf(state.guestSim1.ifBlank { "" }) }
    var fullNameInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {
            if (!state.isAccountBusy) {
                onContinueWithoutLogin()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !state.isAccountBusy,
            dismissOnClickOutside = !state.isAccountBusy,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .testTag("subscription_optional_login_dialog")
        ) {
            SetDialogImeResize()
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.45f)),
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "مزایای حساب کاربری",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = if (isRegisterMode) "ثبت‌نام کن و حساب کاربری بساز!" else "وارد حساب کاربریت شو!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "با داشتن حساب کاربری، هم از هدایای عضویت بهره‌مند می‌شوی و هم اشتراکت همیشه امن و قابل بازیابی است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SubscriptionAccountPerkRow(
                                icon = Icons.Filled.CardGiftcard,
                                text = "بهره‌مندی از هدایا و اعتبار ویژه ساخت حساب"
                            )
                            SubscriptionAccountPerkRow(
                                icon = Icons.Filled.History,
                                text = "بازیابی آسان اشتراک روی گوشی جدید یا بعد از نصب مجدد"
                            )
                            SubscriptionAccountPerkRow(
                                icon = Icons.Filled.VerifiedUser,
                                text = "حفظ دائمی کدهای هدیه، خریدها و امتیاز VIP"
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isRegisterMode,
                            onClick = { isRegisterMode = false },
                            enabled = !state.isAccountBusy,
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("subscription_mode_login")
                        ) {
                            Text("ورود به حساب", fontWeight = FontWeight.Bold)
                        }
                        SegmentedButton(
                            selected = isRegisterMode,
                            onClick = { isRegisterMode = true },
                            enabled = !state.isAccountBusy,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("subscription_mode_register")
                        ) {
                            Text("ثبت‌نام جدید", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = fullNameInput,
                            onValueChange = { fullNameInput = it },
                            label = { Text("نام و نام خانوادگی *") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            enabled = !state.isAccountBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscription_login_fullname_input")
                        )
                    }
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("شماره موبایل *") },
                        placeholder = { Text("09123456789") },
                        leadingIcon = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        enabled = !state.isAccountBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_login_phone_input")
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("رمز عبور (حداقل ۶ کاراکتر) *") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.testTag("subscription_login_password_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "مخفی کردن رمز عبور" else "نمایش رمز عبور"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        enabled = !state.isAccountBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subscription_login_password_input")
                    )

                    if (!state.accountErrorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = state.accountErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    val canSubmit = !state.isAccountBusy &&
                        phoneInput.isNotBlank() &&
                        passwordInput.length >= 6 &&
                        (!isRegisterMode || fullNameInput.isNotBlank())

                    Button(
                        onClick = { onSignInWithPhone(phoneInput, passwordInput, fullNameInput, isRegisterMode) },
                        enabled = canSubmit,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("subscription_login_dialog_phone_btn")
                    ) {
                        if (state.isAccountBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("در حال ثبت اطلاعات...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = if (isRegisterMode) Icons.Filled.PersonAdd else Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRegisterMode) "ثبت‌نام و ساخت حساب کاربری" else "ورود به حساب کاربری",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    TextButton(
                        onClick = onContinueWithoutLogin,
                        enabled = !state.isAccountBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("subscription_login_dialog_skip_btn")
                    ) {
                        Text(
                            text = "فعلاً بدون حساب ادامه بده",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionAccountPerkRow(
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

