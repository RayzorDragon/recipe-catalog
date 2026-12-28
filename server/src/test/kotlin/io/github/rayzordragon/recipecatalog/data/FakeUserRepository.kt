package io.github.rayzordragon.recipecatalog.data

/** Keeps users' languages and display names in memory. */
class FakeUserRepository : UserRepository {
    private val languages = HashMap<String, String>()

    override suspend fun preferredLanguage(id: String): String? = languages[id]

    override suspend fun savePreferredLanguage(id: String, languageTag: String) {
        languages[id] = languageTag
    }

    private val names = HashMap<String, String?>()

    override suspend fun displayName(id: String): String? = names[id]

    override suspend fun saveDisplayName(id: String, name: String?) {
        names[id] = name
    }
}
