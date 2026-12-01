package com.statuslab.app

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.UUID
import kotlin.math.abs

class VideoExportRegressionTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext

    private suspend fun export(asset:String,options:QualityOptions,verify:(StudioInput,List<StudioOutput>)->Unit) {
        val file=File(studioExports(context),"fixture_"+UUID.randomUUID()+".mp4")
        val outputs=mutableListOf<StudioOutput>();val failures=mutableListOf<String>()
        try {
            instrumentation.context.assets.open(asset).use { input -> file.outputStream().use { input.copyTo(it) } }
            val uri=FileProvider.getUriForFile(context,context.packageName+".files",file)
            val source=withContext(Dispatchers.IO) { inspectStudio(context,uri,analyze=false) }
            withContext(Dispatchers.Main) {
                StudioEngine(context).process(StudioRequest(listOf(uri),MediaQualitySettings(video=options)),{ _,_-> },{ outputs.add(it) },{ failures.add(it) })
            }
            assertTrue("Completed ${outputs.map { it.sourceSegment }}; ${failures.joinToString()}",failures.isEmpty())
            assertTrue(outputs.isNotEmpty())
            outputs.forEach {
                assertTrue(it.file.length()>0)
                assertEquals("video/avc",it.facts.videoCodec)
                assertTrue(it.facts.durationMs>0)
                if(source.facts.audioCodec!=null) assertEquals("audio/mp4a-latm",it.facts.audioCodec)
            }
            verify(source,outputs)
        } finally { file.delete();outputs.forEach { it.file.delete() } }
    }

    private fun measuredFrameRate(file:File):Double {
        val extractor=MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val track=(0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString("mime")?.startsWith("video/")==true }
            extractor.selectTrack(track)
            var lo=Long.MAX_VALUE;var hi=Long.MIN_VALUE;var n=0
            while(extractor.sampleTime>=0L) {
                val t=extractor.sampleTime;lo=minOf(lo,t);hi=maxOf(hi,t);n++
                if(!extractor.advance()) break
            }
            return if(n>1 && hi>lo) (n-1)*1_000_000.0/(hi-lo) else 0.0
        } finally { extractor.release() }
    }

    @Test fun h264Aac60FpsIsActuallyExportedAndSplitAt30Fps() = runBlocking {
        export("h264_60_aac.mp4",QualityOptions(statusPreset=StatusPreset.COMPAT,segmentSeconds=1)) { source,outputs ->
            val segments=splitSegments(source.facts.durationMs,1)
            assertEquals("The generated 2-second video has two visual segments",2,segments.size)
            assertEquals(segments.size,outputs.size)
            assertEquals(segments,outputs.map { it.sourceSegment })
            outputs.forEachIndexed { index,out ->
                assertFalse("Unexpected fallback for basic AVC/AAC: ${ProcessingDiagnostics.last(context)}",out.fallback)
                val segment=segments[index]
                assertTrue(abs(out.facts.durationMs-(segment.endMs-segment.startMs))<=300)
                if(out.facts.durationMs>=500) {
                    val fps=measuredFrameRate(out.file)
                    assertTrue("Actual FPS: $fps",fps in 20.0..32.0)
                }
            }
        }
        Unit
    }

    @Test fun hevcIsConvertedToAvcWhenDecoderAvailable() = runBlocking {
        assumeTrue("No HEVC decoder",supportsHevc(false))
        export("hevc_sdr.mp4",QualityOptions(statusPreset=StatusPreset.DETAIL)) { _,outputs ->
            assertEquals(1,outputs.size)
            assertFalse(outputs.single().facts.hdr)
        }
        Unit
    }

    @Test fun hdrIsToneMappedWhenMain10HdrDecoderAvailable() = runBlocking {
        assumeTrue("No advertised HEVC Main10 HDR decoder",supportsHevc(true))
        export("hevc_hdr.mp4",QualityOptions(statusPreset=StatusPreset.DETAIL)) { source,outputs ->
            assertTrue("Fixture must be HDR",source.facts.hdr)
            assertEquals(1,outputs.size)
            assertFalse("Export must be SDR",outputs.single().facts.hdr)
        }
        Unit
    }

    @Test fun smartCopyRemuxesCompatibleWholeVideo() = runBlocking {
        export("h264_60_aac.mp4",QualityOptions(statusPreset=StatusPreset.SMART_COPY)) { source,outputs ->
            val out=outputs.single()
            assertFalse(out.fallback)
            assertEquals("TRANSMUXED",out.videoConversion)
            assertEquals(source.facts.width,out.facts.width)
            assertEquals(source.facts.height,out.facts.height)
            assertTrue(measuredFrameRate(out.file) in 55.0..61.0)
        }
        Unit
    }

    private fun supportsHevc(hdr:Boolean):Boolean =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
            !codec.isEncoder && codec.supportedTypes.any { it.equals("video/hevc",true) } &&
                (!hdr || runCatching { codec.getCapabilitiesForType("video/hevc").profileLevels.any {
                    it.profile==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10
                } }.getOrDefault(false))
        }
}
