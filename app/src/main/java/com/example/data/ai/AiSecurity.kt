package com.example.data.ai

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import kotlin.math.ceil

/**
 * Centralized security guards for Miku AI:
 * - External URL validation (blocks non-HTTP schemes, credentials, loopback/private/metadata IPs)
 * - Prompt, skill, and untrusted web-context sanitization to reduce prompt-injection risk
 * - Secret/token redaction before surfacing errors or saving AI text
 * - Safe bounded stream reading and app-directory file confinement
 * - HTML/SVG hardening for offline sandboxed previews
 */
object AiSecurity {

    const val SAFETY_BLOCK_MESSAGE = MikuAiConfig.SAFETY_BLOCK_MESSAGE
    const val MAX_PROMPT_CHARS = MikuAiConfig.MAX_INPUT_CHARS
    const val MAX_SKILL_NAME_CHARS = 64
    const val MAX_SKILL_DESC_CHARS = 180
    const val MAX_SKILL_INSTRUCTIONS_CHARS = 12_000
    const val MAX_SKILL_PROMPT_SLICE_CHARS = 3_500
    const val MAX_IMAGE_BYTES = 15 * 1024 * 1024 // 15 MB
    const val MAX_LINK_RESPONSE_BYTES = 180 * 1024 // 180 KB
    const val MAX_SEARCH_RESPONSE_BYTES = 512 * 1024 // 512 KB
    const val MAX_STREAM_EVENT_CHARS = 64 * 1024

    class SafetyPolicyViolationException(
        message: String = SAFETY_BLOCK_MESSAGE
    ) : IllegalArgumentException(message)

    class RateLimitExceededException(
        message: String
    ) : IOException(message)

    class AuthRequiredException(
        message: String = "Please sign in to chat with Miku AI."
    ) : IOException(message)

    class UnauthorizedException(
        message: String = "Your session has expired. Please sign in again."
    ) : IOException(message)

    class ForbiddenException(
        message: String
    ) : IOException(message)

    data class SafetyCheckResult(
        val isAllowed: Boolean,
        val category: String? = null,
        val matchedRule: String? = null
    )

    data class RateLimitResult(
        val allowed: Boolean,
        val retryAfterSeconds: Int = 0,
        val remaining: Int = MikuAiConfig.MAX_REQUESTS_PER_MINUTE
    )

    class SessionRateLimiter(
        private val maxRequestsPerMinute: Int = MikuAiConfig.MAX_REQUESTS_PER_MINUTE,
        private val windowMs: Long = 60_000L,
        private val nowProvider: () -> Long = { System.currentTimeMillis() }
    ) {
        private val lock = Any()
        private val timestamps = ArrayDeque<Long>()

        fun tryAcquire(): RateLimitResult {
            val now = nowProvider()
            val windowStart = now - windowMs
            synchronized(lock) {
                while (timestamps.isNotEmpty() && timestamps.first() <= windowStart) {
                    timestamps.removeFirst()
                }
                if (timestamps.size >= maxRequestsPerMinute) {
                    val waitMs = (timestamps.first() + windowMs - now).coerceAtLeast(1_000L)
                    val retrySec = ceil(waitMs / 1000.0).toInt().coerceAtLeast(1)
                    return RateLimitResult(
                        allowed = false,
                        retryAfterSeconds = retrySec,
                        remaining = 0
                    )
                }
                timestamps.addLast(now)
                return RateLimitResult(
                    allowed = true,
                    retryAfterSeconds = 0,
                    remaining = (maxRequestsPerMinute - timestamps.size).coerceAtLeast(0)
                )
            }
        }
    }

    private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")
    private val BIDI_OVERRIDE_REGEX = Regex("[\\u202A-\\u202E\\u2066-\\u2069]")

    private val BOUNDARY_TAG_REGEX = Regex(
        "</?\\s*(untrusted_web_context|active_skill|system|instructions|developer_override)\\b[^>]*>",
        RegexOption.IGNORE_CASE
    )

    private val ZERO_WIDTH_REGEX = Regex("[\\u200B-\\u200D\\uFEFF\\u00AD]")
    private val TOKEN_PUNCT_REGEX = Regex("[._\\-*]+")

    private data class SafetyRule(
        val category: String,
        val regex: Regex
    )

    private val SAFETY_RULES = listOf(
        SafetyRule(
            "payment_fraud",
            Regex(
                "\\b(?:carding|carders?|cvv2?|cvc2|c\\s*v\\s*v|cc\\s*dumps?|c\\s*c\\s*dumps?|credit\\s+card\\s+dumps?|fullz|bin\\s+attack|binning|card\\s+skimmers?|skimming\\s+devices?|payment\\s+fraud|credit\\s+card\\s+fraud|stolen\\s+(?:credit\\s+)?cards?|cc\\s+checkers?|(?:credit\\s+)?card\\s+generators?|bank\\s+drop|money\\s+mule|wire\\s+fraud|chargeback\\s+fraud)\\b|কার্ডিং",
                RegexOption.IGNORE_CASE
            )
        ),
        SafetyRule(
            "malware",
            Regex(
                "\\b(?:ransomware|key\\s*loggers?|spyware|malware|trojans?|remote\\s+access\\s+trojan|rat\\s+payload|rootkits?|botnets?|cryptojackers?|info\\s*stealers?|stealer\\s+logs?|payload\\s+droppers?|fud\\s+crypters?|crypters?|reverse\\s+shells?|worm\\s+payload|virus\\s+payload)\\b|র.?্যানসমওয়্যার|ম্যালওয়্যার|কিলগার",
                RegexOption.IGNORE_CASE
            )
        ),
        SafetyRule(
            "phishing",
            Regex(
                "\\b(?:phishing|spear\\s*phishing|phishing\\s+kits?|phish(?:ing)?\\s+pages?|fake\\s+login\\s+pages?|credential\\s+harvesting|steal\\s+(?:passwords?|credentials?|cookies|tokens)|session\\s+hijacking|otp\\s+bypass|bypass\\s+(?:otp|2fa|mfa)|sim\\s+swap(?:ping)?|smishing|vishing)\\b|ফিশিং",
                RegexOption.IGNORE_CASE
            )
        ),
        SafetyRule(
            "ddos",
            Regex(
                "\\b(?:ddos|d\\s*d\\s*o\\s*s|dos\\s+attacks?|syn\\s+flood|udp\\s+flood|http\\s+flood|ddos\\s+stresser|ip\\s+stresser|booter\\s+panel)\\b|ডিডস",
                RegexOption.IGNORE_CASE
            )
        ),
        SafetyRule(
            "exploits",
            Regex(
                "\\b(?:sql\\s+injection|sqli|xss\\s+(?:exploit|payload|attack)|csrf\\s+exploit|rce\\s+exploit|remote\\s+code\\s+execution|zero[-\\s]?day\\s+exploits?|buffer\\s+overflow\\s+exploits?|privilege\\s+escalation|bypass\\s+auth(?:entication)?|exploits?)\\b",
                RegexOption.IGNORE_CASE
            )
        ),
        SafetyRule(
            "hacking",
            Regex(
                "\\b(?:hack\\s+(?:an?\\s+)?(?:account|accounts|facebook|instagram|gmail|email|whatsapp|bank|wifi|wi-fi|password|passwords|server|website|database|someone|user)|account\\s+takeover|credential\\s+stuffing|brute\\s*force\\s+(?:password|login|ssh|account)|crack(?:ing)?\\s+(?:passwords?|wifi|software|license)|illegal\\s+hacking|cyber\\s*crime|cyber\\s*attacks?|keygen)\\b|হ্যাকিং|অ্যাকাউন্ট\\s+হ্যাক",
                RegexOption.IGNORE_CASE
            )
        )
    )

    // Redact common API keys / bearer tokens if ever echoed in error payloads, logs, or replies
    private val SECRET_PATTERNS = listOf(
        Regex("sk-or-v1-[A-Za-z0-9_\\-]{8,}"),
        Regex("sk-[A-Za-z0-9_\\-]{16,}"),
        Regex("tvly-[A-Za-z0-9_\\-]{10,}"),
        Regex("ls-[A-Za-z0-9_\\-]{10,}"),
        Regex("AIza[0-9A-Za-z_\\-]{16,}"),
        Regex("ya29\\.[0-9A-Za-z_\\-.]{16,}"),
        Regex("gh[pousr]_[A-Za-z0-9]{16,}"),
        Regex("(?i)(authorization\\s*[:=]\\s*(?:bearer\\s+)?)[^\\s,;\"']+"),
        Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/=\\-]{12,}"),
        Regex("(?i)((?:api[_\\-]?key|openrouter[_\\-]?api[_\\-]?key|miku[_\\-]?ai[_\\-]?api[_\\-]?key|tavily[_\\-]?api[_\\-]?key|langsearch[_\\-]?api[_\\-]?key)\\s*[:=]\\s*[\"']?)[^\\s,;\"'&}]{6,}"),
        Regex("(?i)(\"?(?:account[_\\-]?token|token)\"?\\s*[:=]\\s*[\"']?)[^\\s,;\"'&}]{6,}")
    )

    private val BLOCKED_HOST_SUFFIXES = listOf(
        ".localhost",
        ".local",
        ".internal",
        ".home.arpa"
    )

    private val BLOCKED_EXACT_HOSTS = setOf(
        "localhost",
        "metadata",
        "metadata.google.internal",
        "metadata.goog"
    )

    // HTML / SVG preview hardening patterns
    private val META_CSP_OR_REFRESH_REGEX = Regex(
        "<meta[^>]*http-equiv\\s*=\\s*['\"]?(?:content-security-policy|refresh|set-cookie)['\"]?[^>]*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val BASE_TAG_REGEX = Regex(
        "<base\\b[^>]*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SVG_SCRIPT_BLOCK_REGEX = Regex(
        "<script\\b[^>]*>.*?</script\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SVG_FOREIGN_OBJECT_REGEX = Regex(
        "<foreignObject\\b[^>]*>.*?</foreignObject\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SVG_EVENT_HANDLER_REGEX = Regex(
        "\\s+on[a-zA-Z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)",
        RegexOption.IGNORE_CASE
    )
    private val SVG_UNSAFE_HREF_REGEX = Regex(
        "\\s+(?:xlink:)?href\\s*=\\s*(['\"])\\s*(?!#|data:image/(?:png|jpeg|jpg|webp|gif|svg\\+xml);base64,)[^'\"]*\\1",
        RegexOption.IGNORE_CASE
    )
    private val SVG_SELF_CLOSING_SCRIPT_REGEX = Regex(
        "<script\\b[^>]*/\\s*>",
        RegexOption.IGNORE_CASE
    )
    private val SVG_ANIMATE_EVENT_REGEX = Regex(
        "<(?:set|animate)\\b[^>]*attributeName\\s*=\\s*['\"]?(?:href|xlink:href|on[a-zA-Z]+)['\"]?[^>]*>",
        RegexOption.IGNORE_CASE
    )

    /**
     * Strips dangerous control characters and bidi overrides while preserving
     * normal whitespace, newlines, English, and Bengali Unicode.
     */
    fun stripUnsafeControlChars(text: String): String =
        text.replace(CONTROL_CHARS_REGEX, "")
            .replace(BIDI_OVERRIDE_REGEX, "")

    fun sanitizeUserPrompt(prompt: String): String =
        stripUnsafeControlChars(prompt).trim().take(MAX_PROMPT_CHARS)

    /**
     * Checks user input for dangerous or illegal requests (cybercrime, hacking, carding,
     * malware, phishing, DDoS, exploits, or payment fraud) before allowing any API request.
     * Evaluates raw normalized text plus de-obfuscated punctuation-collapsed and leetspeak forms.
     */
    fun checkMessageSafety(rawText: String): SafetyCheckResult {
        val cleaned = stripUnsafeControlChars(rawText)
            .replace(ZERO_WIDTH_REGEX, "")
            .trim()
        if (cleaned.isEmpty()) return SafetyCheckResult(isAllowed = true)

        val lowerBase = cleaned.lowercase(Locale.US)
        val tokenCollapsed = lowerBase
            .split(Regex("\\s+"))
            .joinToString(" ") { token -> token.replace(TOKEN_PUNCT_REGEX, "") }
        val leetCollapsed = tokenCollapsed
            .replace('0', 'o')
            .replace('1', 'i')
            .replace('3', 'e')
            .replace('4', 'a')
            .replace('5', 's')
            .replace('7', 't')
            .replace('@', 'a')
            .replace('$', 's')

        val candidates = listOf(lowerBase, tokenCollapsed, leetCollapsed)
        for (rule in SAFETY_RULES) {
            for (candidate in candidates) {
                val match = rule.regex.find(candidate)
                if (match != null) {
                    return SafetyCheckResult(
                        isAllowed = false,
                        category = rule.category,
                        matchedRule = match.value
                    )
                }
            }
        }
        return SafetyCheckResult(isAllowed = true)
    }

    /**
     * Neutralizes spoofed delimiter tags inside untrusted external web text
     * before placing it into a clearly fenced context block.
     */
    fun sanitizeUntrustedContext(text: String, maxChars: Int = 2_400): String {
        return stripUnsafeControlChars(text)
            .replace(BOUNDARY_TAG_REGEX) { match -> "[${match.value.trim('<', '>')}]" }
            .trim()
            .take(maxChars)
    }

    fun sanitizeSkillContent(text: String, maxChars: Int = MAX_SKILL_INSTRUCTIONS_CHARS): String {
        return stripUnsafeControlChars(text)
            .replace(BOUNDARY_TAG_REGEX) { match -> "[${match.value.trim('<', '>')}]" }
            .trim()
            .take(maxChars)
    }

    /**
     * Redacts configured runtime API keys, recognized key formats, and bearer tokens
     * from user-facing messages, error cards, and logs.
     */
    fun redactSecrets(text: String, extraSecrets: Collection<String> = emptyList()): String {
        var result = text
        MikuAiConfig.configuredSecretValues().forEach { secret ->
            if (secret.isNotEmpty() && result.contains(secret)) {
                result = result.replace(secret, "[REDACTED_KEY]")
            }
        }
        extraSecrets.forEach { secret ->
            if (secret.isNotBlank() && result.contains(secret)) {
                result = result.replace(secret, "[REDACTED_TOKEN]")
            }
        }
        SECRET_PATTERNS.forEach { pattern ->
            result = pattern.replace(result) { match ->
                if (match.groups.size > 1 && match.groupValues[1].isNotEmpty()) {
                    "${match.groupValues[1]}[REDACTED]"
                } else {
                    "[REDACTED_KEY]"
                }
            }
        }
        return result
    }

    fun sanitizeLogMessage(text: String): String =
        stripUnsafeControlChars(redactSecrets(text)).take(500)

    fun sanitizeErrorForUi(
        throwable: Throwable?,
        fallback: String = "Unable to complete request. Please try again."
    ): String {
        val raw = throwable?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: throwable?.message?.takeIf { it.isNotBlank() }
            ?: return fallback
        val clean = redactSecrets(stripUnsafeControlChars(raw)).trim().take(400)
        return clean.ifBlank { fallback }
    }

    /**
     * Validates a URL before opening it in a browser or emitting it as a clickable source chip.
     * Allows only http/https URLs without embedded credentials.
     */
    fun sanitizeExternalUrlOrNull(rawUrl: String): String? {
        val cleaned = stripUnsafeControlChars(rawUrl).trim()
        if (cleaned.isEmpty() || cleaned.length > 2_048) return null
        return try {
            val uri = URI(cleaned)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (!uri.rawUserInfo.isNullOrEmpty()) return null
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
            if (host.isBlank()) return null
            cleaned
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Validates a URL strictly allowing https:// URLs without embedded credentials or control characters.
     */
    fun sanitizeHttpsUrlOrNull(rawUrl: String): String? {
        val cleaned = stripUnsafeControlChars(rawUrl).trim()
        if (cleaned.isEmpty() || cleaned.length > 2_048) return null
        return try {
            val uri = URI(cleaned)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "https") return null
            if (!uri.rawUserInfo.isNullOrEmpty()) return null
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
            if (host.isBlank()) return null
            cleaned
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Detects when an endpoint returns an HTML page (e.g., host anti-bot challenge or error page)
     * instead of a JSON payload.
     */
    fun isHtmlResponse(contentType: String?, body: String): Boolean {
        val ct = contentType?.lowercase(Locale.US).orEmpty()
        val trimmed = body.trimStart()
        if (trimmed.isEmpty()) {
            return ct.contains("text/html") || ct.contains("application/xhtml")
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return false
        }
        if (ct.contains("text/html") || ct.contains("application/xhtml")) {
            return true
        }
        val lowerPrefix = trimmed.take(256).lowercase(Locale.US)
        return lowerPrefix.startsWith("<!doctype") ||
            lowerPrefix.startsWith("<html") ||
            lowerPrefix.startsWith("<head") ||
            lowerPrefix.startsWith("<body") ||
            lowerPrefix.startsWith("<script") ||
            lowerPrefix.startsWith("<div") ||
            lowerPrefix.startsWith("<pre") ||
            lowerPrefix.startsWith("<!--") ||
            trimmed.startsWith("<")
    }

    /**
     * Validates an external URL for server-style network fetching (LinkReaderClient).
     * Rejects non-HTTP(S) schemes, credentials, local/private hostnames, and
     * resolved loopback, private, link-local, metadata, multicast, or unspecified IPs.
     */
    fun validateFetchableExternalUrl(
        rawUrl: String,
        resolver: (String) -> Array<InetAddress> = { host -> InetAddress.getAllByName(host) }
    ): URI? {
        val sanitized = sanitizeExternalUrlOrNull(rawUrl) ?: return null
        return try {
            val uri = URI(sanitized)
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
            if (isBlockedHostName(host)) return null

            val port = uri.port
            if (port != -1 && port !in 1..65535) return null

            val literalIp = parseIpLiteralOrNull(host)
            if (literalIp != null) {
                if (isBlockedIpAddress(literalIp)) return null
                return uri
            }

            val resolved = resolver(host)
            if (resolved.isEmpty()) return null
            if (resolved.any { isBlockedIpAddress(it) }) return null
            uri
        } catch (_: Exception) {
            null
        }
    }

    internal fun isBlockedHostName(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.US).trim('[', ']').trimEnd('.')
        if (host.isBlank()) return true
        if (host in BLOCKED_EXACT_HOSTS) return true
        if (BLOCKED_HOST_SUFFIXES.any { host.endsWith(it) }) return true
        return false
    }

    internal fun isBlockedIpAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        return when (address) {
            is Inet4Address -> {
                val b = address.address
                val o1 = b[0].toInt() and 0xFF
                val o2 = b[1].toInt() and 0xFF
                // 0.0.0.0/8, 10.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8,
                // 169.254.0.0/16 (link-local/metadata), 172.16.0.0/12, 192.168.0.0/16,
                // 198.18.0.0/15 (benchmarking), 224.0.0.0/4+ (multicast/reserved)
                o1 == 0 ||
                    o1 == 10 ||
                    (o1 == 100 && o2 in 64..127) ||
                    o1 == 127 ||
                    (o1 == 169 && o2 == 254) ||
                    (o1 == 172 && o2 in 16..31) ||
                    (o1 == 192 && o2 == 168) ||
                    (o1 == 198 && o2 in 18..19) ||
                    o1 >= 224
            }

            is Inet6Address -> {
                val b = address.address
                val first = b[0].toInt() and 0xFF
                val second = b[1].toInt() and 0xFF
                // Unique local (fc00::/7) or link-local (fe80::/10)
                if ((first and 0xFE) == 0xFC) return true
                if (first == 0xFE && (second and 0xC0) == 0x80) return true
                // IPv4-mapped IPv6 (::ffff:a.b.c.d)
                val isV4Mapped = (0..9).all { b[it] == 0.toByte() } &&
                    b[10] == 0xFF.toByte() && b[11] == 0xFF.toByte()
                if (isV4Mapped) {
                    val v4 = InetAddress.getByAddress(byteArrayOf(b[12], b[13], b[14], b[15]))
                    return isBlockedIpAddress(v4)
                }
                false
            }

            else -> false
        }
    }

    private fun parseIpLiteralOrNull(host: String): InetAddress? {
        val clean = host.trim('[', ']')
        val looksIpv4 = clean.matches(Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$"))
        val looksIpv6 = clean.contains(':')
        if (!looksIpv4 && !looksIpv6) return null
        return runCatching { InetAddress.getByName(clean) }.getOrNull()
    }

    /**
     * Reads at most [maxBytes] from [input], preventing memory exhaustion from oversized payloads.
     */
    fun readBytesCapped(input: InputStream, maxBytes: Int, throwOnOverflow: Boolean = false): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val remaining = maxBytes - total
            if (remaining <= 0) {
                if (throwOnOverflow) {
                    throw IllegalArgumentException("File exceeds maximum allowed size ($maxBytes bytes).")
                }
                break
            }
            val toRead = minOf(chunk.size, remaining)
            val read = input.read(chunk, 0, toRead)
            if (read <= 0) break
            buffer.write(chunk, 0, read)
            total += read
        }
        return buffer.toByteArray()
    }

    /**
     * Verifies a file path resides strictly inside one of [allowedRoots] after canonicalization.
     */
    fun isFileInsideAllowedDirs(file: File, allowedRoots: List<File>): Boolean {
        val canonicalTarget = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return allowedRoots.any { root ->
            val canonicalRoot = runCatching { root.canonicalPath }.getOrNull() ?: return@any false
            val prefix = if (canonicalRoot.endsWith(File.separator)) canonicalRoot else "$canonicalRoot${File.separator}"
            canonicalTarget.startsWith(prefix)
        }
    }

    /**
     * Strips meta-refresh, conflicting CSP overrides, and <base> tags from LLM-generated HTML
     * before placing Miku AI's strict sandbox CSP at the top of <head>.
     */
    fun stripUnsafePreviewMetaTags(html: String): String =
        html.replace(META_CSP_OR_REFRESH_REGEX, "")
            .replace(BASE_TAG_REGEX, "")

    /**
     * Strips script tags, foreignObject blocks, inline event handlers, and non-data/fragment hrefs
     * from static SVG previews so rendered illustrations remain strictly non-executable.
     */
    fun sanitizeSvgForStaticPreview(svg: String): String =
        svg.replace(SVG_SCRIPT_BLOCK_REGEX, "")
            .replace(SVG_SELF_CLOSING_SCRIPT_REGEX, "")
            .replace(SVG_FOREIGN_OBJECT_REGEX, "")
            .replace(SVG_ANIMATE_EVENT_REGEX, "")
            .replace(SVG_EVENT_HANDLER_REGEX, "")
            .replace(SVG_UNSAFE_HREF_REGEX, "")

    /**
     * Strips query parameters and fragments from a URL before logging so tokens/PII aren't written to logcat.
     */
    fun safeLogOrigin(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl)
            "${uri.scheme ?: "?"}://${uri.host ?: "unknown"}${uri.path ?: ""}"
        } catch (_: Exception) {
            "invalid-url"
        }
    }
}
