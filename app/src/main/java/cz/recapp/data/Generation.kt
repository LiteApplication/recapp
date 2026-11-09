package cz.recapp.data

import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import kotlinx.coroutines.CancellationException

/** Sends one message in a fresh conversation (no memory of earlier calls) and returns the whole answer. */
suspend fun Engine.ask(vararg parts: Content): String {
    val out = StringBuilder()
    createConversation().use { conversation ->
        try {
            conversation.sendMessageAsync(Contents.of(*parts)).collect { message ->
                out.append(message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text })
            }
        } catch (e: CancellationException) {
            runCatching { conversation.cancelProcess() }
            throw e
        }
    }
    return out.toString()
}
