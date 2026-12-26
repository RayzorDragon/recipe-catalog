package io.github.rayzordragon.recipecatalog.translations

/** Machine translation. Another service can stand in for [ClaudeCodeTranslator] by implementing this. */
fun interface Translator {
    /**
     * Translates [strings]. [examples] are existing translations (English to
     * [language]) whose wording new ones should match. Returns texts by
     * [EnglishString.id]; a string it couldn't translate is left out.
     */
    fun translate(strings: List<EnglishString>, language: Language, examples: Map<String, String>): Map<String, String>
}

/** The machine couldn't be reached or gave no usable answer. */
class TranslatorException(message: String) : Exception(message)
