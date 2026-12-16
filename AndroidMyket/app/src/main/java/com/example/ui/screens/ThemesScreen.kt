package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode
import com.example.ui.theme.FONT_KEY_AUTO
import com.example.ui.theme.FONT_KEY_BUILTIN_IRANSANS
import com.example.ui.theme.FONT_KEY_BUILTIN_VAZIRMATN
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalUiAppearance
import com.example.ui.theme.listAssetFontOptions
import com.example.ui.theme.skinPreviewSwatches

private data class AppearancePreset(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val skin: AppThemeSkin,
    val themeMode: ThemeMode,
    val amoledDarkEnabled: Boolean,
    val cornerStyle: AppCornerStyle,
    val cardVisualStyle: CardVisualStyle,
    val chatBubbleStyle: ChatBubbleStyle,
    val fontScale: AppFontScale,
    val uiDensity: UiDensityMode
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemesScreen(
    settings: UserSettings,
    onThemeSkinChange: (AppThemeSkin) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSelectedFontKeyChange: (String) -> Unit,
    onFontScaleChange: (AppFontScale) -> Unit,
    onCornerStyleChange: (AppCornerStyle) -> Unit,
    onUiDensityChange: (UiDensityMode) -> Unit,
    onCardVisualStyleChange: (CardVisualStyle) -> Unit,
    onAmoledDarkChange: (Boolean) -> Unit = {},
    onChatBubbleStyleChange: (ChatBubbleStyle) -> Unit = {},
    onApplyPreset: (
        presetNameFa: String,
        AppThemeSkin,
        ThemeMode,
        Boolean,
        AppCornerStyle,
        CardVisualStyle,
        ChatBubbleStyle,
        AppFontScale,
        UiDensityMode
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onResetDefaults: () -> Unit,
    onOpenDrawer: () -> Unit,
    isVipActive: Boolean = false,
    onOpenSubscription: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val availableCustomFonts = remember(context) { listAssetFontOptions(context) }
    val appearance = LocalUiAppearance.current
    val extendedColors = LocalExtendedColors.current
    val systemDark = isSystemInDarkTheme()
    val isDarkPreview = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val presets = remember {
        listOf(
            AppearancePreset(
                id = "classic",
                titleFa = "کلاسیک رسمی",
                subtitleFa = "زمرد ایرانی • حاشیه واضح • متعادل",
                skin = AppThemeSkin.EMERALD,
                themeMode = ThemeMode.LIGHT,
                amoledDarkEnabled = false,
                cornerStyle = AppCornerStyle.STANDARD,
                cardVisualStyle = CardVisualStyle.OUTLINED,
                chatBubbleStyle = ChatBubbleStyle.CLASSIC_FLAT,
                fontScale = AppFontScale.NORMAL,
                uiDensity = UiDensityMode.COMFORTABLE
            ),
            AppearancePreset(
                id = "oled_night",
                titleFa = "مشکی OLED شبانه",
                subtitleFa = "نیلی نیمه‌شب • مشکی خالص AMOLED",
                skin = AppThemeSkin.MIDNIGHT_INDIGO,
                themeMode = ThemeMode.DARK,
                amoledDarkEnabled = true,
                cornerStyle = AppCornerStyle.ROUNDED,
                cardVisualStyle = CardVisualStyle.OUTLINED,
                chatBubbleStyle = ChatBubbleStyle.MODERN,
                fontScale = AppFontScale.NORMAL,
                uiDensity = UiDensityMode.COMFORTABLE
            ),
            AppearancePreset(
                id = "easy_reading",
                titleFa = "مطالعه درشت و راحت",
                subtitleFa = "سبز جنگلی • قلم بزرگ • فاصله باز",
                skin = AppThemeSkin.FOREST_OLIVE,
                themeMode = ThemeMode.LIGHT,
                amoledDarkEnabled = false,
                cornerStyle = AppCornerStyle.ROUNDED,
                cardVisualStyle = CardVisualStyle.ELEVATED,
                chatBubbleStyle = ChatBubbleStyle.SOFT_PILL,
                fontScale = AppFontScale.LARGE,
                uiDensity = UiDensityMode.SPACIOUS
            ),
            AppearancePreset(
                id = "modern_ocean",
                titleFa = "مدرن پرانرژی",
                subtitleFa = "فیروزه‌ای اقیانوسی • تخت ملایم",
                skin = AppThemeSkin.OCEAN_TEAL,
                themeMode = ThemeMode.SYSTEM,
                amoledDarkEnabled = false,
                cornerStyle = AppCornerStyle.ROUNDED,
                cardVisualStyle = CardVisualStyle.FLAT_TONAL,
                chatBubbleStyle = ChatBubbleStyle.MODERN,
                fontScale = AppFontScale.NORMAL,
                uiDensity = UiDensityMode.COMFORTABLE
            ),
            AppearancePreset(
                id = "minimal_mono",
                titleFa = "مینیمال گرافیت",
                subtitleFa = "حباب حاشیه‌دار • فشرده و سریع",
                skin = AppThemeSkin.MONOCHROME,
                themeMode = ThemeMode.DARK,
                amoledDarkEnabled = true,
                cornerStyle = AppCornerStyle.SHARP,
                cardVisualStyle = CardVisualStyle.OUTLINED,
                chatBubbleStyle = ChatBubbleStyle.MINIMAL_OUTLINE,
                fontScale = AppFontScale.NORMAL,
                uiDensity = UiDensityMode.COMPACT
            )
        )
    }

    val previewContainerColor = when (appearance.cardVisualStyle) {
        CardVisualStyle.FLAT_TONAL -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val previewElevation = when (appearance.cardVisualStyle) {
        CardVisualStyle.ELEVATED -> 4.dp
        CardVisualStyle.OUTLINED -> 1.dp
        CardVisualStyle.FLAT_TONAL -> 0.dp
    }
    val previewBorder = when (appearance.cardVisualStyle) {
        CardVisualStyle.OUTLINED -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        CardVisualStyle.ELEVATED -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        CardVisualStyle.FLAT_TONAL -> null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("themes_screen")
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
                        .testTag("themes_drawer_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "باز کردن منو")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پوسته‌ها و شخصی‌سازی ظاهر",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "انتخاب پالت رنگ، فونت دلخواه، فرم کارت‌ها و تراکم نمایش",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onResetDefaults,
                    enabled = true,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("themes_reset_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("بازنشانی")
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

        if (!isVipActive) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("themes_vip_lock_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "پوسته‌های رنگی و بسته‌های ظاهری آماده ویژه VIP است",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = "حالت تاریک، فونت و چیدمان برای همه رایگان است؛ با اشتراک VIP به همه پوسته‌های رنگی و بسته‌های ظاهری آماده دسترسی دارید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                        )
                        Button(
                            onClick = onOpenSubscription,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("themes_upgrade_vip_button")
                        ) {
                            Text("خرید اشتراک VIP", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Live Preview Hero Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "پیش‌نمایش زنده پوسته: ${settings.themeSkin.titleFa}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = if (isDarkPreview && settings.amoledDarkEnabled) {
                                        "${settings.themeMode.titleFa} • OLED"
                                    } else {
                                        settings.themeMode.titleFa
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = previewContainerColor),
                            elevation = CardDefaults.cardElevation(defaultElevation = previewElevation),
                            border = previewBorder,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(appearance.uiDensity.cardPaddingDp.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(MaterialTheme.shapes.small)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountBalance,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "بانک ملت (MELLAT)",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "۱۴۰۵/۰۹/۰۶ • ۱۴:۲۰ • سه‌شنبه",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = extendedColors.bankChipBg,
                                        contentColor = extendedColors.onBankChip
                                    ) {
                                        Text(
                                            text = "تراکنش بانکی",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "واریز مبلغ 12,500,000 ریال به حساب شما با موفقیت انجام شد. مانده: 48,900,000 ریال.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "تضمین محافظت هوشمند بدون تبلیغات",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Mini Chat Bubble Live Preview
                        val isMinimalBubble = settings.chatBubbleStyle == ChatBubbleStyle.MINIMAL_OUTLINE
                        val previewInShape = when (settings.chatBubbleStyle) {
                            ChatBubbleStyle.MODERN -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp)
                            ChatBubbleStyle.SOFT_PILL -> RoundedCornerShape(22.dp)
                            ChatBubbleStyle.CLASSIC_FLAT -> RoundedCornerShape(8.dp)
                            ChatBubbleStyle.MINIMAL_OUTLINE -> RoundedCornerShape(14.dp)
                        }
                        val previewOutShape = when (settings.chatBubbleStyle) {
                            ChatBubbleStyle.MODERN -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
                            ChatBubbleStyle.SOFT_PILL -> RoundedCornerShape(22.dp)
                            ChatBubbleStyle.CLASSIC_FLAT -> RoundedCornerShape(8.dp)
                            ChatBubbleStyle.MINIMAL_OUTLINE -> RoundedCornerShape(14.dp)
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                Surface(
                                    shape = previewInShape,
                                    color = if (isMinimalBubble) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = "سلام، بسته پستی شما امروز ارسال می‌شود.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(
                                    shape = previewOutShape,
                                    color = if (isMinimalBubble) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    border = if (isMinimalBubble) {
                                        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
                                    } else {
                                        null
                                    }
                                ) {
                                    Text(
                                        text = "سپاسگزارم، هماهنگ می‌کنم 👍",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isMinimalBubble) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // One-Tap Appearance Presets
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.alpha(if (isVipActive) 1f else 0.6f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "بسته‌های ظاهری آماده (تنظیم سریع)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تغییر همزمان رنگ، حالت شب، حباب گفتگو و تراکم تنها با یک لمس",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!isVipActive) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "ویژه VIP",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "VIP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(presets, key = { it.id }) { preset ->
                            val isActive = settings.themeSkin == preset.skin &&
                                settings.themeMode == preset.themeMode &&
                                settings.amoledDarkEnabled == preset.amoledDarkEnabled &&
                                settings.chatBubbleStyle == preset.chatBubbleStyle &&
                                settings.cardVisualStyle == preset.cardVisualStyle
                            val presetDark = when (preset.themeMode) {
                                ThemeMode.DARK -> true
                                ThemeMode.LIGHT -> false
                                ThemeMode.SYSTEM -> systemDark
                            }
                            val (p1, p2, p3) = skinPreviewSwatches(preset.skin, presetDark)
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isActive) 1.6.dp else 1.dp,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .width(196.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        if (isVipActive) {
                                            onApplyPreset(
                                                preset.titleFa,
                                                preset.skin,
                                                preset.themeMode,
                                                preset.amoledDarkEnabled,
                                                preset.cornerStyle,
                                                preset.cardVisualStyle,
                                                preset.chatBubbleStyle,
                                                preset.fontScale,
                                                preset.uiDensity
                                            )
                                        } else {
                                            onOpenSubscription()
                                        }
                                    }
                                    .testTag("themes_preset_${preset.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(p1)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(p2)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(p3)
                                            )
                                        }
                                        if (isActive) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "فعال",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.titleFa,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = preset.subtitleFa,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 1: Color Skins
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.alpha(if (isVipActive) 1f else 0.6f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "پوسته‌های رنگی استاندارد",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!isVipActive) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "ویژه VIP",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "VIP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }

                    AppThemeSkin.entries.chunked(2).forEach { rowSkins ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowSkins.forEach { skin ->
                                val selected = settings.themeSkin == skin
                                val (cPrimary, cSecondary, cContainer) = skinPreviewSwatches(skin, isDarkPreview)
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 1.8.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable {
                                            if (isVipActive) onThemeSkinChange(skin) else onOpenSubscription()
                                        }
                                        .testTag("skin_card_${skin.name}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(cPrimary)
                                                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(cSecondary)
                                                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(cContainer)
                                                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = "انتخاب‌شده",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = skin.titleFa,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = skin.subtitleFa,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowSkins.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Brightness Mode (Light / Dark / System) - Free for all
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SettingsBrightness, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "حالت روشنایی",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val icon = when (mode) {
                                ThemeMode.SYSTEM -> Icons.Filled.SettingsBrightness
                                ThemeMode.LIGHT -> Icons.Filled.LightMode
                                ThemeMode.DARK -> Icons.Filled.DarkMode
                            }
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(mode.titleFa) },
                                modifier = Modifier.testTag("themes_mode_${mode.name}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "حالت تاریک مشکی خالص (AMOLED)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "پس‌زمینه مشکی مطلق (#000000) در حالت تاریک برای کاهش مصرف باتری نمایشگرهای OLED",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.amoledDarkEnabled,
                            onCheckedChange = onAmoledDarkChange,
                            modifier = Modifier.testTag("themes_amoled_switch")
                        )
                    }
                }
            }
        }

        // Section 3: Font Family & Text Scale - Free for all
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FontDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "فونت و اندازه نوشتار",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (availableCustomFonts.isEmpty()) {
                            "فونت‌های جدید ایران‌سنس (IRANSans) و وزیرمتن (Vazirmatn) به‌صورت آماده در دسترس هستند."
                        } else {
                            "فونت‌های شناسایی‌شده در پوشه assets/fonts و فونت‌های داخلی برنامه:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = settings.selectedFontKey == FONT_KEY_AUTO,
                            onClick = { onSelectedFontKeyChange(FONT_KEY_AUTO) },
                            label = {
                                Text(
                                    if (availableCustomFonts.isEmpty()) "خودکار (IRANSans)"
                                    else "خودکار (${availableCustomFonts.first().displayName})"
                                )
                            },
                            modifier = Modifier.testTag("themes_font_auto")
                        )
                        FilterChip(
                            selected = settings.selectedFontKey == FONT_KEY_BUILTIN_IRANSANS,
                            onClick = { onSelectedFontKeyChange(FONT_KEY_BUILTIN_IRANSANS) },
                            label = { Text("ایران‌سنس (IRANSans)") },
                            modifier = Modifier.testTag("themes_font_iransans")
                        )
                        FilterChip(
                            selected = settings.selectedFontKey == FONT_KEY_BUILTIN_VAZIRMATN,
                            onClick = { onSelectedFontKeyChange(FONT_KEY_BUILTIN_VAZIRMATN) },
                            label = { Text("وزیرمتن (Vazirmatn)") },
                            modifier = Modifier.testTag("themes_font_builtin")
                        )
                        availableCustomFonts.forEach { option ->
                            FilterChip(
                                selected = settings.selectedFontKey == option.key,
                                onClick = { onSelectedFontKeyChange(option.key) },
                                label = { Text(option.displayName) },
                                modifier = Modifier.testTag("themes_font_${option.key}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = "اندازه متون برنامه",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppFontScale.entries.forEach { scale ->
                            FilterChip(
                                selected = settings.fontScale == scale,
                                onClick = { onFontScaleChange(scale) },
                                label = { Text(scale.titleFa) },
                                modifier = Modifier.testTag("themes_font_scale_${scale.name}")
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Corners, Card Visual Style & Layout Density - Free for all
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "سبک کارت‌ها، گوشه‌ها و تراکم صفحه",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.RoundedCorner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "انحنای گوشه‌ها",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppCornerStyle.entries.forEach { corner ->
                            FilterChip(
                                selected = settings.cornerStyle == corner,
                                onClick = { onCornerStyleChange(corner) },
                                label = { Text(corner.titleFa) },
                                modifier = Modifier.testTag("themes_corner_${corner.name}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = "ظاهر کارت‌های پیامک",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CardVisualStyle.entries.forEach { cardStyle ->
                            FilterChip(
                                selected = settings.cardVisualStyle == cardStyle,
                                onClick = { onCardVisualStyleChange(cardStyle) },
                                label = { Text(cardStyle.titleFa) },
                                modifier = Modifier.testTag("themes_card_style_${cardStyle.name}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "سبک حباب پیام‌ها در گفتگو",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChatBubbleStyle.entries.forEach { bubble ->
                            FilterChip(
                                selected = settings.chatBubbleStyle == bubble,
                                onClick = { onChatBubbleStyleChange(bubble) },
                                label = { Text(bubble.titleFa) },
                                modifier = Modifier.testTag("themes_bubble_style_${bubble.name}")
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = "تراکم و فاصله‌بندی لیست",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UiDensityMode.entries.forEach { density ->
                            FilterChip(
                                selected = settings.uiDensity == density,
                                onClick = { onUiDensityChange(density) },
                                label = { Text(density.titleFa) },
                                modifier = Modifier.testTag("themes_density_${density.name}")
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
