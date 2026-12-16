package com.example.shortcut

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R

object HomeShortcutHelper {

    private const val LAUNCH_SHORTCUT_ID = "separe_payamak_home_launch"

    fun isPinSupported(context: Context): Boolean {
        return runCatching {
            ShortcutManagerCompat.isRequestPinShortcutSupported(context)
        }.getOrDefault(false)
    }

    fun requestPinAppShortcut(
        context: Context,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (!isPinSupported(context)) {
            onResult(false, "لانچر گوشی شما از افزودن خودکار میانبر پشتیبانی نمی‌کند.")
            return
        }
        runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val shortcutInfo = ShortcutInfoCompat.Builder(context, LAUNCH_SHORTCUT_ID)
                .setShortLabel("AMessage")
                .setLongLabel("AMessage • دیوار آتشین ضد تبلیغات")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build()

            val callbackIntent = ShortcutManagerCompat.createShortcutResultIntent(context, shortcutInfo)
            val successCallback = PendingIntent.getBroadcast(
                context,
                5001,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val requested = ShortcutManagerCompat.requestPinShortcut(
                context,
                shortcutInfo,
                successCallback.intentSender
            )
            if (requested) {
                onResult(true, "درخواست افزودن آیکون AMessage به صفحه اصلی ارسال شد.")
            } else {
                onResult(false, "درخواست افزودن میانبر در این لانچر پذیرفته نشد.")
            }
        }.onFailure {
            onResult(false, "امکان ثبت خودکار میانبر روی صفحه اصلی فراهم نشد.")
        }
    }
}
