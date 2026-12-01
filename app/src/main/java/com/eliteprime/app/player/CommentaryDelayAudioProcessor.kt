package com.eliteprime.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * High-precision RAM circular-buffer AudioProcessor that buffers decoded 16-bit or 32-bit float PCM
 * audio in RAM for real-time delay (-) and instant advance (+) synchronization:
 * - Delaying audio (increasing targetDelayMs) holds decoded PCM samples in the RAM ring buffer
 *   while outputting silence until the target delay depth is accumulated.
 * - Advancing audio after a delay (reducing targetDelayMs) immediately skips the buffered RAM
 *   samples forward in O(1) time without pausing, seeking, or re-buffering the network stream.
 */
@OptIn(UnstableApi::class)
class CommentaryDelayAudioProcessor(
    private val maxBufferSeconds: Int = 30
) : BaseAudioProcessor() {

    @Volatile
    private var targetDelayMs: Long = 0L

    private var bytesPerMs = 0
    private var bytesPerFrame = 0
    private var ringBuffer = ByteArray(0)
    private var ringCapacity = 0
    private var head = 0
    private var tail = 0
    private var count = 0

    private fun alignToFrame(bytes: Int): Int {
        val frame = bytesPerFrame
        return if (frame > 1) (bytes / frame) * frame else bytes
    }

    fun setDelayMs(ms: Long) {
        val maxMs = maxBufferSeconds * 1000L
        val clamped = ms.coerceIn(0L, maxMs)
        synchronized(this) {
            targetDelayMs = clamped
            if (bytesPerMs > 0 && ringCapacity > 0) {
                val requiredDelayBytes = alignToFrame((clamped * bytesPerMs).toInt()).coerceIn(0, ringCapacity)
                if (count > requiredDelayBytes) {
                    // When delay is reduced (user clicks + to advance audio back after delaying),
                    // immediately advance the tail pointer in RAM to skip older buffered audio!
                    val skip = alignToFrame(count - requiredDelayBytes).coerceIn(0, count)
                    tail = (tail + skip) % ringCapacity
                    count -= skip
                }
            }
        }
    }

    fun getDelayMs(): Long = targetDelayMs

    fun getBufferedDurationMs(): Long {
        synchronized(this) {
            return if (bytesPerMs > 0) (count / bytesPerMs).toLong() else 0L
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val rate = inputAudioFormat.sampleRate
        val frameSize = inputAudioFormat.bytesPerFrame
        bytesPerFrame = frameSize
        bytesPerMs = (rate * frameSize) / 1000

        val maxCapacity = alignToFrame(bytesPerMs * maxBufferSeconds * 1000)
        if (ringBuffer.size < maxCapacity && maxCapacity > 0) {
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

        synchronized(this) {
            val requiredDelayBytes = alignToFrame((targetDelayMs * bytesPerMs).toInt()).coerceIn(0, ringCapacity)

            if (requiredDelayBytes <= 0 && count == 0) {
                // Direct zero-delay passthrough
                val outBuffer = replaceOutputBuffer(remaining)
                outBuffer.put(inputBuffer)
                outBuffer.flip()
                return
            }

            // 1. Write incoming PCM bytes into the RAM ring buffer
            var bytesToWrite = remaining
            if (bytesToWrite >= ringCapacity) {
                // Keep only the latest ringCapacity bytes
                val skipInput = alignToFrame(bytesToWrite - ringCapacity)
                inputBuffer.position(inputBuffer.position() + skipInput)
                bytesToWrite = inputBuffer.remaining()
            }

            // If writing would overflow ringCapacity, drop oldest bytes from tail
            val overflow = (count + bytesToWrite) - ringCapacity
            if (overflow > 0) {
                val drop = alignToFrame(overflow).coerceIn(0, count)
                tail = (tail + drop) % ringCapacity
                count -= drop
            }

            val written = bytesToWrite
            while (bytesToWrite > 0) {
                val chunkSize = minOf(bytesToWrite, ringCapacity - head)
                inputBuffer.get(ringBuffer, head, chunkSize)
                head = (head + chunkSize) % ringCapacity
                bytesToWrite -= chunkSize
            }
            count += written

            // 2. Output either buffered PCM audio (once count > requiredDelayBytes)
            //    or silence while building up the requested RAM delay so the AudioSink clock keeps ticking smoothly.
            val availableToOutput = alignToFrame((count - requiredDelayBytes).coerceAtLeast(0))
            if (availableToOutput > 0) {
                val toRead = minOf(availableToOutput, remaining)
                val outBuffer = replaceOutputBuffer(toRead)
                var bytesToRead = toRead
                while (bytesToRead > 0) {
                    val chunkSize = minOf(bytesToRead, ringCapacity - tail)
                    outBuffer.put(ringBuffer, tail, chunkSize)
                    tail = (tail + chunkSize) % ringCapacity
                    bytesToRead -= chunkSize
                }
                count -= toRead
                outBuffer.flip()
            } else {
                // Output silence of same size as input while accumulating RAM buffer delay
                val outBuffer = replaceOutputBuffer(remaining)
                for (i in 0 until remaining) {
                    outBuffer.put(0.toByte())
                }
                outBuffer.flip()
            }
        }
    }

    override fun onFlush() {
        synchronized(this) {
            if (targetDelayMs <= 0L) {
                head = 0
                tail = 0
                count = 0
            }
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
            bytesPerFrame = 0
        }
    }
}
