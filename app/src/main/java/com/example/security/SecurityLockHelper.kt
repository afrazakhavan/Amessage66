package com.example.security

import androidx.compose.runtime.Immutable
import com.example.data.model.LinkSafetyInfo
import com.example.data.model.UrlSafetyStatus
import com.example.domain.classifier.PersianTextNormalizer
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Immutable
data class SmartNumberToken(
    val displayText: String,
    val copyValue: String,
    val start: Int,
    val endInclusive: Int
)

@Immutable
data class SmartPhoneToken(
    val displayText: String,
    val dialNumber: String,
    val start: Int,
    val endInclusive: Int
)

@Immutable
data class SmartEntitySpans(
    val linkRanges: List<IntRange>,
    val phoneRanges: List<IntRange>,
    val numberRanges: List<IntRange>
)

@Immutable
data class SmartSmsEntities(
    val links: List<String>,
    val phones: List<String>,
    val numbers: List<String>,
    val numberTokens: List<SmartNumberToken> = emptyList(),
    val phoneTokens: List<SmartPhoneToken> = emptyList(),
    val spans: SmartEntitySpans = SmartEntitySpans(emptyList(), emptyList(), emptyList())
)

object SecurityLockHelper {

    private val EMPTY_SMART_ENTITIES = SmartSmsEntities(emptyList(), emptyList(), emptyList())
    private val smartEntitiesCache = object : LinkedHashMap<String, SmartSmsEntities>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SmartSmsEntities>?): Boolean =
            size > 512
    }
    private val urlSafetyCache = object : LinkedHashMap<String, LinkSafetyInfo>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinkSafetyInfo>?): Boolean =
            size > 256
    }

    val urlRegex = Regex(
        """((?:https?://)?(?:(?:[a-zA-Z0-9-]+\.)+(?:ir|com|net|org|io|co|me|app|shop|store|online|xyz|top|click|buzz|icu|tk|ml|ga|cf)|(?:\d{1,3}\.){3}\d{1,3})(?:/[^\s\u0600-\u06FF<>"{}|\\^`\[\]]*)?)""",
        RegexOption.IGNORE_CASE
    )

    val phoneRegex = Regex(
        """(?<![\da-zA-Z])((?:\+?98|0098|0)?9\d{9}|0\d{2,3}[-\s]?\d{7,8}|\*\d{2,4}(?:\*\d+)*#)(?![\da-zA-Z])"""
    )

    // Matches card numbers (6037-9975-...), thousand-separated amounts (481,800 / 1.420.000 / ۴۵۰٬۰۰۰),
    // decimal numbers (12.50), or 2..24 digit numbers without breaking URLs or dates
    private val numberCandidateRegex = Regex(
        """(?<![\da-zA-Z/]|(?:\d\.))(\d{4}(?:[-\s]\d{4}){3}|\d{1,3}(?:[,٬،.]\d{3})+(?:\.\d{1,4})?|\d+\.\d{1,4}|\d{2,24})(?![\da-zA-Z/]|(?:\.\d))"""
    )

    // Matches alphanumeric promo/gate/tracking codes like PAYCTSC5 or ab12c or SNAPP-20 (4..24 chars, both letter & digit)
    private val alphanumericCodeRegex = Regex(
        """(?<![a-zA-Z0-9/])(?=[a-zA-Z0-9-]*[a-zA-Z])(?=[a-zA-Z0-9-]*\d)[a-zA-Z0-9][a-zA-Z0-9-]{2,22}[a-zA-Z0-9](?![a-zA-Z0-9/])"""
    )

    // Exclude Jalali/Gregorian dates (1405/09/15) and clock times (12:30) from numeric copy chips
    private val dateOrTimeRegex = Regex(
        """(?<!\d)(?:\d{4}/\d{1,2}/\d{1,2}|\d{1,2}:\d{2}(?::\d{2})?)(?!\d)"""
    )

    private val geminiModelRegex = Regex("""^[a-zA-Z0-9._-]{1,64}$""")
    private val utilityOfficialHostRegex = Regex("""^(?:[a-z0-9-]+\.)?(?:abfa|tavanir|nigc)[a-z0-9-]*\.ir$""")
    private val ipv4LiteralRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    private const val PIN_KDF_ITERATIONS = 65_000
    private const val PIN_HASH_PREFIX_SHA256 = "pbkdf2v1$"
    private const val PIN_HASH_PREFIX_SHA1 = "pbkdf2v1_sha1$"
    private val allowedBackupKdfs = setOf("PBKDF2WithHmacSHA256", "PBKDF2WithHmacSHA1")

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashPinLegacySha256(pin: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(saltHex.toByteArray(Charsets.UTF_8))
        val digest = md.digest(pin.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun derivePinPbkdf2Hex(pin: String, saltBytes: ByteArray, algorithm: String, iterations: Int): String {
        val spec = PBEKeySpec(pin.trim().toCharArray(), saltBytes, iterations, 256)
        return try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            bytesToHex(factory.generateSecret(spec).encoded)
        } finally {
            spec.clearPassword()
        }
    }

    fun hashPin(pin: String, saltHex: String): String {
        val cleanSalt = saltHex.trim()
        val saltBytes = runCatching { hexToBytes(cleanSalt) }.getOrNull()
            ?: cleanSalt.toByteArray(Charsets.UTF_8)
        val algo = selectSupportedKdfAlgorithm()
        val prefix = if (algo == "PBKDF2WithHmacSHA256") PIN_HASH_PREFIX_SHA256 else PIN_HASH_PREFIX_SHA1
        val derivedHex = derivePinPbkdf2Hex(pin, saltBytes, algo, PIN_KDF_ITERATIONS)
        return "$prefix$PIN_KDF_ITERATIONS$$derivedHex"
    }

    fun verifyPin(enteredPin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val cleanSalt = saltHex.trim()
        val expectedTrimmed = expectedHashHex.trim()

        val actualBytes = when {
            expectedTrimmed.startsWith(PIN_HASH_PREFIX_SHA256) || expectedTrimmed.startsWith(PIN_HASH_PREFIX_SHA1) -> {
                val isSha256 = expectedTrimmed.startsWith(PIN_HASH_PREFIX_SHA256)
                val algo = if (isSha256) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
                val rest = expectedTrimmed.substringAfter('$')
                val iterStr = rest.substringBefore('$', "")
                val storedHex = rest.substringAfter('$', "")
                val iterations = iterStr.toIntOrNull() ?: return false
                if (iterations !in 10_000..300_000 || storedHex.length != 64) return false
                val saltBytes = runCatching { hexToBytes(cleanSalt) }.getOrNull()
                    ?: cleanSalt.toByteArray(Charsets.UTF_8)
                val prefix = if (isSha256) PIN_HASH_PREFIX_SHA256 else PIN_HASH_PREFIX_SHA1
                val recomputed = "$prefix$iterations$${derivePinPbkdf2Hex(enteredPin, saltBytes, algo, iterations)}"
                recomputed.toByteArray(Charsets.UTF_8)
            }
            else -> hashPinLegacySha256(enteredPin, cleanSalt).toByteArray(Charsets.UTF_8)
        }
        val expectedBytes = expectedTrimmed.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    fun isValidGeminiModelName(model: String): Boolean = geminiModelRegex.matches(model.trim())

    fun sanitizeGeminiModelName(model: String?): String {
        val clean = model?.trim().orEmpty()
        return if (isValidGeminiModelName(clean)) clean else "gemini-2.5-flash"
    }

    fun validateHttpsEndpointUrl(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return Result.success("")
        if (trimmed.length > 512 || trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return Result.failure(IllegalArgumentException("نشانی سرور نامعتبر است."))
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("آدرس سرور باید با https:// شروع شود."))
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("ساختار نشانی سرور نامعتبر است."))
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("فقط پروتکل امن HTTPS مجاز است."))
        }
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return Result.failure(IllegalArgumentException("نشانی سرور نباید شامل اطلاعات کاربری باشد."))
        }
        val host = uri.host?.trim()?.lowercase()?.trimEnd('.')
        if (host.isNullOrBlank() || !host.contains(".")) {
            return Result.failure(IllegalArgumentException("نام دامنه سرور معتبر نیست."))
        }
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
            host.endsWith(".internal") || host.endsWith(".localdomain") || host == "ip6-localhost"
        ) {
            return Result.failure(IllegalArgumentException("اتصال به نشانی‌های محلی و داخلی مجاز نیست."))
        }
        val unbracketedHost = host.removeSurrounding("[", "]")
        val looksLikeIpLiteral = ipv4LiteralRegex.matches(unbracketedHost) || unbracketedHost.contains(":")
        if (looksLikeIpLiteral) {
            val addr = runCatching { InetAddress.getByName(unbracketedHost) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("آدرس IP نامعتبر است."))
            if (isDisallowedIpAddress(addr)) {
                return Result.failure(IllegalArgumentException("اتصال به آدرس IP خصوصی یا محلی مجاز نیست."))
            }
        }
        return Result.success(trimmed)
    }

    private fun isDisallowedIpAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8, 169.254.0.0/16, 172.16.0.0/12, 192.168.0.0/16, 10.0.0.0/8
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            if (b0 == 100 && b1 in 64..127) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
        } else if (addr is Inet6Address && bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            // fc00::/7 (Unique local IPv6)
            if ((b0 and 0xFE) == 0xFC) return true
        }
        return false
    }

    /**
     * Strictly allows only http:// and https:// schemes with a valid host to prevent
     * intent/javascript/file/tel/sms URI abuse or userinfo spoofing.
     */
    fun sanitizeExternalUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.length > 512) return null
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return null

        val colonIdx = trimmed.indexOf(':')
        val slashIdx = trimmed.indexOf('/')
        val hasScheme = colonIdx in 1..15 && (slashIdx == -1 || colonIdx < slashIdx)
        val normalized = if (hasScheme) {
            val scheme = trimmed.substring(0, colonIdx).lowercase()
            if (scheme != "http" && scheme != "https") return null
            trimmed
        } else {
            "https://$trimmed"
        }

        val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (!uri.rawUserInfo.isNullOrEmpty()) return null
        val host = uri.host?.trim()
        if (host.isNullOrBlank() || !host.contains('.')) return null
        return normalized
    }

    fun sanitizeSmsRecipient(raw: String): String {
        return PersianTextNormalizer.normalizeDigits(raw)
            .filter { it.isDigit() || it in "+*#" }
            .take(24)
            .trim()
    }

    private fun IntRange.overlapsAny(others: List<IntRange>): Boolean {
        return others.any { other -> this.first <= other.last && other.first <= this.last }
    }

    /**
     * Fast URL-only extraction used during bulk SMS classification to avoid running 5 regexes per SMS.
     */
    fun extractLinksOnly(body: String): List<String> {
        if (body.isBlank() || !body.contains('.')) return emptyList()
        val normalized = PersianTextNormalizer.normalizeDigits(body)
        return urlRegex.findAll(normalized)
            .mapNotNull { sanitizeExternalUrl(it.value) }
            .distinct()
            .take(5)
            .toList()
    }

    fun extractSmartEntities(body: String): SmartSmsEntities {
        if (body.isBlank()) return EMPTY_SMART_ENTITIES
        if (body.length <= 2000) {
            synchronized(smartEntitiesCache) {
                smartEntitiesCache[body]?.let { return it }
            }
        }
        var hasDot = false
        var digitCount = 0
        var hasAsciiLetter = false
        var hasDateOrTimeSep = false
        for (i in 0 until body.length) {
            val ch = body[i]
            when {
                ch == '.' -> hasDot = true
                ch == '/' || ch == ':' -> hasDateOrTimeSep = true
                ch in '0'..'9' || ch in '۰'..'۹' || ch in '٠'..'٩' -> digitCount++
                ch in 'a'..'z' || ch in 'A'..'Z' -> hasAsciiLetter = true
            }
        }
        if (digitCount < 2 && !hasDot) {
            if (body.length <= 2000) {
                synchronized(smartEntitiesCache) {
                    smartEntitiesCache[body] = EMPTY_SMART_ENTITIES
                }
            }
            return EMPTY_SMART_ENTITIES
        }
        val normalized = PersianTextNormalizer.normalizeDigits(body)

        val linkMatches = if (hasDot) {
            urlRegex.findAll(normalized)
                .mapNotNull { m ->
                    val sanitized = sanitizeExternalUrl(m.value) ?: return@mapNotNull null
                    sanitized to m.range
                }
                .toList()
        } else {
            emptyList()
        }
        val linkRanges = linkMatches.map { it.second }
        val links = linkMatches.map { it.first }.distinct().take(5)

        if (digitCount < 2) {
            val result = if (links.isEmpty()) {
                EMPTY_SMART_ENTITIES
            } else {
                SmartSmsEntities(
                    links = links,
                    phones = emptyList(),
                    numbers = emptyList(),
                    numberTokens = emptyList(),
                    phoneTokens = emptyList(),
                    spans = SmartEntitySpans(
                        linkRanges = linkRanges,
                        phoneRanges = emptyList(),
                        numberRanges = emptyList()
                    )
                )
            }
            if (body.length <= 2000) {
                synchronized(smartEntitiesCache) {
                    smartEntitiesCache[body] = result
                }
            }
            return result
        }

        val phoneMatches = if (digitCount >= 3) {
            phoneRegex.findAll(normalized)
                .filter { m -> !m.range.overlapsAny(linkRanges) }
                .mapNotNull { m ->
                    val rawSlice = body.substring(m.range.first, (m.range.last + 1).coerceAtMost(body.length)).trim()
                    val dialNum = m.value.filter { it.isDigit() || it in "+*#" }
                    if (dialNum.isBlank() || rawSlice.isBlank()) return@mapNotNull null
                    SmartPhoneToken(
                        displayText = rawSlice,
                        dialNumber = dialNum,
                        start = m.range.first,
                        endInclusive = m.range.last
                    )
                }
                .toList()
        } else {
            emptyList()
        }
        val distinctPhoneTokens = phoneMatches.distinctBy { it.dialNumber }.take(5)
        val phoneRanges = phoneMatches.map { it.start..it.endInclusive }
        val phones = distinctPhoneTokens.map { it.displayText }

        val dateOrTimeRanges = if (hasDateOrTimeSep) {
            dateOrTimeRegex.findAll(normalized).map { it.range }.toList()
        } else {
            emptyList()
        }
        val excludedRanges = linkRanges + phoneRanges + dateOrTimeRanges

        val numericMatches = numberCandidateRegex.findAll(normalized)
            .filter { m -> !m.range.overlapsAny(excludedRanges) }
            .mapNotNull { m ->
                val rawSlice = body.substring(m.range.first, (m.range.last + 1).coerceAtMost(body.length))
                val digitsOnly = m.value.filter { it.isDigit() }
                if (digitsOnly.length < 2) return@mapNotNull null
                SmartNumberToken(
                    displayText = rawSlice,
                    copyValue = rawSlice,
                    start = m.range.first,
                    endInclusive = m.range.last
                )
            }
            .toList()

        val numericRanges = numericMatches.map { it.start..it.endInclusive }
        val alphaMatches = if (hasAsciiLetter) {
            alphanumericCodeRegex.findAll(normalized)
                .filter { m -> !m.range.overlapsAny(excludedRanges) && !m.range.overlapsAny(numericRanges) }
                .map { m ->
                    val rawSlice = body.substring(m.range.first, (m.range.last + 1).coerceAtMost(body.length))
                    SmartNumberToken(
                        displayText = rawSlice,
                        copyValue = rawSlice,
                        start = m.range.first,
                        endInclusive = m.range.last
                    )
                }
                .toList()
        } else {
            emptyList()
        }

        val allTokens = (numericMatches + alphaMatches).sortedBy { it.start }
        val numberRanges = allTokens.map { it.start..it.endInclusive }
        val distinctTokens = allTokens
            .distinctBy { it.copyValue }
            .take(12)
        val numbers = distinctTokens.map { it.copyValue }

        val result = SmartSmsEntities(
            links = links,
            phones = phones,
            numbers = numbers,
            numberTokens = distinctTokens,
            phoneTokens = distinctPhoneTokens,
            spans = SmartEntitySpans(
                linkRanges = linkRanges,
                phoneRanges = phoneRanges,
                numberRanges = numberRanges
            )
        )
        if (body.length <= 2000) {
            synchronized(smartEntitiesCache) {
                smartEntitiesCache[body] = result
            }
        }
        return result
    }

    fun resolveOtpInOriginalScript(body: String, normalizedOtp: String): String {
        if (normalizedOtp.isBlank() || body.isBlank()) return normalizedOtp
        if (body.contains(normalizedOtp)) return normalizedOtp

        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val persianOtp = buildString(normalizedOtp.length) {
            for (ch in normalizedOtp) {
                if (ch in '0'..'9') append(persianDigits[ch - '0']) else append(ch)
            }
        }
        if (body.contains(persianOtp)) return persianOtp

        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        val arabicOtp = buildString(normalizedOtp.length) {
            for (ch in normalizedOtp) {
                if (ch in '0'..'9') append(arabicDigits[ch - '0']) else append(ch)
            }
        }
        if (body.contains(arabicOtp)) return arabicOtp

        return normalizedOtp
    }

    private val shortenerDomains = setOf(
        "b2n.ir", "yun.ir", "zil.ink", "bit.ly", "tinyurl.com", "t.co", "is.gd",
        "cutt.ly", "rb.gy", "shorturl.at", "goo.gl", "ow.ly", "2ad.ir", "u2b.ir",
        "s.id", "v.gd", "rebrand.ly", "yek.link", "lnkd.in", "buff.ly", "opizo.com", "tny.im"
    )

    private val highRiskTldSet = setOf("xyz", "top", "click", "buzz", "icu", "tk", "ml", "ga", "cf", "apk")
    private val ipHostRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")

    private val officialDomainsForSafety = setOf(
        "gov.ir", "my.gov.ir", "sso.my.gov.ir", "tax.gov.ir", "sabteahval.ir", "iran.gov.ir", "dolat.ir",
        "adliran.ir", "epolice.ir", "tamin.ir", "tavanir.org.ir", "abfa.ir", "nww.ir", "ghabz.ir",
        "bargheman.com", "nigc.ir", "tci.ir", "post.ir", "tipaxco.com", "mahex.com", "chaparnet.com", "iran.ir",
        "shaparak.ir", "bmi.ir", "my.bmi.ir", "baam.ir", "bankmellat.ir", "mellat.ir", "tejaratbank.ir",
        "bsi.ir", "banksepah.ir", "sepahbank.ir", "sb24.ir", "sb24.com", "bpi.ir",
        "parsian-bank.ir", "pec.ir", "sep.ir", "sadadpsp.ir", "behpardakht.com",
        "blubank.com", "blubank.ir", "blu.bank", "wepod.ir", "pod.ir", "bankino.ir", "sibbank.ir",
        "qmb.ir", "rqb.ir", "shahr-bank.ir", "refah-bank.ir", "bank-maskan.ir", "bki.ir",
        "enbank.ir", "sinabank.ir", "day24.ir", "bankday.ir", "karafarinbank.ir",
        "ba24.ir", "postbank.ir", "tourismbank.ir", "gardeshgari.ir", "melalbank.ir",
        "sarmayebank.ir", "bim.ir", "ttbank.ir", "izbank.ir", "middleeastbank.ir", "khavarmianeh.ir",
        "sejam.ir", "csdiran.ir", "emofid.com", "agah.com",
        "724.ir", "asanpardakht.ir", "asanpardakht.net", "ewano.app", "ewano.ir",
        "digikala.com", "dgkl.ir", "digistyle.com", "mydigipay.com", "digipay.ir", "fidibo.com",
        "snapp.ir", "snapp.taxi", "snappfood.ir", "snapppay.ir", "snapp.link", "snappmarket.com", "snapp.market", "snapptrip.com", "snappdoctor.ir",
        "tapsi.ir", "basalam.com", "torob.com", "divar.ir", "sheypoor.com", "alibaba.ir", "mrbilit.com", "flightio.com", "jabama.com", "otaghak.com",
        "okala.com", "banimode.com", "khanoumi.com", "taghche.com",
        "azki.com", "bimebazar.com", "iraninsurance.ir", "bimehiran.ir",
        "nobitex.ir", "wallex.ir", "bitpin.ir", "ramzinex.com", "tetherland.com",
        "milligold.ir", "wallgold.ir", "talasea.ir", "goldika.ir",
        "irancell.ir", "my.irancell.ir", "lenz.ir", "mci.ir", "my.mci.ir", "hamrah.ir", "hamrah-aval.ir", "hamraheman.ir",
        "rightel.ir", "my.rightel.ir", "shatel.ir", "my.shatel.ir", "asiatech.ir", "mobinnet.net", "hiweb.ir",
        "cafebazaar.ir", "myket.ir", "play.google.com"
    )

    fun extractHostFromUrl(url: String): String {
        return url.trim()
            .trim('\u200C', '\u200D', '\u200E', '\u200F')
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .removePrefix("www.")
            .trim('\u200C', '\u200D', '\u200E', '\u200F', '.', ',', '،', ';', '؛')
    }

    fun isSuspiciousShortenedUrl(url: String): Boolean {
        val host = extractHostFromUrl(url)
        if (host.isBlank()) return false
        return shortenerDomains.any { host == it || host.endsWith(".$it") }
    }

    private fun isVerifiedOfficialUrlHost(host: String): Boolean {
        if (host.isBlank()) return false
        if (officialDomainsForSafety.any { host == it || host.endsWith(".$it") }) return true
        return utilityOfficialHostRegex.matches(host)
    }

    private val spoofingTargetStems = listOf(
        "mellat", "bankmellat", "melli", "bmi", "tejarat", "tejaratbank",
        "saderat", "sepah", "pasargad", "parsian", "saman", "blubank",
        "shaparak", "adliran", "epolice", "sana", "gov", "tamin", "tavanir",
        "sadadpsp", "behpardakht", "digikala", "snapp", "irancell"
    )

    private val urlLikeUnicodeTokenRegex = Regex(
        """(?:https?://|www\.)?[a-zA-Z0-9\u0400-\u04FF\u0370-\u03FF-]{2,63}(?:\.[a-zA-Z0-9\u0400-\u04FF\u0370-\u03FF-]{2,63})*\.[a-zA-Z\u0400-\u04FF\u0370-\u03FF]{2,12}(?:/[^\s]*)?"""
    )

    /**
     * Detects Unicode homograph spoofing (Cyrillic/Greek/bidi characters mixed in domain host),
     * Punycode `xn--` labels, or digit/letter lookalike impersonation of Iranian banks/gov domains.
     * Note: Persian ZWNJ (\u200C) and ZWJ (\u200D) are standard Persian script characters and must NOT trigger false alerts.
     */
    fun detectHomographAttack(urlOrHost: String): String? {
        val raw = urlOrHost.trim()
        if (raw.isBlank()) return null
        val hasBidiOrInvisibleSpoof = raw.any {
            it == '\u200B' || it == '\uFEFF' ||
                it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069'
        }
        if (hasBidiOrInvisibleSpoof) {
            return "نشانی مشکوک حاوی کاراکترهای نامرئی تغییر جهت متن"
        }

        val host = extractHostFromUrl(raw).ifBlank { raw.lowercase() }
        if (isVerifiedOfficialUrlHost(host)) return null

        val hasCyrillic = host.any { it in '\u0400'..'\u04FF' }
        val hasGreek = host.any { it in '\u0370'..'\u03FF' }
        if (hasCyrillic || hasGreek) {
            return "حمله هم‌شکل‌سازی (Homograph): استفاده از حروف جعلی سیریلیک یا یونانی در نشانی «$host»"
        }
        if (host.contains("xn--")) {
            return "حمله هم‌شکل‌سازی (Punycode): نشانی «$host» با کاراکترهای غیرلاتین کدگذاری شده است"
        }

        // Visual ASCII lookalike normalization (e.g. me11at -> mellat, ad1iran -> adliran, ep0lice -> epolice)
        val mainLabels = host.substringBeforeLast('.', host)
        val skeleton = mainLabels
            .replace("rn", "m")
            .replace("vv", "w")
            .replace('0', 'o')
            .replace('1', 'l')
            .replace('3', 'e')
            .replace('4', 'a')
            .replace('5', 's')
        val skeletonI = mainLabels
            .replace('0', 'o')
            .replace('1', 'i')
        val matchesSpoofedStem = spoofingTargetStems.any { stem ->
            (skeleton.contains(stem) || skeletonI.contains(stem)) &&
                (!mainLabels.contains(stem) || (!host.endsWith(".ir") && !host.endsWith(".com")))
        }
        if (matchesSpoofedStem) {
            return "دامنه مشابه و فیشینگ (Homograph Lookalike): شبیه‌سازی نام بانک یا سامانه رسمی در «$host»"
        }
        return null
    }

    fun detectRawHomographInBody(body: String): String? {
        if (body.isBlank()) return null
        for (match in urlLikeUnicodeTokenRegex.findAll(body)) {
            val token = match.value
            val warning = detectHomographAttack(token)
            if (warning != null) return warning
        }
        return null
    }

    fun analyzeUrlSafety(url: String, isContact: Boolean = false): LinkSafetyInfo {
        val cacheKey = if (url.length <= 512) "$isContact|$url" else null
        if (cacheKey != null) {
            synchronized(urlSafetyCache) {
                urlSafetyCache[cacheKey]?.let { return it }
            }
        }
        val sanitized = sanitizeExternalUrl(url) ?: url.trim()
        val host = extractHostFromUrl(sanitized).ifBlank { sanitized }
        val lower = sanitized.lowercase()
        val tld = host.substringAfterLast('.', "")
        val homographWarning = detectHomographAttack(sanitized)
        val result = when {
            homographWarning != null -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.HIGH_RISK_PHISHING,
                labelFa = "هشدار حمله هم‌شکل‌سازی (Homograph)",
                detailFa = homographWarning
            )
            lower.contains(".apk") || ipHostRegex.matches(host) || tld in highRiskTldSet -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.HIGH_RISK_PHISHING,
                labelFa = "هشدار فیشینگ / لینک پرخطر",
                detailFa = "این نشانی ($host) دارای الگوی پرخطر (فایل نصبی یا دامنه مشکوک) است."
            )
            isVerifiedOfficialUrlHost(host) -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.SAFE_VERIFIED,
                labelFa = "پیش‌نمایش امن • دامنه رسمی",
                detailFa = "نشانی معتبر شناخته‌شده ($host)"
            )
            isSuspiciousShortenedUrl(sanitized) && !isContact -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.SUSPICIOUS_SHORTENER,
                labelFa = "لینک کوتاه‌شده مشکوک",
                detailFa = "مقصد واقعی لینک ($host) پنهان است؛ پیش از بازکردن دقت کنید."
            )
            isContact -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.SAFE_CONTACT,
                labelFa = "پیش‌نمایش امن • لینک مخاطب",
                detailFa = "ارسال‌شده توسط مخاطب ذخیره‌شده ($host)"
            )
            else -> LinkSafetyInfo(
                url = sanitized,
                host = host,
                status = UrlSafetyStatus.NEUTRAL,
                labelFa = "پیوند خارجی",
                detailFa = "دامنه: $host (فرستنده ناشناس)"
            )
        }
        if (cacheKey != null) {
            synchronized(urlSafetyCache) {
                urlSafetyCache[cacheKey] = result
            }
        }
        return result
    }

    fun isWithinDndQuietHours(
        nowMillis: Long,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val end = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        return when {
            start == end -> true
            start < end -> nowMinutes in start until end
            else -> nowMinutes >= start || nowMinutes < end
        }
    }

    class BackupPasswordRequiredException(message: String) : IllegalStateException(message)
    class BackupWrongPasswordException(message: String) : IllegalArgumentException(message)

    fun isEncryptedBackupJson(rawText: String): Boolean {
        return runCatching {
            val trimmed = rawText.trim()
            if (!trimmed.startsWith("{")) return false
            JSONObject(trimmed).optString("format") == "separe_payamak_encrypted_v1"
        }.getOrDefault(false)
    }

    private fun bytesToHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        for (ch in clean) {
            val isHex = ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
            require(isHex) { "Invalid hex character" }
        }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray, algorithm: String, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun selectSupportedKdfAlgorithm(): String {
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            "PBKDF2WithHmacSHA256"
        } catch (_: Exception) {
            "PBKDF2WithHmacSHA1"
        }
    }

    fun encryptBackupJson(
        plainJson: String,
        password: String,
        meta: JSONObject = JSONObject()
    ): String {
        require(password.isNotEmpty()) { "رمز عبور پشتیبان نمی‌تواند خالی باشد." }
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val iterations = 65_000
        val kdf = selectSupportedKdfAlgorithm()
        val key = deriveAesKey(password, salt, kdf, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = JSONObject().apply {
            put("format", "separe_payamak_encrypted_v1")
            put("kdf", kdf)
            put("iterations", iterations)
            put("salt", bytesToHex(salt))
            put("iv", bytesToHex(iv))
            put("cipher", bytesToHex(encrypted))
            put("exportedAt", System.currentTimeMillis())
            put("meta", meta)
        }
        return envelope.toString(2)
    }

    fun decryptBackupJson(envelopeJson: String, password: String?): String {
        val root = JSONObject(envelopeJson)
        if (root.optString("format") != "separe_payamak_encrypted_v1") {
            return envelopeJson
        }
        if (password.isNullOrEmpty()) {
            throw BackupPasswordRequiredException("این فایل پشتیبان با رمز عبور رمزنگاری شده است.")
        }
        val kdf = root.optString("kdf", "PBKDF2WithHmacSHA256").trim()
        if (kdf !in allowedBackupKdfs) {
            throw BackupWrongPasswordException("الگوریتم رمزنگاری فایل پشتیبان معتبر نیست.")
        }
        val rawIterations = root.optInt("iterations", 65_000)
        if (rawIterations !in 10_000..300_000) {
            throw BackupWrongPasswordException("تنظیمات رمزگشایی فایل پشتیبان نامعتبر است.")
        }
        return try {
            val salt = hexToBytes(root.getString("salt"))
            val iv = hexToBytes(root.getString("iv"))
            val cipherBytes = hexToBytes(root.getString("cipher"))
            require(salt.size == 16 && iv.size == 12 && cipherBytes.size >= 16)
            val key = deriveAesKey(password, salt, kdf, rawIterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            throw BackupWrongPasswordException("رمز عبور فایل پشتیبان اشتباه است یا فایل آسیب دیده است.")
        }
    }
}
