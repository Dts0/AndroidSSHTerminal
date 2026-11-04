package com.sshtool.ssh

import com.jcraft.jsch.SftpException
import java.io.*
import org.junit.Assert.*
import org.junit.Test

class SftpRenameProtocolTest {
    private fun packet(block: DataOutputStream.() -> Unit): ByteArray {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).block()
        val result = ByteArrayOutputStream()
        DataOutputStream(result).apply { writeInt(body.size()); write(body.toByteArray()) }
        return result.toByteArray()
    }

    private fun response(status: Int = 0, id: Int = 1) =
        packet { writeByte(2); writeInt(3) } +
            packet { writeByte(101); writeInt(id); writeInt(status) }

    private fun DataInputStream.string(): String = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)

    @Test fun renameUsesStandardV3PacketAndLiteralUtf8Paths() {
        val sent = ByteArrayOutputStream()
        val protocol = SftpRenameProtocol(ByteArrayInputStream(response()), sent)
        protocol.initialize()
        protocol.rename("/目录/a*?.txt", "/目录/a\\b.txt")
        DataInputStream(ByteArrayInputStream(sent.toByteArray())).use { data ->
            assertEquals(5, data.readInt())
            assertEquals(1, data.readUnsignedByte())
            assertEquals(3, data.readInt())
            data.readInt()
            assertEquals(18, data.readUnsignedByte()) // never SSH_FXP_EXTENDED / POSIX rename
            assertEquals(1, data.readInt())
            assertEquals("/目录/a*?.txt", data.string())
            assertEquals("/目录/a\\b.txt", data.string())
            assertEquals(-1, data.read())
        }
    }

    @Test fun serverConflictAndMalformedResponsesPropagate() {
        val denied = SftpRenameProtocol(ByteArrayInputStream(response(4)), ByteArrayOutputStream())
        denied.initialize()
        assertEquals(4, assertThrows(SftpException::class.java) { denied.rename("old", "new") }.id)
        val mismatched = SftpRenameProtocol(ByteArrayInputStream(response(id = 99)), ByteArrayOutputStream())
        mismatched.initialize()
        assertThrows(IOException::class.java) { mismatched.rename("old", "new") }
    }

    @Test fun handshakeRejectsOtherVersionsAndUnboundedPackets() {
        val unsupported = SftpRenameProtocol(ByteArrayInputStream(packet { writeByte(2); writeInt(6) }), ByteArrayOutputStream())
        assertThrows(IOException::class.java) { unsupported.initialize() }
        val huge = ByteArrayOutputStream().apply { DataOutputStream(this).writeInt(Int.MAX_VALUE) }
        val invalid = SftpRenameProtocol(ByteArrayInputStream(huge.toByteArray()), ByteArrayOutputStream())
        assertThrows(IOException::class.java) { invalid.initialize() }
    }

    @Test fun quoteEscapesOnlyJschMetacharactersWithoutChangingRawNames() {
        assertEquals("/目录/a\\*\\?\\\\b.txt", quoteSftpPath("/目录/a*?\\b.txt"))
        assertEquals("/directory/file.txt", quoteSftpPath("/directory/file.txt"))
    }
}
