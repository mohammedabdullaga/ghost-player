package com.eliteprime.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * High-precision circular-buffer AudioProcessor that applies real-time delay
 * to decoded 16-bit PCM commentary audio streams for lip-sync / event synchronization.
 */
@OptIn(UnstableApi::class)
class CommentaryDelayAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var targetDelayMs: Long = 0L

    private var bytesPerMs = 0
    private var ringBuffer = ByteArray(0)
    private var ringCapacity = 0
    private var head = 0
    private var tail = 0
    private var count = 0

    fun setDelayMs(ms: Long) {
        val clamped = ms.coerceIn(0L, 120_000L)
        synchronized(this) {
            val oldDelay = targetDelayMs
            targetDelayMs = clamped
            if (bytesPerMs > 0 && clamped < oldDelay) {
                // When delay is reduced, immediately advance the tail pointer (skip old samples)
                val diffBytes = ((oldDelay - clamped) * bytesPerMs).toInt()
                val skip = minOf(diffBytes, count)
                tail = (tail + skip) % ringCapacity
                count -= skip
            }
        }
    }

    fun getDelayMs(): Long = targetDelayMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val rate = inputAudioFormat.sampleRate
        val frameSize = inputAudioFormat.bytesPerFrame
        bytesPerMs = (rate * frameSize) / 1000

        // Buffer up to 120 seconds to allow substantial audio holding / time-shifting
        val maxCapacity = bytesPerMs * 120_000
        if (ringBuffer.size < maxCapacity) {
            ringBuffer = ByteArray(maxCapacity)
            ringCapacity = maxCapacity
        }
        head = 0
        tail = 0
        count = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0 || bytesPerMs <= 0 || ringCapacity == 0) return

        val requiredDelayBytes = (targetDelayMs * bytesPerMs).toInt()

        synchronized(this) {
            if (requiredDelayBytes <= 0 && count == 0) {
                // Direct zero-delay passthrough
                val outBuffer = replaceOutputBuffer(remaining)
                outBuffer.put(inputBuffer)
                outBuffer.flip()
                return
            }

            // Write input bytes into ringBuffer
            var bytesToWrite = remaining
            while (bytesToWrite > 0) {
                val chunkSize = minOf(bytesToWrite, ringCapacity - head)
                inputBuffer.get(ringBuffer, head, chunkSize)
                head = (head + chunkSize) % ringCapacity
                bytesToWrite -= chunkSize
            }
            count = minOf(count + remaining, ringCapacity)

            // If we have accumulated more than the required delay, output the surplus
            val availableToOutput = count - requiredDelayBytes
            if (availableToOutput > 0) {
                val outBuffer = replaceOutputBuffer(availableToOutput)
                var bytesToRead = availableToOutput
                while (bytesToRead > 0) {
                    val chunkSize = minOf(bytesToRead, ringCapacity - tail)
                    outBuffer.put(ringBuffer, tail, chunkSize)
                    tail = (tail + chunkSize) % ringCapacity
                    bytesToRead -= chunkSize
                }
                count -= availableToOutput
                outBuffer.flip()
            }
        }
    }

    override fun onFlush() {
        synchronized(this) {
            head = 0
            tail = 0
            count = 0
        }
    }

    override fun onReset() {
        synchronized(this) {
            head = 0
            tail = 0
            count = 0
            ringBuffer = ByteArray(0)
            ringCapacity = 0
            bytesPerMs = 0
        }
    }
}
