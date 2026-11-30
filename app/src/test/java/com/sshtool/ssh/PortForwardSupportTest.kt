package com.sshtool.ssh

import com.jcraft.jsch.JSchException
import com.sshtool.R
import com.sshtool.data.model.PortForwardDirection
import com.sshtool.data.model.PortForwardRule
import com.sshtool.data.model.portForwardBindAddressesConflict
import com.sshtool.util.UserArgumentException
import com.sshtool.util.UserMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PortForwardSupportTest {

    @Test
    fun normalizeRemoteBindAddressUnwrapsIpv6BracketsAndMapsWildcard() {
        assertEquals("", normalizeRemoteBindAddress("*"))
        assertEquals("", normalizeRemoteBindAddress(" * "))
        assertEquals("::1", normalizeRemoteBindAddress("[::1]"))
        assertEquals("::", normalizeRemoteBindAddress(" [::] "))
        assertEquals("0.0.0.0", normalizeRemoteBindAddress("0.0.0.0"))
        assertEquals("127.0.0.1", normalizeRemoteBindAddress(" 127.0.0.1 "))
    }

    @Test
    fun normalizeForwardTargetHostUnwrapsIpv6Brackets() {
        assertEquals("::1", normalizeForwardTargetHost("[::1]"))
        assertEquals("127.0.0.1", normalizeForwardTargetHost(" 127.0.0.1 "))
        assertEquals("example.com", normalizeForwardTargetHost("example.com"))
    }

    @Test
    fun remoteDuplicateCheckTreatsBracketedAndUnbracketedIpv6AsConflicting() {
        assertTrue(
            portForwardBindAddressesConflict(
                PortForwardDirection.REMOTE,
                "[::1]",
                "::1"
            )
        )
    }

    @Test
    fun remoteForwardSocketFactoryFallsBackAcrossMultipleResolvedAddresses() {
        val badAddress = InetAddress.getByName("127.0.0.2")
        val goodAddress = InetAddress.getByName("127.0.0.1")
        val attempted = mutableListOf<SocketAddress>()
        val closedFailed = mutableListOf<Boolean>()

        val factory = RemoteForwardSocketFactory(
            connectTimeoutMillis = 2_000,
            addressResolver = { arrayOf(badAddress, goodAddress) },
            socketProvider = {
                object : Socket() {
                    private var failed = false
                    override fun connect(endpoint: SocketAddress, timeout: Int) {
                        attempted += endpoint
                        if (attempted.size == 1) {
                            failed = true
                            throw IOException("Connection refused on first address")
                        }
                    }

                    override fun close() {
                        if (failed) closedFailed += true
                    }
                }
            }
        )

        factory.createSocket("localhost", 8080)

        assertEquals(2, attempted.size)
        assertEquals(listOf(true), closedFailed)
    }

    @Test
    fun halfCloseSocketPreservesReadableResponseAfterOutputStreamClose() {
        val executor = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                val serverTask = executor.submit<String> {
                    server.accept().use { peer ->
                        val request = peer.getInputStream().readBytes().toString(Charsets.UTF_8)
                        peer.getOutputStream().write("PONG:$request".toByteArray(Charsets.UTF_8))
                        peer.getOutputStream().flush()
                        request
                    }
                }

                val factory = RemoteForwardSocketFactory(connectTimeoutMillis = 2_000)
                val socket = factory.createSocket("127.0.0.1", server.localPort)
                val input = socket.getInputStream()
                val output = socket.getOutputStream()

                output.write("PING".toByteArray(Charsets.UTF_8))
                output.flush()
                // Mirrors JSch Channel.eof_remote() -> io.out_close().
                output.close()

                assertFalse("Closing output stream must not tear down readable input", socket.isClosed)
                val response = input.readBytes().toString(Charsets.UTF_8)
                assertEquals("PONG:PING", response)
                assertEquals("PING", serverTask.get(5, TimeUnit.SECONDS))

                input.close()
                assertTrue("Closing both streams must close the underlying socket", socket.isClosed)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun portForwardFailureMessageExplainsRemoteForwardRejection() {
        val remoteRule = PortForwardRule(
            direction = PortForwardDirection.REMOTE,
            bindAddress = "0.0.0.0",
            listenPort = 8080,
            targetHost = "127.0.0.1",
            targetPort = 80
        )

        val rejected = portForwardFailureMessage(
            remoteRule,
            JSchException("remote port forwarding failed for listen port 8080")
        )
        assertEquals(UserMessage(R.string.error_remote_forward_rejected, 8080), rejected)

        val wrapped = UserMessage(R.string.port_forward_bind_required)
        assertEquals(wrapped, portForwardFailureMessage(remoteRule, UserArgumentException(wrapped)))

        val localRule = remoteRule.copy(direction = PortForwardDirection.LOCAL)
        val localError = portForwardFailureMessage(localRule, IOException("Address already in use"))
        assertEquals(R.string.error_with_detail, localError.resourceId)
    }
}
