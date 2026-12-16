package com.example.sms

import android.Manifest
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.core.content.ContextCompat

data class PermissionStatusSnapshot(
    val isDefaultSmsApp: Boolean = false,
    val hasReadSms: Boolean = false,
    val hasReceiveSms: Boolean = false,
    val hasSendSms: Boolean = false,
    val hasReadContacts: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasReadPhoneState: Boolean = false,
    val hasReadPhoneNumbers: Boolean = false,
    val canScheduleExactAlarm: Boolean = true
) {
    val allCoreSmsGranted: Boolean
        get() = hasReadSms && hasReceiveSms && hasSendSms

    val hasSimReadPermissions: Boolean
        get() = (hasReadPhoneState && (hasReadPhoneNumbers || hasReadSms || isDefaultSmsApp)) ||
            hasReadPhoneNumbers

    val hasPhoneSimPermissions: Boolean
        get() = hasReadPhoneState && hasReadPhoneNumbers

    val isFullyConfigured: Boolean
        get() = isDefaultSmsApp && allCoreSmsGranted && hasReadContacts && hasNotifications

    val missingPermissionsCount: Int
        get() = listOf(
            isDefaultSmsApp,
            allCoreSmsGranted,
            hasReadContacts,
            hasNotifications,
            hasPhoneSimPermissions,
            canScheduleExactAlarm
        ).count { !it }

    val allPermissionsGranted: Boolean
        get() = missingPermissionsCount == 0
}

data class DefaultSmsLaunchCandidate(
    val intent: Intent,
    val isSettingsFallback: Boolean,
    val requireResolveCheck: Boolean
)

object DefaultSmsHelper {

    fun isDefaultSmsApp(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                val roleHeld = roleManager != null &&
                    roleManager.isRoleAvailable(RoleManager.ROLE_SMS) &&
                    roleManager.isRoleHeld(RoleManager.ROLE_SMS)
                roleHeld || Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            } else {
                Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
            }
        }.getOrDefault(false)
    }

    fun createDefaultSmsIntentCandidates(context: Context): List<DefaultSmsLaunchCandidate> {
        val candidates = mutableListOf<DefaultSmsLaunchCandidate>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    val roleIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                    candidates.add(
                        DefaultSmsLaunchCandidate(
                            intent = roleIntent,
                            isSettingsFallback = false,
                            requireResolveCheck = false
                        )
                    )
                }
            }
        }

        val changeDefaultIntent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
            putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
        }
        candidates.add(
            DefaultSmsLaunchCandidate(
                intent = changeDefaultIntent,
                isSettingsFallback = false,
                requireResolveCheck = true
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            candidates.add(
                DefaultSmsLaunchCandidate(
                    intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                    isSettingsFallback = true,
                    requireResolveCheck = true
                )
            )
        }

        candidates.add(
            DefaultSmsLaunchCandidate(
                intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ),
                isSettingsFallback = true,
                requireResolveCheck = false
            )
        )

        return candidates
    }

    fun createSetDefaultSmsIntent(context: Context): Intent? {
        return createDefaultSmsIntentCandidates(context).firstOrNull { candidate ->
            if (!candidate.requireResolveCheck) {
                true
            } else {
                runCatching {
                    candidate.intent.resolveActivity(context.packageManager) != null
                }.getOrDefault(false)
            }
        }?.intent
    }

    fun getPermissionSnapshot(context: Context): PermissionStatusSnapshot {
        fun granted(perm: String): Boolean = runCatching {
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val phoneNumbersGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            granted(Manifest.permission.READ_PHONE_NUMBERS)
        } else {
            true
        }

        val canScheduleExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val am = context.getSystemService(AlarmManager::class.java)
                am?.canScheduleExactAlarms() ?: true
            }.getOrDefault(true)
        } else {
            true
        }

        return PermissionStatusSnapshot(
            isDefaultSmsApp = isDefaultSmsApp(context),
            hasReadSms = granted(Manifest.permission.READ_SMS),
            hasReceiveSms = granted(Manifest.permission.RECEIVE_SMS),
            hasSendSms = granted(Manifest.permission.SEND_SMS),
            hasReadContacts = granted(Manifest.permission.READ_CONTACTS),
            hasNotifications = notifGranted,
            hasReadPhoneState = granted(Manifest.permission.READ_PHONE_STATE),
            hasReadPhoneNumbers = phoneNumbersGranted,
            canScheduleExactAlarm = canScheduleExactAlarm
        )
    }

    fun requiredRuntimePermissions(): Array<String> {
        return buildList {
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    fun missingRuntimePermissions(context: Context): Array<String> {
        return requiredRuntimePermissions().filter { perm ->
            runCatching {
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }.getOrDefault(true)
        }.toTypedArray()
    }

    fun createAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun shouldOfferRestrictedSettingsHelp(
        isDefaultSmsApp: Boolean,
        wasSettingsFallback: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        return !isDefaultSmsApp && !wasSettingsFallback && sdkInt >= Build.VERSION_CODES.TIRAMISU
    }
}
