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
    private val maxBufferSeconds: Int = 300
) : BaseAudioProcessor() {

    @Volatile
    private var targetDelayMs: Long = 0L

    private var bytesPerMs = 0
    private var bytesPerFrame = 0
    private var maxRingCapacity = 0
    private var ringBuffer = ByteArray(0)
    private var ringCapacity = 0
    private var head = 0
    private var tail = 0
    private var count = 0

    private fun alignToFrame(bytes: Int): Int {
        val frame = bytesPerFrame
        return if (frame > 1) (bytes / frame) * frame else bytes
    }

    private fun delayMsToBytes(ms: Long): Int {
        if (ms <= 0L || bytesPerMs <= 0 || maxRingCapacity <= 0) return 0
        val raw = (ms * bytesPerMs.toLong()).coerceIn(0L, maxRingCapacity.toLong()).toInt()
        return alignToFrame(raw)
    }

    /**
     * Lazily allocates or grows [ringBuffer] only when a non-zero delay is actually requested,
     * keeping idle memory usage at 0 bytes during normal playback.
     */
    private fun ensureRingCapacity(minNeededBytes: Int) {
        if (minNeededBytes <= ringCapacity || maxRingCapacity <= 0) return
        val headroomBytes = bytesPerMs * 2_000 // +2s headroom to avoid repeated reallocs on nudges
        val desired = (minNeededBytes.toLong() + headroomBytes.toLong())
            .coerceIn(minNeededBytes.toLong(), maxRingCapacity.toLong())
            .toInt()
        val newCapacity = alignToFrame(desired).coerceAtLeast(alignToFrame(minNeededBytes))
        if (newCapacity <= ringCapacity) return

        val newBuffer = ByteArray(newCapacity)
        if (count > 0 && ringCapacity > 0) {
            val firstChunk = minOf(count, ringCapacity - tail)
            System.arraycopy(ringBuffer, tail, newBuffer, 0, firstChunk)
            val secondChunk = count - firstChunk
            if (secondChunk > 0) {
                System.arraycopy(ringBuffer, 0, newBuffer, firstChunk, secondChunk)
            }
            tail = 0
            head = count % newCapacity
        } else {
            head = 0
            tail = 0
            count = 0
        }
        ringBuffer = newBuffer
        ringCapacity = newCapacity
    }

    fun setDelayMs(ms: Long) {
        val maxMs = maxBufferSeconds * 1000L
        val clamped = ms.coerceIn(0L, maxMs)
        synchronized(this) {
            targetDelayMs = clamped
            if (bytesPerMs > 0 && ringCapacity > 0) {
                val requiredDelayBytes = delayMsToBytes(clamped).coerceIn(0, ringCapacity)
                if (count > requiredDelayBytes) {
                    // When delay is reduced (user clicks + to advance audio back after delaying),
                    // immediately advance the tail pointer in RAM to skip older buffered audio!
                    val skip = alignToFrame(count - requiredDelayBytes).coerceIn(0, count)
                    tail = (tail + skip) % ringCapacity
                    count -= skip
                }
                if (clamped == 0L && count == 0) {
                    ringBuffer = ByteArray(0)
                    ringCapacity = 0
                    head = 0
                    tail = 0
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
        maxRingCapacity = alignToFrame(
            (bytesPerMs.toLong() * maxBufferSeconds.toLong() * 1000L)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        )
        head = 0
        tail = 0
        count = 0
        // Keep 0 bytes allocated when delay is 0ms; buffer grows lazily on demand.
        ringBuffer = ByteArray(0)
        ringCapacity = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0 || bytesPerMs <= 0 || maxRingCapacity <= 0) return

        synchronized(this) {
            val requiredDelayBytes = delayMsToBytes(targetDelayMs)

            if (requiredDelayBytes <= 0 && count == 0) {
                // Direct zero-delay passthrough with 0 bytes allocated
                val outBuffer = replaceOutputBuffer(remaining)
                outBuffer.put(inputBuffer)
                outBuffer.flip()
                return
            }

            ensureRingCapacity(
                (requiredDelayBytes.toLong() + remaining.toLong())
                    .coerceAtMost(maxRingCapacity.toLong())
                    .toInt()
            )
            if (ringCapacity == 0) return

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

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        synchronized(this) {
            if (targetDelayMs <= 0L) {
                head = 0
                tail = 0
                count = 0
                ringBuffer = ByteArray(0)
                ringCapacity = 0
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
            maxRingCapacity = 0
            bytesPerMs = 0
            bytesPerFrame = 0
        }
    }
}
