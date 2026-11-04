package com.sshtool.ui.filetransfer

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TransferChoice { RENAME, CANCEL }
internal enum class TransferPromptKind { CONFLICT, RENAME }

internal data class TransferPrompt(
    val token: String = UUID.randomUUID().toString(),
    val kind: TransferPromptKind,
    val name: String,
    val input: String = "",
    val invalidName: Boolean = false
)

internal data class TransferAnswer(val choice: TransferChoice, val name: String = "")

/** Dialogs are views of this state; destroying a view never answers a pending question. */
internal class TransferInteraction {
    private data class Pending(val prompt: TransferPrompt, val answer: CompletableDeferred<TransferAnswer>)
    private val pending = mutableMapOf<String, Pending>()
    private val mutablePrompts = MutableStateFlow<Map<String, TransferPrompt>>(emptyMap())
    val prompts = mutablePrompts.asStateFlow()

    suspend fun ask(sessionId: String, prompt: TransferPrompt): TransferAnswer {
        check(sessionId !in pending)
        val request = Pending(prompt, CompletableDeferred())
        pending[sessionId] = request
        mutablePrompts.value = mutablePrompts.value + (sessionId to prompt)
        try {
            return request.answer.await()
        } finally {
            if (pending[sessionId] === request) {
                pending.remove(sessionId)
                mutablePrompts.value = mutablePrompts.value - sessionId
            }
        }
    }

    suspend fun resolveName(
        sessionId: String, original: String, initial: String,
        exists: suspend (String) -> Boolean
    ): String {
        var name = initial
        while (true) {
            if (!exists(name)) return name
            val answer = ask(sessionId, TransferPrompt(
                kind = TransferPromptKind.CONFLICT, name = name))
            when (answer.choice) {
                TransferChoice.CANCEL -> throw CancellationException("File transfer cancelled")
                TransferChoice.RENAME -> {
                    var number = 1
                    var suggestion = numberedTransferName(original, number)
                    while (exists(suggestion)) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        suggestion = numberedTransferName(original, ++number)
                    }
                    var invalid = false
                    while (true) {
                        val entered = ask(sessionId, TransferPrompt(
                            kind = TransferPromptKind.RENAME, name = original, input = suggestion, invalidName = invalid))
                        if (entered.choice == TransferChoice.CANCEL) throw CancellationException("File transfer cancelled")
                        suggestion = entered.name
                        if (isValidTransferName(suggestion)) { name = suggestion; break }
                        invalid = true
                    }
                }
            }
        }
    }

    fun answer(sessionId: String, token: String, answer: TransferAnswer) {
        val request = pending[sessionId] ?: return
        if (request.prompt.token == token) request.answer.complete(answer)
    }

    fun updateInput(sessionId: String, token: String, input: String) {
        val prompt = mutablePrompts.value[sessionId] ?: return
        if (prompt.token == token) mutablePrompts.value = mutablePrompts.value +
            (sessionId to prompt.copy(input = input))
    }
}

internal fun isValidTransferName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." && '/' !in name &&
        !name.hasUnsafeRemoteDisplayCodePoint()

/** Only the last non-leading, non-trailing dot separates an extension. */
internal fun numberedTransferName(original: String, number: Int): String {
    require(number > 0)
    val dot = original.lastIndexOf('.').takeIf { it > 0 && it < original.lastIndex }
    return if (dot == null) "$original($number)"
    else original.substring(0, dot) + "($number)" + original.substring(dot)
}
