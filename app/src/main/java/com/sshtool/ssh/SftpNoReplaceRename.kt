package com.sshtool.ssh

import com.jcraft.jsch.ChannelSubsystem
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Standard SFTP v3 RENAME fails if the destination exists. JSch rename() instead enables
 * posix-rename automatically, whose replace semantics would replace existing files without a name-conflict error. */
internal class SftpRenameProtocol(input: InputStream, output: OutputStream) {
    private val source = DataInputStream(input)
    private val sink = DataOutputStream(output)
    private var requestId = 0

    fun initialize() {
        send { writeByte(1); writeInt(3) } // SSH_FXP_INIT, version 3
        val reply = receive()
        if (reply.readUnsignedByte() != 2 || reply.readInt() != 3) {
            throw IOException("Unsupported SFTP rename protocol")
        }
    }

    fun rename(oldPath: String, newPath: String) {
        val id = ++requestId
        send {
            writeByte(18) // SSH_FXP_RENAME, not posix-rename@openssh.com
            writeInt(id)
            writeString(oldPath)
            writeString(newPath)
        }
        val reply = receive()
        if (reply.readUnsignedByte() != 101 || reply.readInt() != id) {
            throw IOException("Invalid SFTP rename response")
        }
        val status = reply.readInt()
        if (status != 0) throw SftpException(status, "SFTP rename failed")
    }

    private fun send(body: DataOutputStream.() -> Unit) {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { it.body() }
        sink.writeInt(bytes.size())
        bytes.writeTo(sink)
        sink.flush()
    }

    private fun receive(): DataInputStream {
        val length = source.readInt()
        if (length !in 5..MAX_PACKET_SIZE) throw IOException("Invalid SFTP packet length")
        val bytes = ByteArray(length)
        source.readFully(bytes)
        return DataInputStream(ByteArrayInputStream(bytes))
    }

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private companion object { const val MAX_PACKET_SIZE = 1_048_576 }
}

internal class SftpNoReplaceRename(session: Session) : Closeable {
    private val channel = (session.openChannel("subsystem") as ChannelSubsystem).apply {
        setSubsystem("sftp")
    }
    private val protocol: SftpRenameProtocol

    init {
        try {
            protocol = SftpRenameProtocol(channel.inputStream, channel.outputStream)
            channel.connect(30_000)
            protocol.initialize()
        } catch (failure: Exception) {
            channel.disconnect()
            throw failure
        }
    }

    fun rename(oldPath: String, newPath: String) = protocol.rename(oldPath, newPath)
    override fun close() = channel.disconnect()
}
