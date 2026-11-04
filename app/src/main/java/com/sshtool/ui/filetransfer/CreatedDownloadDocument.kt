package com.sshtool.ui.filetransfer

import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Only accepts documents newly created by ACTION_CREATE_DOCUMENT, never an existing user file. */
internal class CreatedDownloadDocument(
    private val open: () -> OutputStream,
    private val remove: () -> Boolean,
    private val readName: () -> String? = { null }
) {
    var actualFileName: String? = null
        private set
    var completed: Boolean = false
        private set
    var cleanupFailed: Boolean = false
        private set
    private var removed = false

    suspend fun receive(
        beforeTransfer: suspend (String?) -> Unit = {},
        transfer: suspend (OutputStream) -> Unit
    ) {
        try {
            // Display names come from the granted document itself, never from parsing its opaque URI.
            // Missing provider metadata must not prevent a valid file from being downloaded.
            actualFileName = try {
                readName()?.takeIf { it.isNotBlank() }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
            beforeTransfer(actualFileName)
            open().use { transfer(it) }
            completed = true
        } finally {
            if (!completed) withContext(NonCancellable + Dispatchers.IO) { discard() }
        }
    }

    /** Idempotent cleanup for an expired picker result, failed transfer, or cancellation. */
    fun discard(): Boolean {
        if (completed || removed) return true
        removed = runCatching(remove).getOrDefault(false)
        cleanupFailed = !removed
        return removed
    }
}
