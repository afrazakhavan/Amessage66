package com.example

import com.example.data.local.UserSettings
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndAppearanceModelsTest {

    @Test
    fun `default user settings carry balanced appearance presets`() {
        val defaults = UserSettings()
        assertEquals(ThemeMode.LIGHT, defaults.themeMode)
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromNameOrDefault(null))
        assertEquals(AppThemeSkin.EMERALD, defaults.themeSkin)
        assertEquals(AppFontScale.NORMAL, defaults.fontScale)
        assertEquals(AppCornerStyle.STANDARD, defaults.cornerStyle)
        assertEquals(UiDensityMode.COMFORTABLE, defaults.uiDensity)
        assertEquals(CardVisualStyle.OUTLINED, defaults.cardVisualStyle)
        assertFalse(defaults.amoledDarkEnabled)
        assertEquals(ChatBubbleStyle.MODERN, defaults.chatBubbleStyle)
    }

    @Test
    fun `enum fromNameOrDefault resolves safely for known and invalid names`() {
        assertEquals(AppThemeSkin.SAPPHIRE, AppThemeSkin.fromNameOrDefault("SAPPHIRE"))
        assertEquals(AppThemeSkin.OCEAN_TEAL, AppThemeSkin.fromNameOrDefault("OCEAN_TEAL"))
        assertEquals(AppThemeSkin.FOREST_OLIVE, AppThemeSkin.fromNameOrDefault("FOREST_OLIVE"))
        assertEquals(AppThemeSkin.SUNSET_ROSE, AppThemeSkin.fromNameOrDefault("SUNSET_ROSE"))
        assertEquals(AppThemeSkin.MIDNIGHT_INDIGO, AppThemeSkin.fromNameOrDefault("MIDNIGHT_INDIGO"))
        assertEquals(AppThemeSkin.EMERALD, AppThemeSkin.fromNameOrDefault("UNKNOWN_SKIN"))
        assertEquals(11, AppThemeSkin.entries.size)
        assertEquals(AppFontScale.EXTRA_LARGE, AppFontScale.fromNameOrDefault("extra_large"))
        assertEquals(AppFontScale.NORMAL, AppFontScale.fromNameOrDefault(null))
        assertEquals(AppCornerStyle.ROUNDED, AppCornerStyle.fromNameOrDefault("ROUNDED"))
        assertEquals(AppCornerStyle.STANDARD, AppCornerStyle.fromNameOrDefault("INVALID"))
        assertEquals(UiDensityMode.COMPACT, UiDensityMode.fromNameOrDefault("COMPACT"))
        assertEquals(UiDensityMode.COMFORTABLE, UiDensityMode.fromNameOrDefault(""))
        assertEquals(CardVisualStyle.FLAT_TONAL, CardVisualStyle.fromNameOrDefault("FLAT_TONAL"))
        assertEquals(CardVisualStyle.OUTLINED, CardVisualStyle.fromNameOrDefault("BAD"))
        assertEquals(ChatBubbleStyle.MINIMAL_OUTLINE, ChatBubbleStyle.fromNameOrDefault("minimal_outline"))
        assertEquals(ChatBubbleStyle.SOFT_PILL, ChatBubbleStyle.fromNameOrDefault("SOFT_PILL"))
        assertEquals(ChatBubbleStyle.CLASSIC_FLAT, ChatBubbleStyle.fromNameOrDefault("CLASSIC_FLAT"))
        assertEquals(ChatBubbleStyle.MODERN, ChatBubbleStyle.fromNameOrDefault("UNKNOWN_STYLE"))
    }

    @Test
    fun `font scale multipliers and density spacings increase monotonically`() {
        val scales = AppFontScale.entries.map { it.multiplier }
        assertTrue(scales.zipWithNext().all { (a, b) -> a < b })

        val paddings = UiDensityMode.entries.map { it.cardPaddingDp }
        assertTrue(paddings.zipWithNext().all { (a, b) -> a < b })
    }
}
