package io.github.rayzordragon.recipecatalog.account

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.modules.subclass

/** The Account screen. */
@Serializable
data object Account : NavKey

/** Registers this feature's keys so the back stack can be saved on every platform. */
fun PolymorphicModuleBuilder<NavKey>.accountNavKeys() {
    subclass(Account::class)
}

/** This feature's destinations; leaving them is reported through [onBack] (ADR 5). */
fun EntryProviderScope<NavKey>.accountEntries(onBack: () -> Unit) {
    entry<Account> { AccountScreen(onBack) }
}
