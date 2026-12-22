package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tanh

object LoudAlarmEngine {
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var currentTrack: AudioTrack? = null

    @Volatile
    private var activeVibrator: Vibrator? = null

    @Volatile
    private var previousAlarmVolume: Int? = null

    fun startLoop(
        context: Context,
        toneId: String,
        volumePercent: Int,
        vibrate: Boolean
    ) {
        stop(context)
        val appContext = context.applicationContext
        boostAlarmStream(appContext, volumePercent)

        val pcm = synthesizePattern(toneId, volumePercent)
        if (vibrate) {
            startVibration(appContext)
        }

        activeJob = scope.launch {
            while (isActive) {
                playBufferBlocking(pcm)
                if (isActive) {
                    delay(180)
                }
            }
        }
    }

    fun preview(
        context: Context,
        toneId: String,
        volumePercent: Int,
        onComplete: (() -> Unit)? = null
    ) {
        stop(context)
        val appContext = context.applicationContext
        val pcm = synthesizePattern(toneId, volumePercent)

        activeJob = scope.launch {
            try {
                repeat(2) {
                    if (!isActive) return@launch
                    playBufferBlocking(pcm)
                    if (isActive) delay(160)
                }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun playTactileClick() {
        scope.launch {
            val samples = (SAMPLE_RATE * 0.075).toInt()
            val buffer = ShortArray(samples)
            var phase = 0.0
            for (i in 0 until samples) {
                val t = i.toDouble() / SAMPLE_RATE
                val freq = 520.0 * exp(-t * 16.0) + 140.0
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val env = exp(-t * 48.0)
                val sample = sin(phase) * env * 0.45
                buffer[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            playBufferBlocking(buffer)
        }
    }

    fun stop(context: Context? = null) {
        activeJob?.cancel()
        activeJob = null
        try {
            currentTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                track.release()
            }
        } catch (_: Exception) {
        }
        currentTrack = null

        try {
            activeVibrator?.cancel()
        } catch (_: Exception) {
        }
        activeVibrator = null

        val prevVol = previousAlarmVolume
        if (context != null && prevVol != null) {
            try {
                val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_ALARM, prevVol, 0)
            } catch (_: Exception) {
            }
            previousAlarmVolume = null
        }
    }

    private fun boostAlarmStream(context: Context, volumePercent: Int) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val currentVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            if (previousAlarmVolume == null) {
                previousAlarmVolume = currentVol
            }
            val target = ((volumePercent.coerceIn(20, 100) / 100.0) * maxVol).toInt().coerceIn(1, maxVol)
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (_: Exception) {
            // Some DND modes may restrict programmatic volume adjustments; USAGE_ALARM still plays loud
        }
    }

    private fun startVibration(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            activeVibrator = vibrator
            val pattern = longArrayOf(0, 380, 200, 380, 220)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun playBufferBlocking(buffer: ShortArray) {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val minBufSize = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val byteSize = maxOf(buffer.size * 2, minBufSize)

        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            currentTrack = track
            track.write(buffer, 0, buffer.size)
            track.play()

            val durationMs = (buffer.size * 1000L) / SAMPLE_RATE
            val endAt = System.currentTimeMillis() + durationMs
            while (System.currentTimeMillis() < endAt && activeJob?.isActive != false) {
                Thread.sleep(25)
            }
        } catch (_: InterruptedException) {
        } catch (_: Exception) {
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
            if (currentTrack === track) {
                currentTrack = null
            }
        }
    }

    private fun synthesizePattern(toneId: String, volumePercent: Int): ShortArray {
        val gain = (volumePercent.coerceIn(20, 100) / 100.0) * 1.35
        val durationSec = 0.80
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val mix = DoubleArray(totalSamples)

        when (toneId) {
            "radar" -> {
                val freqs = doubleArrayOf(1318.5, 1760.0, 1318.5, 2093.0)
                freqs.forEachIndexed { idx, freq ->
                    val start = (idx * 0.145 * SAMPLE_RATE).toInt()
                    val len = (0.125 * SAMPLE_RATE).toInt()
                    for (j in 0 until len) {
                        val pos = start + j
                        if (pos >= totalSamples) break
                        val t = j.toDouble() / SAMPLE_RATE
                        val env = if (t < 0.01) t / 0.01 else exp(-(t - 0.01) * 26.0)
                        val saw = 2.0 * (freq * t - floor(freq * t + 0.5))
                        val tri = 2.0 * kotlin.math.abs(2.0 * ((freq * 2.0) * t - floor((freq * 2.0) * t + 0.5))) - 1.0
                        mix[pos] += (saw * 0.65 + tri * 0.45) * env
                    }
                }
            }

            "piezo" -> {
                for (pulse in 0 until 4) {
                    val start = (pulse * 0.13 * SAMPLE_RATE).toInt()
                    val len = (0.08 * SAMPLE_RATE).toInt()
                    for (j in 0 until len) {
                        val pos = start + j
                        if (pos >= totalSamples) break
                        val t = j.toDouble() / SAMPLE_RATE
                        val env = when {
                            t < 0.005 -> t / 0.005
                            t > 0.07 -> ((0.08 - t) / 0.01).coerceAtLeast(0.0)
                            else -> 1.0
                        }
                        val sq1 = if (sin(2.0 * PI * 2048.0 * t) >= 0) 1.0 else -1.0
                        val sq2 = if (sin(2.0 * PI * 4096.0 * t) >= 0) 1.0 else -1.0
                        mix[pos] += (sq1 * 0.55 + sq2 * 0.35) * env
                    }
                }
            }

            "twinbell" -> {
                for (hit in 0 until 10) {
                    val start = (hit * 0.065 * SAMPLE_RATE).toInt()
                    val len = (0.062 * SAMPLE_RATE).toInt()
                    val carrierFreq = 1480.0 + (hit % 2) * 140.0
                    for (j in 0 until len) {
                        val pos = start + j
                        if (pos >= totalSamples) break
                        val t = j.toDouble() / SAMPLE_RATE
                        val env = if (t < 0.004) t / 0.004 else exp(-(t - 0.004) * 45.0)
                        val mod = if (sin(2.0 * PI * 2960.0 * t) >= 0) 1.0 else -1.0
                        val fm = sin(2.0 * PI * carrierFreq * t + 1.8 * mod)
                        val overtone = sin(2.0 * PI * carrierFreq * 2.41 * t) * 0.35
                        mix[pos] += (fm * 0.8 + overtone) * env
                    }
                }
            }

            "deeppulse" -> {
                doubleArrayOf(0.0, 0.34).forEach { offsetSec ->
                    val start = (offsetSec * SAMPLE_RATE).toInt()
                    val len = (0.28 * SAMPLE_RATE).toInt()
                    var subPhase = 0.0
                    for (j in 0 until len) {
                        val pos = start + j
                        if (pos >= totalSamples) break
                        val t = j.toDouble() / SAMPLE_RATE
                        val fSub = 55.0 + 105.0 * exp(-t * 12.0)
                        subPhase += 2.0 * PI * fSub / SAMPLE_RATE
                        val subEnv = exp(-t * 10.0)
                        val sub = sin(subPhase) * subEnv * 0.95

                        val chimeT = t - 0.035
                        val chime = if (chimeT > 0.0) {
                            val cEnv = if (chimeT < 0.008) chimeT / 0.008 else exp(-(chimeT - 0.008) * 14.0)
                            (sin(2.0 * PI * 1567.98 * chimeT) * 0.65 + sin(2.0 * PI * 3135.96 * chimeT) * 0.25) * cEnv
                        } else 0.0

                        mix[pos] += sub + chime
                    }
                }
            }

            else -> { // chime
                val freqs = doubleArrayOf(1046.5, 1318.5, 1567.98, 2093.0)
                freqs.forEachIndexed { idx, freq ->
                    val start = (idx * 0.11 * SAMPLE_RATE).toInt()
                    val len = (0.26 * SAMPLE_RATE).toInt()
                    for (j in 0 until len) {
                        val pos = start + j
                        if (pos >= totalSamples) break
                        val t = j.toDouble() / SAMPLE_RATE
                        val env = if (t < 0.008) t / 0.008 else exp(-(t - 0.008) * 16.0)
                        val wave = sin(2.0 * PI * freq * t) * 0.7 + sin(2.0 * PI * freq * 2.0 * t) * 0.25
                        mix[pos] += wave * env
                    }
                }
            }
        }

        // Dynamic soft-clip compression for loud, crisp mobile speaker output
        return ShortArray(totalSamples) { i ->
            val compressed = tanh(mix[i] * gain * 1.4)
            (compressed * Short.MAX_VALUE * 0.96).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}
