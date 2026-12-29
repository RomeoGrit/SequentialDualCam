package lt.romeo.sequentialdualcam.merger

import lt.romeo.sequentialdualcam.ClipShape

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.opengl.GLES20
import android.view.Surface
import android.graphics.SurfaceTexture
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MergeRequest(
    val backPath: String,
    val frontPath: String,
    val audioPath: String,
    val outputPath: String,
    val width: Int = 720,
    val height: Int = 1280,
    /** [left, top, width, height] fractions of the output, top-left origin. */
    val backRect: FloatArray,
    val frontRect: FloatArray,
    val backRadiusPx: Float = 0f,
    val frontRadiusPx: Float = 0f,
    val mirrorFront: Boolean = true,
    val primaryFront: Boolean = false,
    val backDiag: FloatArray? = null,
    val frontDiag: FloatArray? = null,
    val diagGapPx: Float = 0f,
    val backShape: ClipShape = ClipShape.RECT,
    val frontShape: ClipShape = ClipShape.RECT,
    val backAudioGain: Float = 0.55f,
    val frontAudioGain: Float = 1.0f,
    val audioSource: AudioSource = AudioSource.BOTH,
    val musicPath: String? = null,
    val musicGain: Float = 0.35f,
    val musicDucking: Boolean = true,
    val musicStartOffsetMs: Long = 0L,
    val bitRate: Int = 6_000_000,
    val frameRate: Int = 30
)

data class MergeResult(
    val path: String,
    val durationMs: Long
)

/**
 * Merges a back-camera clip and a front-camera clip into one portrait mp4:
 * both clips are decoded to OES textures, composited on the GPU into the
 * requested rects, encoded with MediaCodec and muxed together with an
 * audio track bitstream-copied (not re-encoded) from [MergeRequest.audioPath].
 */
class ClipMerger(
    private val request: MergeRequest,
    private val onProgress: (Float) -> Unit = {}
) {

    private class DecoderSession(path: String, textureId: Int) {
        val extractor: MediaExtractor = MediaExtractor()
        val codec: MediaCodec
        val surfaceTexture: SurfaceTexture
        val width: Int
        val height: Int
        val rotationDeg: Int
        val durationUs: Long

        var hasFrame: Boolean = false
        var framePtsUs: Long = 0

        private var inputDone = false
        private var outputDone = false
        private val info = MediaCodec.BufferInfo()

        init {
            extractor.setDataSource(path)
            var videoTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    videoTrack = i
                    format = candidate
                    break
                }
            }
            check(videoTrack >= 0 && format != null) { "No video track in $path" }
            val videoFormat = format!!
            extractor.selectTrack(videoTrack)

            width = videoFormat.getInteger(MediaFormat.KEY_WIDTH)
            height = videoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val rawRotation =
                if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                    videoFormat.getInteger(MediaFormat.KEY_ROTATION)
                } else {
                    0
                }
            rotationDeg = ((rawRotation % 360) + 360) % 360
            durationUs = clipDurationUs(path, videoFormat)

            surfaceTexture = SurfaceTexture(textureId)
            surfaceTexture.setDefaultBufferSize(width, height)
            val surface = Surface(surfaceTexture)
            val mime = videoFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(videoFormat, surface, null, 0)
            codec.start()
        }

        fun prime() {
            advance()
        }

        /** Decode until the next frame is on the surface texture. */
        fun advance(): Boolean {
            var attempts = 0
            while (attempts++ < 5000 && !outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            inputDone = true
                        } else {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inputIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inputIndex, 0, sampleSize,
                                    extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> continue
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> continue
                    outputIndex >= 0 -> {
                        val eos =
                            info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, true)
                        if (eos) outputDone = true
                        if (info.size > 0) {
                            surfaceTexture.updateTexImage()
                            hasFrame = true
                            framePtsUs = info.presentationTimeUs
                            return true
                        }
                        if (eos) break
                    }
                }
            }
            hasFrame = false
            return false
        }

        fun release() {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
            runCatching { surfaceTexture.release() }
        }

        private fun clipDurationUs(path: String, format: MediaFormat): Long {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                val fromRetriever = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                if (fromRetriever != null && fromRetriever > 0) {
                    return fromRetriever * 1000
                }
            } catch (_: Exception) {
                // Fall through to the format duration.
            } finally {
                runCatching { retriever.release() }
            }
            return if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                -1L
            }
        }
    }

    private class AudioCopier(path: String) {
        val format: MediaFormat?
        private val packets: List<Pair<ByteArray, Long>>
        private val basePtsUs: Long

        val hasAudio: Boolean get() = format != null

        init {
            val extractor = MediaExtractor()
            var audioTrack = -1
            var foundFormat: MediaFormat? = null
            val collected = mutableListOf<Pair<ByteArray, Long>>()
            try {
                extractor.setDataSource(path)
                for (i in 0 until extractor.trackCount) {
                    val candidate = extractor.getTrackFormat(i)
                    val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        audioTrack = i
                        foundFormat = candidate
                        break
                    }
                }
                if (audioTrack >= 0) {
                    extractor.selectTrack(audioTrack)
                    val buffer = ByteBuffer.allocate(256 * 1024)
                    while (true) {
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        val pts = extractor.sampleTime
                        val bytes = ByteArray(size)
                        val duplicate = buffer.duplicate()
                        duplicate.get(bytes)
                        collected.add(bytes to pts)
                        extractor.advance()
                    }
                }
            } finally {
                extractor.release()
            }
            format = foundFormat
            packets = collected
            basePtsUs = collected.firstOrNull()?.second ?: 0L
        }

        /** Writes packets up to [limitUs] (source timeline). Returns new cursor. */
        fun writeUpTo(
            muxer: MediaMuxer,
            track: Int,
            limitUs: Long,
            cursor: Int
        ): Int {
            var index = cursor
            val info = MediaCodec.BufferInfo()
            while (index < packets.size) {
                val (bytes, sourcePts) = packets[index]
                val pts = sourcePts - basePtsUs
                if (pts > limitUs) break
                info.set(0, bytes.size, pts, 0)
                muxer.writeSampleData(track, ByteBuffer.wrap(bytes), info)
                index++
            }
            return index
        }
    }

    /** Decoded PCM audio of one clip, used to mix commentary over scene sound. */
    private class PcmTrack(path: String) {
        var available = false
        var sampleRate = 0
        var channels = 0
        var samples: ShortArray = ShortArray(0)
        var firstPtsUs: Long = 0

        init {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(path)
                var trackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val candidate = extractor.getTrackFormat(i)
                    val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        trackIndex = i
                        format = candidate
                        break
                    }
                }
                if (trackIndex >= 0 && format != null) {
                    extractor.selectTrack(trackIndex)
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val decoder = MediaCodec.createDecoderByType(
                        format.getString(MediaFormat.KEY_MIME)!!
                    )
                    codec = decoder
                    decoder.configure(format, null, null, 0)
                    decoder.start()

                    val chunks = mutableListOf<ShortArray>()
                    var total = 0
                    val info = MediaCodec.BufferInfo()
                    var inputDone = false
                    var outputDone = false
                    var attempts = 0
                    while (!outputDone && attempts++ < 5000) {
                        if (!inputDone) {
                            val inputIndex = decoder.dequeueInputBuffer(10_000)
                            if (inputIndex >= 0) {
                                val inputBuffer = decoder.getInputBuffer(inputIndex)
                                if (inputBuffer == null) {
                                    inputDone = true
                                } else {
                                    val sampleSize =
                                        extractor.readSampleData(inputBuffer, 0)
                                    if (sampleSize < 0) {
                                        decoder.queueInputBuffer(
                                            inputIndex, 0, 0, 0,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        inputDone = true
                                    } else {
                                        if (chunks.isEmpty() && total == 0) {
                                            firstPtsUs = extractor.sampleTime
                                        }
                                        decoder.queueInputBuffer(
                                            inputIndex, 0, sampleSize,
                                            extractor.sampleTime, 0
                                        )
                                        extractor.advance()
                                    }
                                }
                            }
                        }
                        val outputIndex = decoder.dequeueOutputBuffer(info, 10_000)
                        when {
                            outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFormat = decoder.outputFormat
                                if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sampleRate = outFormat.getInteger(
                                        MediaFormat.KEY_SAMPLE_RATE
                                    )
                                }
                                if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channels = outFormat.getInteger(
                                        MediaFormat.KEY_CHANNEL_COUNT
                                    )
                                }
                            }
                            outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> continue
                            outputIndex >= 0 -> {
                                val eos =
                                    info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                                val buffer = decoder.getOutputBuffer(outputIndex)
                                if (buffer != null && info.size > 0) {
                                    val duplicate = buffer.duplicate()
                                    duplicate.position(info.offset)
                                    duplicate.limit(info.offset + info.size)
                                    val shorts = ShortArray(info.size / 2)
                                    duplicate.order(ByteOrder.LITTLE_ENDIAN)
                                        .asShortBuffer().get(shorts)
                                    chunks.add(shorts)
                                    total += shorts.size
                                }
                                decoder.releaseOutputBuffer(outputIndex, false)
                                if (eos) outputDone = true
                            }
                        }
                    }
                    if (channels > 0 && total > 0) {
                        val trimmedTotal = total / channels * channels
                        val all = ShortArray(trimmedTotal)
                        var offset = 0
                        for (chunk in chunks) {
                            if (offset >= trimmedTotal) break
                            val count = minOf(chunk.size, trimmedTotal - offset)
                            chunk.copyInto(all, offset, 0, count)
                            offset += count
                        }
                        samples = all
                        available = sampleRate > 0
                    }
                }
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                extractor.release()
            }
        }
    }

    private fun mixPcm(
        back: PcmTrack?,
        front: PcmTrack?,
        sampleRate: Int,
        channels: Int,
        backGain: Float,
        frontGain: Float,
        music: PcmTrack? = null,
        musicGain: Float = 0f,
        musicDucking: Boolean = true,
        musicStartOffsetMs: Long = 0L
    ): ShortArray {
        fun framesOf(track: PcmTrack?): Int =
            if (track == null || !track.available || track.channels != channels) {
                0
            } else {
                track.samples.size / channels
            }

        // Music may have a different channel count than the mix; it is
        // adapted below (mono duplicated, stereo downmixed) instead of
        // being skipped.
        fun framesOfMusic(track: PcmTrack?): Int =
            if (track == null || !track.available || track.channels <= 0) {
                0
            } else {
                track.samples.size / track.channels
            }

        fun offsetOf(track: PcmTrack?): Int =
            if (track == null || !track.available) {
                0
            } else {
                (track.firstPtsUs.coerceAtLeast(0L) * sampleRate / 1_000_000L).toInt()
            }

        val backOffset = offsetOf(back)
        val frontOffset = offsetOf(front)
        val totalFrames = maxOf(
            backOffset + framesOf(back),
            frontOffset + framesOf(front)
        )
        val mixed = ShortArray(totalFrames * channels)

        fun addTrack(track: PcmTrack?, offset: Int, gain: Float) {
            if (track == null || !track.available) return
            val frames = framesOf(track)
            for (frame in 0 until frames) {
                for (channel in 0 until channels) {
                    val sourceIndex = frame * channels + channel
                    val targetIndex = (offset + frame) * channels + channel
                    val value = mixed[targetIndex] / 32768f +
                        track.samples[sourceIndex] / 32768f * gain
                    mixed[targetIndex] =
                        (value.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
            }
        }

        addTrack(back, backOffset, backGain)
        addTrack(front, frontOffset, frontGain)

        // Background music: loop/trim to the clip duration, resampled
        // from its own rate to the mix rate with linear interpolation.
        // Ducking: music is lowered while the voice (already mixed into
        // `mixed` above) is loud and rises back in pauses.
        if (music != null && music.available && musicGain > 0f && totalFrames > 0) {
            val duckWindowGains: FloatArray? = if (musicDucking) {
                val windowFrames = (sampleRate / 20).coerceAtLeast(1)
                val windowCount =
                    (totalFrames + windowFrames - 1) / windowFrames
                val gains = FloatArray(windowCount) { 1f }
                var smoothedRms = 0f
                for (w in 0 until windowCount) {
                    val start = w * windowFrames
                    val end = minOf(start + windowFrames, totalFrames)
                    var sumSq = 0.0
                    var count = 0
                    for (f in start until end) {
                        for (ch in 0 until channels) {
                            val v = mixed[f * channels + ch] / 32768f
                            sumSq += (v * v).toDouble()
                            count++
                        }
                    }
                    val rms = if (count > 0) {
                        kotlin.math.sqrt(sumSq / count).toFloat()
                    } else {
                        0f
                    }
                    // Fast attack, slow release between 50ms windows.
                    smoothedRms = maxOf(smoothedRms * 0.82f, rms)
                    gains[w] = when {
                        smoothedRms <= 0.015f -> 1f
                        smoothedRms >= 0.12f -> 0.25f
                        else -> 1f - (smoothedRms - 0.015f) / 0.105f * 0.75f
                    }
                }
                gains
            } else {
                null
            }
            val duckWindowFrames = (sampleRate / 20).coerceAtLeast(1)
            fun duckGainAt(frame: Int): Float {
                val gains = duckWindowGains ?: return 1f
                if (gains.isEmpty()) return 1f
                val pos = frame.toFloat() / duckWindowFrames
                val wi = pos.toInt().coerceIn(0, gains.lastIndex)
                val frac = pos - wi
                val g0 = gains[wi]
                val g1 = gains[minOf(wi + 1, gains.lastIndex)]
                return g0 + (g1 - g0) * frac
            }
            val srcFrames = framesOfMusic(music)
            if (srcFrames > 0) {
                val offsetSrcFrames =
                    (musicStartOffsetMs.toDouble() * music.sampleRate / 1000.0)
                for (frame in 0 until totalFrames) {
                    val srcPos =
                        (offsetSrcFrames + frame.toDouble() * music.sampleRate / sampleRate) % srcFrames
                    val i0 = srcPos.toInt()
                    val i1 = (i0 + 1) % srcFrames
                    val frac = (srcPos - i0).toFloat()
                    for (channel in 0 until channels) {
                        val srcChannel =
                            if (music.channels == 1) 0 else minOf(channel, music.channels - 1)
                        // Stereo music into a mono mix: average L+R.
                        val s0 = if (channels == 1 && music.channels > 1) {
                            (music.samples[i0 * music.channels] +
                                music.samples[i0 * music.channels + 1]) / 65536f
                        } else {
                            music.samples[i0 * music.channels + srcChannel] / 32768f
                        }
                        val s1 = if (channels == 1 && music.channels > 1) {
                            (music.samples[i1 * music.channels] +
                                music.samples[i1 * music.channels + 1]) / 65536f
                        } else {
                            music.samples[i1 * music.channels + srcChannel] / 32768f
                        }
                        val s = s0 + (s1 - s0) * frac
                        val idx = frame * channels + channel
                        val value = mixed[idx] / 32768f + s * musicGain * duckGainAt(frame)
                        mixed[idx] =
                            (value.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    }
                }
            }
        }
        return mixed
    }

    fun run(): MergeResult {
        val outFile = File(request.outputPath)
        outFile.parentFile?.mkdirs()
        if (outFile.exists()) outFile.delete()

        var encoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var egl: EglHelper? = null
        var compositor: GlCompositor? = null
        var backDecoder: DecoderSession? = null
        var frontDecoder: DecoderSession? = null

        try {
            // Mix both clips' audio (scene lowered, front commentary full).
            // Falls back to copying the first take's audio if mixing fails.
            val pcmBack = runCatching { PcmTrack(request.backPath) }
                .getOrNull()?.takeIf { it.available }
            val pcmFront = runCatching { PcmTrack(request.frontPath) }
                .getOrNull()?.takeIf { it.available }
            val pcmMusic = request.musicPath?.let { path ->
                runCatching { PcmTrack(path) }.getOrNull()?.takeIf { it.available }
            }
            val mixSampleRate = (pcmBack ?: pcmFront ?: pcmMusic)?.sampleRate ?: 0
            val mixChannels = (pcmBack ?: pcmFront ?: pcmMusic)?.channels ?: 0
            val formatsMatch =
                (pcmBack == null || (pcmBack.sampleRate == mixSampleRate &&
                    pcmBack.channels == mixChannels)) &&
                    (pcmFront == null || (pcmFront.sampleRate == mixSampleRate &&
                        pcmFront.channels == mixChannels))
            val mixMode = mixSampleRate > 0 && mixChannels > 0 && formatsMatch &&
                (pcmBack != null || pcmFront != null || pcmMusic != null)
            val mixedSamples: ShortArray? = if (mixMode) {
                // Audio source: SCENE = only back, FACE = only front, BOTH = mix.
                val backGain = when (request.audioSource) {
                    AudioSource.SCENE -> 1.0f
                    AudioSource.FACE -> 0f
                    AudioSource.BOTH -> request.backAudioGain
                }
                val frontGain = when (request.audioSource) {
                    AudioSource.SCENE -> 0f
                    AudioSource.FACE -> 1.0f
                    AudioSource.BOTH -> request.frontAudioGain
                }
                mixPcm(
                    pcmBack, pcmFront, mixSampleRate, mixChannels,
                    backGain, frontGain,
                    music = pcmMusic,
                    musicGain = request.musicGain,
                    musicDucking = request.musicDucking,
                    musicStartOffsetMs = request.musicStartOffsetMs
                )
            } else {
                null
            }

            muxer = MediaMuxer(
                request.outputPath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )
            val audioCopier: AudioCopier? =
                if (mixMode) null else AudioCopier(request.audioPath)
            var audioTrack =
                if (!mixMode && audioCopier!!.hasAudio) {
                    muxer!!.addTrack(audioCopier.format!!)
                } else {
                    -1
                }
            val hasAudio = mixMode || (audioCopier?.hasAudio == true)

            if (mixMode) {
                val audioFormat = MediaFormat.createAudioFormat(
                    "audio/mp4a-latm", mixSampleRate, mixChannels
                ).apply {
                    setInteger(
                        MediaFormat.KEY_AAC_PROFILE,
                        MediaCodecInfo.CodecProfileLevel.AACObjectLC
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
                }
                val aEnc = MediaCodec.createEncoderByType("audio/mp4a-latm")
                audioEncoder = aEnc
                aEnc.configure(
                    audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE
                )
                aEnc.start()
            }

            val encoderFormat = MediaFormat.createVideoFormat(
                "video/avc", request.width, request.height
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, request.bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, request.frameRate)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
            }
            val enc = MediaCodec.createEncoderByType("video/avc")
            encoder = enc
            enc.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = enc.createInputSurface()
            enc.start()

            val eglHelper = EglHelper(inputSurface)
            egl = eglHelper
            val comp = GlCompositor()
            compositor = comp

            val backTex = comp.createOesTexture()
            val frontTex = comp.createOesTexture()
            val back = DecoderSession(request.backPath, backTex)
            val front = DecoderSession(request.frontPath, frontTex)
            backDecoder = back
            frontDecoder = front
            back.prime()
            front.prime()

            val durationUs = maxOf(back.durationUs, front.durationUs, 1L)
            var videoTrack = -1
            var muxerStarted = false
            var encoderDone = false
            var audioDone = false
            var audioCursor = 0
            var audioFrameCursor = 0
            val encInfo = MediaCodec.BufferInfo()

            fun tryStartMuxer() {
                if (!muxerStarted && muxer != null && videoTrack >= 0 &&
                    (!hasAudio || audioTrack >= 0)
                ) {
                    muxer!!.start()
                    muxerStarted = true
                }
            }

            fun drainEncoder(final: Boolean) {
                var attempts = 0
                while (!encoderDone && attempts++ < 1000) {
                    val outputIndex = enc.dequeueOutputBuffer(
                        encInfo, if (final) 10_000 else 5_000
                    )
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (videoTrack < 0) {
                                videoTrack = muxer!!.addTrack(enc.outputFormat)
                                tryStartMuxer()
                            }
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!final) return
                        }
                        outputIndex >= 0 -> {
                            val eos =
                                encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (encInfo.size > 0 && muxerStarted && videoTrack >= 0) {
                                val buffer = enc.getOutputBuffer(outputIndex)
                                if (buffer != null) {
                                    buffer.position(encInfo.offset)
                                    buffer.limit(encInfo.offset + encInfo.size)
                                    muxer!!.writeSampleData(videoTrack, buffer, encInfo)
                                }
                            }
                            enc.releaseOutputBuffer(outputIndex, false)
                            if (eos) {
                                encoderDone = true
                                return
                            }
                        }
                    }
                }
            }

            fun drainAudio(final: Boolean) {
                val aEnc = audioEncoder ?: return
                val aInfo = MediaCodec.BufferInfo()
                var attempts = 0
                while (!audioDone && attempts++ < 500) {
                    val outputIndex = aEnc.dequeueOutputBuffer(
                        aInfo, if (final) 10_000 else 5_000
                    )
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (audioTrack < 0) {
                                audioTrack = muxer!!.addTrack(aEnc.outputFormat)
                                tryStartMuxer()
                            }
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!final) return
                        }
                        outputIndex >= 0 -> {
                            val eos =
                                aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (aInfo.size > 0 && muxerStarted && audioTrack >= 0) {
                                val buffer = aEnc.getOutputBuffer(outputIndex)
                                if (buffer != null) {
                                    buffer.position(aInfo.offset)
                                    buffer.limit(aInfo.offset + aInfo.size)
                                    muxer!!.writeSampleData(audioTrack, buffer, aInfo)
                                }
                            }
                            aEnc.releaseOutputBuffer(outputIndex, false)
                            if (eos) {
                                audioDone = true
                                return
                            }
                        }
                    }
                }
            }

            fun feedAudioUpTo(limitUs: Long) {
                val aEnc = audioEncoder ?: return
                val samples = mixedSamples ?: return
                val totalFrames = samples.size / mixChannels
                var attempts = 0
                while (audioFrameCursor < totalFrames && attempts++ < 500) {
                    val framePtsUs =
                        audioFrameCursor.toLong() * 1_000_000L / mixSampleRate
                    if (framePtsUs > limitUs) break
                    val inputIndex = aEnc.dequeueInputBuffer(5_000)
                    if (inputIndex < 0) {
                        drainAudio(false)
                        continue
                    }
                    val buffer = aEnc.getInputBuffer(inputIndex) ?: break
                    val framesNow = minOf(1024, totalFrames - audioFrameCursor)
                    val shortsCount = framesNow * mixChannels
                    val bytes = ByteArray(shortsCount * 2)
                    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                        .asShortBuffer()
                        .put(samples, audioFrameCursor * mixChannels, shortsCount)
                    buffer.clear()
                    buffer.put(bytes)
                    aEnc.queueInputBuffer(inputIndex, 0, bytes.size, framePtsUs, 0)
                    audioFrameCursor += framesNow
                }
            }

            GLES20.glViewport(0, 0, request.width, request.height)

            while (back.hasFrame || front.hasFrame) {
                val pts = minOf(
                    if (back.hasFrame) back.framePtsUs else Long.MAX_VALUE,
                    if (front.hasFrame) front.framePtsUs else Long.MAX_VALUE
                )

                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                // Draw the main (large) rect first and the small rect on
                // top, whichever camera is primary.
                fun drawBack() {
                    comp.draw(
                        texture = backTex,
                        srcWidth = back.width,
                        srcHeight = back.height,
                        rotationDeg = back.rotationDeg,
                        mirror = false,
                        rectNorm = request.backRect,
                        canvasWidth = request.width,
                        canvasHeight = request.height,
                        radiusPx = request.backRadiusPx,
                        diag = request.backDiag,
                        star = request.backShape == ClipShape.STAR
                    )
                }
                fun drawFront() {
                    comp.draw(
                        texture = frontTex,
                        srcWidth = front.width,
                        srcHeight = front.height,
                        rotationDeg = front.rotationDeg,
                        mirror = request.mirrorFront,
                        rectNorm = request.frontRect,
                        canvasWidth = request.width,
                        canvasHeight = request.height,
                        radiusPx = request.frontRadiusPx,
                        diag = request.frontDiag,
                        star = request.frontShape == ClipShape.STAR
                    )
                }
                if (request.primaryFront) {
                    drawFront()
                    drawBack()
                } else {
                    drawBack()
                    drawFront()
                }
                val gapDiag = request.frontDiag ?: request.backDiag
                if (gapDiag != null && request.diagGapPx > 0f) {
                    comp.draw(
                        texture = backTex,
                        srcWidth = back.width,
                        srcHeight = back.height,
                        rotationDeg = back.rotationDeg,
                        mirror = false,
                        rectNorm = floatArrayOf(0f, 0f, 1f, 1f),
                        canvasWidth = request.width,
                        canvasHeight = request.height,
                        radiusPx = 0f,
                        diag = gapDiag,
                        diagGap = request.diagGapPx /
                            ((request.width + request.height) / 2f),
                        solid = true
                    )
                }
                eglHelper.setPresentationTime(pts * 1000L)
                eglHelper.swapBuffers()
                drainEncoder(false)

                if (mixMode) {
                    feedAudioUpTo(pts)
                    drainAudio(false)
                } else if (muxerStarted && audioTrack >= 0) {
                    audioCursor = audioCopier!!.writeUpTo(
                        muxer!!, audioTrack, pts, audioCursor
                    )
                }
                onProgress((pts.toFloat() / durationUs).coerceIn(0f, 1f))

                if (back.hasFrame && back.framePtsUs == pts) back.advance()
                if (front.hasFrame && front.framePtsUs == pts) front.advance()
            }

            enc.signalEndOfInputStream()
            if (mixMode) {
                feedAudioUpTo(Long.MAX_VALUE)
                val aEnc = audioEncoder
                if (aEnc != null) {
                    var eosAttempts = 0
                    var eosQueued = false
                    while (!eosQueued && eosAttempts++ < 100) {
                        val inIdx = aEnc.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            aEnc.queueInputBuffer(
                                inIdx, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            eosQueued = true
                        } else {
                            drainAudio(false)
                        }
                    }
                }
                drainAudio(true)
            }
            drainEncoder(true)
            if (!mixMode && muxerStarted && audioTrack >= 0) {
                audioCursor = audioCopier!!.writeUpTo(
                    muxer!!, audioTrack, Long.MAX_VALUE, audioCursor
                )
            }
            if (!muxerStarted && videoTrack >= 0) {
                muxer!!.start()
                muxerStarted = true
            }

            if (muxerStarted) muxer!!.stop()
            return MergeResult(request.outputPath, durationUs / 1000)
        } finally {
            runCatching { frontDecoder?.release() }
            runCatching { backDecoder?.release() }
            runCatching { compositor?.release() }
            runCatching { egl?.release() }
            runCatching {
                encoder?.stop()
                encoder?.release()
            }
            runCatching {
                audioEncoder?.stop()
                audioEncoder?.release()
            }
            runCatching { muxer?.release() }
        }
    }
}
