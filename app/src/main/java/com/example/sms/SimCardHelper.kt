package com.example.sms

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class SimSlotInfo(
    val slotNumber: Int, // 1 or 2
    val subscriptionId: Int?,
    val displayLabelFa: String,
    val carrierName: String
)

data class DualSimNumbers(
    val sim1: String? = null,
    val sim2: String? = null,
    val activeSimCount: Int = 0
) {
    fun asNormalizedList(): List<String> = listOfNotNull(sim1, sim2).filter { it.isNotBlank() }.distinct()
}

object SimCardHelper {

    const val SIM_SLOT_ASK_EVERY_TIME = -1
    const val SIM_SLOT_SYSTEM_DEFAULT = 0
    private const val SIM_CACHE_TTL_MS = 60_000L

    @Volatile
    private var cachedAvailableSims: List<SimSlotInfo>? = null
    @Volatile
    private var cachedAvailableSimsAtMs: Long = 0L
    @Volatile
    private var cachedAvailableSimsPermKey: Boolean = false

    @Volatile
    private var cachedDualSimNumbers: DualSimNumbers? = null
    @Volatile
    private var cachedDualSimAtMs: Long = 0L
    @Volatile
    private var cachedDualSimPermMask: Int = -1

    private val GENERIC_CARRIER_NAMES = setOf(
        "no service",
        "emergency calls only",
        "searching",
        "unknown",
        "sim 1",
        "sim 2",
        "sim1",
        "sim2",
        "card 1",
        "card 2",
        "slot 1",
        "slot 2"
    )

    fun resolveCarrierByMccMnc(mcc: String?, mnc: String?): String {
        val cleanMcc = mcc?.trim().orEmpty()
        val cleanMnc = mnc?.trim().orEmpty()
        if (cleanMcc.isBlank() || cleanMnc.isBlank()) return ""
        val normalizedMnc = cleanMnc.toIntOrNull()?.toString()?.padStart(2, '0') ?: cleanMnc.padStart(2, '0')
        val combined = "$cleanMcc$normalizedMnc"
        val rawCombined = "$cleanMcc$cleanMnc"
        return when {
            combined == "43211" || rawCombined == "43211" -> "همراه اول"
            combined == "43235" || rawCombined == "43235" -> "ایرانسل"
            combined == "43219" || rawCombined == "43219" -> "ایرانسل"
            combined == "43220" || rawCombined == "43220" -> "رایتل"
            combined == "43208" || rawCombined == "43208" -> "شاتل موبایل"
            combined == "43232" || rawCombined == "43232" -> "تالیا"
            combined == "43214" || rawCombined == "43214" -> "تله‌کیش"
            combined == "43270" || rawCombined == "43270" -> "مخابرات"
            else -> ""
        }
    }

    fun resolveCarrierByOperatorCode(operatorCode: String?): String {
        val digits = operatorCode?.filter { it.isDigit() }.orEmpty()
        if (digits.length < 5) return ""
        return resolveCarrierByMccMnc(digits.substring(0, 3), digits.substring(3))
    }

    fun normalizeCarrierNameFa(rawCarrier: String): String {
        val clean = rawCarrier.trim()
        if (clean.isBlank()) return ""
        val lower = clean.lowercase()
        if (lower in GENERIC_CARRIER_NAMES) return ""

        resolveCarrierByOperatorCode(clean).takeIf { it.isNotBlank() }?.let { return it }

        return when {
            lower.contains("irancell") || lower.contains("ایرانسل") ||
                lower == "mtn" || lower.contains("mtn-ir") || lower.contains("mtn ir") -> "ایرانسل"
            lower.contains("rightel") || lower.contains("رایتل") -> "رایتل"
            lower.contains("shatel") || lower.contains("شاتل") -> "شاتل موبایل"
            lower.contains("taliya") || lower.contains("تالیا") -> "تالیا"
            lower.contains("samantel") || lower.contains("سامانتل") -> "سامانتل"
            lower.contains("aptel") || lower.contains("آپتل") -> "آپتل"
            lower.contains("lotustel") || lower.contains("لوتوس") -> "لوتوس‌تل"
            lower.contains("ir-mci") || lower == "mci" || lower.contains("mci ") ||
                lower.contains("hamrah") || lower.contains("همراه اول") ||
                lower == "همراه" || lower == "ir-tci" || lower == "tci" -> "همراه اول"
            else -> clean
        }
    }

    @SuppressLint("MissingPermission")
    private fun detectCarrierForSubscription(context: Context, info: SubscriptionInfo, slotNum: Int): String {
        // 1. Highest reliability: SubscriptionInfo MCC + MNC
        val mccStr: String?
        val mncStr: String?
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mccStr = info.mccString
            mncStr = info.mncString
        } else {
            @Suppress("DEPRECATION")
            mccStr = info.mcc.takeIf { it > 0 }?.toString()
            @Suppress("DEPRECATION")
            mncStr = info.mnc.takeIf { it > 0 }?.toString()
        }
        resolveCarrierByMccMnc(mccStr, mncStr).takeIf { it.isNotBlank() }?.let { return it }

        // 2. Per-subscription TelephonyManager (reads SIM's own IMSI operator & SPN cleanly)
        val subTm = runCatching {
            val baseTm = context.getSystemService(TelephonyManager::class.java)
            baseTm?.createForSubscriptionId(info.subscriptionId)
        }.getOrNull()

        if (subTm != null) {
            resolveCarrierByOperatorCode(subTm.simOperator).takeIf { it.isNotBlank() }?.let { return it }
            resolveCarrierByOperatorCode(subTm.networkOperator).takeIf { it.isNotBlank() }?.let { return it }
            val simOpName = subTm.simOperatorName?.toString().orEmpty()
            normalizeCarrierNameFa(simOpName).takeIf { it.isNotBlank() }?.let { return it }
            val netOpName = subTm.networkOperatorName?.toString().orEmpty()
            normalizeCarrierNameFa(netOpName).takeIf { it.isNotBlank() }?.let { return it }
        }

        // 3. SubscriptionInfo carrierName and displayName
        val infoCarrier = info.carrierName?.toString().orEmpty()
        normalizeCarrierNameFa(infoCarrier).takeIf { it.isNotBlank() }?.let { return it }

        val infoDisplay = info.displayName?.toString().orEmpty()
        normalizeCarrierNameFa(infoDisplay).takeIf { it.isNotBlank() }?.let { return it }

        return "سیم‌کارت $slotNum"
    }

    fun getAvailableSims(context: Context, forceRefresh: Boolean = false): List<SimSlotInfo> {
        val fallback = listOf(
            SimSlotInfo(1, null, "سیم‌کارت ۱", "سیم‌کارت ۱"),
            SimSlotInfo(2, null, "سیم‌کارت ۲", "سیم‌کارت ۲")
        )
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return fallback

        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedAvailableSims
            if (cached != null && cachedAvailableSimsPermKey == hasPerm && (now - cachedAvailableSimsAtMs) < SIM_CACHE_TTL_MS) {
                return cached
            }
        }

        val resolved = try {
            val subManager = context.getSystemService(SubscriptionManager::class.java)
            val activeList = subManager?.activeSubscriptionInfoList.orEmpty()
                .filter { it.simSlotIndex >= 0 }
                .sortedBy { it.simSlotIndex }
            if (activeList.isEmpty()) {
                fallback
            } else {
                activeList.mapIndexed { idx, info ->
                    val slotNum = if (info.simSlotIndex in 0..1) {
                        info.simSlotIndex + 1
                    } else {
                        (idx + 1).coerceIn(1, 2)
                    }
                    val friendlyCarrier = detectCarrierForSubscription(context, info, slotNum)
                    SimSlotInfo(
                        slotNumber = slotNum,
                        subscriptionId = info.subscriptionId,
                        displayLabelFa = if (friendlyCarrier.startsWith("سیم‌کارت")) {
                            friendlyCarrier
                        } else {
                            "$friendlyCarrier (سیم ${slotNum})"
                        },
                        carrierName = friendlyCarrier
                    )
                }.distinctBy { it.slotNumber }
            }
        } catch (_: SecurityException) {
            fallback
        } catch (_: Exception) {
            fallback
        }
        cachedAvailableSims = resolved
        cachedAvailableSimsPermKey = hasPerm
        cachedAvailableSimsAtMs = now
        return resolved
    }

    fun resolveSubscriptionIdForSlot(context: Context, slotNumber: Int): Int? {
        if (slotNumber !in 1..2) return null
        return getAvailableSims(context).firstOrNull { it.slotNumber == slotNumber }?.subscriptionId
    }

    fun resolveSimInfoBySubId(subId: Int, availableSims: List<SimSlotInfo>): Pair<Int, String?> {
        return resolveSimInfoBySubId(context = null, subId = subId, availableSims = availableSims)
    }

    fun resolveSimInfoBySubId(
        context: Context?,
        subId: Int,
        availableSims: List<SimSlotInfo>
    ): Pair<Int, String?> {
        if (subId < 0) return 0 to null
        val matched = availableSims.firstOrNull { it.subscriptionId == subId }
        if (matched != null) {
            val carrier = matched.carrierName.takeIf { it.isNotBlank() && !it.startsWith("سیم‌کارت") }
            return matched.slotNumber to carrier
        }
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rawSlotIdx = runCatching { SubscriptionManager.getSlotIndex(subId) }.getOrDefault(-1)
            if (rawSlotIdx in 0..1) {
                val slotNum = rawSlotIdx + 1
                val slotSim = availableSims.firstOrNull { it.slotNumber == slotNum }
                val carrier = slotSim?.carrierName?.takeIf { it.isNotBlank() && !it.startsWith("سیم‌کارت") }
                return slotNum to carrier
            }
        }
        return 0 to null
    }

    fun resolveSimInfoByRawSlot(rawSlot: Int, availableSims: List<SimSlotInfo>): Pair<Int, String?> {
        val slotNum = when (rawSlot) {
            0 -> 1
            1 -> 2
            2 -> 2
            else -> return 0 to null
        }
        val carrier = availableSims.firstOrNull { it.slotNumber == slotNum }
            ?.carrierName
            ?.takeIf { it.isNotBlank() && !it.startsWith("سیم‌کارت") }
        return slotNum to carrier
    }

    fun resolveIncomingSimInfo(context: Context, intent: Intent?): Pair<Int, String?> {
        if (intent == null) return 0 to null
        val sims = getAvailableSims(context)
        val subIdCandidates = listOf(
            intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1),
            intent.getIntExtra("subscription", -1),
            intent.getIntExtra("sub_id", -1),
            intent.getIntExtra("subscription_id", -1)
        )
        for (subId in subIdCandidates) {
            if (subId >= 0) {
                val resolved = resolveSimInfoBySubId(context, subId, sims)
                if (resolved.first in 1..2) return resolved
            }
        }
        val slotCandidates = listOf(
            intent.getIntExtra("android.telephony.extra.SLOT_INDEX", -1),
            intent.getIntExtra("slot", -1),
            intent.getIntExtra("sim_slot", -1),
            intent.getIntExtra("slot_id", -1),
            intent.getIntExtra("phone", -1),
            intent.getIntExtra("simId", -1)
        )
        for (rawSlot in slotCandidates) {
            val resolved = resolveSimInfoByRawSlot(rawSlot, sims)
            if (resolved.first in 1..2) return resolved
        }
        return 0 to null
    }

    fun carrierOrSlotLabel(availableSims: List<SimSlotInfo>, slot: Int): String = when (slot) {
        SIM_SLOT_ASK_EVERY_TIME -> "هر بار پرسیده شود"
        SIM_SLOT_SYSTEM_DEFAULT -> "پیش‌فرض گوشی"
        1, 2 -> availableSims.firstOrNull { it.slotNumber == slot }?.carrierName?.takeIf { it.isNotBlank() }
            ?: "سیم‌کارت $slot"
        else -> "پیش‌فرض گوشی"
    }

    fun simShortLabel(slot: Int): String = when (slot) {
        SIM_SLOT_ASK_EVERY_TIME -> "هر بار پرسیده شود"
        1 -> "سیم ۱"
        2 -> "سیم ۲"
        else -> "پیش‌فرض گوشی"
    }

    /**
     * Safely extracts normalized SIM1 / SIM2 phone numbers keyed by SIM slot index (0 -> sim1, 1 -> sim2).
     */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun extractDualSimNumbers(context: Context, forceRefresh: Boolean = false): DualSimNumbers {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasPhoneNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_NUMBERS
            ) == PackageManager.PERMISSION_GRANTED
        } else false
        val hasReadSms = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPhoneState && !hasPhoneNumbers && !hasReadSms) {
            return DualSimNumbers()
        }

        val permMask = (if (hasPhoneState) 1 else 0) or (if (hasPhoneNumbers) 2 else 0) or (if (hasReadSms) 4 else 0)
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedDualSimNumbers
            if (cached != null && cachedDualSimPermMask == permMask && (now - cachedDualSimAtMs) < SIM_CACHE_TTL_MS) {
                return cached
            }
        }

        var sim1: String? = null
        var sim2: String? = null
        var activeSimCount = 0

        try {
            val subManager = context.getSystemService(SubscriptionManager::class.java)
            val baseTm = context.getSystemService(TelephonyManager::class.java)
            val activeList = if (hasPhoneState) {
                subManager?.activeSubscriptionInfoList.orEmpty()
                    .filter { it.simSlotIndex >= 0 }
                    .sortedBy { it.simSlotIndex }
            } else {
                emptyList()
            }
            activeSimCount = activeList.size

            for ((idx, info) in activeList.withIndex()) {
                val slotNum = if (info.simSlotIndex in 0..1) {
                    info.simSlotIndex + 1
                } else {
                    (idx + 1).coerceIn(1, 2)
                }
                val candidates = mutableListOf<String?>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (hasPhoneNumbers || hasReadSms || hasPhoneState)) {
                    candidates.add(runCatching { subManager?.getPhoneNumber(info.subscriptionId) }.getOrNull())
                }
                @Suppress("DEPRECATION")
                candidates.add(runCatching { info.number }.getOrNull())
                candidates.add(runCatching { baseTm?.createForSubscriptionId(info.subscriptionId)?.line1Number }.getOrNull())

                val resolvedNumber = candidates
                    .mapNotNull { normalizeSimPhoneCandidate(it).takeIf { n -> n.isNotBlank() } }
                    .firstOrNull()

                if (resolvedNumber != null) {
                    if (slotNum == 1 && sim1 == null) {
                        sim1 = resolvedNumber
                    } else if (slotNum == 2 && sim2 == null && resolvedNumber != sim1) {
                        sim2 = resolvedNumber
                    }
                }
            }

            if ((sim1 == null || sim2 == null) && (hasPhoneNumbers || hasPhoneState)) {
                val telecomAccounts = runCatching {
                    val tm = context.getSystemService(TelecomManager::class.java)
                    tm?.callCapablePhoneAccounts.orEmpty().mapNotNull { handle ->
                        runCatching {
                            val account = tm?.getPhoneAccount(handle)
                            val addr = account?.address?.schemeSpecificPart
                                ?: account?.subscriptionAddress?.schemeSpecificPart
                            val norm = normalizeSimPhoneCandidate(addr)
                            val label = account?.label?.toString().orEmpty()
                            norm.takeIf { it.isNotBlank() }?.let { it to label }
                        }.getOrNull()
                    }
                }.getOrDefault(emptyList())

                for ((num, label) in telecomAccounts) {
                    val hintsSlot2 = label.contains("2") || label.contains("۲")
                    val hintsSlot1 = label.contains("1") || label.contains("۱")
                    when {
                        hintsSlot2 && sim2 == null && num != sim1 -> sim2 = num
                        hintsSlot1 && sim1 == null && num != sim2 -> sim1 = num
                        sim1 == null && num != sim2 -> sim1 = num
                        sim2 == null && num != sim1 -> sim2 = num
                    }
                }
            }

            if (sim1 == null && sim2 == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (hasPhoneNumbers || hasReadSms || hasPhoneState)
            ) {
                val defaultSubNum = runCatching {
                    subManager?.getPhoneNumber(SubscriptionManager.DEFAULT_SUBSCRIPTION_ID)
                }.getOrNull()
                    ?.let { normalizeSimPhoneCandidate(it) }
                    ?.takeIf { it.isNotBlank() }
                if (defaultSubNum != null) {
                    sim1 = defaultSubNum
                    if (activeSimCount == 0) activeSimCount = 1
                }
            }

            if (sim1 == null && sim2 == null && (hasPhoneNumbers || hasReadSms || hasPhoneState)) {
                @Suppress("DEPRECATION")
                val fallback = runCatching { baseTm?.line1Number }.getOrNull()
                    ?.let { normalizeSimPhoneCandidate(it) }
                    ?.takeIf { it.isNotBlank() }
                if (fallback != null) {
                    sim1 = fallback
                    if (activeSimCount == 0) activeSimCount = 1
                }
            }
        } catch (_: SecurityException) {
            // Device policy / OS denied reading MSISDN
        } catch (_: Exception) {
            // Ignore provider errors safely
        }

        return DualSimNumbers(sim1 = sim1, sim2 = sim2, activeSimCount = activeSimCount).also {
            cachedDualSimNumbers = it
            cachedDualSimPermMask = permMask
            cachedDualSimAtMs = now
        }
    }

    /**
     * Safely extracts normalized SIM1 / SIM2 phone numbers when runtime permissions allow.
     */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun extractNormalizedPhoneNumbers(context: Context, forceRefresh: Boolean = false): List<String> {
        return extractDualSimNumbers(context, forceRefresh = forceRefresh).asNormalizedList().sorted()
    }

    internal fun normalizeSimPhoneCandidate(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '0'..'9', '+' -> sb.append(ch)
            }
        }
        var digits = sb.toString()
        if (digits.startsWith("+98")) {
            digits = "0" + digits.substring(3)
        } else if (digits.startsWith("0098")) {
            digits = "0" + digits.substring(4)
        } else if (digits.startsWith("98") && digits.length == 12) {
            digits = "0" + digits.substring(2)
        } else if (digits.startsWith("9") && digits.length == 10) {
            digits = "0$digits"
        }
        val pureDigits = digits.filter { it.isDigit() }
        return if (pureDigits.length in 6..16) pureDigits else ""
    }
}
