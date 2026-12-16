package com.example.sms

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class DeviceSmsItem(
    val deviceSmsId: Long,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val isRead: Boolean,
    val isOutgoing: Boolean,
    val isMms: Boolean = false,
    val mmsSubject: String? = null,
    val attachmentUri: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentName: String? = null,
    val simSlot: Int = 0,
    val carrierNameFa: String? = null
)

data class DeviceInboxSnapshot(
    val hasPermission: Boolean,
    val smsCount: Int = 0,
    val latestSmsId: Long = 0L,
    val latestSmsDate: Long = 0L,
    val unreadSmsCount: Int = 0,
    val mmsCount: Int = 0,
    val latestMmsId: Long = 0L,
    val latestMmsDate: Long = 0L
) {
    val contentFingerprint: String
        get() = if (!hasPermission) {
            "no_perm"
        } else {
            "sms:$smsCount:$latestSmsId:$latestSmsDate:mms:$mmsCount:$latestMmsId:$latestMmsDate"
        }

    val fullFingerprint: String
        get() = if (!hasPermission) {
            "no_perm"
        } else {
            "sms:$smsCount:$latestSmsId:$latestSmsDate:unread:$unreadSmsCount:mms:$mmsCount:$latestMmsId:$latestMmsDate"
        }
}

class DeviceSmsReader(private val context: Context) {

    fun hasReadSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun readDeviceInboxSnapshot(): DeviceInboxSnapshot = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext DeviceInboxSnapshot(hasPermission = false)
        var smsCount = 0
        var latestSmsId = 0L
        var latestSmsDate = 0L
        var unreadSmsCount = 0
        var mmsCount = 0
        var latestMmsId = 0L
        var latestMmsDate = 0L

        val smsSelection = "${Telephony.Sms.TYPE} IN (?, ?)"
        val smsArgs = arrayOf(
            Telephony.Sms.MESSAGE_TYPE_INBOX.toString(),
            Telephony.Sms.MESSAGE_TYPE_SENT.toString()
        )
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.DATE),
                smsSelection,
                smsArgs,
                "${Telephony.Sms._ID} DESC"
            )?.use { c ->
                smsCount = c.count
                if (c.moveToFirst()) {
                    latestSmsId = c.getLong(0)
                    latestSmsDate = c.getLong(1)
                }
            }
        }
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.READ} = 0",
                null,
                null
            )?.use { c ->
                unreadSmsCount = c.count
            }
        }
        val mmsSelection = "${Telephony.Mms.MESSAGE_BOX} IN (?, ?)"
        val mmsArgs = arrayOf(
            Telephony.Mms.MESSAGE_BOX_INBOX.toString(),
            Telephony.Mms.MESSAGE_BOX_SENT.toString()
        )
        runCatching {
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE),
                mmsSelection,
                mmsArgs,
                "${Telephony.Mms._ID} DESC"
            )?.use { c ->
                mmsCount = c.count
                if (c.moveToFirst()) {
                    latestMmsId = c.getLong(0)
                    latestMmsDate = c.getLong(1)
                }
            }
        }
        DeviceInboxSnapshot(
            hasPermission = true,
            smsCount = smsCount,
            latestSmsId = latestSmsId,
            latestSmsDate = latestSmsDate,
            unreadSmsCount = unreadSmsCount,
            mmsCount = mmsCount,
            latestMmsId = latestMmsId,
            latestMmsDate = latestMmsDate
        )
    }

    suspend fun readDeviceInboxFingerprint(): String = readDeviceInboxSnapshot().fullFingerprint

    suspend fun readSmsMessagesSince(afterSmsIdExclusive: Long, limit: Int = 500): List<DeviceSmsItem> =
        querySmsMessages(afterSmsIdExclusive = afterSmsIdExclusive, limit = limit)

    suspend fun readAllMessages(limit: Int = 10000): List<DeviceSmsItem> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()
        val result = querySmsMessages(afterSmsIdExclusive = null, limit = limit).toMutableList()
        val mmsLimit = (limit / 5).coerceIn(100, 1000)
        val mmsMessages = readMmsMessages(limit = mmsLimit)
        if (mmsMessages.isNotEmpty()) {
            result.addAll(mmsMessages)
            result.sortByDescending { it.timestamp }
            if (result.size > limit) {
                return@withContext result.take(limit)
            }
        }
        result
    }

    private suspend fun querySmsMessages(
        afterSmsIdExclusive: Long?,
        limit: Int
    ): List<DeviceSmsItem> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()

        val result = mutableListOf<DeviceSmsItem>()
        val availableSims = SimCardHelper.getAvailableSims(context)
        val baseProjection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE
        )
        val extendedProjection = baseProjection + Telephony.Sms.SUBSCRIPTION_ID
        val selection = if (afterSmsIdExclusive != null) {
            "${Telephony.Sms.TYPE} IN (?, ?) AND ${Telephony.Sms._ID} > ?"
        } else {
            "${Telephony.Sms.TYPE} IN (?, ?)"
        }
        val selectionArgs = if (afterSmsIdExclusive != null) {
            arrayOf(
                Telephony.Sms.MESSAGE_TYPE_INBOX.toString(),
                Telephony.Sms.MESSAGE_TYPE_SENT.toString(),
                afterSmsIdExclusive.toString()
            )
        } else {
            arrayOf(
                Telephony.Sms.MESSAGE_TYPE_INBOX.toString(),
                Telephony.Sms.MESSAGE_TYPE_SENT.toString()
            )
        }
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        try {
            val cursor = runCatching {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    extendedProjection,
                    selection,
                    selectionArgs,
                    sortOrder
                )
            }.getOrNull() ?: context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                baseProjection,
                selection,
                selectionArgs,
                sortOrder
            )

            cursor?.use { c ->
                val idIdx = c.getColumnIndex(Telephony.Sms._ID)
                val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
                val readIdx = c.getColumnIndex(Telephony.Sms.READ)
                val typeIdx = c.getColumnIndex(Telephony.Sms.TYPE)
                val subIdIdx = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)
                val oemSlotIndices = listOf("sim_slot", "slot_id", "sim_id")
                    .map { c.getColumnIndex(it) }
                    .filter { it >= 0 }
                val simResolutionCache = HashMap<Int, Pair<Int, String?>>(4)

                while (c.moveToNext() && result.size < limit) {
                    val smsId = if (idIdx >= 0) c.getLong(idIdx) else continue
                    val sender = if (addrIdx >= 0) c.getString(addrIdx).orEmpty().ifBlank { "نامشخص" } else "نامشخص"
                    val body = if (bodyIdx >= 0) c.getString(bodyIdx).orEmpty() else ""
                    val timestamp = if (dateIdx >= 0) c.getLong(dateIdx) else System.currentTimeMillis()
                    val isRead = if (readIdx >= 0) c.getInt(readIdx) == 1 else true
                    val type = if (typeIdx >= 0) c.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val subId = if (subIdIdx >= 0 && !c.isNull(subIdIdx)) c.getInt(subIdIdx) else -1
                    var (slotNum, carrierFa) = simResolutionCache.getOrPut(subId) {
                        SimCardHelper.resolveSimInfoBySubId(context, subId, availableSims)
                    }
                    if (slotNum == 0 && oemSlotIndices.isNotEmpty()) {
                        val oemSlotIdx = oemSlotIndices.firstOrNull { !c.isNull(it) }
                        if (oemSlotIdx != null) {
                            val raw = c.getInt(oemSlotIdx)
                            val fallbackResolved = simResolutionCache.getOrPut(raw) {
                                SimCardHelper.resolveSimInfoBySubId(context, raw, availableSims)
                            }
                            if (fallbackResolved.first in 1..2) {
                                slotNum = fallbackResolved.first
                                carrierFa = fallbackResolved.second
                            } else if (raw in 0..1) {
                                val slotResolved = SimCardHelper.resolveSimInfoByRawSlot(raw, availableSims)
                                slotNum = slotResolved.first
                                carrierFa = slotResolved.second
                            }
                        }
                    }

                    if (body.isNotBlank()) {
                        result.add(
                            DeviceSmsItem(
                                deviceSmsId = smsId,
                                sender = sender,
                                body = body,
                                timestamp = timestamp,
                                isRead = isRead,
                                isOutgoing = (type == Telephony.Sms.MESSAGE_TYPE_SENT),
                                simSlot = slotNum,
                                carrierNameFa = carrierFa
                            )
                        )
                    }
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
        }

        result
    }

    suspend fun readMmsMessagesSince(afterMmsIdExclusive: Long, limit: Int = 100): List<DeviceSmsItem> =
        queryMmsMessages(afterMmsIdExclusive = afterMmsIdExclusive, limit = limit)

    suspend fun readMmsMessages(limit: Int = 250): List<DeviceSmsItem> =
        queryMmsMessages(afterMmsIdExclusive = null, limit = limit)

    private suspend fun queryMmsMessages(
        afterMmsIdExclusive: Long?,
        limit: Int
    ): List<DeviceSmsItem> = withContext(Dispatchers.IO) {
        if (!hasReadSmsPermission()) return@withContext emptyList()
        val mmsList = mutableListOf<DeviceSmsItem>()
        val availableSims = SimCardHelper.getAvailableSims(context)
        val baseProjection = arrayOf(
            Telephony.Mms._ID,
            Telephony.Mms.DATE,
            Telephony.Mms.READ,
            Telephony.Mms.MESSAGE_BOX,
            Telephony.Mms.SUBJECT
        )
        val extendedProjection = baseProjection + Telephony.Mms.SUBSCRIPTION_ID
        val selection = if (afterMmsIdExclusive != null) {
            "${Telephony.Mms.MESSAGE_BOX} IN (?, ?) AND ${Telephony.Mms._ID} > ?"
        } else {
            "${Telephony.Mms.MESSAGE_BOX} IN (?, ?)"
        }
        val selectionArgs = if (afterMmsIdExclusive != null) {
            arrayOf(
                Telephony.Mms.MESSAGE_BOX_INBOX.toString(),
                Telephony.Mms.MESSAGE_BOX_SENT.toString(),
                afterMmsIdExclusive.toString()
            )
        } else {
            arrayOf(
                Telephony.Mms.MESSAGE_BOX_INBOX.toString(),
                Telephony.Mms.MESSAGE_BOX_SENT.toString()
            )
        }
        val sortOrder = "${Telephony.Mms.DATE} DESC"
        try {
            val cursor = runCatching {
                context.contentResolver.query(
                    Telephony.Mms.CONTENT_URI,
                    extendedProjection,
                    selection,
                    selectionArgs,
                    sortOrder
                )
            }.getOrNull() ?: context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                baseProjection,
                selection,
                selectionArgs,
                sortOrder
            )

            cursor?.use { c ->
                val idIdx = c.getColumnIndex(Telephony.Mms._ID)
                val dateIdx = c.getColumnIndex(Telephony.Mms.DATE)
                val readIdx = c.getColumnIndex(Telephony.Mms.READ)
                val boxIdx = c.getColumnIndex(Telephony.Mms.MESSAGE_BOX)
                val subIdx = c.getColumnIndex(Telephony.Mms.SUBJECT)
                val subIdIdx = c.getColumnIndex(Telephony.Mms.SUBSCRIPTION_ID)
                val mmsSimResolutionCache = HashMap<Int, Pair<Int, String?>>(4)

                while (c.moveToNext() && mmsList.size < limit) {
                    val mmsId = if (idIdx >= 0) c.getLong(idIdx) else continue
                    val rawDateSec = if (dateIdx >= 0) c.getLong(dateIdx) else 0L
                    val timestamp = if (rawDateSec > 10_000_000_000L) rawDateSec else rawDateSec * 1000L
                    val isRead = if (readIdx >= 0) c.getInt(readIdx) == 1 else true
                    val box = if (boxIdx >= 0) c.getInt(boxIdx) else Telephony.Mms.MESSAGE_BOX_INBOX
                    val isOutgoing = box == Telephony.Mms.MESSAGE_BOX_SENT
                    val subject = if (subIdx >= 0) c.getString(subIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
                    val subId = if (subIdIdx >= 0 && !c.isNull(subIdIdx)) c.getInt(subIdIdx) else -1
                    val (slotNum, carrierFa) = mmsSimResolutionCache.getOrPut(subId) {
                        SimCardHelper.resolveSimInfoBySubId(context, subId, availableSims)
                    }

                    val sender = readMmsAddress(mmsId, isOutgoing).ifBlank { "نامشخص" }
                    val parts = readMmsParts(mmsId)
                    val displayBody = parts.textBody.ifBlank {
                        subject?.let { "پیام چندرسانه‌ای: $it" }
                            ?: if (parts.attachmentMimeType?.startsWith("image/") == true) {
                                "پیام چندرسانه‌ای (تصویر)"
                            } else {
                                "پیام چندرسانه‌ای (MMS)"
                            }
                    }

                    mmsList.add(
                        DeviceSmsItem(
                            deviceSmsId = mmsId,
                            sender = sender,
                            body = displayBody,
                            timestamp = timestamp.takeIf { it > 0L } ?: System.currentTimeMillis(),
                            isRead = isRead,
                            isOutgoing = isOutgoing,
                            isMms = true,
                            mmsSubject = subject,
                            attachmentUri = parts.attachmentUri,
                            attachmentMimeType = parts.attachmentMimeType,
                            attachmentName = parts.attachmentName,
                            simSlot = slotNum,
                            carrierNameFa = carrierFa
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
        }
        mmsList
    }

    suspend fun filterReadSmsDeviceIds(deviceIds: List<Long>): Set<Long> = withContext(Dispatchers.IO) {
        if (deviceIds.isEmpty() || !hasReadSmsPermission()) return@withContext emptySet()
        val readIds = HashSet<Long>()
        for (chunk in deviceIds.distinct().chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            runCatching {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf(Telephony.Sms._ID),
                    "${Telephony.Sms._ID} IN ($placeholders) AND ${Telephony.Sms.READ} = 1",
                    args,
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        readIds.add(c.getLong(0))
                    }
                }
            }
        }
        readIds
    }

    suspend fun filterReadMmsDeviceIds(deviceIds: List<Long>): Set<Long> = withContext(Dispatchers.IO) {
        if (deviceIds.isEmpty() || !hasReadSmsPermission()) return@withContext emptySet()
        val readIds = HashSet<Long>()
        for (chunk in deviceIds.distinct().chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            runCatching {
                context.contentResolver.query(
                    Telephony.Mms.CONTENT_URI,
                    arrayOf(Telephony.Mms._ID),
                    "${Telephony.Mms._ID} IN ($placeholders) AND ${Telephony.Mms.READ} = 1",
                    args,
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        readIds.add(c.getLong(0))
                    }
                }
            }
        }
        readIds
    }

    private fun readMmsAddress(mmsId: Long, isOutgoing: Boolean): String {
        val targetType = if (isOutgoing) 151 else 137 // PduHeaders.TO = 151, PduHeaders.FROM = 137
        val addrUri = Uri.parse("content://mms/$mmsId/addr")
        return try {
            context.contentResolver.query(
                addrUri,
                arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE),
                null,
                null,
                null
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex(Telephony.Mms.Addr.ADDRESS)
                val typeIdx = cursor.getColumnIndex(Telephony.Mms.Addr.TYPE)
                var fallbackAddr = ""
                while (cursor.moveToNext()) {
                    val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
                    if (addr.isBlank() || addr.equals("insert-address-token", ignoreCase = true)) continue
                    if (type == targetType) return@use addr
                    if (fallbackAddr.isBlank()) fallbackAddr = addr
                }
                fallbackAddr
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private data class MmsPartsSummary(
        val textBody: String,
        val attachmentUri: String?,
        val attachmentMimeType: String?,
        val attachmentName: String?
    )

    private fun readMmsParts(mmsId: Long): MmsPartsSummary {
        val partUri = Uri.parse("content://mms/$mmsId/part")
        val textBuilder = StringBuilder()
        var firstAttachUri: String? = null
        var firstAttachMime: String? = null
        var firstAttachName: String? = null
        try {
            context.contentResolver.query(
                partUri,
                arrayOf(
                    Telephony.Mms.Part._ID,
                    Telephony.Mms.Part.CONTENT_TYPE,
                    Telephony.Mms.Part.TEXT,
                    Telephony.Mms.Part._DATA,
                    Telephony.Mms.Part.NAME,
                    Telephony.Mms.Part.FILENAME,
                    Telephony.Mms.Part.CONTENT_LOCATION
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Mms.Part._ID)
                val ctIdx = cursor.getColumnIndex(Telephony.Mms.Part.CONTENT_TYPE)
                val textIdx = cursor.getColumnIndex(Telephony.Mms.Part.TEXT)
                val dataIdx = cursor.getColumnIndex(Telephony.Mms.Part._DATA)
                val nameIdx = cursor.getColumnIndex(Telephony.Mms.Part.NAME)
                val fnIdx = cursor.getColumnIndex(Telephony.Mms.Part.FILENAME)
                val clIdx = cursor.getColumnIndex(Telephony.Mms.Part.CONTENT_LOCATION)

                while (cursor.moveToNext()) {
                    val partId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val ct = if (ctIdx >= 0) cursor.getString(ctIdx).orEmpty().lowercase() else ""
                    if (ct == "text/plain") {
                        val hasData = dataIdx >= 0 && !cursor.getString(dataIdx).isNullOrBlank()
                        val txt = if (hasData) {
                            readTextFromPartStream(Uri.parse("content://mms/part/$partId"))
                        } else {
                            if (textIdx >= 0) cursor.getString(textIdx).orEmpty() else ""
                        }
                        if (txt.isNotBlank()) {
                            if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                            textBuilder.append(txt.trim())
                        }
                    } else if (ct.isNotBlank() && ct != "application/smil" && !ct.startsWith("text/")) {
                        if (firstAttachUri == null) {
                            firstAttachUri = "content://mms/part/$partId"
                            firstAttachMime = ct
                            firstAttachName = listOfNotNull(
                                if (fnIdx >= 0) cursor.getString(fnIdx)?.takeIf { it.isNotBlank() } else null,
                                if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } else null,
                                if (clIdx >= 0) cursor.getString(clIdx)?.takeIf { it.isNotBlank() } else null
                            ).firstOrNull()
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return MmsPartsSummary(
            textBody = textBuilder.toString().trim(),
            attachmentUri = firstAttachUri,
            attachmentMimeType = firstAttachMime,
            attachmentName = firstAttachName
        )
    }

    private fun readTextFromPartStream(uri: Uri): String {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }.orEmpty()
        }.getOrDefault("")
    }

    fun insertIncomingSmsToSystem(
        sender: String,
        body: String,
        timestamp: Long,
        markAsRead: Boolean
    ): Long? {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return null
        return try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, sender)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, if (markAsRead) 1 else 0)
                put(Telephony.Sms.SEEN, if (markAsRead) 1 else 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            }
            val uri = context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (_: Exception) {
            null
        }
    }

    fun insertSentSmsToSystem(address: String, body: String, timestamp: Long): Long? {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return null
        return try {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            }
            val uri = context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
            uri?.lastPathSegment?.toLongOrNull()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteFromSystemByDeviceIds(deviceIds: List<Long>) = withContext(Dispatchers.IO) {
        if (deviceIds.isEmpty() || !DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext
        try {
            for (id in deviceIds) {
                context.contentResolver.delete(
                    Telephony.Sms.CONTENT_URI,
                    "${Telephony.Sms._ID} = ?",
                    arrayOf(id.toString())
                )
            }
        } catch (_: Exception) {
        }
    }

    suspend fun markAddressReadInSystem(
        addresses: List<String>,
        deviceIds: List<Long> = emptyList()
    ) = withContext(Dispatchers.IO) {
        if ((addresses.isEmpty() && deviceIds.isEmpty()) || !DefaultSmsHelper.isDefaultSmsApp(context)) {
            return@withContext
        }
        try {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            for (chunk in deviceIds.distinct().chunked(100)) {
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                context.contentResolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms._ID} IN ($placeholders) AND ${Telephony.Sms.READ} = 0",
                    args
                )
            }
            val expandedAddresses = LinkedHashSet<String>()
            for (raw in addresses) {
                val clean = raw.trim()
                if (clean.isBlank()) continue
                expandedAddresses.add(clean)
                val digits = clean.filter { it.isDigit() }
                if (digits.length == 10 && digits.startsWith("9")) {
                    expandedAddresses.add("0$digits")
                    expandedAddresses.add("+98$digits")
                    expandedAddresses.add("98$digits")
                } else if (digits.length == 11 && digits.startsWith("09")) {
                    val tail = digits.drop(1)
                    expandedAddresses.add(digits)
                    expandedAddresses.add("+98$tail")
                    expandedAddresses.add("98$tail")
                } else if (digits.length == 12 && digits.startsWith("989")) {
                    val tail = digits.drop(2)
                    expandedAddresses.add("0$tail")
                    expandedAddresses.add("+$digits")
                    expandedAddresses.add(digits)
                } else if (digits.length == 14 && digits.startsWith("00989")) {
                    val tail = digits.drop(4)
                    expandedAddresses.add("0$tail")
                    expandedAddresses.add("+98$tail")
                    expandedAddresses.add("98$tail")
                }
            }
            for (addr in expandedAddresses) {
                context.contentResolver.update(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    values,
                    "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0",
                    arrayOf(addr)
                )
            }
        } catch (_: Exception) {
        }
    }
}
