package com.zenvyra.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCodecTest {
    @Test
    fun percentEncodeUsesUtf8BytesForNonAsciiText() {
        assertEquals("%E6%9D%B1%E4%BA%AC%20Edge", TextCodec.percentEncode("東京 Edge"))
        assertEquals("東京 Edge", TextCodec.percentDecode(TextCodec.percentEncode("東京 Edge")))
    }

    @Test
    fun percentEncodeKeepsOnlyAsciiUnreservedCharactersUnescaped() {
        assertEquals("AZaz09-._~%2B%40", TextCodec.percentEncode("AZaz09-._~+@"))
    }
}
