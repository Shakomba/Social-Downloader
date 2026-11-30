package com.socialdownloader.utils

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

object MediaUtils {

    private const val BUFFER_SIZE = 1024 * 1024 // 1 MB sample buffer

    /**
     * Mux a video-only MP4 and an audio-only MP4 (e.g. Reddit DASH streams)
     * into a single MP4 file without re-encoding.
     */
    fun muxVideoAndAudio(videoFile: File, audioFile: File, outputFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrack(videoExtractor, "video/")
                ?: throw Exception("No video track found")
            val audioTrackIdx = findTrack(audioExtractor, "audio/")

            videoExtractor.selectTrack(videoTrackIdx)
            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat)

            var outAudioTrack = -1
            if (audioTrackIdx != null) {
                audioExtractor.selectTrack(audioTrackIdx)
                val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)
                outAudioTrack = muxer.addTrack(audioFormat)
            }

            muxer.start()
            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()

            copyTrack(videoExtractor, muxer, outVideoTrack, buffer, info)
            if (outAudioTrack >= 0) {
                copyTrack(audioExtractor, muxer, outAudioTrack, buffer, info)
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    /**
     * Extract only the audio track from [inputFile] into [outputFile] without re-encoding.
     * Throws if the input contains no audio track.
     */
    fun extractAudioTrack(inputFile: File, outputFile: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(inputFile.absolutePath)
            val audioTrackIdx = findTrack(extractor, "audio/")
                ?: throw Exception("This video has no audio track")

            extractor.selectTrack(audioTrackIdx)
            val audioFormat = extractor.getTrackFormat(audioTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            val info = MediaCodec.BufferInfo()
            copyTrack(extractor, muxer, outTrack, buffer, info)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun copyTrack(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        trackIndex: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        while (true) {
            info.offset = 0
            info.size = extractor.readSampleData(buffer, 0)
            if (info.size < 0) break
            info.presentationTimeUs = extractor.sampleTime
            @Suppress("DEPRECATION")
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(trackIndex, buffer, info)
            extractor.advance()
        }
    }
}
