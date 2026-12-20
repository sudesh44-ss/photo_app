package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkExtractorTest {

    @Test
    fun extractsNormalizesDeduplicatesAndStripsPunctuation() {
        val text = """
            Check out https://leekduck.com/events, or www.example.com/path).
            Also visit leekduck.com/events! Duplicate: HTTPS://LEEKDUCK.COM/EVENTS
            Ignore email user@gmail.com
        """.trimIndent()

        val urls = LinkExtractor.extractUrls(text)
        assertEquals(
            listOf(
                "https://leekduck.com/events",
                "https://www.example.com/path"
            ),
            urls
        )
    }

    @Test
    fun emptyOrPlainTextReturnsEmptyList() {
        assertTrue(LinkExtractor.extractUrls(null).isEmpty())
        assertTrue(LinkExtractor.extractUrls("   ").isEmpty())
        assertTrue(LinkExtractor.extractUrls("No links in this receipt Rs 250").isEmpty())
    }
}
