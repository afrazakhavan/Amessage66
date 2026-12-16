package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.ClassificationSource
import com.example.data.model.ScheduledSmsStatus
import com.example.data.model.SenderRuleType
import com.example.data.model.SmsCategory

@Immutable
@Entity(
    tableName = "sms_messages",
    indices = [
        Index(value = ["isDeleted", "isAd", "timestamp"]),
        Index(value = ["isDeleted", "isAd", "categoryName", "timestamp"]),
        Index(value = ["normalizedSender", "timestamp"]),
        Index(value = ["normalizedSender", "isDeleted", "timestamp"]),
        Index(value = ["normalizedSender", "isDeleted", "isAd", "isRead", "isOutgoing"]),
        Index(value = ["isDeleted", "isAd", "isPinned", "timestamp"]),
        Index(value = ["isDeleted", "isSuspicious", "timestamp"]),
        Index(value = ["isDeleted", "isArchived", "isAd", "timestamp"]),
        Index(value = ["isDeleted", "isArchived", "isAd", "normalizedSender", "timestamp"]),
        Index(value = ["isDeleted", "isAd", "normalizedSender", "adMarkedAt", "timestamp"]),
        Index(value = ["deviceSmsId", "isMms"])
    ]
)
data class SmsEntity(
    @PrimaryKey val id: String,
    val deviceSmsId: Long?,
    val sender: String,
    val normalizedSender: String,
    val contactName: String? = null,
    val isContact: Boolean = false,
    val body: String,
    val timestamp: Long,
    val isAd: Boolean,
    val categoryName: String,
    val confidence: Int,
    val adScore: Int,
    val sourceName: String,
    val triggersJoined: String,
    val reasonFa: String,
    val extractedOtp: String?,
    val needsAiReview: Boolean,
    val userCorrected: Boolean = false,
    val isRead: Boolean = false,
    val isOutgoing: Boolean = false,
    val deliveryStatus: String = "",
    val isPinned: Boolean = false,
    val groupId: String? = null,
    val groupName: String? = null,
    val noteText: String? = null,
    val isChatPinned: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val bankNameFa: String? = null,
    val billTypeFa: String? = null,
    val isSuspicious: Boolean = false,
    val scamWarningFa: String? = null,
    val isMms: Boolean = false,
    val mmsSubject: String? = null,
    val attachmentUri: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentName: String? = null,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val noteTagColor: String? = null,
    val simSlot: Int = 0,
    val carrierNameFa: String? = null,
    val isUrgent: Boolean = false,
    val urgencyReasonFa: String? = null,
    val adMarkedAt: Long? = null
) {
    val displayTitle: String
        get() = contactName?.takeIf { it.isNotBlank() } ?: sender

    val category: SmsCategory
        get() = SmsCategory.fromNameOrDefault(categoryName)

    val source: ClassificationSource
        get() = ClassificationSource.entries.firstOrNull { it.name == sourceName }
            ?: ClassificationSource.OFFLINE_HEURISTIC

    val triggers: List<String>
        get() = if (triggersJoined.isBlank()) emptyList() else triggersJoined.split("||")

    val hasNote: Boolean
        get() = !noteText.isNullOrBlank()

    val noteTagEnum: com.example.data.model.NoteTagColor?
        get() = com.example.data.model.NoteTagColor.fromKeyOrNull(noteTagColor)
}

@Immutable
@Entity(tableName = "sender_rules")
data class SenderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val value: String,
    val normalizedValue: String,
    val ruleTypeName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isEnabled: Boolean = true,
    val serverRuleId: Long? = null,
    val origin: String = "USER"
) {
    val ruleType: SenderRuleType
        get() = SenderRuleType.entries.firstOrNull { it.name == ruleTypeName }
            ?: SenderRuleType.BLACKLIST
}

@Immutable
@Entity(tableName = "favorite_senders")
data class FavoriteSenderEntity(
    @PrimaryKey val normalizedSender: String,
    val senderAddress: String,
    val displayTitle: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "sender_sim_prefs")
data class SenderSimPreferenceEntity(
    @PrimaryKey val normalizedSender: String,
    val simSlot: Int // 0 = follow app default, 1 = SIM 1, 2 = SIM 2
)

@Immutable
@Entity(
    tableName = "spam_reports",
    indices = [
        Index(value = ["syncStatus", "createdAt"]),
        Index(value = ["normalizedSender"])
    ]
)
data class SpamReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: String = "",
    val sender: String,
    val normalizedSender: String,
    val sampleBody: String,
    val originalCategory: String,
    val reportReasonFa: String = "تبلیغات متفرقه / دسته‌بندی اشتباه",
    val syncStatus: String = "PENDING",
    val serverResponseCode: Int? = null,
    val lastError: String? = null,
    val attemptCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val syncedAt: Long? = null
)

@Immutable
@Entity(
    tableName = "scheduled_sms",
    indices = [
        Index(value = ["status", "scheduledAt"]),
        Index(value = ["normalizedSender", "status", "scheduledAt"])
    ]
)
data class ScheduledSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipientsJoined: String,
    val normalizedSender: String,
    val displayTitle: String,
    val groupName: String? = null,
    val isGroup: Boolean = false,
    val body: String,
    val simSlot: Int = 0,
    val scheduledAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = ScheduledSmsStatus.PENDING.name,
    val errorMessage: String? = null,
    val sentAt: Long? = null
) {
    val recipientsList: List<String>
        get() = recipientsJoined.split("||").map { it.trim() }.filter { it.isNotEmpty() }

    val statusEnum: ScheduledSmsStatus
        get() = ScheduledSmsStatus.fromNameOrDefault(status)
}
