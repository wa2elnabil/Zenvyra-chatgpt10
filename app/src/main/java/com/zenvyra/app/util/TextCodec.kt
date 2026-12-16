package com.zenvyra.app.util

import java.net.URLDecoder
import java.security.MessageDigest

object TextCodec {
    /** Percent-decodes a URI component. Unlike URLDecoder, '+' is preserved. */
    fun percentDecode(value: String): String {
        if ('%' !in value) return value
        return try {
            // URLDecoder treats '+' as space, so protect literal plus signs first.
            URLDecoder.decode(value.replace("+", "%2B"), Charsets.UTF_8.name())
        } catch (_: IllegalArgumentException) {
            value
        }
    }

    /** Encode a URI component (UTF-8), keeping unreserved characters. */
    fun percentEncode(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            // URI unreserved characters are ASCII only. Treating each UTF-8
            // byte as a Unicode Char corrupts non-ASCII text (for example,
            // byte 0xC3 becomes the printable character Ã instead of %C3).
            if (c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code ||
                c in '0'.code..'9'.code || ch in "-._~") {
                sb.append(ch)
            } else {
                sb.append('%').append("%02X".format(c))
            }
        }
        return sb.toString()
    }

    fun stableProfileId(subscriptionId: String, rawLink: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$subscriptionId\n$rawLink".toByteArray(Charsets.UTF_8))
        return "p_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }

}
