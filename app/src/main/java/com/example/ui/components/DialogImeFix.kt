package com.example.ui.components

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/*
 * رفع سراسری مشکل کیبورد در دیالوگ‌ها:
 *
 * پنجره‌ی هر دیالوگ در اندروید soft-input-mode مخصوص خودش را دارد و حالت
 * adjustResize تعریف‌شده در AndroidManifest فقط برای اکتیویتی اعمال می‌شود؛
 * در نتیجه در بسیاری از گوشی‌ها با باز شدن کیبورد، پنجره‌ی دیالوگ تغییر
 * اندازه نمی‌دهد و کیبورد روی فیلدها می‌افتد یا محتوا از صفحه بیرون می‌رود.
 *
 * این کمپیبل، پنجره‌ی دیالوگ را صراحتاً روی ADJUST_RESIZE می‌گذارد تا مثل
 * اکتیویتی با کیبورد جمع شود. استفاده در محتوای هر دیالوگ دارای فیلد متنی:
 *
 *   AlertDialog(
 *       ...,
 *       text = {
 *           SetDialogImeResize()
 *           Column(modifier = Modifier.verticalScroll(rememberScrollState()).imePadding()) { ... }
 *       }
 *   )
 */

@Composable
fun SetDialogImeResize() {
    val view = LocalView.current
    SideEffect {
        // SOFT_INPUT_ADJUST_RESIZE در API 35+ منسوخ اعلام شده اما همچنان در همه نسخه‌های
        // اندروید به‌درستی کار می‌کند و سازگارترین راه جمع‌شدن پنجره دیالوگ با کیبورد است.
        @Suppress("DEPRECATION")
        (view.parent as? DialogWindowProvider)?.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
    }
}
