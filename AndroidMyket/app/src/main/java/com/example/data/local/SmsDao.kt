package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class DbStatsSnapshot(
    val totalMessages: Int = 0,
    val cleanCount: Int = 0,
    val blockedAdsCount: Int = 0,
    val unreadCleanCount: Int = 0,
    val contactsMessagesCount: Int = 0,
    val nonContactsMessagesCount: Int = 0,
    val bankCount: Int = 0,
    val otpCount: Int = 0,
    val billsCount: Int = 0,
    val serviceCount: Int = 0,
    val outgoingCount: Int = 0,
    val aiClassifiedCount: Int = 0,
    val totalThreadsCount: Int = 0,
    val contactThreadsCount: Int = 0,
    val nonContactThreadsCount: Int = 0,
    val bankThreadsCount: Int = 0,
    val favoritesCount: Int = 0,
    val unreadContactsCount: Int = 0,
    val unreadNonContactsCount: Int = 0,
    val unreadBankCount: Int = 0,
    val unreadOtpCount: Int = 0,
    val unreadBillsCount: Int = 0,
    val unreadServiceCount: Int = 0,
    val unreadFavoritesCount: Int = 0,
    val scamWarningCount: Int = 0,
    val unreadScamCount: Int = 0,
    val trashCount: Int = 0,
    val otpThreadsCount: Int = 0,
    val billsThreadsCount: Int = 0,
    val serviceThreadsCount: Int = 0,
    val suspiciousThreadsCount: Int = 0,
    val blockedThreadsCount: Int = 0,
    val mmsCount: Int = 0,
    val notedCount: Int = 0,
    val archivedThreadsCount: Int = 0,
    val urgentCount: Int = 0,
    val trashThreadsCount: Int = 0,
    val totalThreadsWithAdsCount: Int = 0,
    val unreadWithAdsCount: Int = 0
)

@Immutable
data class TopSpamSenderStat(
    val normalizedSender: String,
    val displayTitle: String,
    val blockedCount: Int,
    val latestTimestamp: Long
)

@Immutable
data class TopBlockedReasonStat(
    val reasonFa: String,
    val blockedCount: Int,
    val latestTimestamp: Long
)

data class ReportsAggregateCounts(
    val todayBlockedCount: Int = 0,
    val todayCleanCount: Int = 0,
    val weekBlockedCount: Int = 0,
    val weekCleanCount: Int = 0,
    val monthBlockedCount: Int = 0,
    val monthCleanCount: Int = 0,
    val userRuleClassifiedCount: Int = 0,
    val offlineHeuristicCount: Int = 0
)

data class RuleTypeCounts(
    val whitelistRuleCount: Int = 0,
    val blacklistRuleCount: Int = 0,
    val keywordRuleCount: Int = 0
)

@Dao
interface SmsDao {

    // تک‌پاس: همه شمارش‌های گفتگو با COUNT(DISTINCT CASE...) در همان یک اسکن محاسبه می‌شوند؛
    // قبلاً ~۱۲ زیرکوئری مرتبط یعنی ~۱۲ اسکن کامل جدول بود و در باز شدن برنامه (پس از روزها استفاده به‌عنوان اپ پیش‌فرض پیامک) چند ثانیه هنگ می‌ساخت.
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 THEN 1 ELSE 0 END), 0) AS totalMessages,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 THEN 1 ELSE 0 END), 0) AS cleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 1 THEN 1 ELSE 0 END), 0) AS blockedAdsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadCleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN 1 ELSE 0 END), 0) AS contactsMessagesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN 1 ELSE 0 END), 0) AS nonContactsMessagesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BANK_IMPORTANT' THEN 1 ELSE 0 END), 0) AS bankCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' THEN 1 ELSE 0 END), 0) AS otpCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BILLS' THEN 1 ELSE 0 END), 0) AS billsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN 1 ELSE 0 END), 0) AS serviceCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isOutgoing = 1 THEN 1 ELSE 0 END), 0) AS outgoingCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND sourceName = 'GEMINI_AI' THEN 1 ELSE 0 END), 0) AS aiClassifiedCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 THEN normalizedSender END) AS totalThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN normalizedSender END) AS contactThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN normalizedSender END) AS nonContactThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BANK_IMPORTANT' THEN normalizedSender END) AS bankThreadsCount,
            (SELECT COUNT(*) FROM favorite_senders) AS favoritesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN 1 ELSE 0 END), 0) AS unreadContactsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN 1 ELSE 0 END), 0) AS unreadNonContactsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'BANK_IMPORTANT' THEN 1 ELSE 0 END), 0) AS unreadBankCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'OTP_SECURITY' THEN 1 ELSE 0 END), 0) AS unreadOtpCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'BILLS' THEN 1 ELSE 0 END), 0) AS unreadBillsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN 1 ELSE 0 END), 0) AS unreadServiceCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND normalizedSender IN (SELECT normalizedSender FROM favorite_senders) THEN 1 ELSE 0 END), 0) AS unreadFavoritesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 THEN 1 ELSE 0 END), 0) AS scamWarningCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadScamCount,
            COALESCE(SUM(CASE WHEN isDeleted = 1 THEN 1 ELSE 0 END), 0) AS trashCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' THEN normalizedSender END) AS otpThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BILLS' THEN normalizedSender END) AS billsThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN normalizedSender END) AS serviceThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 THEN normalizedSender END) AS suspiciousThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isAd = 1 THEN normalizedSender END) AS blockedThreadsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isMms = 1 THEN 1 ELSE 0 END), 0) AS mmsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END), 0) AS notedCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 1 THEN normalizedSender END) AS archivedThreadsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isUrgent = 1 THEN 1 ELSE 0 END), 0) AS urgentCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 1 THEN normalizedSender END) AS trashThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 THEN normalizedSender END) AS totalThreadsWithAdsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadWithAdsCount
        FROM sms_messages
        """
    )
    fun observeStatsSnapshot(): Flow<DbStatsSnapshot>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 THEN 1 ELSE 0 END), 0) AS totalMessages,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 THEN 1 ELSE 0 END), 0) AS cleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 1 THEN 1 ELSE 0 END), 0) AS blockedAdsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadCleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN 1 ELSE 0 END), 0) AS contactsMessagesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN 1 ELSE 0 END), 0) AS nonContactsMessagesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BANK_IMPORTANT' THEN 1 ELSE 0 END), 0) AS bankCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' THEN 1 ELSE 0 END), 0) AS otpCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BILLS' THEN 1 ELSE 0 END), 0) AS billsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN 1 ELSE 0 END), 0) AS serviceCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isOutgoing = 1 THEN 1 ELSE 0 END), 0) AS outgoingCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND sourceName = 'GEMINI_AI' THEN 1 ELSE 0 END), 0) AS aiClassifiedCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 THEN normalizedSender END) AS totalThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN normalizedSender END) AS contactThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN normalizedSender END) AS nonContactThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BANK_IMPORTANT' THEN normalizedSender END) AS bankThreadsCount,
            (SELECT COUNT(*) FROM favorite_senders) AS favoritesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND isContact = 1 AND isSuspicious = 0 AND (sourceName != 'CLOUD_RULE' OR categoryName = 'PERSONAL') AND (normalizedSender GLOB '*[0-9]*' OR userCorrected = 1 OR sourceName = 'CLOUD_RULE') THEN 1 ELSE 0 END), 0) AS unreadContactsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND isContact = 0 AND sender != 'نامشخص' AND (sourceName != 'CLOUD_RULE' OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND (userCorrected = 0 OR (categoryName = 'PERSONAL' AND isSuspicious = 0)) AND ((sourceName = 'CLOUD_RULE' AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR (userCorrected = 1 AND categoryName = 'PERSONAL' AND isSuspicious = 0) OR normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '+98*' AND SUBSTR(normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 11 AND 16) OR (normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND normalizedSender NOT GLOB '0098*' AND normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(normalizedSender) BETWEEN 12 AND 17)) THEN 1 ELSE 0 END), 0) AS unreadNonContactsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'BANK_IMPORTANT' THEN 1 ELSE 0 END), 0) AS unreadBankCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'OTP_SECURITY' THEN 1 ELSE 0 END), 0) AS unreadOtpCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'BILLS' THEN 1 ELSE 0 END), 0) AS unreadBillsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN 1 ELSE 0 END), 0) AS unreadServiceCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0 AND normalizedSender IN (SELECT normalizedSender FROM favorite_senders) THEN 1 ELSE 0 END), 0) AS unreadFavoritesCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 THEN 1 ELSE 0 END), 0) AS scamWarningCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadScamCount,
            COALESCE(SUM(CASE WHEN isDeleted = 1 THEN 1 ELSE 0 END), 0) AS trashCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' THEN normalizedSender END) AS otpThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'BILLS' THEN normalizedSender END) AS billsThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'SERVICE_BILL' AND isContact = 0 THEN normalizedSender END) AS serviceThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 THEN normalizedSender END) AS suspiciousThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isAd = 1 THEN normalizedSender END) AS blockedThreadsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isMms = 1 THEN 1 ELSE 0 END), 0) AS mmsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END), 0) AS notedCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 1 THEN normalizedSender END) AS archivedThreadsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isUrgent = 1 THEN 1 ELSE 0 END), 0) AS urgentCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 1 THEN normalizedSender END) AS trashThreadsCount,
            COUNT(DISTINCT CASE WHEN isDeleted = 0 AND isArchived = 0 THEN normalizedSender END) AS totalThreadsWithAdsCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isArchived = 0 AND isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END), 0) AS unreadWithAdsCount
        FROM sms_messages
        """
    )
    suspend fun getStatsSnapshotOnce(): DbStatsSnapshot

    // Paginated individual category messages with sorting (0=newest, 1=oldest, 2=unread first) & time window
    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = :categoryName
          AND (:categoryName != 'SERVICE_BILL' OR isContact = 0)
          AND timestamp >= :minTimestamp
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR bankNameFa LIKE '%' || :query || '%' OR billTypeFa LIKE '%' || :query || '%' OR noteText LIKE '%' || :query || '%')
        ORDER BY isPinned DESC,
                 CASE WHEN :sortMode = 2 THEN (CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 0 ELSE 1 END) ELSE 0 END ASC,
                 CASE WHEN :sortMode = 1 THEN timestamp END ASC,
                 CASE WHEN :sortMode != 1 THEN timestamp END DESC
        LIMIT :limit
        """
    )
    fun observeCleanByCategoryPaged(
        categoryName: String,
        query: String,
        minTimestamp: Long,
        sortMode: Int,
        limit: Int
    ): Flow<List<SmsEntity>>

    // Paginated suspicious / scam warnings across inbox & quarantined messages
    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1
          AND timestamp >= :minTimestamp
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR scamWarningFa LIKE '%' || :query || '%' OR noteText LIKE '%' || :query || '%')
        ORDER BY isPinned DESC,
                 CASE WHEN :sortMode = 2 THEN (CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 0 ELSE 1 END) ELSE 0 END ASC,
                 CASE WHEN :sortMode = 1 THEN timestamp END ASC,
                 CASE WHEN :sortMode != 1 THEN timestamp END DESC
        LIMIT :limit
        """
    )
    fun observeSuspiciousMessagesPaged(
        query: String,
        minTimestamp: Long,
        sortMode: Int,
        limit: Int
    ): Flow<List<SmsEntity>>

    // Paginated blocked ads (30, 60, 90...) - newest marked/reported ads first
    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
        ORDER BY COALESCE(adMarkedAt, timestamp) DESC, timestamp DESC
        LIMIT :limit
        """
    )
    fun observeBlockedAdsPaged(query: String, limit: Int): Flow<List<SmsEntity>>

    // Grouped blocked ads by normalizedSender (each spam sender/shortcode shown once, most recently reported/marked at top)
    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT normalizedSender, MAX(COALESCE(adMarkedAt, timestamp)) AS maxAdTs
            FROM sms_messages
            WHERE isDeleted = 0 AND isAd = 1
              AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
            GROUP BY normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND COALESCE(m.adMarkedAt, m.timestamp) = latest.maxAdTs
        WHERE m.isDeleted = 0 AND m.isAd = 1
        GROUP BY m.normalizedSender
        ORDER BY COALESCE(m.adMarkedAt, m.timestamp) DESC, m.timestamp DESC
        LIMIT :limit
        """
    )
    fun observeBlockedThreadLatestMessagesPaged(query: String, limit: Int): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT DISTINCT normalizedSender FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingBlockedThreadSenders(query: String): List<String>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1 AND normalizedSender = :normalizedSender
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
        ORDER BY COALESCE(adMarkedAt, timestamp) DESC, timestamp DESC
        """
    )
    fun observeBlockedThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1 AND normalizedSender = :normalizedSender
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllBlockedAdIdsForSender(normalizedSender: String, query: String = ""): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND isAd = 1 AND normalizedSender IN (:senders)")
    suspend fun getBlockedAdIdsForSenders(senders: List<String>): List<String>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               0 AS unreadCount,
               0 AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               0 AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               0 AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1 AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getBlockedThreadAggregates(senders: List<String>): List<ThreadAggregate>

    // Paginated Trash (soft-deleted items)
    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
        ORDER BY COALESCE(deletedAt, timestamp) DESC
        LIMIT :limit
        """
    )
    fun observeTrashMessagesPaged(query: String, limit: Int): Flow<List<SmsEntity>>

    // Grouped Trash by normalizedSender (each sender shown once, tap to inspect all deleted messages)
    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT normalizedSender, MAX(COALESCE(deletedAt, timestamp)) AS maxDelTs
            FROM sms_messages
            WHERE isDeleted = 1
              AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
            GROUP BY normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND COALESCE(m.deletedAt, m.timestamp) = latest.maxDelTs
        WHERE m.isDeleted = 1
        GROUP BY m.normalizedSender
        ORDER BY COALESCE(m.deletedAt, m.timestamp) DESC
        LIMIT :limit
        """
    )
    fun observeTrashThreadLatestMessagesPaged(query: String, limit: Int): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               0 AS unreadCount,
               0 AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               0 AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               0 AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 1 AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getTrashThreadAggregates(senders: List<String>): List<ThreadAggregate>

    @Query(
        """
        SELECT DISTINCT normalizedSender FROM sms_messages
        WHERE isDeleted = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingTrashThreadSenders(query: String): List<String>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 1 AND normalizedSender = :normalizedSender
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
        ORDER BY COALESCE(deletedAt, timestamp) DESC
        """
    )
    fun observeTrashThreadMessages(normalizedSender: String, query: String = ""): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 1 AND normalizedSender = :normalizedSender
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllTrashIdsForSender(normalizedSender: String, query: String = ""): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 1 AND normalizedSender IN (:senders)")
    suspend fun getTrashIdsForSenders(senders: List<String>): List<String>

    // Advanced Search across sections, fields, categories, and flags
    @Query(
        """
        SELECT * FROM sms_messages
        WHERE (
            (:scopeMode = 0 AND isDeleted = 0)
            OR (:scopeMode = 1 AND isDeleted = 0 AND isArchived = 0 AND isAd = 0)
            OR (:scopeMode = 2 AND isDeleted = 0 AND isAd = 1)
            OR (:scopeMode = 3 AND isDeleted = 0 AND isArchived = 1)
            OR (:scopeMode = 4 AND isDeleted = 1)
        )
          AND (:categoryName = '' OR categoryName = :categoryName)
          AND timestamp >= :minTimestamp
          AND (:onlyUnread = 0 OR (isRead = 0 AND isOutgoing = 0))
          AND (:onlyUrgent = 0 OR isUrgent = 1)
          AND (:onlyWithNotes = 0 OR (noteText IS NOT NULL AND noteText != ''))
          AND (
              :query = ''
              OR (:fieldMode = 0 AND (sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR noteText LIKE '%' || :query || '%' OR bankNameFa LIKE '%' || :query || '%' OR billTypeFa LIKE '%' || :query || '%' OR mmsSubject LIKE '%' || :query || '%'))
              OR (:fieldMode = 1 AND (sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR normalizedSender LIKE '%' || :query || '%'))
              OR (:fieldMode = 2 AND (body LIKE '%' || :query || '%' OR mmsSubject LIKE '%' || :query || '%'))
              OR (:fieldMode = 3 AND noteText LIKE '%' || :query || '%')
          )
        ORDER BY timestamp DESC
        LIMIT :limit
        """
    )
    fun observeAdvancedSearchMatches(
        query: String,
        scopeMode: Int,
        fieldMode: Int,
        categoryName: String,
        minTimestamp: Long,
        onlyUnread: Int,
        onlyUrgent: Int,
        onlyWithNotes: Int,
        limit: Int = 50
    ): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isUrgent = 1
        ORDER BY isRead ASC, timestamp DESC
        LIMIT :limit
        """
    )
    fun observeTopUrgentMessages(limit: Int = 12): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0
        ORDER BY timestamp DESC
        LIMIT :limit
        """
    )
    fun observeUnreadCleanMessages(limit: Int = 50): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT * FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isRead = 0 AND isOutgoing = 0
        ORDER BY timestamp DESC
        LIMIT :limit
        """
    )
    suspend fun getUnreadCleanMessagesOnce(limit: Int = 50): List<SmsEntity>

    // Grouped threads for ALL / FAVORITES / CONTACTS / NON_CONTACTS with combined date, unread, notes filters
    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT s.normalizedSender, MAX(s.timestamp) AS maxTs
            FROM sms_messages s
            WHERE s.isDeleted = 0 AND s.isArchived = 0 AND (:includeAds = 1 OR s.isAd = 0)
              AND s.timestamp >= :minTimestamp
              AND (
                  :onlyContacts = -1
                  OR (:onlyContacts = 1 AND s.isContact = 1 AND s.isSuspicious = 0 AND (s.sourceName != 'CLOUD_RULE' OR s.categoryName = 'PERSONAL') AND (s.normalizedSender GLOB '*[0-9]*' OR s.userCorrected = 1 OR s.sourceName = 'CLOUD_RULE'))
                  OR (:onlyContacts = 0 AND s.isContact = 0 AND s.sender != 'نامشخص' AND (s.sourceName != 'CLOUD_RULE' OR (s.categoryName = 'PERSONAL' AND s.isSuspicious = 0)) AND (s.userCorrected = 0 OR (s.categoryName = 'PERSONAL' AND s.isSuspicious = 0)) AND ((s.sourceName = 'CLOUD_RULE' AND s.categoryName = 'PERSONAL' AND s.isSuspicious = 0) OR (s.userCorrected = 1 AND s.categoryName = 'PERSONAL' AND s.isSuspicious = 0) OR s.normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (s.normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND s.normalizedSender NOT GLOB '+98*' AND SUBSTR(s.normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(s.normalizedSender) BETWEEN 11 AND 16) OR (s.normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND s.normalizedSender NOT GLOB '0098*' AND s.normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(s.normalizedSender) BETWEEN 12 AND 17)))
              )
              AND (:onlyFavorites = 0 OR s.normalizedSender IN (SELECT normalizedSender FROM favorite_senders))
              AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND (:includeAds = 1 OR u.isAd = 0) AND u.isRead = 0 AND u.isOutgoing = 0))
              AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND (:includeAds = 1 OR n.isAd = 0) AND n.noteText IS NOT NULL AND n.noteText != ''))
              AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.groupName LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
            GROUP BY s.normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND m.timestamp = latest.maxTs
        WHERE m.isDeleted = 0 AND m.isArchived = 0 AND (:includeAds = 1 OR m.isAd = 0)
        GROUP BY m.normalizedSender
        ORDER BY m.isPinned DESC,
                 CASE WHEN :sortMode = 2 THEN (CASE WHEN EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = m.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND (:includeAds = 1 OR u.isAd = 0) AND u.isRead = 0 AND u.isOutgoing = 0) THEN 0 ELSE 1 END) ELSE 0 END ASC,
                 CASE WHEN :sortMode = 1 THEN m.timestamp END ASC,
                 CASE WHEN :sortMode != 1 THEN m.timestamp END DESC
        LIMIT :limit
        """
    )
    fun observeThreadLatestMessagesPaged(
        onlyContacts: Int,
        onlyFavorites: Int,
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long,
        sortMode: Int,
        limit: Int,
        includeAds: Int = 0
    ): Flow<List<SmsEntity>>

    // Full matching IDs / Senders (no LIMIT) for true "Select All" & chunked bulk progress
    @Query(
        """
        SELECT DISTINCT s.normalizedSender FROM sms_messages s
        WHERE s.isDeleted = 0 AND s.isArchived = 0 AND (:includeAds = 1 OR s.isAd = 0)
          AND s.timestamp >= :minTimestamp
          AND (
              :onlyContacts = -1
              OR (:onlyContacts = 1 AND s.isContact = 1 AND s.isSuspicious = 0 AND (s.sourceName != 'CLOUD_RULE' OR s.categoryName = 'PERSONAL') AND (s.normalizedSender GLOB '*[0-9]*' OR s.userCorrected = 1 OR s.sourceName = 'CLOUD_RULE'))
              OR (:onlyContacts = 0 AND s.isContact = 0 AND s.sender != 'نامشخص' AND (s.sourceName != 'CLOUD_RULE' OR (s.categoryName = 'PERSONAL' AND s.isSuspicious = 0)) AND (s.userCorrected = 0 OR (s.categoryName = 'PERSONAL' AND s.isSuspicious = 0)) AND ((s.sourceName = 'CLOUD_RULE' AND s.categoryName = 'PERSONAL' AND s.isSuspicious = 0) OR (s.userCorrected = 1 AND s.categoryName = 'PERSONAL' AND s.isSuspicious = 0) OR s.normalizedSender GLOB '09[0-79][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]' OR (s.normalizedSender GLOB '+[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND s.normalizedSender NOT GLOB '+98*' AND SUBSTR(s.normalizedSender, 2) NOT GLOB '*[^0-9]*' AND LENGTH(s.normalizedSender) BETWEEN 11 AND 16) OR (s.normalizedSender GLOB '00[1-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]*' AND s.normalizedSender NOT GLOB '0098*' AND s.normalizedSender NOT GLOB '*[^0-9]*' AND LENGTH(s.normalizedSender) BETWEEN 12 AND 17)))
          )
          AND (:onlyFavorites = 0 OR s.normalizedSender IN (SELECT normalizedSender FROM favorite_senders))
          AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND (:includeAds = 1 OR u.isAd = 0) AND u.isRead = 0 AND u.isOutgoing = 0))
          AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND (:includeAds = 1 OR n.isAd = 0) AND n.noteText IS NOT NULL AND n.noteText != ''))
          AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.groupName LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingThreadSenders(
        onlyContacts: Int,
        onlyFavorites: Int,
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long,
        includeAds: Int = 0
    ): List<String>

    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT s.normalizedSender, MAX(s.timestamp) AS maxTs
            FROM sms_messages s
            WHERE s.isDeleted = 0 AND s.isArchived = 0 AND s.isAd = 0 AND s.categoryName = :categoryName
              AND (:categoryName != 'SERVICE_BILL' OR s.isContact = 0)
              AND s.timestamp >= :minTimestamp
              AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isAd = 0 AND u.categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR u.isContact = 0) AND u.isRead = 0 AND u.isOutgoing = 0))
              AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND n.isAd = 0 AND n.categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR n.isContact = 0) AND n.noteText IS NOT NULL AND n.noteText != ''))
              AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.bankNameFa LIKE '%' || :query || '%' OR s.billTypeFa LIKE '%' || :query || '%' OR s.groupName LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
            GROUP BY s.normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND m.timestamp = latest.maxTs
        WHERE m.isDeleted = 0 AND m.isArchived = 0 AND m.isAd = 0 AND m.categoryName = :categoryName
          AND (:categoryName != 'SERVICE_BILL' OR m.isContact = 0)
        GROUP BY m.normalizedSender
        ORDER BY m.isPinned DESC,
                 CASE WHEN :sortMode = 2 THEN (CASE WHEN EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = m.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isAd = 0 AND u.categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR u.isContact = 0) AND u.isRead = 0 AND u.isOutgoing = 0) THEN 0 ELSE 1 END) ELSE 0 END ASC,
                 CASE WHEN :sortMode = 1 THEN m.timestamp END ASC,
                 CASE WHEN :sortMode != 1 THEN m.timestamp END DESC
        LIMIT :limit
        """
    )
    fun observeCategoryThreadLatestMessagesPaged(
        categoryName: String,
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long,
        sortMode: Int,
        limit: Int
    ): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT DISTINCT s.normalizedSender FROM sms_messages s
        WHERE s.isDeleted = 0 AND s.isArchived = 0 AND s.isAd = 0 AND s.categoryName = :categoryName
          AND (:categoryName != 'SERVICE_BILL' OR s.isContact = 0)
          AND s.timestamp >= :minTimestamp
          AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isAd = 0 AND u.categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR u.isContact = 0) AND u.isRead = 0 AND u.isOutgoing = 0))
          AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND n.isAd = 0 AND n.categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR n.isContact = 0) AND n.noteText IS NOT NULL AND n.noteText != ''))
          AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.bankNameFa LIKE '%' || :query || '%' OR s.billTypeFa LIKE '%' || :query || '%' OR s.groupName LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingCategoryThreadSenders(
        categoryName: String,
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long
    ): List<String>

    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT s.normalizedSender, MAX(s.timestamp) AS maxTs
            FROM sms_messages s
            WHERE s.isDeleted = 0 AND s.isArchived = 0 AND s.isSuspicious = 1
              AND s.timestamp >= :minTimestamp
              AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isSuspicious = 1 AND u.isRead = 0 AND u.isOutgoing = 0))
              AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND n.isSuspicious = 1 AND n.noteText IS NOT NULL AND n.noteText != ''))
              AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.scamWarningFa LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
            GROUP BY s.normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND m.timestamp = latest.maxTs
        WHERE m.isDeleted = 0 AND m.isArchived = 0 AND m.isSuspicious = 1
        GROUP BY m.normalizedSender
        ORDER BY m.isPinned DESC,
                 CASE WHEN :sortMode = 2 THEN (CASE WHEN EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = m.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isSuspicious = 1 AND u.isRead = 0 AND u.isOutgoing = 0) THEN 0 ELSE 1 END) ELSE 0 END ASC,
                 CASE WHEN :sortMode = 1 THEN m.timestamp END ASC,
                 CASE WHEN :sortMode != 1 THEN m.timestamp END DESC
        LIMIT :limit
        """
    )
    fun observeSuspiciousThreadLatestMessagesPaged(
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long,
        sortMode: Int,
        limit: Int
    ): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT DISTINCT s.normalizedSender FROM sms_messages s
        WHERE s.isDeleted = 0 AND s.isArchived = 0 AND s.isSuspicious = 1
          AND s.timestamp >= :minTimestamp
          AND (:onlyUnread = 0 OR EXISTS (SELECT 1 FROM sms_messages u WHERE u.normalizedSender = s.normalizedSender AND u.isDeleted = 0 AND u.isArchived = 0 AND u.isSuspicious = 1 AND u.isRead = 0 AND u.isOutgoing = 0))
          AND (:onlyWithNotes = 0 OR EXISTS (SELECT 1 FROM sms_messages n WHERE n.normalizedSender = s.normalizedSender AND n.isDeleted = 0 AND n.isArchived = 0 AND n.isSuspicious = 1 AND n.noteText IS NOT NULL AND n.noteText != ''))
          AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.scamWarningFa LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%' OR s.mmsSubject LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingSuspiciousThreadSenders(
        onlyUnread: Int,
        onlyWithNotes: Int,
        query: String,
        minTimestamp: Long
    ): List<String>

    // Archived Conversations (#24)
    @Query(
        """
        SELECT m.* FROM sms_messages m
        INNER JOIN (
            SELECT s.normalizedSender, MAX(s.timestamp) AS maxTs
            FROM sms_messages s
            WHERE s.isDeleted = 0 AND s.isArchived = 1
              AND (:query = '' OR s.sender LIKE '%' || :query || '%' OR s.contactName LIKE '%' || :query || '%' OR s.body LIKE '%' || :query || '%' OR s.noteText LIKE '%' || :query || '%')
            GROUP BY s.normalizedSender
        ) latest ON m.normalizedSender = latest.normalizedSender AND m.timestamp = latest.maxTs
        WHERE m.isDeleted = 0 AND m.isArchived = 1
        GROUP BY m.normalizedSender
        ORDER BY COALESCE(m.archivedAt, m.timestamp) DESC
        LIMIT :limit
        """
    )
    fun observeArchivedThreadLatestMessagesPaged(query: String, limit: Int): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END) AS unreadCount,
               0 AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               SUM(CASE WHEN isChatPinned = 1 THEN 1 ELSE 0 END) AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               MAX(isUrgent) AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 1 AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getArchivedThreadAggregates(senders: List<String>): List<ThreadAggregate>

    @Query(
        """
        UPDATE sms_messages
        SET isArchived = :archived,
            archivedAt = :archivedAt,
            isPinned = CASE WHEN :archived = 1 THEN 0 ELSE isPinned END
        WHERE isDeleted = 0 AND normalizedSender = :normalizedSender
        """
    )
    suspend fun setThreadArchived(normalizedSender: String, archived: Boolean, archivedAt: Long?)

    @Query(
        """
        UPDATE sms_messages
        SET isArchived = :archived,
            archivedAt = :archivedAt,
            isPinned = CASE WHEN :archived = 1 THEN 0 ELSE isPinned END
        WHERE isDeleted = 0 AND normalizedSender IN (:senders)
        """
    )
    suspend fun setThreadsArchived(senders: List<String>, archived: Boolean, archivedAt: Long?)

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = :categoryName
          AND (:categoryName != 'SERVICE_BILL' OR isContact = 0)
          AND timestamp >= :minTimestamp
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR bankNameFa LIKE '%' || :query || '%' OR billTypeFa LIKE '%' || :query || '%' OR noteText LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingCategoryMsgIds(
        categoryName: String,
        query: String,
        minTimestamp: Long
    ): List<String>

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1
          AND timestamp >= :minTimestamp
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR scamWarningFa LIKE '%' || :query || '%' OR noteText LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingSuspiciousMsgIds(
        query: String,
        minTimestamp: Long
    ): List<String>

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%' OR reasonFa LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingBlockedAdIds(query: String): List<String>

    @Query(
        """
        SELECT id FROM sms_messages
        WHERE isDeleted = 1
          AND (:query = '' OR sender LIKE '%' || :query || '%' OR contactName LIKE '%' || :query || '%' OR body LIKE '%' || :query || '%')
        """
    )
    suspend fun getAllMatchingTrashIds(query: String): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND normalizedSender IN (:senders)")
    suspend fun getCleanIdsForSenders(senders: List<String>): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND normalizedSender IN (:senders)")
    suspend fun getActiveIdsForSenders(senders: List<String>): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND normalizedSender = :normalizedSender")
    suspend fun getAllActiveIdsForSender(normalizedSender: String): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0")
    suspend fun getAllCleanIds(): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND isAd = 1")
    suspend fun getAllBlockedAdIds(): List<String>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 1")
    suspend fun getAllTrashIds(): List<String>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END) AS unreadCount,
               MAX(isPinned) AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               SUM(CASE WHEN isChatPinned = 1 THEN 1 ELSE 0 END) AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               MAX(isUrgent) AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND (:includeAds = 1 OR isAd = 0) AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getThreadAggregates(senders: List<String>, includeAds: Int = 0): List<ThreadAggregate>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END) AS unreadCount,
               MAX(isPinned) AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               SUM(CASE WHEN isChatPinned = 1 THEN 1 ELSE 0 END) AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               MAX(isUrgent) AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = :categoryName AND (:categoryName != 'SERVICE_BILL' OR isContact = 0) AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getCategoryThreadAggregates(categoryName: String, senders: List<String>): List<ThreadAggregate>

    @Query(
        """
        SELECT normalizedSender,
               COUNT(*) AS totalCount,
               SUM(CASE WHEN isRead = 0 AND isOutgoing = 0 THEN 1 ELSE 0 END) AS unreadCount,
               MAX(isPinned) AS isPinned,
               MAX(CASE WHEN noteText IS NOT NULL AND noteText != '' THEN 1 ELSE 0 END) AS hasNotes,
               MAX(isSuspicious) AS hasScamWarning,
               SUM(CASE WHEN isChatPinned = 1 THEN 1 ELSE 0 END) AS chatPinnedCount,
               MAX(isMms) AS hasMms,
               MAX(isUrgent) AS isUrgent,
               MAX(CASE WHEN noteTagColor IS NOT NULL AND noteTagColor != '' THEN noteTagColor ELSE NULL END) AS latestNoteTagColor,
               MAX(simSlot) AS primarySimSlot,
               MAX(carrierNameFa) AS primaryCarrierNameFa
        FROM sms_messages
        WHERE isDeleted = 0 AND isArchived = 0 AND isSuspicious = 1 AND normalizedSender IN (:senders)
        GROUP BY normalizedSender
        """
    )
    suspend fun getSuspiciousThreadAggregates(senders: List<String>): List<ThreadAggregate>

    // Pin counts (strictly capped at 10 per tab & 10 per chat)
    @Query("SELECT COUNT(DISTINCT normalizedSender) FROM sms_messages WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND isPinned = 1")
    suspend fun countPinnedThreads(): Int

    @Query("SELECT COUNT(*) FROM sms_messages WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = :categoryName AND isPinned = 1")
    suspend fun countPinnedInCategory(categoryName: String): Int

    @Query("SELECT COUNT(*) FROM sms_messages WHERE isDeleted = 0 AND normalizedSender = :normalizedSender AND isChatPinned = 1")
    suspend fun countChatPinnedInThread(normalizedSender: String): Int

    @Query("UPDATE sms_messages SET isPinned = :pinned WHERE id = :id")
    suspend fun setMessagePinned(id: String, pinned: Boolean)

    @Query("UPDATE sms_messages SET isChatPinned = :pinned WHERE id = :id")
    suspend fun setMessageChatPinned(id: String, pinned: Boolean)

    @Query("UPDATE sms_messages SET isPinned = :pinned WHERE normalizedSender = :normalizedSender AND isDeleted = 0")
    suspend fun setThreadPinned(normalizedSender: String, pinned: Boolean)

    // Per-message note + colored tag (#25)
    @Query("UPDATE sms_messages SET noteText = :noteText WHERE id = :id")
    suspend fun updateMessageNote(id: String, noteText: String?)

    @Query("UPDATE sms_messages SET noteText = :noteText, noteTagColor = :noteTagColor WHERE id = :id")
    suspend fun updateMessageNoteWithTag(id: String, noteText: String?, noteTagColor: String?)

    // Favorites (Bookmarks)
    @Query("SELECT * FROM favorite_senders ORDER BY addedAt DESC")
    fun observeFavoriteSenders(): Flow<List<FavoriteSenderEntity>>

    @Query("SELECT * FROM favorite_senders")
    suspend fun getFavoriteSendersOnce(): List<FavoriteSenderEntity>

    @Query("SELECT normalizedSender FROM favorite_senders")
    fun observeFavoriteSenderKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteSender(favorite: FavoriteSenderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavoriteSenders(favorites: List<FavoriteSenderEntity>)

    @Query("DELETE FROM favorite_senders WHERE normalizedSender = :normalizedSender")
    suspend fun deleteFavoriteSender(normalizedSender: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_senders WHERE normalizedSender = :normalizedSender)")
    suspend fun isSenderFavorite(normalizedSender: String): Boolean

    @Query("SELECT COUNT(*) FROM favorite_senders")
    suspend fun countFavoriteSenders(): Int

    // Per-sender SIM preference
    @Query("SELECT * FROM sender_sim_prefs")
    fun observeSenderSimPrefs(): Flow<List<SenderSimPreferenceEntity>>

    @Query("SELECT * FROM sender_sim_prefs")
    suspend fun getSenderSimPrefsOnce(): List<SenderSimPreferenceEntity>

    @Query("SELECT simSlot FROM sender_sim_prefs WHERE normalizedSender = :normalizedSender LIMIT 1")
    suspend fun getSenderSimSlot(normalizedSender: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSenderSimPref(pref: SenderSimPreferenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSenderSimPrefs(prefs: List<SenderSimPreferenceEntity>)

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND isAd = 0 AND normalizedSender = :normalizedSender")
    suspend fun getCleanIdsForSender(normalizedSender: String): List<String>

    @Query("SELECT * FROM sms_messages WHERE isDeleted = 0 AND normalizedSender = :normalizedSender ORDER BY timestamp ASC")
    fun observeThreadMessages(normalizedSender: String): Flow<List<SmsEntity>>

    @Query(
        """
        SELECT normalizedSender FROM sms_messages
        WHERE isDeleted = 0
          AND (
              normalizedSender IN (:candidates)
              OR (
                  :tail10 != ''
                  AND normalizedSender GLOB '*[0-9]*'
                  AND LENGTH(normalizedSender) >= 10
                  AND SUBSTR(normalizedSender, LENGTH(normalizedSender) - 9) = :tail10
              )
          )
        ORDER BY isArchived ASC, isAd ASC, timestamp DESC
        LIMIT 1
        """
    )
    suspend fun findExistingThreadSender(candidates: List<String>, tail10: String): String?

    @Query("SELECT * FROM sms_messages WHERE isDeleted = 0 AND normalizedSender = :normalizedSender AND isRead = 0")
    suspend fun getUnreadMessagesForThreadOnce(normalizedSender: String): List<SmsEntity>

    @Query("SELECT id FROM sms_messages WHERE isDeleted = 0 AND normalizedSender = :normalizedSender AND isRead = 0 AND isOutgoing = 0 ORDER BY timestamp ASC LIMIT 1")
    suspend fun getOldestUnreadMessageIdForThread(normalizedSender: String): String?

    @Query("SELECT COUNT(*) FROM sms_messages WHERE isDeleted = 0 AND isAd = 1 AND timestamp >= :sinceTimestamp")
    suspend fun countBlockedAdsSince(sinceTimestamp: Long): Int

    @Query("SELECT COUNT(*) FROM sms_messages WHERE isDeleted = 0 AND isAd = 0 AND timestamp >= :sinceTimestamp")
    suspend fun countCleanSince(sinceTimestamp: Long): Int

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 1 AND timestamp >= :todayStart THEN 1 ELSE 0 END), 0) AS todayBlockedCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 0 AND timestamp >= :todayStart THEN 1 ELSE 0 END), 0) AS todayCleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 1 AND timestamp >= :weekStart THEN 1 ELSE 0 END), 0) AS weekBlockedCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 0 AND timestamp >= :weekStart THEN 1 ELSE 0 END), 0) AS weekCleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 1 AND timestamp >= :monthStart THEN 1 ELSE 0 END), 0) AS monthBlockedCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND isAd = 0 AND timestamp >= :monthStart THEN 1 ELSE 0 END), 0) AS monthCleanCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND sourceName = 'USER_RULE' THEN 1 ELSE 0 END), 0) AS userRuleClassifiedCount,
            COALESCE(SUM(CASE WHEN isDeleted = 0 AND sourceName = 'OFFLINE_HEURISTIC' THEN 1 ELSE 0 END), 0) AS offlineHeuristicCount
        FROM sms_messages
        """
    )
    suspend fun getReportsAggregateCountsOnce(
        todayStart: Long,
        weekStart: Long,
        monthStart: Long
    ): ReportsAggregateCounts

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN ruleTypeName = 'WHITELIST' THEN 1 ELSE 0 END), 0) AS whitelistRuleCount,
            COALESCE(SUM(CASE WHEN ruleTypeName = 'BLACKLIST' THEN 1 ELSE 0 END), 0) AS blacklistRuleCount,
            COALESCE(SUM(CASE WHEN ruleTypeName = 'KEYWORD_BLOCK' THEN 1 ELSE 0 END), 0) AS keywordRuleCount
        FROM sender_rules
        """
    )
    suspend fun getRuleTypeCountsOnce(): RuleTypeCounts

    @Query(
        """
        SELECT normalizedSender,
               COALESCE(NULLIF(MAX(contactName), ''), MAX(sender)) AS displayTitle,
               COUNT(*) AS blockedCount,
               MAX(timestamp) AS latestTimestamp
        FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1
        GROUP BY normalizedSender
        ORDER BY blockedCount DESC, latestTimestamp DESC
        LIMIT :limit
        """
    )
    suspend fun getTopSpamSenders(limit: Int = 8): List<TopSpamSenderStat>

    @Query("SELECT COUNT(*) FROM sms_messages WHERE isDeleted = 0 AND sourceName = :sourceName")
    suspend fun countMessagesBySource(sourceName: String): Int

    @Query("SELECT COUNT(*) FROM sender_rules WHERE ruleTypeName = :ruleTypeName")
    suspend fun countRulesByType(ruleTypeName: String): Int

    @Query(
        """
        SELECT reasonFa,
               COUNT(*) AS blockedCount,
               MAX(timestamp) AS latestTimestamp
        FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1 AND reasonFa != ''
        GROUP BY reasonFa
        ORDER BY blockedCount DESC, latestTimestamp DESC
        LIMIT :limit
        """
    )
    suspend fun getTopBlockedReasons(limit: Int = 5): List<TopBlockedReasonStat>

    @Query("SELECT * FROM sms_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: String): SmsEntity?

    @Query("SELECT * FROM sms_messages WHERE id IN (:ids)")
    suspend fun getMessagesByIds(ids: List<String>): List<SmsEntity>

    @Query("SELECT * FROM sms_messages WHERE isDeleted = 0 AND needsAiReview = 1 AND userCorrected = 0 AND isOutgoing = 0 AND sourceName != 'GEMINI_AI' ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getMessagesNeedingAiReview(limit: Int = 10): List<SmsEntity>

    @Query("SELECT COUNT(*) FROM sms_messages")
    suspend fun getTotalMessageCountOnce(): Int

    @Query("SELECT COALESCE(MAX(deviceSmsId), 0) FROM sms_messages WHERE isMms = 0 AND deviceSmsId IS NOT NULL")
    suspend fun getMaxSmsDeviceId(): Long

    @Query("SELECT COALESCE(MAX(deviceSmsId), 0) FROM sms_messages WHERE isMms = 1 AND deviceSmsId IS NOT NULL")
    suspend fun getMaxMmsDeviceId(): Long

    @Query("SELECT id, deviceSmsId FROM sms_messages WHERE isDeleted = 0 AND isRead = 0 AND isMms = 0 AND deviceSmsId IS NOT NULL")
    suspend fun getUnreadSmsDeviceRefs(): List<UnreadDeviceSmsRef>

    @Query("SELECT id, deviceSmsId FROM sms_messages WHERE isDeleted = 0 AND isRead = 0 AND isMms = 1 AND deviceSmsId IS NOT NULL")
    suspend fun getUnreadMmsDeviceRefs(): List<UnreadDeviceSmsRef>

    @Query("SELECT * FROM sms_messages")
    suspend fun getAllMessagesOnce(): List<SmsEntity>

    @Query("SELECT * FROM sms_messages WHERE isDeleted = 0")
    suspend fun getAllActiveMessagesOnce(): List<SmsEntity>

    @Query("SELECT * FROM sms_messages WHERE isDeleted = 1")
    suspend fun getAllDeletedMessagesOnce(): List<SmsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: SmsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<SmsEntity>)

    // Soft-delete / Restore / Permanent Delete / Expired OTP cleanup (#3)
    @Query("UPDATE sms_messages SET isDeleted = 1, deletedAt = :deletedAt, isArchived = 0, archivedAt = NULL, isPinned = 0, isChatPinned = 0 WHERE id IN (:ids)")
    suspend fun softDeleteMessagesByIds(ids: List<String>, deletedAt: Long)

    @Query("UPDATE sms_messages SET isDeleted = 1, deletedAt = :deletedAt, isArchived = 0, archivedAt = NULL, isPinned = 0, isChatPinned = 0 WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0")
    suspend fun softDeleteAllCleanMessages(deletedAt: Long)

    @Query("UPDATE sms_messages SET isArchived = 1, archivedAt = :now WHERE isDeleted = 0 AND isArchived = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' AND isPinned = 0 AND isChatPinned = 0 AND (noteText IS NULL OR noteText = '') AND timestamp < :cutoffTimestamp")
    suspend fun archiveExpiredOtpMessages(cutoffTimestamp: Long, now: Long): Int

    @Query("UPDATE sms_messages SET isDeleted = 1, deletedAt = :now, isArchived = 0, archivedAt = NULL, isPinned = 0, isChatPinned = 0 WHERE isDeleted = 0 AND isAd = 0 AND categoryName = 'OTP_SECURITY' AND isPinned = 0 AND isChatPinned = 0 AND (noteText IS NULL OR noteText = '') AND timestamp < :cutoffTimestamp")
    suspend fun trashExpiredOtpMessages(cutoffTimestamp: Long, now: Long): Int

    @Query("UPDATE sms_messages SET isDeleted = 0, deletedAt = NULL WHERE id IN (:ids)")
    suspend fun restoreMessagesByIds(ids: List<String>)

    @Query("UPDATE sms_messages SET isDeleted = 0, deletedAt = NULL WHERE isDeleted = 1")
    suspend fun restoreAllTrash()

    @Query("DELETE FROM sms_messages WHERE id = :id")
    suspend fun deleteMessageById(id: String)

    @Query("DELETE FROM sms_messages WHERE id IN (:ids)")
    suspend fun deleteMessagesByIds(ids: List<String>)

    @Query("DELETE FROM sms_messages WHERE isDeleted = 1")
    suspend fun emptyTrash()

    @Query("DELETE FROM sms_messages WHERE isAd = 1")
    suspend fun clearAllBlockedAds()

    @Query("SELECT MIN(timestamp) FROM sms_messages WHERE isDeleted = 0 AND isAd = 1")
    suspend fun getOldestActiveAdTimestamp(): Long?

    @Query("SELECT deviceSmsId FROM sms_messages WHERE isAd = 1 AND timestamp < :cutoffTimestamp AND deviceSmsId IS NOT NULL")
    suspend fun getOldAdDeviceIds(cutoffTimestamp: Long): List<Long>

    @Query("DELETE FROM sms_messages WHERE isAd = 1 AND timestamp < :cutoffTimestamp")
    suspend fun deleteOldAdsOlderThan(cutoffTimestamp: Long): Int

    @Query("DELETE FROM sms_messages WHERE isAd = 0")
    suspend fun clearAllCleanMessages()

    @Query("UPDATE sms_messages SET isRead = 1 WHERE normalizedSender = :normalizedSender AND isRead = 0 AND isDeleted = 0")
    suspend fun markThreadAsRead(normalizedSender: String)

    @Query("UPDATE sms_messages SET isRead = 1 WHERE isAd = 0 AND isRead = 0 AND isDeleted = 0")
    suspend fun markAllCleanAsRead()

    @Query("UPDATE sms_messages SET isRead = 1 WHERE id IN (:ids)")
    suspend fun markMessagesAsRead(ids: List<String>)

    @Query("SELECT * FROM sender_rules ORDER BY createdAt DESC")
    fun observeRules(): Flow<List<SenderRuleEntity>>

    @Query("SELECT * FROM sender_rules")
    suspend fun getRulesOnce(): List<SenderRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: SenderRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<SenderRuleEntity>)

    @Query("DELETE FROM sender_rules WHERE id = :ruleId")
    suspend fun deleteRuleById(ruleId: Long)

    @Query("DELETE FROM sender_rules WHERE id IN (:ruleIds)")
    suspend fun deleteRulesByIds(ruleIds: List<Long>)

    @Query("UPDATE sender_rules SET value = :value, normalizedValue = :normalizedValue, ruleTypeName = :ruleTypeName WHERE id = :ruleId")
    suspend fun updateRuleById(ruleId: Long, value: String, normalizedValue: String, ruleTypeName: String)

    @Query("UPDATE sender_rules SET isEnabled = :isEnabled WHERE id = :ruleId")
    suspend fun updateRuleEnabled(ruleId: Long, isEnabled: Boolean)

    @Query("UPDATE sender_rules SET value = :value, normalizedValue = :normalizedValue, ruleTypeName = :ruleTypeName, serverRuleId = :serverRuleId, origin = :origin WHERE id = :ruleId")
    suspend fun updateSyncedRuleById(
        ruleId: Long,
        value: String,
        normalizedValue: String,
        ruleTypeName: String,
        serverRuleId: Long?,
        origin: String
    )

    @Query("SELECT EXISTS(SELECT 1 FROM sender_rules WHERE ruleTypeName = :ruleTypeName AND normalizedValue = :normalizedValue AND id != :excludeId)")
    suspend fun ruleExists(ruleTypeName: String, normalizedValue: String, excludeId: Long = -1L): Boolean

    @Query("DELETE FROM sender_rules WHERE normalizedValue = :normalizedValue")
    suspend fun deleteRulesByNormalizedValue(normalizedValue: String)

    // Spam & Ad Sender Reporting (Local database + Pending Server Sync Queue)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpamReport(report: SpamReportEntity): Long

    @Query("SELECT DISTINCT normalizedSender FROM spam_reports WHERE normalizedSender != ''")
    suspend fun getReportedNormalizedSendersOnce(): List<String>

    @Query(
        """
        SELECT normalizedSender, MAX(sender) AS sender, MAX(categoryName) AS categoryName
        FROM sms_messages
        WHERE isDeleted = 0 AND isAd = 1 AND normalizedSender != ''
        GROUP BY normalizedSender
        """
    )
    suspend fun getDistinctActiveAdSendersOnce(): List<DistinctAdSenderTuple>

    @Query(
        """
        SELECT normalizedSender, MAX(sender) AS sender, MAX(categoryName) AS categoryName
        FROM sms_messages
        WHERE isDeleted = 0 AND isSuspicious = 1 AND isAd = 0 AND normalizedSender != ''
        GROUP BY normalizedSender
        """
    )
    suspend fun getDistinctActiveSuspiciousSendersOnce(): List<DistinctAdSenderTuple>

    @Query("SELECT * FROM spam_reports WHERE syncStatus IN ('PENDING', 'FAILED') ORDER BY createdAt ASC")
    suspend fun getPendingSpamReports(): List<SpamReportEntity>

    @Query("SELECT * FROM spam_reports WHERE id = :id LIMIT 1")
    suspend fun getSpamReportById(id: Long): SpamReportEntity?

    @Query("SELECT body FROM sms_messages WHERE normalizedSender = :normalizedSender AND isOutgoing = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestInboundBodyForSender(normalizedSender: String): String?

    @Query("SELECT * FROM spam_reports ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecentSpamReports(limit: Int = 50): Flow<List<SpamReportEntity>>

    @Query("DELETE FROM spam_reports WHERE id = :id")
    suspend fun deleteSpamReportById(id: Long)

    @Query("DELETE FROM spam_reports WHERE normalizedSender = :normalizedSender")
    suspend fun deleteSpamReportsByNormalizedSender(normalizedSender: String)

    @Query("SELECT COUNT(*) FROM spam_reports")
    fun observeTotalSpamReportsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM spam_reports WHERE syncStatus != 'SYNCED'")
    fun observePendingSpamReportsCount(): Flow<Int>

    @Query(
        """
        UPDATE spam_reports
        SET syncStatus = :status,
            serverResponseCode = :code,
            lastError = :error,
            attemptCount = attemptCount + 1,
            syncedAt = :syncedAt
        WHERE id = :id
        """
    )
    suspend fun updateSpamReportSyncState(
        id: Long,
        status: String,
        code: Int?,
        error: String?,
        syncedAt: Long?
    )

    // Scheduled SMS
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledSms(item: ScheduledSmsEntity): Long

    @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
    suspend fun getScheduledSmsById(id: Long): ScheduledSmsEntity?

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' ORDER BY scheduledAt ASC")
    suspend fun getPendingScheduledSmsOnce(): List<ScheduledSmsEntity>

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' ORDER BY scheduledAt ASC")
    fun observePendingScheduledSms(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END ASC, scheduledAt ASC")
    fun observeAllScheduledSms(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' AND normalizedSender = :normalizedSender ORDER BY scheduledAt ASC")
    fun observePendingScheduledForSender(normalizedSender: String): Flow<List<ScheduledSmsEntity>>

    @Query(
        """
        UPDATE scheduled_sms
        SET status = :status,
            errorMessage = :errorMessage,
            sentAt = :sentAt
        WHERE id = :id
        """
    )
    suspend fun updateScheduledSmsStatus(
        id: Long,
        status: String,
        errorMessage: String?,
        sentAt: Long?
    )

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun deleteScheduledSmsById(id: Long)
}

data class ThreadAggregate(
    val normalizedSender: String,
    val totalCount: Int,
    val unreadCount: Int,
    val isPinned: Boolean,
    val hasNotes: Boolean = false,
    val hasScamWarning: Boolean = false,
    val chatPinnedCount: Int = 0,
    val hasMms: Boolean = false,
    val isUrgent: Boolean = false,
    val latestNoteTagColor: String? = null,
    val primarySimSlot: Int = 0,
    val primaryCarrierNameFa: String? = null
)

data class DistinctAdSenderTuple(
    val normalizedSender: String,
    val sender: String,
    val categoryName: String
)

data class UnreadDeviceSmsRef(
    val id: String,
    val deviceSmsId: Long
)
