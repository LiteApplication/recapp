package cz.recapp.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

const val SAMPLE_RATE = 16_000 // what Gemma's audio encoder expects

sealed interface AudioSource {
    data class Path(val path: String) : AudioSource
    data class Resource(val id: Int) : AudioSource
}

object AudioDecoder {
    /**
     * Decodes [source] (any format Android can decode, e.g. our Ogg/Opus recordings) into [out] as
     * 16 kHz mono 16-bit little-endian PCM. Streams to disk, so an hour long recording doesn't sit in memory.
     * @return the number of samples written.
     */
    fun decodeToPcm16(context: Context, source: AudioSource, out: File): Long {
        val extractor = MediaExtractor()
        when (source) {
            is AudioSource.Path -> extractor.setDataSource(source.path)
            is AudioSource.Resource -> context.resources.openRawResourceFd(source.id).use {
                extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
        }
        try {
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()

            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val resampler = Resampler()
            var written = 0L
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            BufferedOutputStream(out.outputStream(), 1 shl 16).use { sink ->
                while (!outputDone) {
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    } else if (o >= 0) {
                        val shorts = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val mono = FloatArray(shorts.remaining() / channels)
                        for (k in mono.indices) {
                            var sum = 0f
                            repeat(channels) { sum += shorts.get() / 32768f }
                            mono[k] = sum / channels
                        }
                        codec.releaseOutputBuffer(o, false)
                        val converted = resampler.process(mono, rate, SAMPLE_RATE)
                        val bytes = ByteBuffer.allocate(converted.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                        converted.forEach { bytes.putShort((it.coerceIn(-1f, 1f) * 32767).toInt().toShort()) }
                        sink.write(bytes.array())
                        written += converted.size
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            codec.stop()
            codec.release()
            return written
        } finally {
            extractor.release()
        }
    }

    /** Linear interpolation across batches, good enough for speech. */
    private class Resampler {
        private var base = 0L // global index of the first sample of the current batch
        private var last = 0f // last sample of the previous batch
        private var produced = 0L

        fun process(batch: FloatArray, from: Int, to: Int): FloatArray {
            if (batch.isEmpty()) return batch
            val step = from.toDouble() / to
            val out = ArrayList<Float>((batch.size / step).toInt() + 2)
            fun x(g: Long) = if (g < base) last else batch[(g - base).toInt()]
            while (true) {
                val pos = produced * step
                val i0 = pos.toLong()
                if (i0 + 1 >= base + batch.size) break
                val frac = (pos - i0).toFloat()
                out += x(i0) * (1 - frac) + x(i0 + 1) * frac
                produced++
            }
            last = batch.last()
            base += batch.size
            return out.toFloatArray()
        }
    }
}

/** Wraps 16 kHz mono 16-bit PCM in a WAV header, the container LiteRT-LM decodes for us. */
fun wavBytes(pcm: ShortArray): ByteArray {
    val data = pcm.size * 2
    val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
    b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
    b.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
    b.put("data".toByteArray()).putInt(data)
    pcm.forEach { b.putShort(it) }
    return b.array()
}
