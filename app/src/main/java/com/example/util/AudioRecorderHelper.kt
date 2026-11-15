package com.example.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Lightweight MediaRecorder wrapper recording AAC-LC audio in an MPEG-4 container (.m4a),
 * ready for Firebase AI Logic (`audio/mp4`) transcription.
 */
class AudioRecorderHelper(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var active: Boolean = false

    val isRecording: Boolean
        get() = active

    fun startRecording(): File {
        stopAndReleaseInternal()
        val dir = File(context.cacheDir, "audio_recordings").apply { mkdirs() }
        val target = File(dir, "studio_voice_${System.currentTimeMillis()}.m4a")

        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(target.absolutePath)
                prepare()
                start()
            }
            recorder = instance
            outputFile = target
            active = true
            return target
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio recording", e)
            try {
                instance.release()
            } catch (_: Exception) {
            }
            target.delete()
            active = false
            recorder = null
            outputFile = null
            throw IllegalStateException(e.localizedMessage ?: "Unable to access device microphone.", e)
        }
    }

    /**
     * Stops recording cleanly and returns the recorded `.m4a` bytes along with file reference.
     */
    fun stopRecording(): ByteArray? {
        val file = outputFile
        val current = recorder
        active = false
        recorder = null
        outputFile = null

        if (current != null) {
            try {
                current.stop()
            } catch (e: Exception) {
                Log.w(TAG, "MediaRecorder stop interrupted", e)
            } finally {
                try {
                    current.reset()
                    current.release()
                } catch (_: Exception) {
                }
            }
        }

        if (file == null || !file.exists() || file.length() == 0L) {
            file?.delete()
            return null
        }

        return try {
            file.readBytes()
        } finally {
            file.delete()
        }
    }

    /**
     * Reads normalized audio amplitude [0f..1f] for live level visualization while recording.
     */
    fun readNormalizedAmplitude(): Float {
        if (!active) return 0f
        val maxAmp = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        return (maxAmp / 18_000f).coerceIn(0f, 1f)
    }

    fun cleanup() {
        stopAndReleaseInternal()
    }

    private fun stopAndReleaseInternal() {
        active = false
        val current = recorder
        recorder = null
        if (current != null) {
            try {
                current.stop()
            } catch (_: Exception) {
            }
            try {
                current.reset()
                current.release()
            } catch (_: Exception) {
            }
        }
        outputFile?.delete()
        outputFile = null
    }

    companion object {
        private const val TAG = "AudioRecorderHelper"
    }
}
