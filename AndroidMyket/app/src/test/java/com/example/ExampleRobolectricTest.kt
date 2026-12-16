package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SpamReportEntity
import com.example.data.model.SmsCategory
import com.example.data.model.SpamReportSyncStatus
import com.example.data.remote.SpamReportRemoteClient
import com.example.data.remote.SpamReportUploadResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read localized string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AMessage(دیوار آتشین ضد تبلیغ)", appName)
    }

    @Test
    fun `spam reports queue locally in Room and stay PENDING when server URL is empty`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.smsDao()
            val reportId = dao.insertSpamReport(
                SpamReportEntity(
                    messageId = "msg-1",
                    sender = "+983000112233",
                    normalizedSender = "3000112233",
                    sampleBody = "تبلیغ نادرست در دسته قبوض",
                    originalCategory = SmsCategory.BILLS.name,
                    reportReasonFa = "گزارش کاربر",
                    syncStatus = SpamReportSyncStatus.PENDING.name
                )
            )
            assertTrue(reportId > 0)
            assertEquals(1, dao.observeTotalSpamReportsCount().first())
            assertEquals(1, dao.observePendingSpamReportsCount().first())

            val pending = dao.getPendingSpamReports()
            assertEquals(1, pending.size)

            val uploadRes = SpamReportRemoteClient().submitReport("", pending.first())
            assertEquals(SpamReportUploadResult.EndpointNotConfigured, uploadRes)

            dao.updateSpamReportSyncState(
                id = reportId,
                status = SpamReportSyncStatus.SYNCED.name,
                code = 200,
                error = null,
                syncedAt = System.currentTimeMillis()
            )
            assertEquals(0, dao.observePendingSpamReportsCount().first())
            assertEquals(1, dao.observeTotalSpamReportsCount().first())
        } finally {
            db.close()
        }
    }

    @Test
    fun `encrypted backup round-trips safely and rejects tampered KDF or iteration count`() {
        val plain = """{"version":1,"messages":[{"body":"سلام"}]}"""
        val encrypted = com.example.security.SecurityLockHelper.encryptBackupJson(plain, "StrongPass#1405")
        assertTrue(com.example.security.SecurityLockHelper.isEncryptedBackupJson(encrypted))
        assertEquals(plain, com.example.security.SecurityLockHelper.decryptBackupJson(encrypted, "StrongPass#1405"))

        val tamperedKdf = org.json.JSONObject(encrypted).apply { put("kdf", "DES") }.toString()
        var kdfRejected = false
        try {
            com.example.security.SecurityLockHelper.decryptBackupJson(tamperedKdf, "StrongPass#1405")
        } catch (_: com.example.security.SecurityLockHelper.BackupWrongPasswordException) {
            kdfRejected = true
        }
        assertTrue(kdfRejected)

        val tamperedIterations = org.json.JSONObject(encrypted).apply { put("iterations", 100) }.toString()
        var iterRejected = false
        try {
            com.example.security.SecurityLockHelper.decryptBackupJson(tamperedIterations, "StrongPass#1405")
        } catch (_: com.example.security.SecurityLockHelper.BackupWrongPasswordException) {
            iterRejected = true
        }
        assertTrue(iterRejected)
    }

    @Test
    fun `getShareableBackupFile resolves managed backups and rejects traversal outside backups dir`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val backupsDir = java.io.File(context.filesDir, "backups").apply { mkdirs() }
            val managedFile = java.io.File(backupsDir, "amessage_test_backup.json").apply {
                writeText("""{"format":"separe_payamak_backup_v2","messages":[]}""")
            }
            val outsideFile = java.io.File(context.filesDir, "outside_secret.json").apply {
                writeText("""{"secret":true}""")
            }

            val manager = com.example.data.backup.SmsBackupManager(context, db.smsDao())
            val resolved = manager.getShareableBackupFile(managedFile.absolutePath)
            assertEquals(managedFile.canonicalFile, resolved?.canonicalFile)

            val traversalAttempt = java.io.File(backupsDir, "../outside_secret.json").absolutePath
            assertEquals(null, manager.getShareableBackupFile(traversalAttempt))
            assertEquals(null, manager.getShareableBackupFile(outsideFile.absolutePath))
            assertEquals(null, manager.getShareableBackupFile(java.io.File(backupsDir, "missing.json").absolutePath))

            managedFile.delete()
            outsideFile.delete()
        } finally {
            db.close()
        }
    }

    @Test
    fun `parseNotifications maps granular display targets and legacy channels`() {
        val client = com.example.data.remote.SepareBackendClient()
        val payload = org.json.JSONArray().apply {
            put(
                org.json.JSONObject().apply {
                    put("id", 1L)
                    put("title", "فقط پوش")
                    put("body", "اعلان سیستمی")
                    put("delivery_channel", "push")
                    put("show_push", 1)
                    put("show_dashboard", 0)
                    put("show_in_app", 0)
                }
            )
            put(
                org.json.JSONObject().apply {
                    put("id", 2L)
                    put("title", "فقط داشبورد")
                    put("body", "بنر صفحه اصلی")
                    put("delivery_channel", "in_app")
                    put("show_push", false)
                    put("show_dashboard", true)
                    put("show_in_app", false)
                }
            )
            put(
                org.json.JSONObject().apply {
                    put("id", 3L)
                    put("title", "فقط بخش اعلانات")
                    put("body", "نمایش درون لیست اعلانات")
                    put("delivery_channel", "in_app")
                    put("show_push", "0")
                    put("show_dashboard", "0")
                    put("show_in_app", "1")
                }
            )
            put(
                org.json.JSONObject().apply {
                    put("id", 4L)
                    put("title", "هر سه مورد")
                    put("body", "نمایش کامل")
                    put("delivery_channel", "both")
                    put("show_push", true)
                    put("show_dashboard", true)
                    put("show_in_app", true)
                }
            )
            put(
                org.json.JSONObject().apply {
                    put("id", 5L)
                    put("title", "ساختار قدیمی")
                    put("body", "فقط کانال قدیمی")
                    put("delivery_channel", "push")
                }
            )
        }

        val parsed = client.parseNotifications(payload)
        assertEquals(5, parsed.size)

        val pushOnly = parsed[0]
        org.junit.Assert.assertTrue(pushOnly.showPush)
        org.junit.Assert.assertFalse(pushOnly.showDashboard)
        org.junit.Assert.assertFalse(pushOnly.showInApp)
        assertEquals("push", pushOnly.deliveryChannel)

        val dashboardOnly = parsed[1]
        org.junit.Assert.assertFalse(dashboardOnly.showPush)
        org.junit.Assert.assertTrue(dashboardOnly.showDashboard)
        org.junit.Assert.assertFalse(dashboardOnly.showInApp)
        assertEquals("in_app", dashboardOnly.deliveryChannel)

        val inAppOnly = parsed[2]
        org.junit.Assert.assertFalse(inAppOnly.showPush)
        org.junit.Assert.assertFalse(inAppOnly.showDashboard)
        org.junit.Assert.assertTrue(inAppOnly.showInApp)
        assertEquals("in_app", inAppOnly.deliveryChannel)

        val allThree = parsed[3]
        org.junit.Assert.assertTrue(allThree.showPush)
        org.junit.Assert.assertTrue(allThree.showDashboard)
        org.junit.Assert.assertTrue(allThree.showInApp)
        assertEquals("both", allThree.deliveryChannel)

        val legacyPush = parsed[4]
        org.junit.Assert.assertTrue(legacyPush.showPush)
        org.junit.Assert.assertFalse(legacyPush.showDashboard)
        org.junit.Assert.assertFalse(legacyPush.showInApp)
        assertEquals("push", legacyPush.deliveryChannel)
    }

    @Test
    fun `reclassifyAllOffline moves 100 percent of thread including userCorrected, outgoing, GEMINI_AI and ad messages on panel category rule`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefsRepo = com.example.data.local.UserPreferencesRepository(context)
            val norm = com.example.domain.classifier.PersianTextNormalizer.normalizeSender("09830007788")
            prefsRepo.setSenderTabOverride(listOf(norm), com.example.data.model.MoveThreadTarget.NON_CONTACTS)
            prefsRepo.saveCloudCategoryPrefixes(mapOf("9830007788" to SmsCategory.BANK_IMPORTANT.name))
            // Verify removeSenderTabOverrides cleans up the local override key when panel rules change
            prefsRepo.removeSenderTabOverrides(listOf(norm))
            assertEquals(null, prefsRepo.settingsFlow.first().senderTabOverrides[norm])

            val dao = db.smsDao()
            val messages = listOf(
                com.example.data.local.SmsEntity(
                    id = "m1",
                    deviceSmsId = 101L,
                    sender = "+9830007788",
                    normalizedSender = norm,
                    body = "تخفیف ویژه خرید اقساطی لینک http://ad.example",
                    timestamp = 1000L,
                    isAd = true,
                    categoryName = SmsCategory.AD_SPAM.name,
                    confidence = 95,
                    adScore = 90,
                    sourceName = com.example.data.model.ClassificationSource.OFFLINE_HEURISTIC.name,
                    triggersJoined = "AD_KEYWORD",
                    reasonFa = "تبلیغات محلی",
                    extractedOtp = null,
                    needsAiReview = false
                ),
                com.example.data.local.SmsEntity(
                    id = "m2",
                    deviceSmsId = 102L,
                    sender = "30007788",
                    normalizedSender = norm,
                    body = "پیام کاربر قبلاً اصلاح‌شده",
                    timestamp = 2000L,
                    isAd = false,
                    categoryName = SmsCategory.BILLS.name,
                    confidence = 100,
                    adScore = 0,
                    sourceName = com.example.data.model.ClassificationSource.USER_RULE.name,
                    triggersJoined = "USER_FEEDBACK",
                    reasonFa = "اصلاح دستی کاربر",
                    extractedOtp = null,
                    needsAiReview = false,
                    userCorrected = true
                ),
                com.example.data.local.SmsEntity(
                    id = "m3",
                    deviceSmsId = 103L,
                    sender = "9830007788",
                    normalizedSender = norm,
                    body = "پاسخ ارسالی از کاربر",
                    timestamp = 3000L,
                    isAd = false,
                    categoryName = SmsCategory.PERSONAL.name,
                    confidence = 100,
                    adScore = 0,
                    sourceName = com.example.data.model.ClassificationSource.OFFLINE_HEURISTIC.name,
                    triggersJoined = "OUTGOING",
                    reasonFa = "ارسالی",
                    extractedOtp = null,
                    needsAiReview = false,
                    isOutgoing = true
                ),
                com.example.data.local.SmsEntity(
                    id = "m4",
                    deviceSmsId = 104L,
                    sender = "09830007788",
                    normalizedSender = norm,
                    body = "اطلاعیه سیستمی با برچسب هوش مصنوعی",
                    timestamp = 4000L,
                    isAd = false,
                    categoryName = SmsCategory.SERVICE_BILL.name,
                    confidence = 88,
                    adScore = 0,
                    sourceName = com.example.data.model.ClassificationSource.GEMINI_AI.name,
                    triggersJoined = "GEMINI_AI",
                    reasonFa = "تحلیل هوش مصنوعی",
                    extractedOtp = null,
                    needsAiReview = false
                )
            )
            dao.upsertMessages(messages)

            val repo = com.example.data.repository.SmsRepository(
                smsDao = dao,
                deviceSmsReader = com.example.sms.DeviceSmsReader(context),
                contactsResolver = com.example.sms.ContactsResolver(context),
                smsSenderManager = com.example.sms.SmsSenderManager(context),
                prefsRepo = prefsRepo
            )
            repo.reclassifyAllOffline(isVipActive = true)

            val updated = dao.getAllMessagesOnce()
            assertEquals(4, updated.size)
            updated.forEach { entity ->
                assertEquals("Message ${entity.id} must be BANK_IMPORTANT", SmsCategory.BANK_IMPORTANT, entity.category)
                assertEquals("Message ${entity.id} must not be ad", false, entity.isAd)
                assertEquals("Message ${entity.id} must not be suspicious", false, entity.isSuspicious)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `cancelSmsNotificationsForMessages cancels matching active sms notifications while preserving unread ticker`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as android.app.Application
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(nm)

        com.example.sms.SmsBroadcastReceiver.postImportantSmsNotification(
            context = context,
            messageId = "msg-notif-1",
            rawSender = "+989120001122",
            normalizedSender = "09120001122",
            displaySender = "09120001122",
            body = "پیام آزمایشی",
            timestamp = 1_700_000_000_000L,
            category = SmsCategory.PERSONAL,
            extractedOtp = null,
            scamWarningFa = null,
            bankNameFa = null,
            billTypeFa = null
        )
        nm.notify(
            com.example.sms.UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
            com.example.sms.UnreadTickerNotificationManager.buildPlaceholderNotification(context)
        )
        assertTrue(shadowNm.allNotifications.size >= 2)

        val adEntity = com.example.data.local.SmsEntity(
            id = "msg-notif-1",
            deviceSmsId = 500L,
            sender = "+989120001122",
            normalizedSender = "09120001122",
            body = "پیام آزمایشی",
            timestamp = 1_700_000_000_000L,
            isAd = true,
            categoryName = SmsCategory.AD_SPAM.name,
            confidence = 99,
            adScore = 95,
            sourceName = com.example.data.model.ClassificationSource.USER_RULE.name,
            triggersJoined = "",
            reasonFa = "تبلیغات",
            extractedOtp = null,
            needsAiReview = false
        )
        com.example.sms.SmsBroadcastReceiver.cancelSmsNotificationsForMessages(context, listOf(adEntity))

        val remainingIds = nm.activeNotifications.map { it.id }.toSet()
        val expectedSmsNotifId = com.example.sms.SmsBroadcastReceiver.resolveNotificationId("09120001122", "09120001122")
        org.junit.Assert.assertFalse("SMS notification should be cancelled", expectedSmsNotifId in remainingIds)
        assertTrue(
            "Unread ticker notification must remain active",
            com.example.sms.UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID in remainingIds
        )
    }

    @Test
    fun `reclassifyAllOffline marks newly detected VIP ads read, clears urgency, and cancels active notifications`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as android.app.Application
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefsRepo = com.example.data.local.UserPreferencesRepository(context)
            prefsRepo.saveCloudCategoryPrefixes(mapOf("9850004455" to SmsCategory.AD_SPAM.name))
            val dao = db.smsDao()
            val norm = com.example.domain.classifier.PersianTextNormalizer.normalizeSender("+9850004455")
            dao.upsertMessage(
                com.example.data.local.SmsEntity(
                    id = "ad-notif-1",
                    deviceSmsId = 601L,
                    sender = "+9850004455",
                    normalizedSender = norm,
                    body = "فروش ویژه آخر فصل",
                    timestamp = 5000L,
                    isAd = false,
                    categoryName = SmsCategory.PERSONAL.name,
                    confidence = 55,
                    adScore = 10,
                    sourceName = com.example.data.model.ClassificationSource.OFFLINE_HEURISTIC.name,
                    triggersJoined = "",
                    reasonFa = "شخصی",
                    extractedOtp = null,
                    needsAiReview = false,
                    isRead = false,
                    isUrgent = true,
                    urgencyReasonFa = "فوری"
                )
            )
            com.example.sms.SmsBroadcastReceiver.postImportantSmsNotification(
                context = context,
                messageId = "ad-notif-1",
                rawSender = "+9850004455",
                normalizedSender = norm,
                displaySender = "+9850004455",
                body = "فروش ویژه آخر فصل",
                timestamp = 5000L,
                category = SmsCategory.PERSONAL,
                extractedOtp = null,
                scamWarningFa = null,
                bankNameFa = null,
                billTypeFa = null
            )
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val notifId = com.example.sms.SmsBroadcastReceiver.resolveNotificationId(norm, "+9850004455")
            assertTrue(nm.activeNotifications.any { it.id == notifId })

            val repo = com.example.data.repository.SmsRepository(
                smsDao = dao,
                deviceSmsReader = com.example.sms.DeviceSmsReader(context),
                contactsResolver = com.example.sms.ContactsResolver(context),
                smsSenderManager = com.example.sms.SmsSenderManager(context),
                prefsRepo = prefsRepo
            )
            repo.reclassifyAllOffline(isVipActive = true)

            val reclassified = dao.getMessageById("ad-notif-1")!!
            assertTrue(reclassified.isAd)
            assertTrue(reclassified.isRead)
            org.junit.Assert.assertFalse(reclassified.isUrgent)
            org.junit.Assert.assertFalse(nm.activeNotifications.any { it.id == notifId })
        } finally {
            db.close()
        }
    }
}

