package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.components.toPersianDigits
import com.example.ui.theme.LocalUiAppearance

object DeveloperSupportInfo {
    const val DEVELOPER_NAME = "developerAx"
    const val DEVELOPER_EMAIL = "afrazdeveloper@gmail.com"

    fun copySupportEmail(context: Context, onFeedback: (String) -> Unit) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Support Email", DEVELOPER_EMAIL))
        onFeedback("ایمیل پشتیبانی ($DEVELOPER_EMAIL) کپی شد.")
    }

    fun launchSupportEmail(
        context: Context,
        subject: String = "پشتیبانی AMessage (نسخه ${BuildConfig.VERSION_NAME})",
        body: String = "",
        onFeedback: (String) -> Unit
    ) {
        val uri = Uri.parse(
            "mailto:$DEVELOPER_EMAIL" +
                "?subject=${Uri.encode(subject)}" +
                if (body.isNotBlank()) "&body=${Uri.encode(body)}" else ""
        )
        val intent = Intent(Intent.ACTION_SENDTO, uri)
        val launched = runCatching {
            val chooser = Intent.createChooser(intent, "ارسال ایمیل به پشتیبانی ($DEVELOPER_NAME)")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.isSuccess

        if (!launched) {
            copySupportEmail(context) {
                onFeedback("برنامه ایمیل در دستگاه یافت نشد؛ آدرس $DEVELOPER_EMAIL کپی شد.")
            }
        }
    }
}

enum class AboutPrivacySection(val titleFa: String) {
    ABOUT("درباره ما و پشتیبانی"),
    PRIVACY("حریم خصوصی")
}

@Composable
fun AboutAndPrivacyScreen(
    initialSection: AboutPrivacySection = AboutPrivacySection.ABOUT,
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit,
    onShowFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appearance = LocalUiAppearance.current
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

    BackHandler(onBack = onNavigateBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("about_privacy_screen")
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("about_privacy_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "منو")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeSection.titleFa,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اطلاعات توسعه‌دهنده، ارتباط با پشتیبانی و تعهدات حریم خصوصی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(appearance.uiDensity.listSpacingDp.dp)
        ) {

        // Section Switch Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AboutPrivacySection.entries.forEach { section ->
                    FilterChip(
                        selected = activeSection == section,
                        onClick = { activeSection = section },
                        leadingIcon = {
                            Icon(
                                imageVector = if (section == AboutPrivacySection.ABOUT) Icons.Filled.Info else Icons.Filled.Security,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(section.titleFa, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("section_chip_${section.name}")
                    )
                }
            }
        }

        if (activeSection == AboutPrivacySection.ABOUT) {
            // App Identity Hero
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "AMessage",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "نسخه ${toPersianDigits(BuildConfig.VERSION_NAME)} • دیوار آتشین ضد تبلیغات",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Text(
                                text = "AMessage (دیوار آتشین ضد تبلیغات) برای ایجاد یک صندوق پیامک آرام، امن و بدون تبلیغات آزاردهنده طراحی شده است. تفکیک پیامک‌های بانکی، کد تایید، قبوض و هشدار کلاهبرداری به‌صورت بومی و سریع روی خود دستگاه انجام می‌شود.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }

            // Developer & Support Email Card
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "درباره سازنده و ارتباط با پشتیبانی",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "نام سازنده:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = DeveloperSupportInfo.DEVELOPER_NAME,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ایمیل سازنده:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = DeveloperSupportInfo.DEVELOPER_EMAIL,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "برای ارسال پیشنهاد، گزارش مشکل، درخواست قابلیت جدید یا راهنمایی درباره تنظیمات پیشرفته می‌توانید مستقیم به ایمیل پشتیبانی پیام بفرستید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    DeveloperSupportInfo.launchSupportEmail(
                                        context = context,
                                        onFeedback = onShowFeedback
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("about_send_support_email_button")
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ارسال ایمیل به پشتیبانی", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    DeveloperSupportInfo.copySupportEmail(
                                        context = context,
                                        onFeedback = onShowFeedback
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("about_copy_email_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "کپی ایمیل پشتیبانی", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        } else {
            // Privacy Policy Hero
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "تعهدنامه حریم خصوصی AMessage",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = "حریم خصوصی و امنیت داده‌های شما اولویت اصلی AMessage است. تمامی پیامک‌ها و تنظیمات امنیتی با استانداردهای رمزنگاری محافظت می‌شوند و کنترل کامل مدیریت آن‌ها در اختیار شماست.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            item {
                PrivacyPolicyItemCard(
                    icon = Icons.Filled.Shield,
                    title = "۱. محافظت هوشمند و نگهداری امن داده‌ها",
                    description = "تمامی پیامک‌ها، تحلیل ضدتبلیغ، قوانین شخصی و یادداشت‌ها در فضای امن و رمزنگاری‌شده دستگاه پردازش و نگهداری می‌شوند و دسترسی به آن‌ها تنها تحت کنترل تنظیمات شماست."
                )
            }
            item {
                PrivacyPolicyItemCard(
                    icon = Icons.Filled.Lock,
                    title = "۲. کنترل کامل همگام‌سازی و سرویس‌های اختیاری",
                    description = "استفاده از قابلیت‌های همگام‌سازی، گزارش اسپم یا اتصال به هوش مصنوعی کاملاً اختیاری است و صرفاً مطابق تنظیمات و انتخاب مستقیم خود شما انجام می‌شود."
                )
            }
            item {
                PrivacyPolicyItemCard(
                    icon = Icons.Filled.Security,
                    title = "۳. شفافیت دسترسی‌های اندروید",
                    description = "دسترسی پیامک (SMS) برای دریافت، تفکیک، مسدودسازی تبلیغات و ارسال پیام استفاده می‌شود و دسترسی مخاطبین برای نمایش نام آشنایان، شناسایی پیام‌های غیرمخاطب و بهبود مدیریت گفتگوها کاربرد دارد."
                )
            }
            item {
                PrivacyPolicyItemCard(
                    icon = Icons.Filled.VerifiedUser,
                    title = "۴. کاربرد محدود شماره تماس و سیم‌کارت",
                    description = "شماره تماس‌ها و اطلاعات سیم‌کارت شما صرفاً برای احراز هویت یکتای شما در برنامه و همگام‌سازی روزانهٔ بانک ابری اسپم، تبلیغات و کلاهبرداری استفاده می‌شوند. متن پیامک‌های شما برای این همگام‌سازی ارسال نمی‌شود و این اطلاعات به هیچ شخص یا نهاد ثالثی واگذار یا ارائه نمی‌شوند."
                )
            }
            item {
                PrivacyPolicyItemCard(
                    icon = Icons.Filled.CheckCircle,
                    title = "۵. محافظت امنیتی و پشتیبان‌گیری رمزنگاری‌شده",
                    description = "امکان فعال‌سازی قفل پین/بیومتریک، جلوگیری از ثبت پیش‌نمایش صفحه در اپلیکیشن‌های اخیر، مخفی‌سازی محتوای اعلان هر بانک یا فرستنده و پشتیبان‌گیری رمزنگاری‌شده با استاندارد AES در اختیار شماست."
                )
            }

            // Support Contact at bottom of Privacy Policy
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "سوال یا درخواست درباره حریم خصوصی دارید؟",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "توسعه‌دهنده: ${DeveloperSupportInfo.DEVELOPER_NAME} • ${DeveloperSupportInfo.DEVELOPER_EMAIL}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = {
                                DeveloperSupportInfo.launchSupportEmail(
                                    context = context,
                                    subject = "سوال حریم خصوصی AMessage",
                                    onFeedback = onShowFeedback
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("privacy_contact_email_button")
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ارسال ایمیل به ${DeveloperSupportInfo.DEVELOPER_NAME}")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

private const val DEVELOPER_NAME_CONST = DeveloperSupportInfo.DEVELOPER_NAME

@Composable
private fun PrivacyPolicyItemCard(
    icon: ImageVector,
    title: String,
    description: String
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
