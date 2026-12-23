package com.example.photo.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChangelogParserTest {

    @Test
    fun parseChangelog_extractsHtmlAndMarkdownImagesWithoutLeakingTags() {
        val raw = """
            <img width="4096" height="2304" alt="Banner" src="https://github.com/user-attachments/assets/abc-123" />
            Intro summary line for Glimpse update.
            ---
            ## Highlights
            - Smart Greeting header with auto-collapse
            * Backblaze B2 dedicated page
            • Dynamic About & Diagnostics links
            ![Preview Shot](https://example.com/preview.png)
            ### Bug Fixes
            - Fixed ViewerScreen bounds crash
        """.trimIndent()

        val blocks = parseChangelog(raw)

        assertTrue(blocks.contains(ChangelogBlock.Image("https://github.com/user-attachments/assets/abc-123")))
        assertTrue(blocks.contains(ChangelogBlock.Image("https://example.com/preview.png")))
        assertTrue(blocks.contains(ChangelogBlock.Paragraph("Intro summary line for Glimpse update.")))
        assertTrue(blocks.contains(ChangelogBlock.Heading("Highlights")))
        assertTrue(blocks.contains(ChangelogBlock.Bullet("Smart Greeting header with auto-collapse")))
        assertTrue(blocks.contains(ChangelogBlock.Bullet("Backblaze B2 dedicated page")))
        assertTrue(blocks.contains(ChangelogBlock.Bullet("Dynamic About & Diagnostics links")))
        assertTrue(blocks.contains(ChangelogBlock.Heading("Bug Fixes")))
        assertTrue(blocks.contains(ChangelogBlock.Bullet("Fixed ViewerScreen bounds crash")))

        val allText = blocks.mapNotNull {
            when (it) {
                is ChangelogBlock.Heading -> it.text
                is ChangelogBlock.Bullet -> it.text
                is ChangelogBlock.Paragraph -> it.text
                is ChangelogBlock.Image -> null
            }
        }.joinToString(" ")
        assertFalse(allText.contains("<img"))
        assertFalse(allText.contains("src="))
        assertFalse(allText.contains("---"))
    }

    @Test
    fun parseChangelog_blankBodyReturnsEmptyList() {
        assertEquals(emptyList<ChangelogBlock>(), parseChangelog("   \n\t  "))
    }
}
