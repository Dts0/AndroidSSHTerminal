package com.sshtool.ssh

import com.jcraft.jsch.JSchException
import com.jcraft.jsch.SocketFactory
import com.sshtool.R
import com.sshtool.data.model.PortForwardDirection
import com.sshtool.data.model.PortForwardRule
import com.sshtool.util.UserMessage
import com.sshtool.util.UserMessageCarrier
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Normalize a remote bind address for JSch's `tcpip-forward` and
 * `cancel-tcpip-forward` requests.
 *
 * - Strips enclosing IPv6 brackets (`[::1]` -> `::1`), which OpenSSH rejects.
 * - Maps `*` to `""` (RFC 4254 wildcard), preventing JSch's `delPortForwardingR`
 *   from sending an unnormalized `*` in `cancel-tcpip-forward`.
 */
internal fun normalizeRemoteBindAddress(address: String): String {
    val unwrapped = unwrapBracketedHost(address)
    return if (unwrapped == "*") "" else unwrapped
}

/** Trim whitespace and unwrap bracketed IPv6 literals (`[::1]` -> `::1`). */
internal fun normalizeForwardTargetHost(host: String): String = unwrapBracketedHost(host)

/**
 * Convert a port-forwarding startup exception into a user-facing message.
 * When the SSH server rejects `tcpip-forward`, RFC 4254 `SSH_MSG_REQUEST_FAILURE`
 * carries no reason text and JSch throws a generic message; provide actionable
 * troubleshooting guidance (AllowTcpForwarding / port conflict / permissions).
 */
internal fun portForwardFailureMessage(rule: PortForwardRule, failure: Throwable): UserMessage {
    if (failure is UserMessageCarrier) return failure.userMessage
    if (rule.direction == PortForwardDirection.REMOTE &&
        failure is JSchException &&
        failure.message?.startsWith("remote port forwarding failed") == true
    ) {
        return UserMessage(R.string.error_remote_forward_rejected, rule.listenPort)
    }
    return UserMessage.fromThrowable(failure, R.string.error_forward_start)
}

private fun unwrapBracketedHost(value: String): String {
    val trimmed = value.trim()
    return if (trimmed.length >= 2 && trimmed.first() == '[' && trimmed.last() == ']') {
        trimmed.substring(1, trimmed.lastIndex).trim()
    } else {
        trimmed
    }
}

/**
 * Custom [SocketFactory] for JSch remote port forwarding (`ChannelForwardedTCPIP`).
 *
 * Addresses two real-world failures in JSch 0.2.18's default `Util.createSocket`:
 * 1. Dual-stack fallback: `InetSocketAddress(host, port)` only attempts the first
 *    resolved IP. When `localhost` resolves to `::1` first while a local service
 *    only binds IPv4 `127.0.0.1` (or vice versa), trying all resolved addresses
 *    prevents silent connection refusal.
 * 2. TCP half-close: JSch's `Channel.eof_remote()` closes `socket.getOutputStream()`,
 *    which in Java closes the entire socket and truncates unread response data.
 *    [HalfCloseSocket] maps stream close to `shutdownInput()`/`shutdownOutput()`
 *    and only closes the underlying socket once both sides are closed.
 */
internal class RemoteForwardSocketFactory(
    private val connectTimeoutMillis: Int = DEFAULT_CONNECT_TIMEOUT_MILLIS,
    private val addressResolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) },
    private val socketProvider: () -> Socket = { HalfCloseSocket() }
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        val target = normalizeForwardTargetHost(host)
        val addresses = addressResolver(target)
        if (addresses.isEmpty()) {
            throw IOException("No addresses resolved for $target")
        }
        var lastError: IOException? = null
        for (address in addresses) {
            val candidate = socketProvider()
            try {
                candidate.connect(InetSocketAddress(address, port), connectTimeoutMillis)
                return candidate
            } catch (failure: IOException) {
                lastError = failure
                runCatching { candidate.close() }
            }
        }
        throw lastError ?: IOException("Unable to connect to $target:$port")
    }

    override fun getInputStream(socket: Socket): InputStream = socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream = socket.getOutputStream()

    internal companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MILLIS = 10_000
    }
}

/**
 * A [Socket] whose stream `close()` methods perform TCP half-close rather than
 * tearing down the opposite direction. Closing both streams (or calling
 * [Socket.close] directly) closes the underlying socket.
 */
internal class HalfCloseSocket : Socket() {
    private val closeLock = Any()
    private var inputOpened = false
    private var outputOpened = false
    private var inputClosed = false
    private var outputClosed = false

    override fun getInputStream(): InputStream {
        val delegate = super.getInputStream()
        synchronized(closeLock) { inputOpened = true }
        return object : FilterInputStream(delegate) {
            override fun close() = closeHalf(isOutput = false)
        }
    }

    override fun getOutputStream(): OutputStream {
        val delegate = super.getOutputStream()
        synchronized(closeLock) { outputOpened = true }
        return object : FilterOutputStream(delegate) {
            override fun write(b: ByteArray, off: Int, len: Int) {
                out.write(b, off, len)
            }

            override fun close() = closeHalf(isOutput = true)
        }
    }

    private fun closeHalf(isOutput: Boolean) {
        val shouldCloseSocket = synchronized(closeLock) {
            if (isOutput) outputClosed = true else inputClosed = true
            (!inputOpened || inputClosed) && (!outputOpened || outputClosed)
        }
        if (shouldCloseSocket) {
            if (!isClosed) super.close()
        } else if (!isClosed) {
            runCatching {
                if (isOutput) {
                    if (!isOutputShutdown) shutdownOutput()
                } else {
                    if (!isInputShutdown) shutdownInput()
                }
            }
        }
    }
}
