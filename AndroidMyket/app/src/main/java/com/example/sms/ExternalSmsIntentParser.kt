package com.example.sms

import com.example.security.SecurityLockHelper
import java.io.ByteArrayOutputStream

data class ExternalSmsComposeRequest(
    val id: Long,
    val recipient: String,
    val body: String = ""
)

data class ParsedExternalSmsPayload(
    val recipient: String,
    val body: String
)

object ExternalSmsIntentParser {

    private val smsSchemes = setOf("sms", "smsto", "mms", "mmsto")

    fun parseFromRawParts(
        scheme: String?,
        rawSchemeSpecificPart: String?,
        extraAddresses: String? = null,
        extraBody: String? = null
    ): ParsedExternalSmsPayload? {
        val cleanScheme = scheme?.trim()?.lowercase()
        val hasSmsScheme = cleanScheme in smsSchemes
        if (!hasSmsScheme) {
            return null
        }

        val rawSsp = rawSchemeSpecificPart.orEmpty()
        val recipientSegmentRaw = rawSsp.substringBefore('?')
        val querySegmentRaw = if ('?' in rawSsp) rawSsp.substringAfter('?') else ""

        val decodedRecipientSegment = percentDecodeUtf8(recipientSegmentRaw)
            .removePrefix("//")
            .trim()

        val uriRecipient = decodedRecipientSegment
            .split(',', ';')
            .firstNotNullOfOrNull { candidate ->
                SecurityLockHelper.sanitizeSmsRecipient(candidate).takeIf { it.isNotBlank() }
            }
            .orEmpty()

        val fallbackExtraRecipient = extraAddresses.orEmpty()
            .split(',', ';')
            .firstNotNullOfOrNull { candidate ->
                SecurityLockHelper.sanitizeSmsRecipient(candidate).takeIf { it.isNotBlank() }
            }
            .orEmpty()

        val finalRecipient = uriRecipient.ifBlank { fallbackExtraRecipient }

        val queryBody = extractQueryBody(querySegmentRaw)
        val finalBody = queryBody
            .ifBlank { extraBody.orEmpty().trim() }
            .take(2000)

        return ParsedExternalSmsPayload(
            recipient = finalRecipient,
            body = finalBody
        )
    }

    private fun extractQueryBody(query: String): String {
        if (query.isBlank()) return ""
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            val key = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val normalizedKey = percentDecodeUtf8(key).trim().lowercase()
            if (normalizedKey == "body" || normalizedKey == "sms_body") {
                val rawValue = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
                return percentDecodeUtf8(rawValue).trim()
            }
        }
        return ""
    }

    /**
     * Percent-decodes UTF-8 URI sequences without altering literal '+' signs in phone numbers or SMS bodies.
     */
    internal fun percentDecodeUtf8(input: String): String {
        if (input.isEmpty() || !input.contains('%')) return input
        val out = ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '%' && i + 2 < input.length) {
                val hi = input[i + 1].digitToIntOrNull(16)
                val lo = input[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
