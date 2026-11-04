package com.sshtool.ssh

import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class PreparedUploadCommitTest {
    private val original = RemoteFileEntry("a?.sh", "/dir/a?.sh", false, size = 10)

    private class Destination(var target: RemoteFileEntry?) : PreparedUploadDestination {
        var installed = false
        var concurrent: RemoteFileEntry? = null
        var failure: IOException? = null
        override fun inspect() = target
        override fun installNoReplace() {
            concurrent?.let { target = it; throw IOException("Destination exists") }
            failure?.let { throw it }
            installed = true
        }
    }

    @Test fun absentTargetCanBeInstalled() {
        val destination = Destination(null)
        commitPreparedUpload(destination) {}
        assertTrue(destination.installed)
    }

    @Test fun everyExistingTargetRequiresAnotherNameAndRemainsUntouched() {
        listOf(original, original.copy(isDirectory = true), original.copy(isSymbolicLink = true)).forEach { target ->
            val destination = Destination(target)
            assertEquals(target, assertThrows(RemoteDestinationConflict::class.java) {
                commitPreparedUpload(destination) {}
            }.existing)
            assertFalse(destination.installed)
            assertEquals(target, destination.target)
        }
    }

    @Test fun concurrentCreationRequiresRenameWithoutReplacingTheNewFile() {
        val destination = Destination(null).apply { concurrent = original }
        assertThrows(RemoteDestinationConflict::class.java) { commitPreparedUpload(destination) {} }
        assertEquals(original, destination.target)
        assertFalse(destination.installed)
    }

    @Test fun cancellationBeforeInstallLeavesDestinationUntouched() {
        val destination = Destination(null)
        assertThrows(CancellationException::class.java) {
            commitPreparedUpload(destination) { throw CancellationException() }
        }
        assertFalse(destination.installed)
    }

    @Test fun otherProtocolFailuresPropagateWithoutBeingMisreportedAsConflicts() {
        val error = IOException("Channel failed")
        val destination = Destination(null).apply { failure = error }
        assertSame(error, assertThrows(IOException::class.java) { commitPreparedUpload(destination) {} })
        assertNull(destination.target)
        assertFalse(destination.installed)
    }
}
