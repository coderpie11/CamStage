package com.camstage.engine.recorder

import com.camstage.core.model.*
import org.junit.Assert.*
import org.junit.Test

class EncoderSelectionTest {
    private val request = RecordingConfig(targetFps = 60)
    private val portrait = AspectRatioPreset.PORTRAIT_9_16
    private val landscape = AspectRatioPreset.LANDSCAPE_16_9
    private val rates = 100_000..40_000_000
    private val fast = AvcDevice("fast", rates) { _,_,_ -> true }
    private val slow = AvcDevice("slow", rates) { _,_,fps -> fps == 30 }

    @Test fun triesEveryEncoderBeforeReducingFrameRate() {
        val choices = encoderChoices(request, portrait, listOf(slow, fast), false)
        assertEquals("fast", choices.first().name)
        assertEquals(request, choices.first().config)
        assertEquals(listOf(60,30,30,30,30), choices.map { it.config.targetFps })
    }

    @Test fun keeps1080At30BeforeDroppingTo720() {
        val choices = encoderChoices(request, landscape, listOf(slow), false)
        assertEquals(listOf(1080,720), choices.map { it.config.resolutionPreset.shortEdge })
        assertTrue(choices.all { it.config.targetFps == 30 })
    }

    @Test fun checksActualPortraitDimensionsAndClampsBitrate() {
        val tablet = AvcDevice("tablet", 500_000..4_500_000) { w,h,f -> w == 720 && h == 1280 && f == 30 }
        val choice = encoderChoices(request, portrait, listOf(tablet), false).single()
        assertEquals(4_500_000, choice.bitrate)
        assertEquals(720 to 1280, choice.config.dimensions(portrait))
        assertTrue(encoderChoices(request, landscape, listOf(tablet), false).isEmpty())
    }

    @Test fun neverUpscalesAndRespectsMinimumRate() {
        val hd = request.copy(resolutionPreset = RecordingResolution.HD_720P, targetFps = 30)
        val only = encoderChoices(hd, portrait, listOf(fast.copy(bitrate = 12_000_000..18_000_000)), false).single()
        assertEquals(12_000_000, only.bitrate)
        assertEquals(hd.resolutionPreset, only.config.resolutionPreset)
    }

    @Test fun incompatibleDraftAndMissingHardwareHaveNoUnsafeFallback() {
        assertTrue(encoderChoices(request, portrait, listOf(slow), true).isEmpty())
        assertTrue(encoderChoices(request, portrait, emptyList(), false).isEmpty())
        assertEquals(1, encoderChoices(request, portrait, listOf(fast), true).size)
    }
}
