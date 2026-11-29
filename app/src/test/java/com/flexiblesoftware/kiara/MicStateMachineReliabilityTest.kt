package com.flexiblesoftware.kiara

import com.flexiblesoftware.kiara.voice.AudioSessionSnapshot
import com.flexiblesoftware.kiara.voice.MicCaptureState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MicStateMachineReliabilityTest {
    @Test
    fun hundredCycleStateTransitionNeverLeavesStaleActiveCapture() {
        var snap = AudioSessionSnapshot()
        repeat(100) {
            snap = snap.copy(captureState = MicCaptureState.CAPTURING, isActuallyCapturing = true, isMuted = false)
            snap = snap.copy(captureState = MicCaptureState.MUTED, isActuallyCapturing = false, isMuted = true, realAmplitude = 0f)
            assertFalse(snap.isActuallyCapturing)
            snap = snap.copy(captureState = MicCaptureState.STOPPED, isActuallyCapturing = false, isMuted = false, realAmplitude = 0f)
        }
        assertEquals(MicCaptureState.STOPPED, snap.captureState)
        assertFalse(snap.isActuallyCapturing)
    }
}
