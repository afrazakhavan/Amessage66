package com.example.ui

import com.example.security.SecurityLockHelper
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface RemoteActionTarget {
    data object None : RemoteActionTarget
    data class ExternalUrl(val url: String) : RemoteActionTarget
    data object OpenNotificationsSheet : RemoteActionTarget
    data class OpenTab(val route: String) : RemoteActionTarget
    data class OpenSecondary(val route: String, val promoCode: String? = null) : RemoteActionTarget
    // دیالوگ ثبت کد هدیه با کد پیش‌پرشده (app://gift?code=X)
    data class OpenGiftRedeem(val code: String? = null) : RemoteActionTarget
}

object RemoteActionLinkResolver {

    fun resolve(rawUrl: String?): RemoteActionTarget {
        val clean = rawUrl?.trim().orEmpty()
        if (clean.isBlank()) return RemoteActionTarget.None

        if (clean.startsWith("app://", ignoreCase = true)) {
            val withoutScheme = clean.substring(6)
            val pathPart = withoutScheme
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
                .lowercase()
            val queryPart = withoutScheme
                .substringAfter('?', "")
                .substringBefore('#')
            val codeParam = extractQueryParam(queryPart, "code")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            return when (pathPart) {
                "", "dashboard", "home" -> RemoteActionTarget.OpenTab(AppRoutes.DASHBOARD)
                "inbox", "messages" -> RemoteActionTarget.OpenTab(AppRoutes.INBOX)
                "blocked", "ads", "spam" -> RemoteActionTarget.OpenTab(AppRoutes.BLOCKED)
                "reports", "stats" -> RemoteActionTarget.OpenTab(AppRoutes.REPORTS)
                "settings" -> RemoteActionTarget.OpenTab(AppRoutes.SETTINGS)
                "gift", "gift_code", "redeem", "promo" -> RemoteActionTarget.OpenGiftRedeem(codeParam)
                "account", "auth", "profile" -> RemoteActionTarget.OpenSecondary(AppRoutes.ACCOUNT)
                "subscription", "vip" -> RemoteActionTarget.OpenSecondary(
                    route = AppRoutes.SUBSCRIPTION,
                    promoCode = codeParam
                )
                "themes", "theme", "appearance" -> RemoteActionTarget.OpenSecondary(AppRoutes.THEMES)
                "permissions" -> RemoteActionTarget.OpenSecondary(AppRoutes.PERMISSIONS)
                "archive" -> RemoteActionTarget.OpenSecondary(AppRoutes.ARCHIVE)
                "trash" -> RemoteActionTarget.OpenSecondary(AppRoutes.TRASH)
                "backup", "backup_restore", "restore" -> RemoteActionTarget.OpenSecondary(AppRoutes.BACKUP_RESTORE)
                "rules", "personal_rules", "blacklist" -> RemoteActionTarget.OpenSecondary(AppRoutes.PERSONAL_RULES)
                "quick_replies", "replies" -> RemoteActionTarget.OpenSecondary(AppRoutes.QUICK_REPLIES)
                "about" -> RemoteActionTarget.OpenSecondary(AppRoutes.ABOUT)
                "privacy", "privacy_policy" -> RemoteActionTarget.OpenSecondary(AppRoutes.PRIVACY_POLICY)
                "notifications", "notices" -> RemoteActionTarget.OpenNotificationsSheet
                else -> RemoteActionTarget.OpenTab(AppRoutes.DASHBOARD)
            }
        }

        if (clean.startsWith("bazaar://", ignoreCase = true) ||
            clean.startsWith("myket://", ignoreCase = true)
        ) {
            return RemoteActionTarget.ExternalUrl(clean)
        }

        val safeWebUrl = SecurityLockHelper.sanitizeExternalUrl(clean)
        if (safeWebUrl != null && safeWebUrl.startsWith("https://", ignoreCase = true)) {
            return RemoteActionTarget.ExternalUrl(safeWebUrl)
        }

        return RemoteActionTarget.None
    }

    fun withPromoCode(rawUrl: String?, promoCode: String?): String? {
        val cleanUrl = rawUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val cleanCode = promoCode?.trim()?.takeIf { it.isNotBlank() } ?: return cleanUrl
        if (!cleanUrl.startsWith("app://", ignoreCase = true)) return cleanUrl

        val withoutScheme = cleanUrl.substring(6)
        val pathPart = withoutScheme
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
            .lowercase()
        if (pathPart != "subscription" && pathPart != "vip" && pathPart != "gift" && pathPart != "gift_code" && pathPart != "redeem") {
            return cleanUrl
        }
        val queryPart = withoutScheme.substringAfter('?', "").substringBefore('#')
        if (!extractQueryParam(queryPart, "code").isNullOrBlank()) {
            return cleanUrl
        }
        val encodedCode = URLEncoder.encode(cleanCode, StandardCharsets.UTF_8.name())
        val base = cleanUrl.substringBefore('#')
        val fragment = cleanUrl.substringAfter('#', "")
        val sep = if ('?' in base) '&' else '?'
        val updated = "${base}${sep}code=${encodedCode}"
        return if (fragment.isNotBlank()) "${updated}#${fragment}" else updated
    }

    private fun extractQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            val k = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            if (k.equals(key, ignoreCase = true)) {
                val rawVal = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
                return runCatching {
                    URLDecoder.decode(rawVal, StandardCharsets.UTF_8.name())
                }.getOrDefault(rawVal)
            }
        }
        return null
    }
}
