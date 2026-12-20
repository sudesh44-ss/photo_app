package com.example.photo.engine.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class EphemeralIntentExpiryTest {

    private val fixedNowMs = 1_780_000_000_000L

    @Test
    fun classify_detectsOtpVerificationScreenshot() {
        val result = EphemeralIntentDetector.classify(
            ocrText = "Your one-time password (OTP) for login is 839201. Valid for 5 minutes. Do not share.",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            defaultWindowHours = 24,
            nowMs = fixedNowMs
        )

        assertNotNull(result)
        assertEquals(EphemeralCategory.OTP, result!!.category)
        assertEquals(fixedNowMs + 24L * 3_600_000L, result.suggestedExpiresAtMs)
        assertTrue(result.confidence >= 0.90f)
    }

    @Test
    fun classify_detectsWifiQrPass() {
        val result = EphemeralIntentDetector.classify(
            ocrText = "Cafe Guest Wi-Fi\nSSID: BeanHouse_5G\nPassword: brew2026\nScan QR to connect",
            semanticLabel = "QR Code",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            defaultWindowHours = 72,
            nowMs = fixedNowMs
        )

        assertNotNull(result)
        assertEquals(EphemeralCategory.QR_PASS, result!!.category)
    }

    @Test
    fun classify_detectsTicketAndExtendsExpiryPastFutureEventDate() {
        val futureCal = Calendar.getInstance().apply {
            timeInMillis = fixedNowMs
            add(Calendar.DAY_OF_YEAR, 10)
        }
        val day = futureCal.get(Calendar.DAY_OF_MONTH)
        val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val month = monthNames[futureCal.get(Calendar.MONTH)]
        val year = futureCal.get(Calendar.YEAR)
        val futureDateStr = String.format(java.util.Locale.US, "%02d %s %04d", day, month, year)

        val result = EphemeralIntentDetector.classify(
            ocrText = "IRCTC e-Ticket PNR: 2849102938 Departure: $futureDateStr Coach B4 Seat 21",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            defaultWindowHours = 72,
            nowMs = fixedNowMs
        )

        assertNotNull(result)
        assertEquals(EphemeralCategory.TICKET, result!!.category)
        // Must stay valid beyond the 3-day default window because travel date is +10 days away
        assertTrue(result.suggestedExpiresAtMs > fixedNowMs + 9L * 24L * 3_600_000L)
    }

    @Test
    fun classify_detectsTransientOrderAndPaymentStatus() {
        val result = EphemeralIntentDetector.classify(
            ocrText = "Payment Successful! Paid ₹480 to FreshMart via UPI. Order confirmed, arriving tomorrow.",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            defaultWindowHours = 72,
            nowMs = fixedNowMs
        )

        assertNotNull(result)
        assertEquals(EphemeralCategory.PAYMENT, result!!.category)
    }

    @Test
    fun classify_protectsPermanentFormalDocuments() {
        val taxDoc = EphemeralIntentDetector.classify(
            ocrText = "Income Tax Return Form 16 Acknowledgement UTR 123456789012 OTP verified",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            nowMs = fixedNowMs
        )
        assertNull(taxDoc)

        val idDoc = EphemeralIntentDetector.classify(
            ocrText = "Government of India Aadhaar Card QR verification password",
            isScreenshot = true,
            captureTimestampMs = fixedNowMs,
            nowMs = fixedNowMs
        )
        assertNull(idDoc)
    }

    @Test
    fun formatRemainingTime_formatsDaysHoursAndMinutes() {
        assertEquals("2d 4h", EphemeralIntentDetector.formatRemainingTime(fixedNowMs + (52L * 3_600_000L), fixedNowMs))
        assertEquals("22h", EphemeralIntentDetector.formatRemainingTime(fixedNowMs + (22L * 3_600_000L), fixedNowMs))
        assertEquals("15m", EphemeralIntentDetector.formatRemainingTime(fixedNowMs + (15L * 60_000L), fixedNowMs))
    }

    @Test
    fun databaseVersionIsAtLeast46AndRegistryDocumentsV69AndV70() {
        assertTrue(com.example.photo.engine.db.PhotoDatabaseHelper.DATABASE_VERSION >= 46)
        val versions = com.example.photo.engine.development.DevelopmentRegistry.recentAdditions.map { it.version }
        assertTrue("v6.9.0" in versions)
        assertTrue("v7.0.0" in versions)
    }
}
