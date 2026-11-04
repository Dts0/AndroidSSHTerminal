package com.sshtool.ui.filetransfer

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TransferInteractionTest {
    @Test fun numberedNamesPreserveLastExtensionAndHiddenNames() {
        assertEquals("report(1).txt", numberedTransferName("report.txt", 1))
        assertEquals("archive.tar(3).gz", numberedTransferName("archive.tar.gz", 3))
        assertEquals("README(2)", numberedTransferName("README", 2))
        assertEquals(".bashrc(1)", numberedTransferName(".bashrc", 1))
        assertEquals("trailing.(1)", numberedTransferName("trailing.", 1))
        assertEquals("中文(1).txt", numberedTransferName("中文.txt", 1))
    }

    @Test fun validLiteralNamesAllowGlobCharactersButRejectPathAndDisplayControls() {
        listOf("a?.txt", "a*.txt", "a\\b.txt", "报告.txt").forEach { assertTrue(it, isValidTransferName(it)) }
        listOf("", " ", ".", "..", "a/b", "a\u0000b", "a\nb", "a\u202Eb").forEach {
            assertFalse(it, isValidTransferName(it))
        }
    }

    @Test fun pendingPromptAndEditedInputSurviveObserverReplacement() = runBlocking {
        val interaction = TransferInteraction()
        val prompt = TransferPrompt(kind = TransferPromptKind.RENAME, name = "file.txt", input = "file(1).txt")
        val request = async(start = CoroutineStart.UNDISPATCHED) { interaction.ask("s", prompt) }
        interaction.updateInput("s", prompt.token, "edited.txt")
        assertEquals("edited.txt", interaction.prompts.value["s"]?.input)
        interaction.answer("other-session", prompt.token, TransferAnswer(TransferChoice.CANCEL))
        interaction.answer("s", "old-token", TransferAnswer(TransferChoice.CANCEL))
        assertFalse(request.isCompleted)
        interaction.answer("s", prompt.token, TransferAnswer(TransferChoice.RENAME, "edited.txt"))
        assertEquals("edited.txt", request.await().name)
        assertTrue(interaction.prompts.value.isEmpty())
    }

    @Test fun cancellingRequestClearsPromptWithoutAnsweringAnotherSession() = runBlocking {
        val interaction = TransferInteraction()
        val a = async(start = CoroutineStart.UNDISPATCHED) {
            interaction.ask("a", TransferPrompt(kind = TransferPromptKind.CONFLICT, name = "a"))
        }
        val b = async(start = CoroutineStart.UNDISPATCHED) {
            interaction.ask("b", TransferPrompt(kind = TransferPromptKind.CONFLICT, name = "b"))
        }
        a.cancel(); a.join()
        assertEquals(setOf("b"), interaction.prompts.value.keys)
        interaction.answer("b", interaction.prompts.value.getValue("b").token, TransferAnswer(TransferChoice.CANCEL))
        assertEquals(TransferChoice.CANCEL, b.await().choice)
    }

    @Test fun renameSuggestsFirstAvailableNumberAndAsksAgainWhenEditedNameConflicts() = runBlocking {
        val interaction = TransferInteraction()
        val occupied = setOf("file.txt", "file(1).txt", "other.txt")
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            interaction.resolveName("s", "file.txt", "file.txt", occupied::contains)
        }
        fun answer(prompt: TransferPrompt, choice: TransferChoice, name: String = "") =
            interaction.answer("s", prompt.token, TransferAnswer(choice, name))
        val conflict = interaction.prompts.value.getValue("s")
        answer(conflict, TransferChoice.RENAME)
        val rename = interaction.prompts.first { it["s"]?.kind == TransferPromptKind.RENAME }.getValue("s")
        assertEquals("file(2).txt", rename.input)
        answer(rename, TransferChoice.RENAME, "other.txt")
        val repeated = interaction.prompts.first {
            it["s"]?.kind == TransferPromptKind.CONFLICT && it["s"]?.token != conflict.token
        }.getValue("s")
        assertEquals("other.txt", repeated.name)
        answer(repeated, TransferChoice.RENAME)
        val renamedAgain = interaction.prompts.first {
            it["s"]?.kind == TransferPromptKind.RENAME && it["s"]?.token != rename.token
        }.getValue("s")
        assertEquals("file(2).txt", renamedAgain.input)
        answer(renamedAgain, TransferChoice.RENAME, "available.txt")
        assertEquals("available.txt", result.await())
    }

    @Test fun cancellingAConflictDoesNotInspectOrCreateAnotherTarget() = runBlocking {
        val interaction = TransferInteraction()
        val inspected = mutableListOf<String>()
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            interaction.resolveName("s", "file", "file", { inspected += it; true })
        }
        val prompt = interaction.prompts.value.getValue("s")
        interaction.answer("s", prompt.token, TransferAnswer(TransferChoice.CANCEL))
        try { result.await(); fail("Expected cancellation") } catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(listOf("file"), inspected)
        assertTrue(interaction.prompts.value.isEmpty())
    }

    @Test fun invalidRenameStaysInInputAndMissingTargetNeedsNoPrompt() = runBlocking {
        val interaction = TransferInteraction()
        assertEquals("new.txt", interaction.resolveName("s", "new.txt", "new.txt", { false }))
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            interaction.resolveName("s", "file.txt", "file.txt", { it == "file.txt" })
        }
        var prompt = interaction.prompts.value.getValue("s")
        interaction.answer("s", prompt.token, TransferAnswer(TransferChoice.RENAME))
        prompt = interaction.prompts.first { it["s"]?.kind == TransferPromptKind.RENAME }.getValue("s")
        interaction.answer("s", prompt.token, TransferAnswer(TransferChoice.RENAME, "../escape"))
        val invalid = interaction.prompts.first { it["s"]?.invalidName == true }.getValue("s")
        assertEquals("../escape", invalid.input)
        interaction.answer("s", invalid.token, TransferAnswer(TransferChoice.RENAME, "valid.txt"))
        assertEquals("valid.txt", result.await())
    }
}
