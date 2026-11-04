package com.sshtool.ui.filetransfer

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CreatedDownloadDocumentTest {
    @Test fun successfulSaveClosesStreamAndDoesNotDeleteTheNewFile() = runBlocking {
        var closed = false
        var deleted = false
        val output = object : ByteArrayOutputStream() { override fun close() { closed = true } }
        val document = CreatedDownloadDocument({ output }, { deleted = true; true })
        document.receive { it.write("download".toByteArray()) }
        assertTrue(document.completed)
        assertTrue(closed)
        assertFalse(deleted)
        assertEquals("download", output.toString("UTF-8"))
        document.discard()
        assertFalse(deleted)
    }

    @Test fun failedTransferClosesStreamAndRemovesOnlyTheCreatedDocument() = runBlocking {
        var closed = false
        var deletes = 0
        val document = CreatedDownloadDocument(
            { object : ByteArrayOutputStream() { override fun close() { closed = true } } },
            { deletes++; true })
        try {
            document.receive { it.write(1); throw IOException("Transfer failed") }
            fail("Expected failure")
        } catch (_: IOException) { }
        assertTrue(closed)
        assertFalse(document.completed)
        assertFalse(document.cleanupFailed)
        assertEquals(1, deletes)
        document.discard()
        assertEquals(1, deletes)
    }

    @Test fun openingOrClosingFailureAlsoRemovesTheCreatedDocument() = runBlocking {
        for (failOnOpen in listOf(true, false)) {
            var deleted = false
            val document = CreatedDownloadDocument({
                if (failOnOpen) throw IOException("Cannot open")
                object : OutputStream() {
                    override fun write(value: Int) = Unit
                    override fun close(): Unit = throw IOException("Cannot close")
                }
            }, { deleted = true; true })
            try { document.receive {}; fail("Expected failure") } catch (_: IOException) { }
            assertFalse(document.completed)
            assertTrue(deleted)
        }
    }

    @Test fun cancellationDoesNotLeaveAPartialDownload() = runBlocking {
        var deleted = false
        val started = CompletableDeferred<Unit>()
        val document = CreatedDownloadDocument({ ByteArrayOutputStream() }, { deleted = true; true })
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            document.receive { started.complete(Unit); awaitCancellation() }
        }
        started.await()
        job.cancel()
        job.join()
        assertFalse(document.completed)
        assertTrue(deleted)
    }

    @Test fun expiredPickerResultCanBeDiscardedWithoutOpeningIt() {
        var deleted = false
        val document = CreatedDownloadDocument({ error("Must not open expired result") }, { deleted = true; true })
        assertTrue(document.discard())
        assertTrue(deleted)
    }

    @Test fun cleanupFailureIsReportedWithoutReplacingThePrimaryError() = runBlocking {
        val error = IOException("Transfer failed")
        val document = CreatedDownloadDocument({ ByteArrayOutputStream() }, { throw IOException("Cannot delete") })
        try { document.receive { throw error }; fail("Expected failure") }
        catch (failure: IOException) { assertSame(error, failure) }
        assertTrue(document.cleanupFailed)
        assertFalse(document.completed)
    }

    @Test fun actualProviderNameIsReportedBeforeWritingAndRetainedAfterCompletion() = runBlocking {
        val events = mutableListOf<String>()
        val document = CreatedDownloadDocument(
            open = { events += "open"; ByteArrayOutputStream() },
            remove = { error("Must not remove a successful document") },
            readName = { events += "metadata"; "report (2).txt" })
        document.receive(beforeTransfer = { actualName ->
            assertEquals("report (2).txt", actualName)
            assertFalse(document.completed)
            events += "notice"
        }) {
            it.write(1)
            events += "transfer"
        }
        assertEquals(listOf("metadata", "notice", "open", "transfer"), events)
        assertTrue(document.completed)
        assertEquals("report (2).txt", document.actualFileName)
    }

    @Test fun missingOrFailingNameMetadataNeverBlocksDownloadOrInventsAName() = runBlocking {
        val readers: List<() -> String?> = listOf({ null }, { " " }, { throw IOException("No metadata") })
        for (reader in readers) {
            var transferred = false
            val document = CreatedDownloadDocument({ ByteArrayOutputStream() }, { true }, reader)
            document.receive(beforeTransfer = { assertNull(it) }) { transferred = true }
            assertTrue(transferred)
            assertTrue(document.completed)
            assertNull(document.actualFileName)
        }
    }

    @Test fun cancellationDuringNameNotificationCleansNewDocumentBeforeOpeningIt() = runBlocking {
        var deleted = false
        val notified = CompletableDeferred<Unit>()
        val document = CreatedDownloadDocument(
            open = { error("Must not open after cancelling the notification") },
            remove = { deleted = true; true },
            readName = { "renamed.txt" })
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            document.receive(beforeTransfer = { notified.complete(Unit); awaitCancellation() }) {
                error("Must not transfer after cancellation")
            }
        }
        notified.await()
        job.cancel()
        job.join()
        assertTrue(deleted)
        assertFalse(document.completed)
    }
}
