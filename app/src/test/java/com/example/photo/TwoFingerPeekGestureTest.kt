package com.example.photo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.photo.ui.components.PeekMediaPayload
import com.example.photo.ui.components.PeekPinchArbitrator
import com.example.photo.ui.components.PeekQuickAction
import com.example.photo.ui.components.TwoFingerGestureDecision
import com.example.photo.ui.components.TwoFingerPeekController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwoFingerPeekGestureTest {

    @Test
    fun `PeekPinchArbitrator distinguishes stationary 160ms hold from pinch spread`() {
        val threshold = 48f

        assertEquals(
            TwoFingerGestureDecision.UNDECIDED,
            PeekPinchArbitrator.classifyMotion(
                initialSpanPx = 300f,
                currentSpanPx = 310f,
                pinchSpanThresholdPx = threshold,
                elapsedHoldMs = 80L
            )
        )

        assertEquals(
            TwoFingerGestureDecision.STATIONARY_PEEK,
            PeekPinchArbitrator.classifyMotion(
                initialSpanPx = 300f,
                currentSpanPx = 318f,
                pinchSpanThresholdPx = threshold,
                elapsedHoldMs = 160L
            )
        )

        assertEquals(
            TwoFingerGestureDecision.PINCH_ZOOM,
            PeekPinchArbitrator.classifyMotion(
                initialSpanPx = 300f,
                currentSpanPx = 365f,
                pinchSpanThresholdPx = threshold,
                elapsedHoldMs = 180L,
                pinchEnabled = true
            )
        )

        // When pinch is disabled on flat grids, small movement stays Peek instead of pinch
        assertEquals(
            TwoFingerGestureDecision.STATIONARY_PEEK,
            PeekPinchArbitrator.classifyMotion(
                initialSpanPx = 300f,
                currentSpanPx = 310f,
                pinchSpanThresholdPx = threshold,
                elapsedHoldMs = 165L,
                pinchEnabled = false,
                peekEnabled = true
            )
        )
    }

    @Test
    fun `TwoFingerPeekController supports slide-to-action hit testing and release execution`() {
        var selectRan = 0
        var shareRan = 0
        var hideRan = 0
        var deleteRan = 0

        val controller = TwoFingerPeekController()
        val payload = PeekMediaPayload(
            id = 42L,
            uri = null,
            filePath = "/storage/emulated/0/DCIM/Camera/clip.mp4",
            filename = "clip.mp4",
            dateAddedMs = 1_765_000_000_000L,
            width = 1920,
            height = 1080,
            isVideo = true,
            durationMs = 21_000L,
            onSelect = { selectRan++ },
            onShare = { shareRan++ },
            onHide = { hideRan++ },
            onDelete = { deleteRan++ }
        )

        controller.beginPeek(payload)
        assertTrue(controller.isPeeking)

        controller.registerActionBounds(PeekQuickAction.SELECT, Rect(40f, 1200f, 180f, 1320f))
        controller.registerActionBounds(PeekQuickAction.SHARE, Rect(200f, 1200f, 340f, 1320f))
        controller.registerActionBounds(PeekQuickAction.HIDE, Rect(360f, 1200f, 500f, 1320f))
        controller.registerActionBounds(PeekQuickAction.DELETE, Rect(520f, 1200f, 660f, 1320f))

        // Midpoint inside card -> no hovered action
        assertNull(controller.updatePointerInRoot(Offset(350f, 800f)))
        assertNull(controller.hoveredAction)

        // Slide down onto Hide button
        assertEquals(PeekQuickAction.HIDE, controller.updatePointerInRoot(Offset(420f, 1260f)))
        assertEquals(PeekQuickAction.HIDE, controller.hoveredAction)

        // Lifting fingers triggers Hide and closes overlay
        val executed = controller.finishPeekGesture()
        assertEquals(PeekQuickAction.HIDE, executed)
        assertEquals(1, hideRan)
        assertEquals(0, selectRan + shareRan + deleteRan)
        assertFalse(controller.isPeeking)
    }

    @Test
    fun `PeekMediaPayload formats badge, duration, and clamped aspect ratio`() {
        val videoPayload = PeekMediaPayload(
            id = 1L,
            uri = null,
            filePath = "",
            filename = "clip.mp4",
            dateAddedMs = 1_765_280_000_000L,
            width = 1920,
            height = 1080,
            isVideo = true,
            durationMs = 21_000L
        )
        assertEquals("Video • 00:21", videoPayload.badgeText())
        assertEquals(1.55f, videoPayload.normalizedAspectRatio, 0.01f)

        val photoPayload = PeekMediaPayload(
            id = 2L,
            uri = null,
            filePath = "",
            filename = "portrait.jpg",
            dateAddedMs = 1_765_280_000L,
            width = 900,
            height = 2400,
            isVideo = false
        )
        assertEquals("Photo", photoPayload.badgeText())
        assertEquals(0.62f, photoPayload.normalizedAspectRatio, 0.01f)
        assertTrue(photoPayload.formattedDate().isNotBlank())
    }
}
