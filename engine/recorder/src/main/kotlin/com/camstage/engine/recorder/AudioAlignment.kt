package com.camstage.engine.recorder

import com.camstage.core.model.PcmAudioMixer.FRAME
import com.camstage.core.model.PcmAudioMixer.RATE

internal data class PcmBlock(val pcm: ShortArray, val ptsUs: Long, val padding: Boolean = false)

/** Quantize the shared pause-adjusted clock to whole 20 ms slots. A failed codec
 * dequeue retries the same block. Only successful submission advances the cursor. */
internal class AudioAlignment {
    private val periodUs = FRAME * 1_000_000L / RATE
    var endUs = 0L
        private set

    fun next(input: PcmBlock): PcmBlock? {
        require(input.pcm.size == FRAME)
        val slot = input.ptsUs / periodUs * periodUs
        return when {
            slot < endUs -> null
            slot > endUs -> PcmBlock(ShortArray(FRAME), endUs, padding = true)
            else -> input.copy(ptsUs = endUs)
        }
    }

    fun accept(block: PcmBlock) {
        require(block.ptsUs == endUs && block.pcm.size == FRAME)
        endUs += periodUs
    }
}
