package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class PermissionGuideType {
    DEFAULT_SMS,
    CORE_SMS,
    CONTACTS,
    NOTIFICATIONS,
    SIM_PHONE,
    OVERLAY,
    EXACT_ALARM,
    BATTERY_UNRESTRICTED,
    RESTRICTED_SETTINGS
}

private val PhoneBezelOuter = Color(0xFF1A1E26)
private val PhoneBezelStroke = Color(0xFF39414F)
private val AndroidScreenBg = Color(0xFFF4F6FA)
private val AndroidCardBg = Color(0xFFFFFFFF)
private val AndroidDarkInk = Color(0xFF181C24)
private val AndroidMutedInk = Color(0xFF5D6675)
private val AndroidDivider = Color(0xFFE3E7EF)
private val AndroidPrimaryBlue = Color(0xFF1A73E8)
private val AndroidPrimaryBg = Color(0xFFE8F0FE)
private val HighlightEmerald = Color(0xFF0E9F6E)
private val HighlightEmeraldBg = Color(0xFFECFDF5)

@Composable
fun PermissionPhonePreview(
    guideType: PermissionGuideType,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        // Realistic modern Android smartphone bezel + screen
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = PhoneBezelOuter,
            border = BorderStroke(2.dp, PhoneBezelStroke),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = AndroidScreenBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AndroidStatusBar()

                        when (guideType) {
                            PermissionGuideType.DEFAULT_SMS -> DefaultSmsPhoneContent()
                            PermissionGuideType.CORE_SMS -> RuntimeDialogPhoneContent(
                                icon = Icons.Filled.Sms,
                                titleEn = "Allow AMessage to send and view SMS messages?",
                                subtitleFa = "اجازه دسترسی به خواندن، دریافت و ارسال پیامک"
                            )
                            PermissionGuideType.CONTACTS -> RuntimeDialogPhoneContent(
                                icon = Icons.Filled.Contacts,
                                titleEn = "Allow AMessage to access your contacts?",
                                subtitleFa = "نمایش نام مخاطبین در لیست گفتگوها"
                            )
                            PermissionGuideType.NOTIFICATIONS -> NotificationsPhoneContent()
                            PermissionGuideType.SIM_PHONE -> RuntimeDialogPhoneContent(
                                icon = Icons.Filled.SimCard,
                                titleEn = "Allow AMessage to access phone & SIM info?",
                                subtitleFa = "تشخیص اپراتور و برچسب سیم‌کارت ۱ و ۲"
                            )
                            PermissionGuideType.OVERLAY -> SettingsTogglePhoneContent(
                                headerTitle = "Display over other apps",
                                headerSubtitle = "نمایش روی برنامه‌های دیگر",
                                toggleLabel = "Allow display over other apps",
                                toggleSubtitle = "نمایش حباب کد تایید (OTP) روی سایر برنامه‌ها",
                                helperFooter = "با روشن کردن این کلید، رمز پویا بلافاصله روی صفحه بانکی یا مرورگر ظاهر می‌شود."
                            )
                            PermissionGuideType.EXACT_ALARM -> SettingsTogglePhoneContent(
                                headerTitle = "Alarms & reminders",
                                headerSubtitle = "زنگ‌ها و یادآوری‌ها",
                                toggleLabel = "Allow setting alarms and reminders",
                                toggleSubtitle = "اجرای دقیق ارسال پیامک زمان‌بندی‌شده",
                                helperFooter = "فعال بودن این گزینه باعث ارسال سر وقت پیامک‌های زمان‌بندی‌شده حتی در حالت خواب گوشی می‌شود."
                            )
                            PermissionGuideType.BATTERY_UNRESTRICTED -> BatteryPhoneContent()
                            PermissionGuideType.RESTRICTED_SETTINGS -> RestrictedSettingsPhoneContent()
                        }

                        // Android navigation gesture bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, bottom = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF9AA3B2))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidStatusBar() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AndroidCardBg)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "10:45",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = AndroidDarkInk,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            // Punch-hole camera
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF111318))
                    .align(Alignment.Center)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = Icons.Filled.Wifi,
                    contentDescription = null,
                    tint = AndroidDarkInk,
                    modifier = Modifier.size(12.dp)
                )
                Icon(
                    imageVector = Icons.Filled.SignalCellularAlt,
                    contentDescription = null,
                    tint = AndroidDarkInk,
                    modifier = Modifier.size(12.dp)
                )
                Icon(
                    imageVector = Icons.Filled.BatteryChargingFull,
                    contentDescription = null,
                    tint = HighlightEmerald,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun AndroidSettingsTopBar(
    title: String,
    subtitle: String
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(color = AndroidCardBg, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = AndroidDarkInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AndroidDarkInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            fontSize = 10.sp,
                            color = AndroidMutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = AndroidDivider, thickness = 0.8.dp)
            }
        }
    }
}

@Composable
private fun DefaultSmsPhoneContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        AndroidSettingsTopBar(
            title = "Default SMS app",
            subtitle = "انتخاب برنامه پیش‌فرض پیامک"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                RadioOptionRow(
                    title = "Messages (پیام‌های گوشی)",
                    subtitle = "برنامه فعلی سیستم",
                    selected = false,
                    highlighted = false
                )
                RadioOptionRow(
                    title = "AMessage",
                    subtitle = "فیلتر هوشمند پیامک، بانک و کد تایید",
                    selected = true,
                    highlighted = true,
                    badgeText = "انتخاب کنید"
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 11.sp,
                            color = AndroidMutedInk,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = HighlightEmerald,
                        border = BorderStroke(1.5.dp, Color(0xFF065F46))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Set as default",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeDialogPhoneContent(
    icon: ImageVector,
    titleEn: String,
    subtitleFa: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFDDE2EB))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AndroidCardBg,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, AndroidDivider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AndroidPrimaryBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = AndroidPrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = titleEn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AndroidDarkInk,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
                Text(
                    text = subtitleFa,
                    fontSize = 10.sp,
                    color = AndroidMutedInk,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HighlightEmeraldBg,
                    border = BorderStroke(1.5.dp, HighlightEmerald),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Allow  •  اجازه دادن",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HighlightEmerald
                        )
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = HighlightEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF3F5F8),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Don't allow",
                        fontSize = 11.sp,
                        color = AndroidMutedInk,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationsPhoneContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        AndroidSettingsTopBar(
            title = "App notifications",
            subtitle = "تنظیمات اعلان برنامه AMessage"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppHeaderPreviewRow(
                icon = Icons.Filled.NotificationsActive,
                subtitle = "اعلان پیامک، تراکنش بانکی و رمز پویا"
            )
            HighlightedSwitchRow(
                title = "All AMessage notifications",
                subtitle = "نمایش همه اعلان‌ها (Show notifications)",
                checked = true
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AndroidCardBg,
                border = BorderStroke(0.8.dp, AndroidDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniChannelRow(label = "پیامک‌های ورودی و مهم", checked = true)
                    HorizontalDivider(color = AndroidDivider, thickness = 0.6.dp)
                    MiniChannelRow(label = "رمز پویا و هشدار کلاهبرداری", checked = true)
                }
            }
        }
    }
}

@Composable
private fun SettingsTogglePhoneContent(
    headerTitle: String,
    headerSubtitle: String,
    toggleLabel: String,
    toggleSubtitle: String,
    helperFooter: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AndroidSettingsTopBar(
            title = headerTitle,
            subtitle = headerSubtitle
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppHeaderPreviewRow(
                icon = if (headerTitle.contains("Alarm")) Icons.Filled.ScheduleSend else Icons.Filled.Layers,
                subtitle = headerSubtitle
            )
            HighlightedSwitchRow(
                title = toggleLabel,
                subtitle = toggleSubtitle,
                checked = true
            )
            Text(
                text = helperFooter,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color = AndroidMutedInk,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun BatteryPhoneContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        AndroidSettingsTopBar(
            title = "App battery usage",
            subtitle = "تنظیم صرفه‌جویی باتری برنامه"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            AppHeaderPreviewRow(
                icon = Icons.Filled.BatteryChargingFull,
                subtitle = "مدیریت فعالیت پس‌زمینه"
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                RadioOptionRow(
                    title = "Unrestricted",
                    subtitle = "بدون محدودیت (No restrictions) • اجرای فوری پیامک",
                    selected = true,
                    highlighted = true,
                    badgeText = "پیشنهادی"
                )
                RadioOptionRow(
                    title = "Optimized (Recommended by OS)",
                    subtitle = "بهینه‌سازی سیستمی (ممکن است تاخیر ایجاد کند)",
                    selected = false,
                    highlighted = false
                )
                RadioOptionRow(
                    title = "Restricted",
                    subtitle = "محدودشده (متوقف شدن فیلتر هنگام قفل صفحه)",
                    selected = false,
                    highlighted = false
                )
            }
        }
    }
}

@Composable
private fun RestrictedSettingsPhoneContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Surface(color = AndroidCardBg, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = AndroidDarkInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App info",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AndroidDarkInk,
                                maxLines = 1
                            )
                            Text(
                                text = "اطلاعات برنامه AMessage",
                                fontSize = 10.sp,
                                color = AndroidMutedInk,
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(HighlightEmeraldBg)
                                .border(1.5.dp, HighlightEmerald, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = null,
                                tint = HighlightEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = AndroidDivider, thickness = 0.8.dp)
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppHeaderPreviewRow(
                icon = Icons.Filled.Shield,
                subtitle = "صفحه اطلاعات برنامه • تنظیمات محدودشده"
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HighlightEmeraldBg,
                    border = BorderStroke(1.5.dp, HighlightEmerald),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow restricted settings",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AndroidDarkInk
                            )
                            Text(
                                text = "اجازه به تنظیمات محدودشده (منوی ⋮ بالا)",
                                fontSize = 10.sp,
                                color = HighlightEmerald,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = HighlightEmerald,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Text(
                text = "در شیائومی / HyperOS: اگر منوی ⋮ بالا دیده نشد، صفحه را به پایین بکشید یا در حریم خصوصی گزینه تنظیمات محدودشده را فعال کنید.",
                fontSize = 9.5.sp,
                lineHeight = 13.5.sp,
                color = AndroidMutedInk,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun AppHeaderPreviewRow(
    icon: ImageVector,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AndroidCardBg,
        border = BorderStroke(0.8.dp, AndroidDivider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF0E9F6E), Color(0xFF065F46)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AMessage",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AndroidDarkInk
                )
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    color = AndroidMutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AndroidPrimaryBlue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun HighlightedSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = HighlightEmeraldBg,
        border = BorderStroke(1.5.dp, HighlightEmerald),
        modifier = Modifier.fillMaxWidth()
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AndroidDarkInk
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.sp,
                        color = HighlightEmerald
                    )
                }
                FakeMaterialSwitch(checked = checked)
            }
        }
    }
}

@Composable
private fun MiniChannelRow(label: String, checked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = AndroidDarkInk,
            modifier = Modifier.weight(1f)
        )
        FakeMaterialSwitch(checked = checked, compact = true)
    }
}

@Composable
private fun FakeMaterialSwitch(checked: Boolean, compact: Boolean = false) {
    val trackW = if (compact) 30.dp else 38.dp
    val trackH = if (compact) 17.dp else 21.dp
    val thumbSize = if (compact) 13.dp else 15.dp
    Box(
        modifier = Modifier
            .width(trackW)
            .height(trackH)
            .clip(RoundedCornerShape(50))
            .background(if (checked) HighlightEmerald else Color(0xFFB5BDCB))
            .padding(horizontal = 2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    highlighted: Boolean,
    badgeText: String? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) HighlightEmeraldBg else AndroidCardBg,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 0.8.dp,
            color = if (highlighted) HighlightEmerald else AndroidDivider
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.6.dp,
                        color = if (selected) HighlightEmerald else AndroidMutedInk,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(HighlightEmerald)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = AndroidDarkInk,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = HighlightEmerald
                        ) {
                            Text(
                                text = badgeText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 9.5.sp,
                    color = if (highlighted) Color(0xFF065F46) else AndroidMutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
