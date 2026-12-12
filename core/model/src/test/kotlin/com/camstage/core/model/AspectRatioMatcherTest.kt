package com.camstage.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AspectRatioMatcherTest {

    @Test
    fun `exact portrait and landscape dimensions do not require fill configuration`() {
        assertFalse(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1080,
                mediaHeightPx = 1920,
                target = AspectRatioPreset.PORTRAIT_9_16,
            ),
        )
        assertFalse(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1920,
                mediaHeightPx = 1080,
                target = AspectRatioPreset.LANDSCAPE_16_9,
            ),
        )
    }

    @Test
    fun `dimensions within 2 percent tolerance do not require fill configuration`() {
        // 9:16 = 0.5625; 1080 / 1900 = 0.5684 (~1.05% delta)
        assertFalse(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1080,
                mediaHeightPx = 1900,
                target = AspectRatioPreset.PORTRAIT_9_16,
            ),
        )
        // 16:9 = 1.7778; 1920 / 1090 = 1.7615 (~0.92% delta)
        assertFalse(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1920,
                mediaHeightPx = 1090,
                target = AspectRatioPreset.LANDSCAPE_16_9,
            ),
        )
    }

    @Test
    fun `mismatched aspect ratios require fill configuration`() {
        // Landscape photo in 9:16 portrait project
        assertTrue(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1920,
                mediaHeightPx = 1080,
                target = AspectRatioPreset.PORTRAIT_9_16,
            ),
        )
        // Portrait photo in 16:9 landscape project
        assertTrue(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1080,
                mediaHeightPx = 1920,
                target = AspectRatioPreset.LANDSCAPE_16_9,
            ),
        )
        // Square 1:1 in 9:16 or 16:9
        assertTrue(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1080,
                mediaHeightPx = 1080,
                target = AspectRatioPreset.PORTRAIT_9_16,
            ),
        )
        // 4:3 in 16:9
        assertTrue(
            AspectRatioMatcher.needsFillConfiguration(
                mediaWidthPx = 1600,
                mediaHeightPx = 1200,
                target = AspectRatioPreset.LANDSCAPE_16_9,
            ),
        )
    }

    @Test
    fun `zero or negative dimensions require fill configuration`() {
        assertTrue(AspectRatioMatcher.needsFillConfiguration(0, 1920, AspectRatioPreset.PORTRAIT_9_16))
        assertTrue(AspectRatioMatcher.needsFillConfiguration(1080, 0, AspectRatioPreset.PORTRAIT_9_16))
        assertTrue(AspectRatioMatcher.needsFillConfiguration(-100, 100, AspectRatioPreset.LANDSCAPE_16_9))
    }
}
