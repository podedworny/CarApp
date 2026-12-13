package com.example.carapp.obd

import com.example.carapp.data.obd.StreamElmTransport
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class StreamElmTransportTest {
    @Test fun tcpCommandsUseCarriageReturnAndReadUntilPrompt() = runBlocking {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 4000
            val responder = async(Dispatchers.IO) {
                server.accept().use { socket ->
                    socket.soTimeout = 4000
                    val input = socket.getInputStream()
                    val command = ByteArray(5)
                    java.io.DataInputStream(input).readFully(command)
                    assertEquals("010C\r", String(command, Charsets.US_ASCII))
                    socket.getOutputStream().write("41 0C 1F 40\r>".toByteArray())
                }
            }
            val transport = StreamElmTransport(open = { Socket() },
                establish = { it.connect(server.localSocketAddress, 4000) },
                input = { it.getInputStream() }, output = { it.getOutputStream() })
            try {
                transport.connect()
                assertTrue(runCatching { transport.command("04") }.exceptionOrNull() is IllegalArgumentException)
                assertEquals("41 0C 1F 40\r", transport.command("010C"))
                responder.await()
            } finally { transport.close() }
        }
    }
}
