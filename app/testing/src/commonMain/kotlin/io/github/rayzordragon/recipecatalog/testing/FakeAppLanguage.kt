package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.platform.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow

/** Keeps the choice in memory and counts how often the phone's settings were opened. */
class FakeAppLanguage(
    override val languages: List<String> = listOf("en", "es"),
    override val setInPhoneSettings: Boolean = false,
    override val opensLanguagePage: Boolean = true,
    chosen: String? = null,
    var phoneLanguage: String = "en-US",
) : AppLanguage {
    override val chosen = MutableStateFlow(chosen)

    override fun current(): String = chosen.value ?: phoneLanguage

    var phoneSettingsOpened = 0
        private set

    override fun choose(languageTag: String?) {
        chosen.value = languageTag
    }

    override fun openPhoneSettings() {
        phoneSettingsOpened++
    }
}
