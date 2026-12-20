package com.example.photo

import com.example.photo.engine.creative.CollageAspectRatio
import com.example.photo.engine.creative.CollageSlotCropState
import com.example.photo.engine.creative.CollageStudioEngine
import com.example.photo.engine.creative.CollageStudioTab
import com.example.photo.engine.creative.FreestyleBackdropStyle
import com.example.photo.engine.creative.MinimalBorderSubTab
import com.example.photo.engine.creative.PosterTemplate
import com.example.photo.engine.creative.StitchDirection
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageStudioEngineTest {

    @Test
    fun testAll4StudioTabsAnd5AspectRatios() {
        assertEquals(4, CollageStudioTab.entries.size)
        assertEquals(listOf("Minimal", "Freestyle", "Poster", "Stitching"), CollageStudioTab.entries.map { it.label })

        assertEquals(5, CollageAspectRatio.entries.size)
        assertEquals(listOf("3:4", "1:1", "4:3", "9:16", "16:9"), CollageAspectRatio.entries.map { it.label })
        assertEquals(CollageAspectRatio.RATIO_1_1, CollageAspectRatio.RATIO_3_4.next())
        assertEquals(CollageAspectRatio.RATIO_3_4, CollageAspectRatio.RATIO_16_9.next())

        val (w, h) = CollageAspectRatio.RATIO_3_4.canvasSizePx(2000)
        assertEquals(2000, h)
        assertEquals(1500, w)

        assertEquals(listOf("Borders", "Color"), MinimalBorderSubTab.entries.map { it.label })
    }

    @Test
    fun testDynamicMinimalLayoutsForCounts2Through9() {
        for (count in 2..9) {
            val layouts = CollageStudioEngine.buildMinimalLayoutsForCount(count)
            assertTrue("Expected >= 3 layouts for $count photos", layouts.size >= 3)
            for (layout in layouts) {
                assertEquals("Slot count mismatch for ${layout.id}", count, layout.slots.size)
                for (slot in layout.slots) {
                    assertTrue(slot.left >= 0f && slot.left < slot.right && slot.right <= 1.001f)
                    assertTrue(slot.top >= 0f && slot.top < slot.bottom && slot.bottom <= 1.001f)
                }
            }
        }
    }

    @Test
    fun testFreestyleCardsPosterTemplatesAndStitchModes() {
        assertEquals(7, FreestyleBackdropStyle.entries.size)
        assertEquals(5, PosterTemplate.entries.size)
        assertEquals("CHIC 100", PosterTemplate.CHIC_100.headline)
        assertEquals(4, StitchDirection.entries.size)

        val slotsChic4 = CollageStudioEngine.buildPosterSlots(PosterTemplate.CHIC_100, 4)
        assertEquals(4, slotsChic4.size)
        assertTrue(slotsChic4.all { it.top >= 0.16f && it.bottom <= 0.86f })

        val sampleCrop = CollageSlotCropState(panXNorm = 0.2f, panYNorm = -0.1f, zoom = 1.6f)
        assertEquals(1.6f, sampleCrop.zoom, 0.001f)

        val fakeItems = (1L..7L).map { id -> createDummyItem(id) }
        val cards = CollageStudioEngine.buildInitialFreestyleCards(fakeItems)
        assertEquals(7, cards.size)
        assertEquals(fakeItems.map { it.id }, cards.map { it.itemId })
    }

    private fun createDummyItem(id: Long): ScreenshotItem {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as sun.misc.Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        ScreenshotItem::class.java.getDeclaredField("id").apply { isAccessible = true }.set(item, id)
        return item
    }
}
