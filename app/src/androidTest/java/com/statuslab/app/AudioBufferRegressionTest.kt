package com.statuslab.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(UnstableApi::class)
class AudioBufferRegressionTest {
    @Test fun emptyInputBeforePcmDoesNotCopyBufferOntoItself() {
        val processor=ForceAudioEncode()
        processor.configure(AudioProcessor.AudioFormat(48000,1,C.ENCODING_PCM_16BIT))
        processor.flush()
        try {
            // Media3 calls queueInput(EMPTY_BUFFER) even when no samples are pending.
            repeat(3) {
                processor.queueInput(AudioProcessor.EMPTY_BUFFER)
                assertFalse(processor.output.hasRemaining())
            }
            val source=ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).putShort(123).putShort(-456)
            source.flip()
            processor.queueInput(source)
            val actual=processor.output.order(ByteOrder.nativeOrder())
            assertEquals(123,actual.short.toInt())
            assertEquals(-456,actual.short.toInt())
            assertFalse(source.hasRemaining())
            processor.queueInput(AudioProcessor.EMPTY_BUFFER)
            assertFalse(processor.output.hasRemaining())
        } finally { processor.reset() }
    }
}
