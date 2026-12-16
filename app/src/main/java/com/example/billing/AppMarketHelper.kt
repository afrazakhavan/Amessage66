package com.example.billing

import android.content.Context
import android.os.Build
import com.example.BuildConfig

object AppMarketHelper {
    const val MARKET_BAZAAR = "bazaar"
    const val MARKET_MYKET = "myket"
    const val MARKET_DIRECT = "direct"

    private const val PKG_BAZAAR = "com.farsitel.bazaar"
    private const val PKG_MYKET = "ir.mservices.market"

    fun defaultMarket(): String = normalizeMarket(BuildConfig.APP_MARKET)

    fun normalizeMarket(raw: String?): String {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return when (clean) {
            MARKET_MYKET, "myket.ir", PKG_MYKET -> MARKET_MYKET
            MARKET_DIRECT, "web", "apk", "site" -> MARKET_DIRECT
            MARKET_BAZAAR, "cafebazaar", PKG_BAZAAR -> MARKET_BAZAAR
            else -> MARKET_BAZAAR
        }
    }

    fun fromInstallerPackage(installerPackage: String?): String? {
        val pkg = installerPackage?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return null
        return when {
            pkg == PKG_MYKET || pkg.contains("mservices.market") || pkg.contains("myket") -> MARKET_MYKET
            pkg == PKG_BAZAAR || pkg.contains("farsitel.bazaar") -> MARKET_BAZAAR
            else -> null
        }
    }

    fun detectAppMarket(context: Context): String {
        val installer = runCatching {
            val pm = context.packageManager
            val appPkg = context.packageName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(appPkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(appPkg)
            }
        }.getOrNull()
        return fromInstallerPackage(installer) ?: defaultMarket()
    }

    fun marketLabelFa(market: String?): String {
        return when (normalizeMarket(market)) {
            MARKET_MYKET -> "مایکت"
            MARKET_DIRECT -> "نصب مستقیم"
            else -> "کافه‌بازار"
        }
    }
}
