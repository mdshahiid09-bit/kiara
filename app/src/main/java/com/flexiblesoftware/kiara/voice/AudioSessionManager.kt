package com.flexiblesoftware.kiara.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import androidx.core.content.ContextCompat
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

enum class MicCaptureState { STOPPED, STARTING, CAPTURING, MUTED, ERROR }

data class AudioSessionSnapshot(
    val captureState: MicCaptureState = MicCaptureState.STOPPED,
    val isActuallyCapturing: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerphoneOn: Boolean = true,
    val activeOutputDevice: String = "Speaker",
    val realAmplitude: Float = 0f,
    val lastError: String? = null
)

/**
 * Single authoritative owner for microphone capture & 24kHz PCM playback.
 * Guarantees no duplicate AudioRecord sessions and reports actual capture state only.
 */
class AudioSessionManager(private val context: Context) {
    companion object {
        const val INPUT_SAMPLE_RATE = 16_000
        const val OUTPUT_SAMPLE_RATE = 24_000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val sessionRunning = AtomicBoolean(false)

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _snapshot = MutableStateFlow(AudioSessionSnapshot())
    val snapshot: StateFlow<AudioSessionSnapshot> = _snapshot.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshActiveDeviceLabel()
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshActiveDeviceLabel()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun startSession(onAudioChunk: (ByteArray) -> Unit): Result<Unit> = mutex.withLock {
        if (sessionRunning.get()) {
            DiagnosticLogger.warn("AudioSession", "Ignored duplicate startSession() request.")
            return Result.success(Unit)
        }
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            _snapshot.value = _snapshot.value.copy(
                captureState = MicCaptureState.ERROR,
                isActuallyCapturing = false,
                lastError = "Microphone permission not granted."
            )
            return Result.failure(SecurityException("RECORD_AUDIO permission missing"))
        }

        _snapshot.value = _snapshot.value.copy(captureState = MicCaptureState.STARTING, lastError = null)

        return runCatching {
            requestAudioFocus()
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
            applySpeakerRouting(_snapshot.value.isSpeakerphoneOn)

            val minBuf = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                throw IllegalStateException("AudioRecord failed to initialize on this device.")
            }

            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            }

            val outMinBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4800)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(outMinBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioRecord = record
            audioTrack = track
            record.startRecording()
            track.play()

            val actuallyRecording = record.recordingState == AudioRecord.RECORDSTATE_RECORDING
            sessionRunning.set(actuallyRecording)
            _snapshot.value = _snapshot.value.copy(
                captureState = if (actuallyRecording) MicCaptureState.CAPTURING else MicCaptureState.ERROR,
                isActuallyCapturing = actuallyRecording,
                isMuted = false,
                lastError = if (actuallyRecording) null else "AudioRecord did not enter RECORDING state."
            )
            refreshActiveDeviceLabel()

            captureJob = scope.launch {
                val buffer = ByteArray(3200) // ~100ms at 16kHz 16-bit mono
                while (isActive && sessionRunning.get()) {
                    val rec = audioRecord ?: break
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val muted = _snapshot.value.isMuted
                        val amp = if (muted) 0f else computeNormalizedRms(buffer, read)
                        _snapshot.value = _snapshot.value.copy(
                            isActuallyCapturing = !muted && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING,
                            realAmplitude = amp
                        )
                        if (!muted) {
                            onAudioChunk(buffer.copyOf(read))
                        }
                    }
                }
            }
            DiagnosticLogger.info("AudioSession", "Started single-owner AudioRecord(16kHz) + AudioTrack(24kHz).")
        }.onFailure { err ->
            cleanupLocked()
            _snapshot.value = _snapshot.value.copy(
                captureState = MicCaptureState.ERROR,
                isActuallyCapturing = false,
                realAmplitude = 0f,
                lastError = err.message ?: "Audio startup error"
            )
            DiagnosticLogger.error("AudioSession", "Failed to start audio session: ${err.message}")
        }
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        val track = audioTrack ?: return
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
            runCatching { track.write(pcmBytes, 0, pcmBytes.size) }
        }
    }

    fun flushPlaybackForBargeIn() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    fun setMuted(muted: Boolean) {
        val capturingNow = sessionRunning.get() && !muted && (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        _snapshot.value = _snapshot.value.copy(
            isMuted = muted,
            captureState = when {
                !sessionRunning.get() -> MicCaptureState.STOPPED
                muted -> MicCaptureState.MUTED
                else -> MicCaptureState.CAPTURING
            },
            isActuallyCapturing = capturingNow,
            realAmplitude = if (muted) 0f else _snapshot.value.realAmplitude
        )
    }

    fun setSpeakerphone(enabled: Boolean) {
        applySpeakerRouting(enabled)
        _snapshot.value = _snapshot.value.copy(isSpeakerphoneOn = enabled)
        refreshActiveDeviceLabel()
    }

    suspend fun stopSession() = mutex.withLock {
        cleanupLocked()
    }

    private fun cleanupLocked() {
        sessionRunning.set(false)
        captureJob?.cancel()
        captureJob = null
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { echoCanceler?.release() }; echoCanceler = null
        runCatching { noiseSuppressor?.release() }; noiseSuppressor = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }; audioRecord = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }; audioTrack = null
        abandonAudioFocus()
        _snapshot.value = _snapshot.value.copy(
            captureState = MicCaptureState.STOPPED,
            isActuallyCapturing = false,
            isMuted = false,
            realAmplitude = 0f
        )
        DiagnosticLogger.info("AudioSession", "Audio session cleanly stopped and released.")
    }

    @Suppress("DEPRECATION")
    private fun applySpeakerRouting(speaker: Boolean) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) audioManager.setCommunicationDevice(device)
            } else {
                audioManager.isSpeakerphoneOn = speaker
            }
        }
    }

    private fun refreshActiveDeviceLabel() {
        val label = runCatching {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            when {
                outputs.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET } -> "Bluetooth Headset"
                outputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET } -> "Wired Headset"
                _snapshot.value.isSpeakerphoneOn -> "Speaker"
                else -> "Earpiece"
            }
        }.getOrDefault("Speaker")
        _snapshot.value = _snapshot.value.copy(activeOutputDevice = label)
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
    }

    private fun computeNormalizedRms(bytes: ByteArray, length: Int): Float {
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample.toDouble() * sample.toDouble()
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples)
        return (rms / 12000.0).toFloat().coerceIn(0f, 1f)
    }
}
