package io.github.rayzordragon.recipecatalog.service

import kotlinx.coroutines.CompletableDeferred

/** Remembers what was [sent], and answers with [results] by token, otherwise that it was sent. */
class FakePushSender : PushSender {
    val sent = mutableListOf<Pair<String, PushMessage>>()

    /** Completes with the first message sent: sending runs in the background, after the answer. */
    val firstSent = CompletableDeferred<PushMessage>()
    var results = emptyMap<String, PushResult>()

    override suspend fun send(token: String, message: PushMessage): PushResult {
        sent += token to message
        firstSent.complete(message)
        return results[token] ?: PushResult.Sent
    }
}
