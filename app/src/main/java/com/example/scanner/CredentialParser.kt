package com.example.scanner

import com.example.data.model.CredentialCategory
import com.example.data.model.DetectedCredential
import com.example.data.model.DetectionConfidence
import com.example.data.model.ScanSourceType
import java.util.UUID

/**
 * On-device heuristic credential parser for OCR output from photos, screenshots, and PDF documents.
 * Extracts usernames, emails, account IDs, passwords, PINs, Wi-Fi keys, recovery codes, and websites.
 */
object CredentialParser {

    private val EMAIL_REGEX = Regex(
        """[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""
    )
    private val URL_REGEX = Regex(
        """(?:https?://)?(?:www\.)?[a-zA-Z0-9\-]+(?:\.[a-zA-Z0-9\-]+)+(?:/[^\s]*)?"""
    )

    private val SERVICE_LABEL_REGEX = Regex(
        """^(?:service|site|website|web|portal|app|application|account\s*name|provider|platform|bank|host|server|system|title)\s*[:=\-—]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val WIFI_SSID_REGEX = Regex(
        """^(?:ssid|network\s*name|wi-?fi\s*name|wi-?fi|network|wlan)\s*[:=\-—]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val USERNAME_LABEL_REGEX = Regex(
        """^(?:user\s*name|username|user\s*id|userid|user|login\s*id|login|e-?mail(?:\s*address)?|mail|account\s*(?:id|number|#|no\.?)|member\s*id|handle|sign\s*in|id)\s*[:=\-—]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val PASSWORD_LABEL_REGEX = Regex(
        """^(?:pass\s*word|password|pass\s*code|passcode|pass\s*phrase|passphrase|pass|pwd|pw|pin(?:\s*code)?|secret(?:\s*key)?|security\s*key|network\s*key|wpa\d?(?:\s*key)?|psk|access\s*code|recovery\s*(?:code|key)|backup\s*code|api\s*key|auth\s*token|token|key)\s*[:=\-—]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val STANDALONE_USERNAME_HEADER = Regex(
        """^(?:user\s*name|username|user\s*id|login|e-?mail(?:\s*address)?|ssid|network\s*name)\s*[:=\-—]?$""",
        RegexOption.IGNORE_CASE
    )
    private val STANDALONE_PASSWORD_HEADER = Regex(
        """^(?:pass\s*word|password|passcode|pass|pwd|pin(?:\s*code)?|security\s*key|network\s*key|wpa\d?|secret\s*key|recovery\s*code)\s*[:=\-—]?$""",
        RegexOption.IGNORE_CASE
    )
    private val STANDALONE_SERVICE_HEADER = Regex(
        """^(?:service|website|site|account|portal|provider|app)\s*[:=\-—]?$""",
        RegexOption.IGNORE_CASE
    )

    private val NOISE_LINES = setOf(
        "sign in", "log in", "login", "forgot password?", "forgot password",
        "remember me", "keep me signed in", "continue", "submit", "next",
        "show password", "hide password", "create account", "sign up",
        "terms of service", "privacy policy", "cancel", "ok", "done"
    )

    private data class WorkingRecord(
        var title: String = "",
        var username: String = "",
        var password: String = "",
        var website: String = "",
        var isWifi: Boolean = false,
        val snippetLines: MutableList<String> = mutableListOf()
    ) {
        fun hasCredentialSignal(): Boolean =
            username.isNotBlank() || password.isNotBlank()
    }

    fun parseText(
        rawText: String,
        sourceType: ScanSourceType,
        sourceLabel: String,
        previewUri: String? = null
    ): List<DetectedCredential> {
        if (rawText.isBlank()) return emptyList()

        val rawLines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }

        val results = mutableListOf<WorkingRecord>()
        var current = WorkingRecord()
        var pendingHeader: String? = null
        var lastCandidateHeading = ""

        fun flushCurrent() {
            if (current.hasCredentialSignal()) {
                if (current.title.isBlank() && lastCandidateHeading.isNotBlank()) {
                    current.title = lastCandidateHeading
                }
                results.add(current)
                current = WorkingRecord()
                lastCandidateHeading = ""
            }
        }

        var index = 0
        while (index < rawLines.size) {
            val line = rawLines[index]

            if (line.isBlank()) {
                // Blank line separates distinct credential blocks if current already has both or strong fields
                if (current.username.isNotBlank() && current.password.isNotBlank()) {
                    flushCurrent()
                }
                pendingHeader = null
                index++
                continue
            }

            if (isNoiseLine(line)) {
                index++
                continue
            }

            // Handle next-line value for standalone header like "Username:" on line N, value on line N+1
            if (pendingHeader != null) {
                when (pendingHeader) {
                    "USER" -> {
                        if (current.username.isNotBlank() && current.password.isNotBlank()) {
                            flushCurrent()
                        }
                        current.username = cleanValue(line)
                        current.snippetLines.add("Username: ${current.username}")
                    }
                    "PASS" -> {
                        current.password = cleanValue(line)
                        current.snippetLines.add("Secret: ${maskForSnippet(current.password)}")
                    }
                    "SERVICE" -> {
                        if (current.hasCredentialSignal()) flushCurrent()
                        current.title = cleanServiceName(line)
                        extractDomain(line)?.let { if (current.website.isBlank()) current.website = it }
                        current.snippetLines.add(line)
                    }
                }
                pendingHeader = null
                index++
                continue
            }

            // Check standalone headers where value is on the following line
            when {
                STANDALONE_USERNAME_HEADER.matches(line) -> {
                    if (line.contains("ssid", ignoreCase = true) || line.contains("network", ignoreCase = true)) {
                        current.isWifi = true
                    }
                    pendingHeader = "USER"
                    index++
                    continue
                }
                STANDALONE_PASSWORD_HEADER.matches(line) -> {
                    pendingHeader = "PASS"
                    index++
                    continue
                }
                STANDALONE_SERVICE_HEADER.matches(line) -> {
                    pendingHeader = "SERVICE"
                    index++
                    continue
                }
            }

            // Check inline Wi-Fi SSID label
            val wifiMatch = WIFI_SSID_REGEX.find(line)
            if (wifiMatch != null) {
                if (current.username.isNotBlank() && current.password.isNotBlank()) {
                    flushCurrent()
                }
                val ssid = cleanValue(wifiMatch.groupValues[1])
                if (ssid.isNotBlank()) {
                    current.isWifi = true
                    if (current.title.isBlank()) current.title = "$ssid Wi-Fi"
                    current.username = ssid
                    current.snippetLines.add(line)
                    index++
                    continue
                }
            }

            // Check inline Service/Website label
            val serviceMatch = SERVICE_LABEL_REGEX.find(line)
            if (serviceMatch != null) {
                val value = cleanValue(serviceMatch.groupValues[1])
                if (value.isNotBlank()) {
                    if (current.hasCredentialSignal()) {
                        flushCurrent()
                    }
                    extractDomain(value)?.let { current.website = it }
                    current.title = cleanServiceName(value)
                    current.snippetLines.add(line)
                    index++
                    continue
                }
            }

            // Check inline Username / Email / Login label
            val userMatch = USERNAME_LABEL_REGEX.find(line)
            if (userMatch != null) {
                val value = cleanValue(userMatch.groupValues[1])
                if (value.isNotBlank() && !isPlaceholderValue(value)) {
                    if (current.username.isNotBlank() && current.password.isNotBlank()) {
                        flushCurrent()
                    } else if (current.username.isNotBlank() && !value.contains("@")) {
                        flushCurrent()
                    }
                    current.username = value
                    current.snippetLines.add(line)
                    index++
                    continue
                }
            }

            // Check inline Password / PIN / Key label
            val passMatch = PASSWORD_LABEL_REGEX.find(line)
            if (passMatch != null) {
                val value = cleanValue(passMatch.groupValues[1])
                if (value.isNotBlank() && !isPlaceholderValue(value)) {
                    if (current.password.isNotBlank()) {
                        flushCurrent()
                    }
                    current.password = value
                    current.snippetLines.add(
                        line.substringBefore(value) + maskForSnippet(value)
                    )
                    index++
                    continue
                }
            }

            // Check for standalone email address
            val emailMatch = EMAIL_REGEX.find(line)
            if (emailMatch != null) {
                val email = emailMatch.value
                if (current.username.isNotBlank() && current.password.isNotBlank()) {
                    flushCurrent()
                }
                if (current.username.isBlank()) {
                    current.username = email
                    current.snippetLines.add(line)
                }
                // Check if the same line also contains a URL
                extractDomain(line.replace(email, ""))?.let {
                    if (current.website.isBlank()) current.website = it
                }
                index++
                continue
            }

            // Check for URL / domain
            val domain = extractDomain(line)
            if (domain != null) {
                if (current.hasCredentialSignal() && current.website.isNotBlank()) {
                    flushCurrent()
                }
                if (current.website.isBlank()) {
                    current.website = domain
                    if (current.title.isBlank()) {
                        current.title = serviceTitleFromDomain(domain)
                    }
                    current.snippetLines.add(line)
                }
                index++
                continue
            }

            // Track short title-like heading lines (e.g., "Netflix Account", "GitHub", "Chase Bank")
            if (isLikelyHeading(line)) {
                if (current.username.isNotBlank() && current.password.isNotBlank()) {
                    flushCurrent()
                }
                lastCandidateHeading = cleanServiceName(line)
            }

            index++
        }

        flushCurrent()

        return results
            .filter { it.username.isNotBlank() || it.password.isNotBlank() }
            .distinctBy { "${it.title.lowercase()}|${it.username.lowercase()}|${it.password}" }
            .map { rec ->
                val resolvedWebsite = rec.website.ifBlank {
                    inferWebsiteFromEmail(rec.username)
                }
                val resolvedTitle = rec.title.ifBlank {
                    when {
                        rec.isWifi && rec.username.isNotBlank() -> "${rec.username} Wi-Fi"
                        resolvedWebsite.isNotBlank() -> serviceTitleFromDomain(resolvedWebsite)
                        rec.username.contains("@") -> {
                            val domainPart = rec.username.substringAfter("@").substringBefore(".")
                            domainPart.replaceFirstChar { it.uppercase() } + " Account"
                        }
                        else -> sourceLabel.substringBeforeLast(".").take(28).ifBlank { "Scanned Account" }
                    }
                }
                val confidence = when {
                    rec.username.isNotBlank() && rec.password.isNotBlank() -> DetectionConfidence.HIGH
                    rec.password.isNotBlank() || (rec.username.isNotBlank() && resolvedWebsite.isNotBlank()) ->
                        DetectionConfidence.MEDIUM
                    else -> DetectionConfidence.LOW
                }
                val category = inferCategory(
                    title = resolvedTitle,
                    website = resolvedWebsite,
                    username = rec.username,
                    isWifi = rec.isWifi
                )
                DetectedCredential(
                    tempId = UUID.randomUUID().toString(),
                    title = resolvedTitle,
                    username = rec.username,
                    password = rec.password,
                    website = resolvedWebsite,
                    category = category,
                    notes = if (rec.password.isBlank()) {
                        "Username detected during scan. Add password if needed."
                    } else "",
                    confidence = confidence,
                    sourceType = sourceType,
                    sourceLabel = sourceLabel,
                    rawSnippet = rec.snippetLines.take(4).joinToString("\n"),
                    previewUri = previewUri,
                    isSelected = confidence != DetectionConfidence.LOW || results.size <= 3
                )
            }
    }

    private fun isNoiseLine(line: String): Boolean {
        val lower = line.lowercase().trim()
        if (lower in NOISE_LINES) return true
        if (lower.length <= 2) return true
        // Common phone status bar timestamps like 12:34 or 9:41 AM or battery 85%
        if (Regex("""^\d{1,2}:\d{2}(?:\s*[ap]m)?$""", RegexOption.IGNORE_CASE).matches(lower)) return true
        if (Regex("""^\d{1,3}%$""").matches(lower)) return true
        return false
    }

    private fun isPlaceholderValue(value: String): Boolean {
        val lower = value.lowercase().trim()
        return lower in setOf(
            "enter password", "enter your password", "your password",
            "enter username", "enter email", "email address", "********", "••••••••",
            "required", "optional", "none", "n/a"
        ) || lower.all { it == '*' || it == '•' || it == '●' }
    }

    private fun isLikelyHeading(line: String): Boolean {
        if (line.length !in 3..42) return false
        if (line.contains("@") || line.contains("://")) return false
        val words = line.split(Regex("\\s+"))
        if (words.size > 5) return false
        val letterCount = line.count { it.isLetter() }
        return letterCount >= 3
    }

    private fun cleanValue(raw: String): String =
        raw.trim().trim('"', '\'', '`', '(', ')', '[', ']')

    private fun cleanServiceName(raw: String): String {
        val cleaned = raw
            .replace(Regex("""^https?://(?:www\.)?""", RegexOption.IGNORE_CASE), "")
            .substringBefore("/")
            .trim(' ', '-', ':', '|', '•', '*')
        if (cleaned.contains(".") && !cleaned.contains(" ")) {
            return serviceTitleFromDomain(cleaned)
        }
        return cleaned.take(40)
    }

    private fun extractDomain(text: String): String? {
        val match = URL_REGEX.find(text) ?: return null
        val candidate = match.value.trimEnd('.', ',', ';', ')', ']')
        if (candidate.contains("@")) return null
        val tld = candidate.substringAfterLast(".").substringBefore("/").lowercase()
        val validTlds = setOf(
            "com", "org", "net", "io", "co", "dev", "app", "gov", "edu",
            "ai", "cloud", "me", "uk", "de", "ca", "au", "jp", "bank", "tv", "gg", "xyz"
        )
        if (tld !in validTlds) return null
        return candidate
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .lowercase()
    }

    private fun inferWebsiteFromEmail(username: String): String {
        if (!username.contains("@")) return ""
        val domain = username.substringAfter("@").lowercase().trim()
        val genericMailProviders = setOf(
            "gmail.com", "googlemail.com", "yahoo.com", "outlook.com",
            "hotmail.com", "icloud.com", "me.com", "proton.me", "protonmail.com", "aol.com"
        )
        return if (domain in genericMailProviders) "" else domain
    }

    private fun serviceTitleFromDomain(domain: String): String {
        val host = domain
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore(".")
        val knownBrands = mapOf(
            "github" to "GitHub",
            "gitlab" to "GitLab",
            "aws" to "AWS",
            "google" to "Google",
            "gmail" to "Gmail",
            "netflix" to "Netflix",
            "spotify" to "Spotify",
            "amazon" to "Amazon",
            "paypal" to "PayPal",
            "chase" to "Chase",
            "stripe" to "Stripe",
            "slack" to "Slack",
            "notion" to "Notion",
            "figma" to "Figma",
            "dropbox" to "Dropbox",
            "linkedin" to "LinkedIn",
            "instagram" to "Instagram",
            "reddit" to "Reddit",
            "discord" to "Discord",
            "openai" to "OpenAI",
            "cloudflare" to "Cloudflare",
            "apple" to "Apple",
            "microsoft" to "Microsoft"
        )
        return knownBrands[host.lowercase()]
            ?: host.replaceFirstChar { it.uppercase() }
    }

    private fun inferCategory(
        title: String,
        website: String,
        username: String,
        isWifi: Boolean
    ): CredentialCategory {
        if (isWifi) return CredentialCategory.WIFI
        val combined = "$title $website $username".lowercase()
        return when {
            listOf("wifi", "wi-fi", "router", "ssid", "wlan", "modem", "netgear", "tp-link", "eero", "ubiquiti")
                .any { it in combined } -> CredentialCategory.WIFI
            listOf("bank", "chase", "wells", "citi", "amex", "visa", "paypal", "venmo", "stripe", "fidelity", "schwab", "robinhood", "tax", "irs", "billing", "invest", "finance", "credit")
                .any { it in combined } -> CredentialCategory.FINANCE
            listOf("github", "gitlab", "aws", "azure", "gcp", "console", "docker", "npm", "vercel", "cloudflare", "ssh", "api", "dev", "heroku", "digitalocean", "bitbucket", "jira")
                .any { it in combined } -> CredentialCategory.DEVELOPER
            listOf("slack", "zoom", "teams", "okta", "workday", "corp", "vpn", "office", "workspace", "notion", "figma", "salesforce", "confluence", "employee", "hr")
                .any { it in combined } -> CredentialCategory.WORK
            listOf("instagram", "facebook", "twitter", "x.com", "reddit", "discord", "tiktok", "snapchat", "linkedin", "youtube", "twitch", "bluesky")
                .any { it in combined } -> CredentialCategory.SOCIAL
            listOf("amazon", "ebay", "etsy", "shopify", "walmart", "target", "bestbuy", "costco", "store", "shop", "netflix", "spotify", "hulu", "disney")
                .any { it in combined } -> CredentialCategory.SHOPPING
            else -> CredentialCategory.PERSONAL
        }
    }

    private fun maskForSnippet(secret: String): String {
        if (secret.length <= 2) return "••"
        return secret.take(1) + "•".repeat((secret.length - 2).coerceIn(2, 10)) + secret.takeLast(1)
    }
}
