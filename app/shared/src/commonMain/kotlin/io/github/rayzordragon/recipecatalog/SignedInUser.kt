package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.platform.AuthService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The signed-in user's id, or null while signed out: now, and on every change. */
internal fun AuthService.userIds(): Flow<String?> = callbackFlow {
    val subscription = observeUser { trySend(it?.id) }
    awaitClose { subscription.cancel() }
}.distinctUntilChanged()
