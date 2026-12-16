package com.zenvyra.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagLogRedactionTest {
    @Test
    fun redactsShareLinksAndUuidCredentials() {
        val input = "node=vless://12345678-1234-1234-1234-123456789abc@edge.example:443?security=tls"
        val result = DiagLog.redactForDisplay(input)

        assertTrue(result.contains("vless://[redacted]"))
        assertFalse(result.contains("12345678-1234-1234-1234-123456789abc"))
        assertFalse(result.contains("edge.example:443"))
    }

    @Test
    fun redactsSubscriptionUrlsAndSensitiveKeyValuePairs() {
        val input = "fetch https://provider.example/subscription?token=topsecret failed password=anothersecret"
        val result = DiagLog.redactForDisplay(input)

        assertTrue(result.contains("https://provider.example/[redacted]"))
        assertFalse(result.contains("topsecret"))
        assertFalse(result.contains("anothersecret"))
    }
}
