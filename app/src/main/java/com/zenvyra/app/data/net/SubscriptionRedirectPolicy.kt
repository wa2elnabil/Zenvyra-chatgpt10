package com.zenvyra.app.data.net

/**
 * Pure redirect rules for subscription downloads.
 * HTTPS→HTTP is blocked; cross-origin redirects drop sensitive and custom headers.
 */
object SubscriptionRedirectPolicy {
    private val SENSITIVE = setOf(
        "authorization", "proxy-authorization", "cookie", "set-cookie",
        "x-api-key", "x-auth-token", "token"
    )
    private val SAFE_CROSS_HOST = setOf("user-agent", "accept", "accept-language")

    fun allowRedirect(priorIsHttps: Boolean, nextIsHttps: Boolean): Boolean {
        if (priorIsHttps && !nextIsHttps) return false
        return true
    }

    /** HTTP origin identity includes scheme, host, and effective port. */
    fun sameOrigin(
        priorScheme: String,
        priorHost: String,
        priorPort: Int,
        nextScheme: String,
        nextHost: String,
        nextPort: Int
    ): Boolean = priorScheme.equals(nextScheme, ignoreCase = true) &&
        priorHost.equals(nextHost, ignoreCase = true) && priorPort == nextPort

    fun shouldStripHeaderOnOriginChange(headerName: String): Boolean {
        val lower = headerName.lowercase()
        return lower in SENSITIVE || lower !in SAFE_CROSS_HOST
    }
}
