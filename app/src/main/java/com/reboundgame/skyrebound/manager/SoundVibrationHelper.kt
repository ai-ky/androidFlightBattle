package com.reboundgame.skyrebound.manager

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.sin

class SoundVibrationHelper(private val context: Context) {

    private val executor = Executors.newCachedThreadPool()
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val sampleRate = 22050

    // 播放合成的 PCM 資料
    private fun playPcm(pcmData: ShortArray) {
        executor.execute {
            try {
                val minBufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferSize = pcmData.size.coerceAtLeast(minBufferSize)
                
                val audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(pcmData, 0, pcmData.size)
                audioTrack.play()
                
                // 等待播放完畢後釋放
                val playTimeMs = (pcmData.size * 1000L) / sampleRate
                Thread.sleep(playTimeMs + 100)
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // 1. 射擊音效：高頻率向下掃頻 (Sweep Down)
    fun playShootSound() {
        val durationMs = 120
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ShortArray(numSamples)
        val startFreq = 1200.0
        val endFreq = 400.0

        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val freq = startFreq + (endFreq - startFreq) * t
            val angle = 2.0 * Math.PI * freq * (i.toDouble() / sampleRate)
            // 漸弱
            val amplitude = (1.0 - t) * Short.MAX_VALUE * 0.4
            pcm[i] = (sin(angle) * amplitude).toInt().toShort()
        }
        playPcm(pcm)
    }

    // 2. 爆炸音效：隨機噪聲加上低頻震盪，且振幅指數衰減
    fun playExplodeSound() {
        val durationMs = 400
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val noise = (Math.random() * 2.0 - 1.0)
            val angle = 2.0 * Math.PI * 60.0 * (i.toDouble() / sampleRate)
            // 噪聲混和低頻
            val signal = noise * 0.7 + sin(angle) * 0.3
            // 指數衰減
            val amplitude = Math.exp(-4.0 * t) * Short.MAX_VALUE * 0.6
            pcm[i] = (signal * amplitude).toInt().toShort()
        }
        playPcm(pcm)
    }

    // 3. 受傷音效：低沉的方波/鋸齒波，營造被擊中的沉重感
    fun playHurtSound() {
        val durationMs = 150
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ShortArray(numSamples)
        val freq = 120.0

        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val periodSamples = sampleRate / freq
            // 鋸齒波
            val signal = 2.0 * ((i % periodSamples) / periodSamples) - 1.0
            val amplitude = (1.0 - t) * Short.MAX_VALUE * 0.5
            pcm[i] = (signal * amplitude).toInt().toShort()
        }
        playPcm(pcm)
    }

    // 4. 反彈音效：向上掃頻，清脆的聲響 (Sweep Up)
    fun playReboundSound() {
        val durationMs = 250
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ShortArray(numSamples)
        val startFreq = 300.0
        val endFreq = 1500.0

        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val freq = startFreq + (endFreq - startFreq) * t
            val angle = 2.0 * Math.PI * freq * (i.toDouble() / sampleRate)
            val amplitude = (1.0 - t) * Short.MAX_VALUE * 0.5
            pcm[i] = (sin(angle) * amplitude).toInt().toShort()
        }
        playPcm(pcm)
    }

    // 5. 大招音效：低頻匯聚後接巨大爆炸
    fun playSkillSound() {
        val durationMs = 800
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ShortArray(numSamples)
        
        // 前半段 300ms 為匯聚聲，後半段 500ms 為爆炸聲
        val transitionIndex = (sampleRate * 0.3).toInt()

        for (i in 0 until numSamples) {
            if (i < transitionIndex) {
                // 匯聚：低頻率往上掃，且音量上升
                val t = i.toDouble() / transitionIndex
                val freq = 100.0 + 400.0 * t
                val angle = 2.0 * Math.PI * freq * (i.toDouble() / sampleRate)
                val amplitude = t * Short.MAX_VALUE * 0.5
                pcm[i] = (sin(angle) * amplitude).toInt().toShort()
            } else {
                // 爆炸：強烈噪聲與震盪，指數衰減
                val t = (i - transitionIndex).toDouble() / (numSamples - transitionIndex)
                val noise = (Math.random() * 2.0 - 1.0)
                val angle = 2.0 * Math.PI * 50.0 * (i.toDouble() / sampleRate)
                val signal = noise * 0.8 + sin(angle) * 0.2
                val amplitude = Math.exp(-3.0 * t) * Short.MAX_VALUE * 0.8
                pcm[i] = (signal * amplitude).toInt().toShort()
            }
        }
        playPcm(pcm)
    }

    // 6. 勝利音效：歡樂大三和弦音階
    fun playVictorySound() {
        val notes = doubleArrayOf(261.63, 329.63, 392.00, 523.25) // C4, E4, G4, C5
        val noteDurationMs = 150
        val noteSamples = (sampleRate * (noteDurationMs / 1000.0)).toInt()
        val pcm = ShortArray(noteSamples * notes.size)

        for (n in notes.indices) {
            val freq = notes[n]
            val offset = n * noteSamples
            for (i in 0 until noteSamples) {
                val angle = 2.0 * Math.PI * freq * (i.toDouble() / sampleRate)
                val t = i.toDouble() / noteSamples
                val amplitude = (1.0 - t) * Short.MAX_VALUE * 0.4
                pcm[offset + i] = (sin(angle) * amplitude).toInt().toShort()
            }
        }
        playPcm(pcm)
    }

    // 7. 失敗音效：悲傷下降音階
    fun playDefeatSound() {
        val notes = doubleArrayOf(392.00, 349.23, 311.13, 261.63) // G4, F4, Eb4, C4
        val noteDurationMs = 250
        val noteSamples = (sampleRate * (noteDurationMs / 1000.0)).toInt()
        val pcm = ShortArray(noteSamples * notes.size)

        for (n in notes.indices) {
            val freq = notes[n]
            val offset = n * noteSamples
            for (i in 0 until noteSamples) {
                val angle = 2.0 * Math.PI * freq * (i.toDouble() / sampleRate)
                val t = i.toDouble() / noteSamples
                val amplitude = (1.0 - t * 0.5) * Short.MAX_VALUE * 0.4
                pcm[offset + i] = (sin(angle) * amplitude).toInt().toShort()
            }
        }
        playPcm(pcm)
    }

    // 震動回饋
    fun vibrate(durationMs: Long) {
        vibrator?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(durationMs)
            }
        }
    }

    // 釋放資源
    fun release() {
        executor.shutdown()
    }
}
