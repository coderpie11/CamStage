package com.camstage.engine.recorder

import com.camstage.core.model.*
import com.camstage.core.model.RecordingState.*

internal fun RecordingConfig.dimensions(aspect: AspectRatioPreset): Pair<Int, Int> {
    val unit = resolutionPreset.shortEdge / 9
    return aspect.widthRatio * unit to aspect.heightRatio * unit
}

internal class RecordingSession {
    var state = IDLE
        private set

    fun transition(next: RecordingState): Boolean {
        val allowed = when (state) {
            IDLE -> next == RECORDING
            RECORDING -> next == PAUSED || next == FINALIZING
            PAUSED -> next == RECORDING || next == FINALIZING
            FINALIZING -> next == IDLE
        }
        if (allowed) state = next
        return allowed
    }
}
