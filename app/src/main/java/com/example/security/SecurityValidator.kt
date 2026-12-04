package com.example.security

import java.net.InetAddress
import java.net.URI
import java.util.Locale

/**
 * Security validation utilities for external calendar URLs and user inputs.
 * Enforces HTTPS-only external connections, blocks loopback/private network targets,
 * and strips unsafe control characters from user-supplied text.
 */
object SecurityValidator {

    const val MAX_ICS_RESPONSE_BYTES: Long = 4L * 1024L * 1024L // 4 MB safety cap

    data class UrlValidationResult(
        val isValid: Boolean,
        val normalizedUrl: String = "",
        val errorMessage: String? = null
    )

    fun validateSecureCalendarUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(false, errorMessage = "Please paste an iCal (.ics) link.")
        }
        if (trimmed.length > 1000) {
            return UrlValidationResult(false, errorMessage = "Calendar link is too long (max 1000 characters).")
        }
        if (trimmed.any { it.code < 0x20 || it.code == 0x7F }) {
            return UrlValidationResult(false, errorMessage = "Calendar link contains invalid characters.")
        }

        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlValidationResult(false, errorMessage = "Enter a valid HTTPS calendar link.")

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "https") {
            return UrlValidationResult(
                false,
                errorMessage = "Only secure HTTPS calendar links (https://...) are allowed."
            )
        }

        val host = uri.host?.lowercase(Locale.US)?.trim('[', ']')
            ?: return UrlValidationResult(false, errorMessage = "Calendar link must include a valid domain.")

        if (!uri.userInfo.isNullOrBlank()) {
            return UrlValidationResult(false, errorMessage = "Calendar links with embedded credentials are not allowed.")
        }

        if (isBlockedHost(host)) {
            return UrlValidationResult(
                false,
                errorMessage = "Local or private network addresses are blocked for security."
            )
        }

        return UrlValidationResult(isValid = true, normalizedUrl = trimmed)
    }

    fun isBlockedHost(host: String): Boolean {
        val h = host.lowercase(Locale.US).trim('[', ']')
        if (h.isBlank()) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) {
            return true
        }
        if (h == "::1" || h == "0:0:0:0:0:0:0:1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) {
            return true
        }
        // Check literal IPv4 ranges directly without requiring DNS
        val ipv4Parts = h.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
            if (a >= 224) return true
        }
        return false
    }

    /**
     * Post-DNS verification against private, loopback, or link-local resolved addresses.
     */
    fun isSafeResolvedAddress(address: InetAddress): Boolean {
        return !address.isAnyLocalAddress &&
            !address.isLoopbackAddress &&
            !address.isLinkLocalAddress &&
            !address.isSiteLocalAddress &&
            !address.isMulticastAddress
    }

    fun sanitizeSingleLineText(raw: String, maxLen: Int): String {
        return raw
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLen)
    }

    fun sanitizeMultiLineText(raw: String, maxLen: Int): String {
        return raw
            .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]"), "")
            .trim()
            .take(maxLen)
    }
}
