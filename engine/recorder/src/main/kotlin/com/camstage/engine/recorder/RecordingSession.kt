package com.camstage.engine.recorder

import com.camstage.core.model.*
import kotlinx.coroutines.CompletableDeferred
import com.camstage.core.model.RecordingState.*

internal fun RecordingConfig.dimensions(aspect: AspectRatioPreset): Pair<Int, Int> {
    val unit = resolutionPreset.shortEdge / 9
    return aspect.widthRatio * unit to aspect.heightRatio * unit
}

internal class RecordingSession {
    var state = IDLE
        private set

    // Access under the recorder lock. Each countdown owns a unique decision so
    // a cancelled worker cannot start or finalize a subsequent recording.
    var countdown: CompletableDeferred<Boolean>? = null
        private set

    fun prepare(): CompletableDeferred<Boolean>? {
        if (state != IDLE || countdown != null) return null
        return CompletableDeferred<Boolean>().also { countdown = it }
    }

    fun startPrepared(): Boolean {
        val start = countdown ?: return false
        if (!transition(RECORDING)) return false
        start.complete(true)
        return true
    }

    fun cancelPreparation() {
        if (state != IDLE) return
        countdown?.complete(false)
        countdown = null
    }

    fun transition(next: RecordingState): Boolean {
        val allowed = when (state) {
            IDLE -> next == RECORDING
            RECORDING -> next == PAUSED || next == FINALIZING
            PAUSED -> next == RECORDING || next == FINALIZING
            FINALIZING -> next == IDLE
        }
        if (allowed) {
            state = next
            if (next == IDLE) countdown = null
        }
        return allowed
    }
}
