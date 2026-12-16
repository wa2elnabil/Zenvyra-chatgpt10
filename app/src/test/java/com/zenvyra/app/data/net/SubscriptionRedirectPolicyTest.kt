package com.zenvyra.app.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionRedirectPolicyTest {
    @Test
    fun blocksHttpsToHttp() {
        assertFalse(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = true, nextIsHttps = false))
    }

    @Test
    fun allowsHttpsToHttps() {
        assertTrue(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = true, nextIsHttps = true))
    }

    @Test
    fun allowsHttpToHttp() {
        assertTrue(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = false, nextIsHttps = false))
    }

    @Test
    fun sameOriginRequiresSameSchemeHostAndPort() {
        assertTrue(SubscriptionRedirectPolicy.sameOrigin("https", "example.com", 443, "https", "EXAMPLE.com", 443))
        assertFalse(SubscriptionRedirectPolicy.sameOrigin("https", "example.com", 443, "https", "example.com", 8443))
        assertFalse(SubscriptionRedirectPolicy.sameOrigin("https", "example.com", 443, "http", "example.com", 443))
        assertFalse(SubscriptionRedirectPolicy.sameOrigin("https", "example.com", 443, "https", "other.example", 443))
    }

    @Test
    fun stripsAuthorizationOnOriginChange() {
        assertTrue(SubscriptionRedirectPolicy.shouldStripHeaderOnOriginChange("Authorization"))
        assertTrue(SubscriptionRedirectPolicy.shouldStripHeaderOnOriginChange("X-Api-Key"))
        assertFalse(SubscriptionRedirectPolicy.shouldStripHeaderOnOriginChange("User-Agent"))
        assertFalse(SubscriptionRedirectPolicy.shouldStripHeaderOnOriginChange("Accept"))
    }
}
