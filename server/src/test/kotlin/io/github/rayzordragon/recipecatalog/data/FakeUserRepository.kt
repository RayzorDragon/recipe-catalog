package io.github.rayzordragon.recipecatalog.data

/** Keeps users' languages in memory. */
class FakeUserRepository : UserRepository {
    private val languages = HashMap<String, String>()

    override suspend fun preferredLanguage(id: String): String? = languages[id]

    override suspend fun savePreferredLanguage(id: String, languageTag: String) {
        languages[id] = languageTag
    }
}
