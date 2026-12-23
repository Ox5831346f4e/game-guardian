package com.example

import com.example.data.network.HttpsUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HttpsUrlValidatorTest {

    @Test
    fun `accepts valid https script url`() {
        assertNull(HttpsUrlValidator.validate("https://example.com/scripts/test.lua"))
    }

    @Test
    fun `rejects http scheme`() {
        assertNotNull(HttpsUrlValidator.validate("http://example.com/scripts/test.lua"))
    }

    @Test
    fun `rejects localhost and private ipv4`() {
        assertNotNull(HttpsUrlValidator.validate("https://localhost/test.lua"))
        assertNotNull(HttpsUrlValidator.validate("https://127.0.0.1/test.lua"))
        assertNotNull(HttpsUrlValidator.validate("https://192.168.1.5/test.lua"))
        assertNotNull(HttpsUrlValidator.validate("https://10.0.0.1/test.lua"))
    }

    @Test
    fun `extracts lua filename cleanly`() {
        assertEquals(
            "probe.lua",
            HttpsUrlValidator.extractSuggestedFileName("https://example.com/dir/probe.lua")
        )
        assertEquals(
            "payload.lua",
            HttpsUrlValidator.extractSuggestedFileName("https://example.com/dir/payload")
        )
    }
}
