package com.example

import com.example.obd.PromptStreamReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream

class PromptStreamReaderTest {

    private class ZeroAvailablePipedInputStream : PipedInputStream() {
        override fun available(): Int = 0
    }

    @Test
    fun `stream reader with zero available and blocking read receives reply ending in greater-than`() = runBlocking {
        val pipedIn = ZeroAvailablePipedInputStream()
        val pipedOut = PipedOutputStream(pipedIn)
        val dummyOut = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {}
        }

        val reader = PromptStreamReader(
            input = pipedIn,
            output = dummyOut,
            threadName = "Test-Reader",
            onLinkLost = {}
        )

        val writerThread = Thread({
            Thread.sleep(150)
            val response = "ELM327 v2.1\r\r>".toByteArray(Charsets.US_ASCII)
            pipedOut.write(response)
            pipedOut.flush()
        }).apply { start() }

        val reply = reader.sendCommand("ATI", timeoutMs = 2500L)
        reader.stop()
        writerThread.join(1000)

        assertEquals("ELM327 v2.1\r\r>", reply)
    }
}
