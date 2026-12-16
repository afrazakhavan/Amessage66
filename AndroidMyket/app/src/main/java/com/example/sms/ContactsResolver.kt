package com.example.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.domain.classifier.PersianTextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class DeviceContact(
    val name: String,
    val phoneNumber: String,
    val normalizedNumber: String
) {
    val hasRealName: Boolean
        get() = ContactsResolver.hasRealContactName(name, phoneNumber)

    val displayLabel: String
        get() = if (hasRealName) name.trim() else phoneNumber
}

class ContactsResolver(private val context: Context) {

    private val cacheLock = Any()
    @Volatile private var cachedStructuredNames: Map<Long, Triple<String?, String?, String?>>? = null
    @Volatile private var cachedStructuredNamesAtMs: Long = 0L
    @Volatile private var cachedContacts: List<DeviceContact>? = null
    @Volatile private var cachedContactsLimit: Int = 0
    @Volatile private var cachedContactsAtMs: Long = 0L
    @Volatile private var cachedPhoneLookupMap: Map<String, String>? = null
    @Volatile private var cachedPhoneLookupAtMs: Long = 0L

    companion object {
        private const val CONTACTS_CACHE_TTL_MS = 60_000L
        fun hasRealContactName(rawName: String?, phoneNumber: String? = null): Boolean {
            val cleanName = rawName?.trim().orEmpty()
            if (cleanName.isBlank()) return false
            val hasLetters = cleanName.any { it.isLetter() }
            if (hasLetters) return true

            val nameDigits = PersianTextNormalizer.normalizeDigits(cleanName).filter { it.isDigit() }
            if (nameDigits.isEmpty()) return false
            val phoneDigits = PersianTextNormalizer.normalizeDigits(phoneNumber.orEmpty()).filter { it.isDigit() }
            if (nameDigits == phoneDigits) return false
            if (phoneDigits.length >= 10 && nameDigits.endsWith(phoneDigits.takeLast(10))) return false
            if (nameDigits.length >= 7) return false
            return true
        }

        fun formatStructuredFullName(
            givenName: String?,
            middleName: String?,
            familyName: String?,
            displayName: String?,
            phoneNumber: String? = null
        ): String {
            val structured = listOfNotNull(givenName, middleName, familyName)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
            val cleanDisplay = displayName?.trim().orEmpty()

            val chosen = when {
                hasRealContactName(structured, phoneNumber) -> structured
                hasRealContactName(cleanDisplay, phoneNumber) -> cleanDisplay
                else -> ""
            }
            return chosen.trim()
        }

        fun findMatchingContact(contacts: List<DeviceContact>, phoneOrAddress: String): DeviceContact? {
            if (contacts.isEmpty() || phoneOrAddress.isBlank()) return null
            val normTarget = PersianTextNormalizer.normalizeSender(phoneOrAddress)
            if (normTarget.isBlank()) return null
            val targetDigits = normTarget.filter { it.isDigit() }
            val targetTail10 = if (targetDigits.length >= 10) targetDigits.takeLast(10) else ""

            return contacts.firstOrNull { contact ->
                val contactNorm = contact.normalizedNumber.ifBlank {
                    PersianTextNormalizer.normalizeSender(contact.phoneNumber)
                }
                if (contactNorm.equals(normTarget, ignoreCase = true) ||
                    contact.phoneNumber.equals(phoneOrAddress.trim(), ignoreCase = true)
                ) {
                    true
                } else if (targetTail10.isNotEmpty()) {
                    val contactDigits = contactNorm.filter { it.isDigit() }
                    contactDigits.length >= 10 && contactDigits.takeLast(10) == targetTail10
                } else {
                    false
                }
            }
        }
    }

    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun lookupContactName(phoneOrSender: String): String? {
        if (!hasContactsPermission() || phoneOrSender.isBlank()) return null
        // Skip purely alphabetic brand names like "MELLAT"
        if (phoneOrSender.none { it.isDigit() }) return null

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneOrSender)
            )
            var contactId: Long = -1L
            var displayName: String? = null
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup.CONTACT_ID,
                    ContactsContract.PhoneLookup.DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    if (idIdx >= 0) contactId = cursor.getLong(idIdx)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                }
            }

            val structuredName = if (contactId > 0L) lookupStructuredNameForContact(contactId) else null
            val resolved = formatStructuredFullName(
                givenName = structuredName?.first,
                middleName = structuredName?.second,
                familyName = structuredName?.third,
                displayName = displayName,
                phoneNumber = phoneOrSender
            )
            resolved.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun lookupStructuredNameForContact(contactId: Long): Triple<String?, String?, String?>? {
        return try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
                ),
                "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(
                    contactId.toString(),
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                ),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val givenIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
                    val middleIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME)
                    val familyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
                    Triple(
                        if (givenIdx >= 0) cursor.getString(givenIdx) else null,
                        if (middleIdx >= 0) cursor.getString(middleIdx) else null,
                        if (familyIdx >= 0) cursor.getString(familyIdx) else null
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadStructuredNamesByContactId(
        forceRefresh: Boolean = false
    ): Map<Long, Triple<String?, String?, String?>> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedStructuredNames
            if (cached != null && (now - cachedStructuredNamesAtMs) < CONTACTS_CACHE_TTL_MS) {
                return cached
            }
        }
        val map = HashMap<Long, Triple<String?, String?, String?>>(256)
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                    ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val givenIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
                val middleIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME)
                val familyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
                while (cursor.moveToNext()) {
                    val cid = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    if (cid <= 0L) continue
                    val given = if (givenIdx >= 0) cursor.getString(givenIdx) else null
                    val middle = if (middleIdx >= 0) cursor.getString(middleIdx) else null
                    val family = if (familyIdx >= 0) cursor.getString(familyIdx) else null
                    if (!given.isNullOrBlank() || !middle.isNullOrBlank() || !family.isNullOrBlank()) {
                        map.putIfAbsent(cid, Triple(given, middle, family))
                    }
                }
            }
        } catch (_: Exception) {
            // Fall back cleanly to DISPLAY_NAME
        }
        synchronized(cacheLock) {
            cachedStructuredNames = map
            cachedStructuredNamesAtMs = System.currentTimeMillis()
        }
        return map
    }

    suspend fun loadAllContacts(
        limit: Int = 250,
        forceRefresh: Boolean = false
    ): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedContacts
            if (cached != null && cachedContactsLimit >= limit && (now - cachedContactsAtMs) < CONTACTS_CACHE_TTL_MS) {
                return@withContext if (cached.size > limit) cached.take(limit) else cached
            }
        }
        val seen = linkedSetOf<String>()
        val results = mutableListOf<DeviceContact>()
        val structuredNames = loadStructuredNamesByContactId(forceRefresh = forceRefresh)
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < limit) {
                    val cid = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (num.isNotBlank()) {
                        val norm = PersianTextNormalizer.normalizeSender(num).ifBlank { num }
                        if (seen.add(norm)) {
                            val structured = structuredNames[cid]
                            val resolvedName = formatStructuredFullName(
                                givenName = structured?.first,
                                middleName = structured?.second,
                                familyName = structured?.third,
                                displayName = displayName,
                                phoneNumber = num
                            )
                            results.add(
                                DeviceContact(
                                    name = resolvedName,
                                    phoneNumber = num,
                                    normalizedNumber = norm
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        val sorted = results.sortedWith(
            compareBy<DeviceContact> { !it.hasRealName }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayLabel }
        )
        synchronized(cacheLock) {
            cachedContacts = sorted
            cachedContactsLimit = limit
            cachedContactsAtMs = System.currentTimeMillis()
        }
        sorted
    }

    /**
     * Loads all device contacts in a single fast ContentResolver query on Dispatchers.IO
     * so syncing thousands of SMS messages does O(1) in-memory lookups without lagging the UI.
     */
    suspend fun buildPhonebookLookupMap(forceRefresh: Boolean = false): Map<String, String> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyMap()
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = cachedPhoneLookupMap
            if (cached != null && (now - cachedPhoneLookupAtMs) < CONTACTS_CACHE_TTL_MS) {
                return@withContext cached
            }
        }
        val map = HashMap<String, String>(512)
        val structuredNames = loadStructuredNamesByContactId(forceRefresh = forceRefresh)
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val cid = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (num.isNotBlank()) {
                        val structured = structuredNames[cid]
                        val resolvedName = formatStructuredFullName(
                            givenName = structured?.first,
                            middleName = structured?.second,
                            familyName = structured?.third,
                            displayName = displayName,
                            phoneNumber = num
                        )
                        if (resolvedName.isNotBlank()) {
                            val norm = PersianTextNormalizer.normalizeSender(num)
                            if (norm.isNotBlank()) {
                                map.putIfAbsent(norm, resolvedName)
                                val digits = norm.filter { it.isDigit() }
                                if (digits.length >= 10) {
                                    map.putIfAbsent("tail_${digits.takeLast(10)}", resolvedName)
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            return@withContext emptyMap()
        }
        synchronized(cacheLock) {
            cachedPhoneLookupMap = map
            cachedPhoneLookupAtMs = System.currentTimeMillis()
        }
        map
    }
}
