package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode

@Immutable
data class SepareExtendedColors(
    val unreadCardBg: Color,
    val unreadCardBorder: Color,
    val selectedCardBg: Color,
    val selectedCardBorder: Color,
    val noteBg: Color,
    val noteBorder: Color,
    val onNote: Color,
    val noteAccent: Color,
    val scamBg: Color,
    val scamBorder: Color,
    val onScam: Color,
    val bankChipBg: Color,
    val onBankChip: Color,
    val billChipBg: Color,
    val onBillChip: Color,
    val serviceChipBg: Color,
    val onServiceChip: Color
)

@Immutable
data class UiAppearanceConfig(
    val themeSkin: AppThemeSkin = AppThemeSkin.EMERALD,
    val fontScale: AppFontScale = AppFontScale.NORMAL,
    val cornerStyle: AppCornerStyle = AppCornerStyle.STANDARD,
    val uiDensity: UiDensityMode = UiDensityMode.COMFORTABLE,
    val cardVisualStyle: CardVisualStyle = CardVisualStyle.OUTLINED,
    val amoledDarkEnabled: Boolean = false,
    val chatBubbleStyle: ChatBubbleStyle = ChatBubbleStyle.MODERN
)

private val LightExtendedColors = SepareExtendedColors(
    unreadCardBg = LightUnreadBg,
    unreadCardBorder = LightUnreadBorder,
    selectedCardBg = LightSelectedBg,
    selectedCardBorder = LightSelectedBorder,
    noteBg = LightNoteBg,
    noteBorder = LightNoteBorder,
    onNote = LightOnNote,
    noteAccent = LightNoteAccent,
    scamBg = LightScamBg,
    scamBorder = LightScamBorder,
    onScam = LightOnScam,
    bankChipBg = LightBankChipBg,
    onBankChip = LightOnBankChip,
    billChipBg = LightBillChipBg,
    onBillChip = LightOnBillChip,
    serviceChipBg = LightServiceChipBg,
    onServiceChip = LightOnServiceChip
)

private val DarkExtendedColors = SepareExtendedColors(
    unreadCardBg = DarkUnreadBg,
    unreadCardBorder = DarkUnreadBorder,
    selectedCardBg = DarkSelectedBg,
    selectedCardBorder = DarkSelectedBorder,
    noteBg = DarkNoteBg,
    noteBorder = DarkNoteBorder,
    onNote = DarkOnNote,
    noteAccent = DarkNoteAccent,
    scamBg = DarkScamBg,
    scamBorder = DarkScamBorder,
    onScam = DarkOnScam,
    bankChipBg = DarkBankChipBg,
    onBankChip = DarkOnBankChip,
    billChipBg = DarkBillChipBg,
    onBillChip = DarkOnBillChip,
    serviceChipBg = DarkServiceChipBg,
    onServiceChip = DarkOnServiceChip
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
val LocalUiAppearance = staticCompositionLocalOf { UiAppearanceConfig() }

private val EmeraldDarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkOnEmeraldPrimary,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = DarkOnEmeraldContainer,
    secondary = DarkTealSecondary,
    onSecondary = DarkOnTealSecondary,
    secondaryContainer = DarkTealContainer,
    onSecondaryContainer = DarkOnTealContainer,
    tertiary = DarkGoldTertiary,
    onTertiary = DarkOnGoldTertiary,
    tertiaryContainer = DarkGoldContainer,
    onTertiaryContainer = DarkOnGoldContainer,
    error = DarkCoralAlert,
    onError = DarkOnCoralAlert,
    errorContainer = DarkCoralContainer,
    onErrorContainer = DarkOnCoralContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val EmeraldLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OnEmeraldPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = TealSecondary,
    onSecondary = OnTealSecondary,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = GoldTertiary,
    onTertiary = OnGoldTertiary,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    error = CoralAlert,
    onError = OnCoralAlert,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer,
    background = MintBackground,
    onBackground = OnMintBackground,
    surface = MintSurface,
    onSurface = OnMintBackground,
    surfaceVariant = MintSurfaceVariant,
    onSurfaceVariant = OnMintSurfaceVariant,
    surfaceContainerLowest = MintSurfaceContainerLowest,
    surfaceContainerLow = MintSurfaceContainerLow,
    surfaceContainer = MintSurfaceContainer,
    surfaceContainerHigh = MintSurfaceContainerHigh,
    outline = MintOutline,
    outlineVariant = MintOutlineVariant
)

private val SapphireLightColorScheme = EmeraldLightColorScheme.copy(
    primary = SapphireLightPrimary,
    onPrimary = Color.White,
    primaryContainer = SapphireLightPrimaryContainer,
    onPrimaryContainer = SapphireLightOnPrimaryContainer,
    secondary = SapphireLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = SapphireLightSecondaryContainer,
    onSecondaryContainer = SapphireLightOnSecondaryContainer,
    background = SapphireLightBg,
    surface = SapphireLightBg,
    surfaceContainerLow = SapphireLightSurfaceLow,
    surfaceContainer = SapphireLightSurfaceContainer,
    surfaceContainerHigh = SapphireLightSurfaceHigh
)

private val SapphireDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = SapphireDarkPrimary,
    onPrimary = SapphireDarkOnPrimary,
    primaryContainer = SapphireDarkPrimaryContainer,
    onPrimaryContainer = SapphireDarkOnPrimaryContainer,
    secondary = SapphireDarkSecondary,
    onSecondary = SapphireDarkOnSecondary,
    secondaryContainer = SapphireDarkSecondaryContainer,
    onSecondaryContainer = SapphireDarkOnSecondaryContainer,
    background = SapphireDarkBg,
    surface = SapphireDarkBg,
    surfaceContainerLowest = SapphireDarkSurfaceLowest,
    surfaceContainerLow = SapphireDarkSurfaceLow,
    surfaceContainer = SapphireDarkSurfaceContainer,
    surfaceContainerHigh = SapphireDarkSurfaceHigh
)

private val VioletLightColorScheme = EmeraldLightColorScheme.copy(
    primary = VioletLightPrimary,
    onPrimary = Color.White,
    primaryContainer = VioletLightPrimaryContainer,
    onPrimaryContainer = VioletLightOnPrimaryContainer,
    secondary = VioletLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = VioletLightSecondaryContainer,
    onSecondaryContainer = VioletLightOnSecondaryContainer,
    background = VioletLightBg,
    surface = VioletLightBg,
    surfaceContainerLow = VioletLightSurfaceLow,
    surfaceContainer = VioletLightSurfaceContainer,
    surfaceContainerHigh = VioletLightSurfaceHigh
)

private val VioletDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = VioletDarkPrimary,
    onPrimary = VioletDarkOnPrimary,
    primaryContainer = VioletDarkPrimaryContainer,
    onPrimaryContainer = VioletDarkOnPrimaryContainer,
    secondary = VioletDarkSecondary,
    onSecondary = VioletDarkOnSecondary,
    secondaryContainer = VioletDarkSecondaryContainer,
    onSecondaryContainer = VioletDarkOnSecondaryContainer,
    background = VioletDarkBg,
    surface = VioletDarkBg,
    surfaceContainerLowest = VioletDarkSurfaceLowest,
    surfaceContainerLow = VioletDarkSurfaceLow,
    surfaceContainer = VioletDarkSurfaceContainer,
    surfaceContainerHigh = VioletDarkSurfaceHigh
)

private val AmberLightColorScheme = EmeraldLightColorScheme.copy(
    primary = AmberLightPrimary,
    onPrimary = Color.White,
    primaryContainer = AmberLightPrimaryContainer,
    onPrimaryContainer = AmberLightOnPrimaryContainer,
    secondary = AmberLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = AmberLightSecondaryContainer,
    onSecondaryContainer = AmberLightOnSecondaryContainer,
    background = AmberLightBg,
    surface = AmberLightBg,
    surfaceContainerLow = AmberLightSurfaceLow,
    surfaceContainer = AmberLightSurfaceContainer,
    surfaceContainerHigh = AmberLightSurfaceHigh
)

private val AmberDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = AmberDarkPrimary,
    onPrimary = AmberDarkOnPrimary,
    primaryContainer = AmberDarkPrimaryContainer,
    onPrimaryContainer = AmberDarkOnPrimaryContainer,
    secondary = AmberDarkSecondary,
    onSecondary = AmberDarkOnSecondary,
    secondaryContainer = AmberDarkSecondaryContainer,
    onSecondaryContainer = AmberDarkOnSecondaryContainer,
    background = AmberDarkBg,
    surface = AmberDarkBg,
    surfaceContainerLowest = AmberDarkSurfaceLowest,
    surfaceContainerLow = AmberDarkSurfaceLow,
    surfaceContainer = AmberDarkSurfaceContainer,
    surfaceContainerHigh = AmberDarkSurfaceHigh
)

private val CrimsonLightColorScheme = EmeraldLightColorScheme.copy(
    primary = CrimsonLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonLightPrimaryContainer,
    onPrimaryContainer = CrimsonLightOnPrimaryContainer,
    secondary = CrimsonLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = CrimsonLightSecondaryContainer,
    onSecondaryContainer = CrimsonLightOnSecondaryContainer,
    background = CrimsonLightBg,
    surface = CrimsonLightBg,
    surfaceContainerLow = CrimsonLightSurfaceLow,
    surfaceContainer = CrimsonLightSurfaceContainer,
    surfaceContainerHigh = CrimsonLightSurfaceHigh
)

private val CrimsonDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = CrimsonDarkPrimary,
    onPrimary = CrimsonDarkOnPrimary,
    primaryContainer = CrimsonDarkPrimaryContainer,
    onPrimaryContainer = CrimsonDarkOnPrimaryContainer,
    secondary = CrimsonDarkSecondary,
    onSecondary = CrimsonDarkOnSecondary,
    secondaryContainer = CrimsonDarkSecondaryContainer,
    onSecondaryContainer = CrimsonDarkOnSecondaryContainer,
    background = CrimsonDarkBg,
    surface = CrimsonDarkBg,
    surfaceContainerLowest = CrimsonDarkSurfaceLowest,
    surfaceContainerLow = CrimsonDarkSurfaceLow,
    surfaceContainer = CrimsonDarkSurfaceContainer,
    surfaceContainerHigh = CrimsonDarkSurfaceHigh
)

private val MonochromeLightColorScheme = EmeraldLightColorScheme.copy(
    primary = MonoLightPrimary,
    onPrimary = Color.White,
    primaryContainer = MonoLightPrimaryContainer,
    onPrimaryContainer = MonoLightOnPrimaryContainer,
    secondary = MonoLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = MonoLightSecondaryContainer,
    onSecondaryContainer = MonoLightOnSecondaryContainer,
    background = MonoLightBg,
    surface = MonoLightBg,
    surfaceContainerLow = MonoLightSurfaceLow,
    surfaceContainer = MonoLightSurfaceContainer,
    surfaceContainerHigh = MonoLightSurfaceHigh
)

private val MonochromeDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = MonoDarkPrimary,
    onPrimary = MonoDarkOnPrimary,
    primaryContainer = MonoDarkPrimaryContainer,
    onPrimaryContainer = MonoDarkOnPrimaryContainer,
    secondary = MonoDarkSecondary,
    onSecondary = MonoDarkOnSecondary,
    secondaryContainer = MonoDarkSecondaryContainer,
    onSecondaryContainer = MonoDarkOnSecondaryContainer,
    background = MonoDarkBg,
    surface = MonoDarkBg,
    surfaceContainerLowest = MonoDarkSurfaceLowest,
    surfaceContainerLow = MonoDarkSurfaceLow,
    surfaceContainer = MonoDarkSurfaceContainer,
    surfaceContainerHigh = MonoDarkSurfaceHigh
)

private val OceanLightColorScheme = EmeraldLightColorScheme.copy(
    primary = OceanLightPrimary,
    onPrimary = Color.White,
    primaryContainer = OceanLightPrimaryContainer,
    onPrimaryContainer = OceanLightOnPrimaryContainer,
    secondary = OceanLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = OceanLightSecondaryContainer,
    onSecondaryContainer = OceanLightOnSecondaryContainer,
    background = OceanLightBg,
    surface = OceanLightBg,
    surfaceContainerLow = OceanLightSurfaceLow,
    surfaceContainer = OceanLightSurfaceContainer,
    surfaceContainerHigh = OceanLightSurfaceHigh
)

private val OceanDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = OceanDarkPrimary,
    onPrimary = OceanDarkOnPrimary,
    primaryContainer = OceanDarkPrimaryContainer,
    onPrimaryContainer = OceanDarkOnPrimaryContainer,
    secondary = OceanDarkSecondary,
    onSecondary = OceanDarkOnSecondary,
    secondaryContainer = OceanDarkSecondaryContainer,
    onSecondaryContainer = OceanDarkOnSecondaryContainer,
    background = OceanDarkBg,
    surface = OceanDarkBg,
    surfaceContainerLowest = OceanDarkSurfaceLowest,
    surfaceContainerLow = OceanDarkSurfaceLow,
    surfaceContainer = OceanDarkSurfaceContainer,
    surfaceContainerHigh = OceanDarkSurfaceHigh
)

private val ForestLightColorScheme = EmeraldLightColorScheme.copy(
    primary = ForestLightPrimary,
    onPrimary = Color.White,
    primaryContainer = ForestLightPrimaryContainer,
    onPrimaryContainer = ForestLightOnPrimaryContainer,
    secondary = ForestLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = ForestLightSecondaryContainer,
    onSecondaryContainer = ForestLightOnSecondaryContainer,
    background = ForestLightBg,
    surface = ForestLightBg,
    surfaceContainerLow = ForestLightSurfaceLow,
    surfaceContainer = ForestLightSurfaceContainer,
    surfaceContainerHigh = ForestLightSurfaceHigh
)

private val ForestDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = ForestDarkPrimary,
    onPrimary = ForestDarkOnPrimary,
    primaryContainer = ForestDarkPrimaryContainer,
    onPrimaryContainer = ForestDarkOnPrimaryContainer,
    secondary = ForestDarkSecondary,
    onSecondary = ForestDarkOnSecondary,
    secondaryContainer = ForestDarkSecondaryContainer,
    onSecondaryContainer = ForestDarkOnSecondaryContainer,
    background = ForestDarkBg,
    surface = ForestDarkBg,
    surfaceContainerLowest = ForestDarkSurfaceLowest,
    surfaceContainerLow = ForestDarkSurfaceLow,
    surfaceContainer = ForestDarkSurfaceContainer,
    surfaceContainerHigh = ForestDarkSurfaceHigh
)

private val SunsetLightColorScheme = EmeraldLightColorScheme.copy(
    primary = SunsetLightPrimary,
    onPrimary = Color.White,
    primaryContainer = SunsetLightPrimaryContainer,
    onPrimaryContainer = SunsetLightOnPrimaryContainer,
    secondary = SunsetLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = SunsetLightSecondaryContainer,
    onSecondaryContainer = SunsetLightOnSecondaryContainer,
    background = SunsetLightBg,
    surface = SunsetLightBg,
    surfaceContainerLow = SunsetLightSurfaceLow,
    surfaceContainer = SunsetLightSurfaceContainer,
    surfaceContainerHigh = SunsetLightSurfaceHigh
)

private val SunsetDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = SunsetDarkPrimary,
    onPrimary = SunsetDarkOnPrimary,
    primaryContainer = SunsetDarkPrimaryContainer,
    onPrimaryContainer = SunsetDarkOnPrimaryContainer,
    secondary = SunsetDarkSecondary,
    onSecondary = SunsetDarkOnSecondary,
    secondaryContainer = SunsetDarkSecondaryContainer,
    onSecondaryContainer = SunsetDarkOnSecondaryContainer,
    background = SunsetDarkBg,
    surface = SunsetDarkBg,
    surfaceContainerLowest = SunsetDarkSurfaceLowest,
    surfaceContainerLow = SunsetDarkSurfaceLow,
    surfaceContainer = SunsetDarkSurfaceContainer,
    surfaceContainerHigh = SunsetDarkSurfaceHigh
)

private val IndigoLightColorScheme = EmeraldLightColorScheme.copy(
    primary = IndigoLightPrimary,
    onPrimary = Color.White,
    primaryContainer = IndigoLightPrimaryContainer,
    onPrimaryContainer = IndigoLightOnPrimaryContainer,
    secondary = IndigoLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = IndigoLightSecondaryContainer,
    onSecondaryContainer = IndigoLightOnSecondaryContainer,
    background = IndigoLightBg,
    surface = IndigoLightBg,
    surfaceContainerLow = IndigoLightSurfaceLow,
    surfaceContainer = IndigoLightSurfaceContainer,
    surfaceContainerHigh = IndigoLightSurfaceHigh
)

private val IndigoDarkColorScheme = EmeraldDarkColorScheme.copy(
    primary = IndigoDarkPrimary,
    onPrimary = IndigoDarkOnPrimary,
    primaryContainer = IndigoDarkPrimaryContainer,
    onPrimaryContainer = IndigoDarkOnPrimaryContainer,
    secondary = IndigoDarkSecondary,
    onSecondary = IndigoDarkOnSecondary,
    secondaryContainer = IndigoDarkSecondaryContainer,
    onSecondaryContainer = IndigoDarkOnSecondaryContainer,
    background = IndigoDarkBg,
    surface = IndigoDarkBg,
    surfaceContainerLowest = IndigoDarkSurfaceLowest,
    surfaceContainerLow = IndigoDarkSurfaceLow,
    surfaceContainer = IndigoDarkSurfaceContainer,
    surfaceContainerHigh = IndigoDarkSurfaceHigh
)

fun buildAppShapes(cornerStyle: AppCornerStyle): Shapes = when (cornerStyle) {
    AppCornerStyle.SHARP -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp)
    )
    AppCornerStyle.STANDARD -> Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(30.dp)
    )
    AppCornerStyle.ROUNDED -> Shapes(
        extraSmall = RoundedCornerShape(14.dp),
        small = RoundedCornerShape(20.dp),
        medium = RoundedCornerShape(26.dp),
        large = RoundedCornerShape(32.dp),
        extraLarge = RoundedCornerShape(38.dp)
    )
}

val AppShapes = buildAppShapes(AppCornerStyle.STANDARD)

fun skinPreviewSwatches(skin: AppThemeSkin, darkTheme: Boolean): Triple<Color, Color, Color> = when (skin) {
    AppThemeSkin.EMERALD -> if (darkTheme) {
        Triple(DarkEmeraldPrimary, DarkTealSecondary, DarkEmeraldContainer)
    } else {
        Triple(EmeraldPrimary, TealSecondary, EmeraldContainer)
    }
    AppThemeSkin.SAPPHIRE -> if (darkTheme) {
        Triple(SapphireDarkPrimary, SapphireDarkSecondary, SapphireDarkPrimaryContainer)
    } else {
        Triple(SapphireLightPrimary, SapphireLightSecondary, SapphireLightPrimaryContainer)
    }
    AppThemeSkin.VIOLET -> if (darkTheme) {
        Triple(VioletDarkPrimary, VioletDarkSecondary, VioletDarkPrimaryContainer)
    } else {
        Triple(VioletLightPrimary, VioletLightSecondary, VioletLightPrimaryContainer)
    }
    AppThemeSkin.AMBER_SAND -> if (darkTheme) {
        Triple(AmberDarkPrimary, AmberDarkSecondary, AmberDarkPrimaryContainer)
    } else {
        Triple(AmberLightPrimary, AmberLightSecondary, AmberLightPrimaryContainer)
    }
    AppThemeSkin.CRIMSON_RUBY -> if (darkTheme) {
        Triple(CrimsonDarkPrimary, CrimsonDarkSecondary, CrimsonDarkPrimaryContainer)
    } else {
        Triple(CrimsonLightPrimary, CrimsonLightSecondary, CrimsonLightPrimaryContainer)
    }
    AppThemeSkin.MONOCHROME -> if (darkTheme) {
        Triple(MonoDarkPrimary, MonoDarkSecondary, MonoDarkPrimaryContainer)
    } else {
        Triple(MonoLightPrimary, MonoLightSecondary, MonoLightPrimaryContainer)
    }
    AppThemeSkin.OCEAN_TEAL -> if (darkTheme) {
        Triple(OceanDarkPrimary, OceanDarkSecondary, OceanDarkPrimaryContainer)
    } else {
        Triple(OceanLightPrimary, OceanLightSecondary, OceanLightPrimaryContainer)
    }
    AppThemeSkin.FOREST_OLIVE -> if (darkTheme) {
        Triple(ForestDarkPrimary, ForestDarkSecondary, ForestDarkPrimaryContainer)
    } else {
        Triple(ForestLightPrimary, ForestLightSecondary, ForestLightPrimaryContainer)
    }
    AppThemeSkin.SUNSET_ROSE -> if (darkTheme) {
        Triple(SunsetDarkPrimary, SunsetDarkSecondary, SunsetDarkPrimaryContainer)
    } else {
        Triple(SunsetLightPrimary, SunsetLightSecondary, SunsetLightPrimaryContainer)
    }
    AppThemeSkin.MIDNIGHT_INDIGO -> if (darkTheme) {
        Triple(IndigoDarkPrimary, IndigoDarkSecondary, IndigoDarkPrimaryContainer)
    } else {
        Triple(IndigoLightPrimary, IndigoLightSecondary, IndigoLightPrimaryContainer)
    }
    AppThemeSkin.DYNAMIC -> if (darkTheme) {
        Triple(Color(0xFF8AB4F8), Color(0xFF81C995), Color(0xFF283548))
    } else {
        Triple(Color(0xFF1A73E8), Color(0xFF1E8E3E), Color(0xFFD2E3FC))
    }
}

private fun resolveColorScheme(
    skin: AppThemeSkin,
    darkTheme: Boolean,
    amoledDarkEnabled: Boolean,
    context: android.content.Context
): ColorScheme {
    val base = if (skin == AppThemeSkin.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        when (skin) {
            AppThemeSkin.SAPPHIRE -> if (darkTheme) SapphireDarkColorScheme else SapphireLightColorScheme
            AppThemeSkin.VIOLET -> if (darkTheme) VioletDarkColorScheme else VioletLightColorScheme
            AppThemeSkin.AMBER_SAND -> if (darkTheme) AmberDarkColorScheme else AmberLightColorScheme
            AppThemeSkin.CRIMSON_RUBY -> if (darkTheme) CrimsonDarkColorScheme else CrimsonLightColorScheme
            AppThemeSkin.MONOCHROME -> if (darkTheme) MonochromeDarkColorScheme else MonochromeLightColorScheme
            AppThemeSkin.OCEAN_TEAL -> if (darkTheme) OceanDarkColorScheme else OceanLightColorScheme
            AppThemeSkin.FOREST_OLIVE -> if (darkTheme) ForestDarkColorScheme else ForestLightColorScheme
            AppThemeSkin.SUNSET_ROSE -> if (darkTheme) SunsetDarkColorScheme else SunsetLightColorScheme
            AppThemeSkin.MIDNIGHT_INDIGO -> if (darkTheme) IndigoDarkColorScheme else IndigoLightColorScheme
            AppThemeSkin.EMERALD, AppThemeSkin.DYNAMIC -> if (darkTheme) EmeraldDarkColorScheme else EmeraldLightColorScheme
        }
    }
    return if (darkTheme && amoledDarkEnabled) {
        base.copy(
            background = OledPureBlack,
            surface = OledPureBlack,
            surfaceContainerLowest = OledSurfaceLowest,
            surfaceContainerLow = OledSurfaceLow,
            surfaceContainer = OledSurfaceContainer,
            surfaceContainerHigh = OledSurfaceHigh,
            outlineVariant = OledOutlineVariant
        )
    } else {
        base
    }
}

@Composable
fun SeparePayamakTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    selectedFontKey: String = FONT_KEY_AUTO,
    themeSkin: AppThemeSkin = AppThemeSkin.EMERALD,
    fontScale: AppFontScale = AppFontScale.NORMAL,
    cornerStyle: AppCornerStyle = AppCornerStyle.STANDARD,
    uiDensity: UiDensityMode = UiDensityMode.COMFORTABLE,
    cardVisualStyle: CardVisualStyle = CardVisualStyle.OUTLINED,
    amoledDarkEnabled: Boolean = false,
    chatBubbleStyle: ChatBubbleStyle = ChatBubbleStyle.MODERN,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val effectiveSkin = if (dynamicColor) AppThemeSkin.DYNAMIC else themeSkin
    val colorScheme = remember(effectiveSkin, darkTheme, amoledDarkEnabled, context) {
        resolveColorScheme(effectiveSkin, darkTheme, amoledDarkEnabled, context)
    }
    val baseExtended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val extendedColors = remember(baseExtended, colorScheme, darkTheme) {
        baseExtended.copy(
            unreadCardBg = if (darkTheme) {
                lerp(colorScheme.surfaceContainerLowest, colorScheme.primaryContainer, 0.28f)
            } else {
                lerp(colorScheme.surfaceContainerLowest, colorScheme.primaryContainer, 0.26f)
            },
            unreadCardBorder = colorScheme.primary.copy(alpha = 0.50f),
            selectedCardBg = if (darkTheme) {
                lerp(colorScheme.surfaceContainerLowest, colorScheme.secondaryContainer, 0.34f)
            } else {
                lerp(colorScheme.surfaceContainerLowest, colorScheme.secondaryContainer, 0.32f)
            },
            selectedCardBorder = colorScheme.secondary
        )
    }

    val typography = remember(context, selectedFontKey, fontScale) {
        buildAppTypography(
            fontFamily = loadFontFamilyFromAssetsOrDefault(context, selectedFontKey),
            fontScaleMultiplier = fontScale.multiplier
        )
    }
    val shapes = remember(cornerStyle) { buildAppShapes(cornerStyle) }
    val appearanceConfig = remember(
        effectiveSkin,
        fontScale,
        cornerStyle,
        uiDensity,
        cardVisualStyle,
        amoledDarkEnabled,
        chatBubbleStyle
    ) {
        UiAppearanceConfig(
            themeSkin = effectiveSkin,
            fontScale = fontScale,
            cornerStyle = cornerStyle,
            uiDensity = uiDensity,
            cardVisualStyle = cardVisualStyle,
            amoledDarkEnabled = amoledDarkEnabled,
            chatBubbleStyle = chatBubbleStyle
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(view, darkTheme) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
        LocalUiAppearance provides appearanceConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
