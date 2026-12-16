package com.example.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

const val CUSTOM_FONTS_ASSET_DIR = "fonts"
const val FONT_KEY_AUTO = ""
const val FONT_KEY_BUILTIN_IRANSANS = "__BUILTIN_IRANSANS__"
const val FONT_KEY_BUILTIN_VAZIRMATN = "__BUILTIN_VAZIRMATN__"

data class AssetFontOption(
    val key: String,
    val displayName: String,
    val assetFiles: List<String>
)

val IranSansFontFamily = FontFamily(
    Font(R.font.iransans_light, FontWeight.Light),
    Font(R.font.iransan, FontWeight.Normal),
    Font(R.font.iransans_medium, FontWeight.Medium),
    Font(R.font.iransans_bold, FontWeight.SemiBold),
    Font(R.font.iransans_bold, FontWeight.Bold)
)

val VazirmatnFontFamily = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Light),
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.SemiBold),
    Font(R.font.vazirmatn, FontWeight.Bold)
)

private val weightSuffixRegex = Regex(
    """[-_\s]?(extra[-_]?light|ultra[-_]?light|semi[-_]?bold|demi[-_]?bold|extra[-_]?bold|ultra[-_]?bold|thin|hairline|light|regular|normal|book|medium|bold|black|heavy)$""",
    RegexOption.IGNORE_CASE
)

private fun inferFontWeightFromFilename(fileName: String): FontWeight {
    val lower = fileName.substringBeforeLast('.').lowercase()
    return when {
        lower.contains("thin") || lower.contains("hairline") -> FontWeight.Thin
        lower.contains("extralight") || lower.contains("ultralight") || lower.contains("extra-light") -> FontWeight.ExtraLight
        lower.contains("light") -> FontWeight.Light
        lower.contains("semibold") || lower.contains("demibold") || lower.contains("semi-bold") -> FontWeight.SemiBold
        lower.contains("extrabold") || lower.contains("ultrabold") || lower.contains("extra-bold") -> FontWeight.ExtraBold
        lower.contains("bold") -> FontWeight.Bold
        lower.contains("medium") -> FontWeight.Medium
        lower.contains("black") || lower.contains("heavy") -> FontWeight.Black
        else -> FontWeight.Normal
    }
}

private fun extractFamilyBaseName(fileName: String): String {
    val noExt = fileName.substringBeforeLast('.')
    var base = noExt.replace(weightSuffixRegex, "").trim('-', '_', ' ')
    // Strip a second trailing weight token if needed (e.g., MyFont-Bold-FD -> keep MyFont-FD or MyFont)
    if (base.isBlank()) base = noExt
    return base
}

@Volatile
private var cachedAssetFontOptions: List<AssetFontOption>? = null

fun listAssetFontOptions(context: Context): List<AssetFontOption> {
    cachedAssetFontOptions?.let { return it }
    val rawFiles = runCatching { context.assets.list(CUSTOM_FONTS_ASSET_DIR)?.toList().orEmpty() }
        .getOrDefault(emptyList())
        .filter { name ->
            val lower = name.lowercase()
            lower.endsWith(".ttf") || lower.endsWith(".otf")
        }
        .sorted()

    val computed = if (rawFiles.isEmpty()) {
        emptyList()
    } else {
        rawFiles
            .groupBy { extractFamilyBaseName(it).lowercase() }
            .entries
            .map { (groupKey, files) ->
                val display = extractFamilyBaseName(files.first())
                    .replace('-', ' ')
                    .replace('_', ' ')
                    .trim()
                    .ifBlank { groupKey }
                AssetFontOption(
                    key = groupKey,
                    displayName = display,
                    assetFiles = files
                )
            }
            .sortedBy { it.displayName }
    }
    cachedAssetFontOptions = computed
    return computed
}

fun loadFontFamilyFromAssetsOrDefault(
    context: Context,
    selectedFontKey: String = FONT_KEY_AUTO
): FontFamily {
    if (selectedFontKey == FONT_KEY_BUILTIN_IRANSANS) {
        return IranSansFontFamily
    }
    if (selectedFontKey == FONT_KEY_BUILTIN_VAZIRMATN) {
        return VazirmatnFontFamily
    }
    val options = listAssetFontOptions(context)
    if (options.isEmpty()) {
        return IranSansFontFamily
    }
    val chosen = if (selectedFontKey.isBlank()) {
        options.first()
    } else {
        options.firstOrNull { it.key == selectedFontKey } ?: return IranSansFontFamily
    }

    return runCatching {
        val weighted = chosen.assetFiles
            .map { file -> file to inferFontWeightFromFilename(file) }
            .distinctBy { it.second }

        val fonts = if (weighted.size == 1) {
            val singleFile = weighted.first().first
            val assetPath = "$CUSTOM_FONTS_ASSET_DIR/$singleFile"
            listOf(
                Font(path = assetPath, assetManager = context.assets, weight = FontWeight.Normal),
                Font(path = assetPath, assetManager = context.assets, weight = FontWeight.Medium),
                Font(path = assetPath, assetManager = context.assets, weight = FontWeight.SemiBold),
                Font(path = assetPath, assetManager = context.assets, weight = FontWeight.Bold)
            )
        } else {
            val list = weighted.map { (file, weight) ->
                Font(path = "$CUSTOM_FONTS_ASSET_DIR/$file", assetManager = context.assets, weight = weight)
            }.toMutableList()
            if (weighted.none { it.second == FontWeight.Normal }) {
                val fallbackFile = weighted.first().first
                list.add(
                    0,
                    Font(
                        path = "$CUSTOM_FONTS_ASSET_DIR/$fallbackFile",
                        assetManager = context.assets,
                        weight = FontWeight.Normal
                    )
                )
            }
            list
        }
        FontFamily(fonts)
    }.getOrElse {
        IranSansFontFamily
    }
}

fun buildAppTypography(
    fontFamily: FontFamily,
    fontScaleMultiplier: Float = 1.0f
): Typography {
    fun s(baseSp: Float) = (baseSp * fontScaleMultiplier).sp
    return Typography(
        displaySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(32f),
            lineHeight = s(42f)
        ),
        headlineMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(24f),
            lineHeight = s(34f)
        ),
        headlineSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = s(20f),
            lineHeight = s(28f)
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(18f),
            lineHeight = s(26f)
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(15f),
            lineHeight = s(22f)
        ),
        titleSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(13f),
            lineHeight = s(20f)
        ),
        bodyLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(15f),
            lineHeight = s(24f)
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(13f),
            lineHeight = s(21f)
        ),
        bodySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = s(12f),
            lineHeight = s(18f)
        ),
        labelLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = s(13f),
            lineHeight = s(18f)
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(12f),
            lineHeight = s(16f)
        ),
        labelSmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = s(11f),
            lineHeight = s(15f)
        )
    )
}

val AppTypography = buildAppTypography(VazirmatnFontFamily)
