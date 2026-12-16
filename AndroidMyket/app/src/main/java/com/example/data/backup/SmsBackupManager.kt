package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.local.FavoriteSenderEntity
import com.example.data.local.SenderRuleEntity
import com.example.data.local.SenderSimPreferenceEntity
import com.example.data.local.SmsDao
import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.BackupSelectionOptions
import com.example.data.model.NoteTagColor
import com.example.security.SecurityLockHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupProgress(
    val processed: Int,
    val total: Int,
    val stageFa: String
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    val percent: Int
        get() = (fraction * 100).toInt().coerceIn(0, 100)
}

data class BackupSummaryResult(
    val messagesCount: Int,
    val rulesCount: Int,
    val favoritesCount: Int,
    val quickRepliesCount: Int = 0,
    val includesSettings: Boolean = false
)

data class BackupFileItem(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val messagesCount: Int? = null,
    val rulesCount: Int? = null,
    val favoritesCount: Int? = null,
    val isEncrypted: Boolean = false,
    val includesSettings: Boolean = false
)

data class BackupExportOutcome(
    val summary: BackupSummaryResult,
    val managedFile: BackupFileItem? = null
)

class SmsBackupManager(
    private val context: Context,
    private val smsDao: SmsDao,
    private val prefsRepo: UserPreferencesRepository? = null
) {
    companion object {
        private const val BACKUP_FORMAT_V1 = "separe_payamak_backup_v1"
        private const val BACKUP_FORMAT_V2 = "separe_payamak_backup_v2"
        private const val BACKUPS_DIR_NAME = "backups"
        private const val META_SUFFIX = ".meta"
        private const val MAX_JSON_BYTES = 30 * 1024 * 1024 // 30 MB guard
        private const val MAX_IMPORT_MESSAGES = 50_000
    }

    private fun backupsDirectory(): File {
        return File(context.filesDir, BACKUPS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    private fun resolveSafeBackupFile(filePath: String): File? {
        return runCatching {
            val dirCanonical = backupsDirectory().canonicalFile
            val target = File(filePath).canonicalFile
            if (target.parentFile == dirCanonical && target.isFile) target else null
        }.getOrNull()
    }

    fun getShareableBackupFile(filePath: String): File? {
        return resolveSafeBackupFile(filePath)?.takeIf { it.isFile && it.canRead() }
    }

    private fun metaFileFor(backupFile: File): File {
        return File(backupFile.parentFile, "${backupFile.name}$META_SUFFIX")
    }

    private data class SidecarMetaInfo(
        val messagesCount: Int?,
        val rulesCount: Int?,
        val favoritesCount: Int?,
        val isEncrypted: Boolean,
        val includesSettings: Boolean
    )

    private fun writeSidecarMeta(
        backupFile: File,
        exportedAt: Long,
        summary: BackupSummaryResult,
        isEncrypted: Boolean
    ) {
        runCatching {
            val metaObj = JSONObject().apply {
                put("exportedAt", exportedAt)
                put("messagesCount", summary.messagesCount)
                put("rulesCount", summary.rulesCount)
                put("favoritesCount", summary.favoritesCount)
                put("quickRepliesCount", summary.quickRepliesCount)
                put("includesSettings", summary.includesSettings)
                put("isEncrypted", isEncrypted)
                put("format", BACKUP_FORMAT_V2)
            }
            metaFileFor(backupFile).writeText(metaObj.toString(), Charsets.UTF_8)
        }
    }

    private fun readSidecarOrHeaderCounts(backupFile: File): SidecarMetaInfo {
        val meta = metaFileFor(backupFile)
        if (meta.isFile) {
            val parsed = runCatching {
                val obj = JSONObject(meta.readText(Charsets.UTF_8))
                SidecarMetaInfo(
                    messagesCount = obj.optInt("messagesCount", -1).takeIf { it >= 0 },
                    rulesCount = obj.optInt("rulesCount", -1).takeIf { it >= 0 },
                    favoritesCount = obj.optInt("favoritesCount", -1).takeIf { it >= 0 },
                    isEncrypted = obj.optBoolean("isEncrypted", false),
                    includesSettings = obj.optBoolean("includesSettings", false)
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }

        if (backupFile.length() > MAX_JSON_BYTES) {
            return SidecarMetaInfo(null, null, null, isEncrypted = false, includesSettings = false)
        }

        return runCatching {
            val rawText = backupFile.readText(Charsets.UTF_8)
            val root = JSONObject(rawText)
            val fmt = root.optString("format")
            when {
                SecurityLockHelper.isEncryptedBackupJson(rawText) -> {
                    val m = root.optJSONObject("meta")
                    val msgs = m?.optInt("messagesCount", -1)?.takeIf { it >= 0 }
                    val rules = m?.optInt("rulesCount", -1)?.takeIf { it >= 0 }
                    val favs = m?.optInt("favoritesCount", -1)?.takeIf { it >= 0 }
                    val qr = m?.optInt("quickRepliesCount", 0)?.coerceAtLeast(0) ?: 0
                    val incSettings = m?.optBoolean("includesSettings", false) ?: false
                    val exportedAt = root.optLong("exportedAt", backupFile.lastModified())
                    if (msgs != null) {
                        writeSidecarMeta(
                            backupFile,
                            exportedAt,
                            BackupSummaryResult(msgs, rules ?: 0, favs ?: 0, qr, incSettings),
                            isEncrypted = true
                        )
                    }
                    SidecarMetaInfo(msgs, rules, favs, isEncrypted = true, includesSettings = incSettings)
                }
                fmt == BACKUP_FORMAT_V1 || fmt == BACKUP_FORMAT_V2 -> {
                    val msgs = root.optJSONArray("messages")?.length() ?: 0
                    val rules = root.optJSONArray("rules")?.length() ?: 0
                    val favs = root.optJSONArray("favorites")?.length() ?: 0
                    val hasSettings = root.has("settings")
                    val qrCount = root.optJSONArray("quickReplies")?.length() ?: 0
                    val exportedAt = root.optLong("exportedAt", backupFile.lastModified())
                    writeSidecarMeta(
                        backupFile,
                        exportedAt,
                        BackupSummaryResult(msgs, rules, favs, qrCount, hasSettings),
                        isEncrypted = false
                    )
                    SidecarMetaInfo(msgs, rules, favs, isEncrypted = false, includesSettings = hasSettings)
                }
                else -> SidecarMetaInfo(null, null, null, isEncrypted = false, includesSettings = false)
            }
        }.getOrDefault(SidecarMetaInfo(null, null, null, isEncrypted = false, includesSettings = false))
    }

    private suspend fun buildBackupPayload(
        exportedAt: Long,
        selection: BackupSelectionOptions = BackupSelectionOptions(),
        onProgress: (BackupProgress) -> Unit
    ): Pair<String, BackupSummaryResult> {
        onProgress(BackupProgress(0, 100, "در حال جمع‌آوری داده‌های انتخاب‌شده..."))
        val messages = if (selection.includeMessages) smsDao.getAllActiveMessagesOnce() else emptyList()
        val rules = if (selection.includeRules) smsDao.getRulesOnce() else emptyList()
        val favorites = if (selection.includeFavorites) smsDao.getFavoriteSendersOnce() else emptyList()
        val simPrefs = if (selection.includeSimPrefs) smsDao.getSenderSimPrefsOnce() else emptyList()

        val total = (messages.size + rules.size + favorites.size + simPrefs.size).coerceAtLeast(1)
        var processed = 0

        val messagesArray = JSONArray()
        for (msg in messages) {
            messagesArray.put(
                JSONObject().apply {
                    put("id", msg.id)
                    if (msg.deviceSmsId != null) put("deviceSmsId", msg.deviceSmsId)
                    put("sender", msg.sender)
                    put("normalizedSender", msg.normalizedSender)
                    if (msg.contactName != null) put("contactName", msg.contactName)
                    put("isContact", msg.isContact)
                    put("body", msg.body)
                    put("timestamp", msg.timestamp)
                    put("isAd", msg.isAd)
                    put("categoryName", msg.categoryName)
                    put("confidence", msg.confidence)
                    put("adScore", msg.adScore)
                    put("sourceName", msg.sourceName)
                    put("triggersJoined", msg.triggersJoined)
                    put("reasonFa", msg.reasonFa)
                    if (msg.extractedOtp != null) put("extractedOtp", msg.extractedOtp)
                    put("needsAiReview", msg.needsAiReview)
                    put("userCorrected", msg.userCorrected)
                    put("isRead", msg.isRead)
                    put("isOutgoing", msg.isOutgoing)
                    put("deliveryStatus", msg.deliveryStatus)
                    put("isPinned", msg.isPinned)
                    if (msg.groupId != null) put("groupId", msg.groupId)
                    if (msg.groupName != null) put("groupName", msg.groupName)
                    if (msg.noteText != null) put("noteText", msg.noteText)
                    put("isChatPinned", msg.isChatPinned)
                    if (msg.bankNameFa != null) put("bankNameFa", msg.bankNameFa)
                    if (msg.billTypeFa != null) put("billTypeFa", msg.billTypeFa)
                    put("isSuspicious", msg.isSuspicious)
                    if (msg.scamWarningFa != null) put("scamWarningFa", msg.scamWarningFa)
                    put("isMms", msg.isMms)
                    if (msg.mmsSubject != null) put("mmsSubject", msg.mmsSubject)
                    if (msg.attachmentUri != null) put("attachmentUri", msg.attachmentUri)
                    if (msg.attachmentMimeType != null) put("attachmentMimeType", msg.attachmentMimeType)
                    if (msg.attachmentName != null) put("attachmentName", msg.attachmentName)
                    put("isArchived", msg.isArchived)
                    if (msg.archivedAt != null) put("archivedAt", msg.archivedAt)
                    if (msg.noteTagColor != null) put("noteTagColor", msg.noteTagColor)
                    put("simSlot", msg.simSlot)
                    if (msg.carrierNameFa != null) put("carrierNameFa", msg.carrierNameFa)
                    put("isUrgent", msg.isUrgent)
                    if (msg.urgencyReasonFa != null) put("urgencyReasonFa", msg.urgencyReasonFa)
                }
            )
            processed++
            if (processed % 50 == 0 || processed == messages.size) {
                onProgress(
                    BackupProgress(
                        processed = processed,
                        total = total,
                        stageFa = "در حال آماده‌سازی پیامک‌ها (${processed} از ${messages.size})..."
                    )
                )
                yield()
            }
        }

        val rulesArray = JSONArray()
        for (rule in rules) {
            rulesArray.put(
                JSONObject().apply {
                    put("value", rule.value)
                    put("normalizedValue", rule.normalizedValue)
                    put("ruleTypeName", rule.ruleTypeName)
                    put("createdAt", rule.createdAt)
                    put("isEnabled", rule.isEnabled)
                    put("origin", rule.origin)
                }
            )
            processed++
        }

        val favArray = JSONArray()
        for (fav in favorites) {
            favArray.put(
                JSONObject().apply {
                    put("normalizedSender", fav.normalizedSender)
                    put("senderAddress", fav.senderAddress)
                    put("displayTitle", fav.displayTitle)
                    put("addedAt", fav.addedAt)
                }
            )
            processed++
        }

        val simArray = JSONArray()
        for (pref in simPrefs) {
            simArray.put(
                JSONObject().apply {
                    put("normalizedSender", pref.normalizedSender)
                    put("simSlot", pref.simSlot)
                }
            )
            processed++
        }

        val settingsObj = if (selection.includeSettings) prefsRepo?.exportSettingsToJson() else null
        val quickReplyItems = if (selection.includeQuickReplies && prefsRepo != null) {
            prefsRepo.settingsFlow.first().quickReplyItems
        } else {
            emptyList()
        }
        val quickRepliesArray = if (selection.includeQuickReplies && prefsRepo != null) {
            JSONArray(UserPreferencesRepository.encodeQuickReplyItems(quickReplyItems))
        } else {
            null
        }

        onProgress(BackupProgress(total, total, "در حال ذخیره فایل پشتیبان..."))
        val root = JSONObject().apply {
            put("format", BACKUP_FORMAT_V2)
            put("exportedAt", exportedAt)
            put("messages", messagesArray)
            put("rules", rulesArray)
            put("favorites", favArray)
            put("simPrefs", simArray)
            if (settingsObj != null) put("settings", settingsObj)
            if (quickRepliesArray != null) put("quickReplies", quickRepliesArray)
        }
        val summary = BackupSummaryResult(
            messagesCount = messages.size,
            rulesCount = rules.size,
            favoritesCount = favorites.size,
            quickRepliesCount = quickReplyItems.size,
            includesSettings = settingsObj != null
        )
        return root.toString() to summary
    }

    private fun maybeEncryptPayload(
        payloadJson: String,
        summary: BackupSummaryResult,
        password: String?
    ): Pair<String, Boolean> {
        val cleanPwd = password?.takeIf { it.isNotBlank() } ?: return payloadJson to false
        val metaObj = JSONObject().apply {
            put("messagesCount", summary.messagesCount)
            put("rulesCount", summary.rulesCount)
            put("favoritesCount", summary.favoritesCount)
            put("quickRepliesCount", summary.quickRepliesCount)
            put("includesSettings", summary.includesSettings)
        }
        return SecurityLockHelper.encryptBackupJson(payloadJson, cleanPwd, metaObj) to true
    }

    private fun writeVaultBackupFile(
        exportedAt: Long,
        finalText: String,
        summary: BackupSummaryResult,
        isEncrypted: Boolean
    ): BackupFileItem {
        val dir = backupsDirectory()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(exportedAt))
        val suffix = (exportedAt % 1000L).toString().padStart(3, '0')
        var target = File(dir, "separe_payamak_${stamp}_$suffix.json")
        var counter = 1
        while (target.exists()) {
            target = File(dir, "separe_payamak_${stamp}_${suffix}_$counter.json")
            counter++
        }
        val tmpFile = File(dir, "${target.name}.tmp")
        BufferedWriter(OutputStreamWriter(FileOutputStream(tmpFile), Charsets.UTF_8)).use { writer ->
            writer.write(finalText)
        }
        if (!tmpFile.renameTo(target)) {
            tmpFile.copyTo(target, overwrite = true)
            tmpFile.delete()
        }
        target.setLastModified(exportedAt)
        writeSidecarMeta(target, exportedAt, summary, isEncrypted)
        return BackupFileItem(
            fileName = target.name,
            filePath = target.absolutePath,
            sizeBytes = target.length(),
            lastModifiedMillis = target.lastModified(),
            messagesCount = summary.messagesCount,
            rulesCount = summary.rulesCount,
            favoritesCount = summary.favoritesCount,
            isEncrypted = isEncrypted,
            includesSettings = summary.includesSettings
        )
    }

    suspend fun createManagedBackup(
        password: String? = null,
        selection: BackupSelectionOptions = BackupSelectionOptions(),
        onProgress: (BackupProgress) -> Unit
    ): Result<Pair<BackupFileItem, BackupSummaryResult>> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val (payloadJson, summary) = buildBackupPayload(now, selection, onProgress)
            val (finalText, isEncrypted) = maybeEncryptPayload(payloadJson, summary, password)
            val fileItem = writeVaultBackupFile(now, finalText, summary, isEncrypted)
            Result.success(fileItem to summary)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در تهیه نسخه پشتیبان."))
        }
    }

    suspend fun exportToUri(
        uri: Uri,
        password: String? = null,
        selection: BackupSelectionOptions = BackupSelectionOptions(),
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupExportOutcome> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val (payloadJson, summary) = buildBackupPayload(now, selection, onProgress)
            val (finalText, isEncrypted) = maybeEncryptPayload(payloadJson, summary, password)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8)).use { writer ->
                    writer.write(finalText)
                }
            } ?: return@withContext Result.failure(IllegalStateException("دسترسی نوشتن در فایل پشتیبان برقرار نشد."))

            // Keep a local managed copy so every exported backup also appears in the managed list and is immediately shareable
            val managedCopy = runCatching { writeVaultBackupFile(now, finalText, summary, isEncrypted) }.getOrNull()

            Result.success(BackupExportOutcome(summary = summary, managedFile = managedCopy))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در تهیه نسخه پشتیبان."))
        }
    }

    suspend fun copyBackupFileToUri(
        filePath: String,
        destUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val source = resolveSafeBackupFile(filePath)
                ?: return@withContext Result.failure(IllegalArgumentException("فایل پشتیبان یافت نشد."))
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(source).use { input ->
                    input.copyTo(out)
                }
            } ?: return@withContext Result.failure(IllegalStateException("دسترسی نوشتن در مسیر انتخابی برقرار نشد."))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در ذخیره نسخه پشتیبان."))
        }
    }

    suspend fun listManagedBackups(): List<BackupFileItem> = withContext(Dispatchers.IO) {
        val dir = backupsDirectory()
        val files = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".json", ignoreCase = true)
        } ?: return@withContext emptyList()

        files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val meta = readSidecarOrHeaderCounts(file)
                BackupFileItem(
                    fileName = file.name,
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    lastModifiedMillis = file.lastModified(),
                    messagesCount = meta.messagesCount,
                    rulesCount = meta.rulesCount,
                    favoritesCount = meta.favoritesCount,
                    isEncrypted = meta.isEncrypted,
                    includesSettings = meta.includesSettings
                )
            }
    }

    suspend fun deleteBackupFiles(filePaths: List<String>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (path in filePaths) {
            val safeFile = resolveSafeBackupFile(path) ?: continue
            val metaFile = metaFileFor(safeFile)
            if (safeFile.delete()) {
                deleted++
                if (metaFile.exists()) {
                    metaFile.delete()
                }
            }
        }
        deleted
    }

    suspend fun restoreFromFile(
        filePath: String,
        password: String? = null,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryResult> = withContext(Dispatchers.IO) {
        try {
            val safeFile = resolveSafeBackupFile(filePath)
                ?: return@withContext Result.failure(IllegalArgumentException("فایل پشتیبان انتخاب‌شده یافت نشد."))
            FileInputStream(safeFile).use { input ->
                importFromStream(input, password, onProgress)
            }
        } catch (e: SecurityLockHelper.BackupPasswordRequiredException) {
            Result.failure(e)
        } catch (e: SecurityLockHelper.BackupWrongPasswordException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در بازیابی فایل پشتیبان."))
        }
    }

    suspend fun importFromUri(
        uri: Uri,
        password: String? = null,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryResult> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                importFromStream(input, password, onProgress)
            } ?: Result.failure(IllegalStateException("باز کردن فایل پشتیبان ممکن نشد."))
        } catch (e: SecurityLockHelper.BackupPasswordRequiredException) {
            Result.failure(e)
        } catch (e: SecurityLockHelper.BackupWrongPasswordException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "خطا در بازیابی فایل پشتیبان."))
        }
    }

    private suspend fun importFromStream(
        input: InputStream,
        password: String?,
        onProgress: (BackupProgress) -> Unit
    ): Result<BackupSummaryResult> {
        onProgress(BackupProgress(0, 100, "در حال خواندن فایل پشتیبان..."))
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            val buf = CharArray(8192)
            var totalChars = 0
            while (true) {
                val read = reader.read(buf)
                if (read < 0) break
                totalChars += read
                if (totalChars > MAX_JSON_BYTES) {
                    return Result.failure(
                        IllegalArgumentException("حجم فایل پشتیبان بیش از حد مجاز است.")
                    )
                }
                sb.append(buf, 0, read)
            }
        }
        val rawText = sb.toString()
        val decryptedJson = if (SecurityLockHelper.isEncryptedBackupJson(rawText)) {
            onProgress(BackupProgress(10, 100, "در حال رمزگشایی فایل پشتیبان..."))
            SecurityLockHelper.decryptBackupJson(rawText, password)
        } else {
            rawText
        }

        val root = JSONObject(decryptedJson)
        val fmt = root.optString("format")
        if (fmt != BACKUP_FORMAT_V1 && fmt != BACKUP_FORMAT_V2) {
            return Result.failure(
                IllegalArgumentException("فرمت این فایل با پشتیبان سپر پیامک سازگار نیست.")
            )
        }

        val messagesArray = root.optJSONArray("messages") ?: JSONArray()
        if (messagesArray.length() > MAX_IMPORT_MESSAGES) {
            return Result.failure(
                IllegalArgumentException("تعداد پیامک‌های فایل پشتیبان بیش از سقف مجاز است.")
            )
        }
        val rulesArray = root.optJSONArray("rules") ?: JSONArray()
        val favArray = root.optJSONArray("favorites") ?: JSONArray()
        val simArray = root.optJSONArray("simPrefs") ?: JSONArray()
        val rulesCountBounded = rulesArray.length().coerceAtMost(2000)
        val favCountBounded = favArray.length().coerceAtMost(2000)
        val simCountBounded = simArray.length().coerceAtMost(2000)

        val total = (messagesArray.length() + rulesCountBounded + favCountBounded + simCountBounded)
            .coerceAtLeast(1)
        var processed = 0

        val messageBuffer = ArrayList<SmsEntity>(100)
        for (i in 0 until messagesArray.length()) {
            val obj = messagesArray.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() }?.take(120) ?: continue
            val sender = obj.optString("sender").takeIf { it.isNotBlank() }?.take(120) ?: continue
            val normSender = obj.optString("normalizedSender").ifBlank { sender }.take(120)

            val safeCategory = com.example.data.model.SmsCategory
                .fromNameOrDefault(obj.optString("categoryName", "PERSONAL")).name
            val safeSource = com.example.data.model.ClassificationSource.entries
                .firstOrNull { it.name == obj.optString("sourceName") }?.name
                ?: com.example.data.model.ClassificationSource.OFFLINE_HEURISTIC.name
            val safeNote = obj.optString("noteText").trim().take(400).takeIf { it.isNotEmpty() }
            val safeAttachmentUri = obj.optString("attachmentUri")
                .trim()
                .take(300)
                .takeIf { it.startsWith("content://", ignoreCase = true) }

            messageBuffer.add(
                SmsEntity(
                    id = id,
                    deviceSmsId = if (!obj.isNull("deviceSmsId")) obj.optLong("deviceSmsId") else null,
                    sender = sender,
                    normalizedSender = normSender,
                    contactName = obj.optString("contactName").takeIf { it.isNotBlank() }?.take(160),
                    isContact = obj.optBoolean("isContact", false),
                    body = obj.optString("body").take(10_000),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isAd = obj.optBoolean("isAd", false),
                    categoryName = safeCategory,
                    confidence = obj.optInt("confidence", 80).coerceIn(0, 100),
                    adScore = obj.optInt("adScore", 0),
                    sourceName = safeSource,
                    triggersJoined = obj.optString("triggersJoined", "").take(2_000),
                    reasonFa = obj.optString("reasonFa", "").take(1_000),
                    extractedOtp = obj.optString("extractedOtp").takeIf { it.isNotBlank() }?.take(16),
                    needsAiReview = obj.optBoolean("needsAiReview", false),
                    userCorrected = obj.optBoolean("userCorrected", false),
                    isRead = obj.optBoolean("isRead", true),
                    isOutgoing = obj.optBoolean("isOutgoing", false),
                    deliveryStatus = obj.optString("deliveryStatus", "").take(100),
                    isPinned = obj.optBoolean("isPinned", false),
                    groupId = obj.optString("groupId").takeIf { it.isNotBlank() }?.take(100),
                    groupName = obj.optString("groupName").takeIf { it.isNotBlank() }?.take(120),
                    noteText = safeNote,
                    isChatPinned = obj.optBoolean("isChatPinned", false),
                    isDeleted = false,
                    deletedAt = null,
                    bankNameFa = obj.optString("bankNameFa").takeIf { it.isNotBlank() }?.take(60),
                    billTypeFa = obj.optString("billTypeFa").takeIf { it.isNotBlank() }?.take(60),
                    isSuspicious = obj.optBoolean("isSuspicious", false),
                    scamWarningFa = obj.optString("scamWarningFa").takeIf { it.isNotBlank() }?.take(300),
                    isMms = obj.optBoolean("isMms", false),
                    mmsSubject = obj.optString("mmsSubject").takeIf { it.isNotBlank() }?.take(200),
                    attachmentUri = safeAttachmentUri,
                    attachmentMimeType = obj.optString("attachmentMimeType").takeIf { it.isNotBlank() }?.take(120),
                    attachmentName = obj.optString("attachmentName").takeIf { it.isNotBlank() }?.take(160),
                    isArchived = obj.optBoolean("isArchived", false),
                    archivedAt = if (!obj.isNull("archivedAt")) obj.optLong("archivedAt") else null,
                    noteTagColor = NoteTagColor.fromKeyOrNull(obj.optString("noteTagColor"))?.key,
                    simSlot = obj.optInt("simSlot", 0).coerceIn(0, 2),
                    carrierNameFa = obj.optString("carrierNameFa").takeIf { it.isNotBlank() }?.take(48),
                    isUrgent = obj.optBoolean("isUrgent", false),
                    urgencyReasonFa = obj.optString("urgencyReasonFa").takeIf { it.isNotBlank() }?.take(120)
                )
            )
            processed++
            if (messageBuffer.size >= 100) {
                smsDao.upsertMessages(messageBuffer.toList())
                messageBuffer.clear()
                onProgress(
                    BackupProgress(
                        processed = processed,
                        total = total,
                        stageFa = "در حال بازیابی پیامک‌ها (${processed} از ${messagesArray.length()})..."
                    )
                )
                yield()
            }
        }
        if (messageBuffer.isNotEmpty()) {
            smsDao.upsertMessages(messageBuffer.toList())
            messageBuffer.clear()
        }

        onProgress(BackupProgress(processed, total, "در حال بازیابی قوانین، علاقه‌مندی‌ها و سیم‌کارت..."))

        val existingRules = smsDao.getRulesOnce()
            .map { "${it.ruleTypeName}:${it.normalizedValue}" }
            .toHashSet()
        val rulesToInsert = mutableListOf<SenderRuleEntity>()
        for (i in 0 until rulesCountBounded) {
            val obj = rulesArray.optJSONObject(i) ?: continue
            val value = obj.optString("value").trim().take(120).takeIf { it.isNotBlank() } ?: continue
            val normVal = obj.optString("normalizedValue").trim().take(120).ifBlank { value }
            val rawTypeName = obj.optString("ruleTypeName", "BLACKLIST")
            val typeName = com.example.data.model.SenderRuleType.entries
                .firstOrNull { it.name == rawTypeName }?.name
                ?: com.example.data.model.SenderRuleType.BLACKLIST.name
            if (existingRules.add("$typeName:$normVal")) {
                rulesToInsert.add(
                    SenderRuleEntity(
                        value = value,
                        normalizedValue = normVal,
                        ruleTypeName = typeName,
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        origin = obj.optString("origin", "USER").ifBlank { "USER" }
                    )
                )
            }
            processed++
        }
        if (rulesToInsert.isNotEmpty()) {
            smsDao.insertRules(rulesToInsert)
        }

        val favList = mutableListOf<FavoriteSenderEntity>()
        for (i in 0 until favCountBounded) {
            val obj = favArray.optJSONObject(i) ?: continue
            val norm = obj.optString("normalizedSender").takeIf { it.isNotBlank() }?.take(120) ?: continue
            favList.add(
                FavoriteSenderEntity(
                    normalizedSender = norm,
                    senderAddress = obj.optString("senderAddress", norm).take(120),
                    displayTitle = obj.optString("displayTitle", norm).take(160),
                    addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                )
            )
            processed++
        }
        if (favList.isNotEmpty()) {
            smsDao.insertFavoriteSenders(favList)
        }

        val simList = mutableListOf<SenderSimPreferenceEntity>()
        for (i in 0 until simCountBounded) {
            val obj = simArray.optJSONObject(i) ?: continue
            val norm = obj.optString("normalizedSender").takeIf { it.isNotBlank() }?.take(120) ?: continue
            val slot = obj.optInt("simSlot", 0).coerceIn(0, 2)
            if (slot in 1..2) {
                simList.add(SenderSimPreferenceEntity(norm, slot))
            }
            processed++
        }
        if (simList.isNotEmpty()) {
            smsDao.upsertSenderSimPrefs(simList)
        }

        val settingsObj = root.optJSONObject("settings")
        val quickRepliesFallback = root.optJSONArray("quickReplies")
        if (prefsRepo != null && (settingsObj != null || quickRepliesFallback != null)) {
            prefsRepo.importSettingsFromJson(settingsObj, quickRepliesFallback)
        }
        val restoredQuickRepliesCount = settingsObj?.optJSONArray("quickReplyItems")?.length()
            ?: quickRepliesFallback?.length()
            ?: 0

        onProgress(BackupProgress(total, total, "بازیابی با موفقیت کامل شد"))
        return Result.success(
            BackupSummaryResult(
                messagesCount = messagesArray.length(),
                rulesCount = rulesToInsert.size,
                favoritesCount = favList.size,
                quickRepliesCount = restoredQuickRepliesCount,
                includesSettings = settingsObj != null
            )
        )
    }
}
