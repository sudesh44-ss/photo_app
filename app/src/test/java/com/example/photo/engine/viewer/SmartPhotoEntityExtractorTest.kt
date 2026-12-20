package com.example.photo.engine.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPhotoEntityExtractorTest {

    @Test
    fun extract_prioritizesOtpPhoneAndUpiWithinTopThreeCap() {
        val ocr = """
            Your verification code is 492817 for login.
            Support Call: +91 98765 43210 or 9876543210
            Pay via UPI: sudesh.shop@okaxis
            Email: help@example.com
            Link: https://track.example.org/order/123
        """.trimIndent()

        val entities = SmartPhotoEntityExtractor.extractEntitiesFromText(ocr)

        assertEquals(3, entities.size)
        assertEquals(SmartEntityType.OTP, entities[0].type)
        assertEquals("492817", entities[0].rawValue)
        assertEquals(SmartEntityType.PHONE, entities[1].type)
        assertEquals("+919876543210", entities[1].rawValue)
        assertEquals(SmartEntityType.UPI, entities[2].type)
        assertEquals("sudesh.shop@okaxis", entities[2].rawValue)
    }

    @Test
    fun extract_doesNotConfuseEmailWithUpiOrYearWithOtp() {
        val ocr = """
            Welcome! Security code check year 2026 notice.
            Contact alice.smith@gmail.com for details.
            Visit https://docs.glimpse.app/guide
        """.trimIndent()

        val entities = SmartPhotoEntityExtractor.extractEntitiesFromText(ocr)

        assertFalse(entities.any { it.type == SmartEntityType.OTP })
        assertFalse(entities.any { it.type == SmartEntityType.UPI })
        assertTrue(entities.any { it.type == SmartEntityType.EMAIL && it.rawValue == "alice.smith@gmail.com" })
        assertTrue(entities.any { it.type == SmartEntityType.URL && it.rawValue == "https://docs.glimpse.app/guide" })
    }

    @Test
    fun extract_extractsBankIfscAndReferenceIdWithoutFakePhoneMatch() {
        val ocr = """
            Transfer Details:
            IFSC: HDFC0001234
            PNR: AWB92837412IN
            UTR: 412987654321
        """.trimIndent()

        val entities = SmartPhotoEntityExtractor.extractEntitiesFromText(ocr)

        assertTrue(entities.any { it.type == SmartEntityType.BANK_IFSC && it.rawValue == "HDFC0001234" })
        assertTrue(entities.any { it.type == SmartEntityType.REFERENCE_ID && it.rawValue == "AWB92837412IN" })
        assertFalse(entities.any { it.type == SmartEntityType.PHONE })
    }

    @Test
    fun extract_returnsEmptyListForBlankOrPlainProse() {
        assertTrue(SmartPhotoEntityExtractor.extractEntitiesFromText("").isEmpty())
        assertTrue(SmartPhotoEntityExtractor.extractEntitiesFromText("Sunset over the hills with orange clouds.").isEmpty())
    }
}
