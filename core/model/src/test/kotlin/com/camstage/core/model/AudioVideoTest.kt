package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AudioVideoTest {
    private val normal = AudioMixerConfig()
    private fun mix(config: AudioMixerConfig) =
        PcmAudioMixer.mix(shortArrayOf(900, -400), shortArrayOf(-100, 300), config)

    @Test fun seekLimits() {
        assertEquals(0L, seekDelta(4000, -5000, 9000))
        assertEquals(9000L, seekDelta(8100, 5000, 9000))
        assertEquals(7000L, seekDelta(2000, 5000, 9000))
        assertEquals(0L, clampSeekPosition(42, -1))
        assertEquals(999L, seekDelta(420, Long.MAX_VALUE, 999))
    }
    @Test fun clock() {
        assertEquals("00:00", formatDurationMs(-1))
        assertEquals("01:05", formatDurationMs(65999))
        assertEquals("100:01", formatDurationMs(6001000))
    }
    @Test fun preferences() {
        val prefs = StagePreferences(audioConfig = AudioMixerConfig(true,true,.5f,2f,false,true))
        assertEquals(prefs, Json.decodeFromString<StagePreferences>(Json.encodeToString(prefs)))
        assertEquals(normal, Json.decodeFromString<StagePreferences>("{}").audioConfig)
    }
    @Test(expected = IllegalArgumentException::class) fun invalidGain() { normal.copy(clipGain = 2.1f) }
    @Test fun bothActive() { assertArrayEquals(shortArrayOf(800,-100), mix(normal)) }
    @Test fun micOff() { assertArrayEquals(shortArrayOf(-100,300), mix(normal.copy(isMicMuted = true))) }
    @Test fun clipOff() { assertArrayEquals(shortArrayOf(900,-400), mix(normal.copy(isClipMuted = true))) }
    @Test fun bothOff() { assertArrayEquals(ShortArray(2), mix(AudioMixerConfig(true,true))) }
    @Test fun balance() { assertArrayEquals(shortArrayOf(250,400), mix(normal.copy(micGain = .5f, clipGain = 2f))) }
    @Test fun saturatesBothSigns() {
        val peaks = shortArrayOf(30000, -30000)
        assertArrayEquals(shortArrayOf(32767,-32768), PcmAudioMixer.mix(peaks, peaks, normal))
    }
    @Test fun level() {
        assertEquals(0f, PcmAudioMixer.rms(shortArrayOf()), 0f)
        assertEquals(0f, PcmAudioMixer.rms(ShortArray(960)), 0f)
        assertEquals(.5f, PcmAudioMixer.rms(shortArrayOf(-16384,16384)), .0001f)
        assertEquals(1f, PcmAudioMixer.rms(shortArrayOf(-32768)), 0f)
    }
}
