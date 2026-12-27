package io.github.rayzordragon.recipecatalog.data

/**
 * How to reach the database, read from environment variables so no host or
 * credential is ever in the code or the repo:
 *
 * - `DATABASE_URL`: a JDBC URL, e.g. `jdbc:postgresql://db:5432/recipe_catalog`
 * - `DATABASE_USER`
 * - `DATABASE_PASSWORD`: optional, for databases that trust local connections
 */
data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String?,
) {
    // Keeps the password out of logs and error messages.
    override fun toString() = "DatabaseConfig(url=$url, user=$user, password=${if (password == null) "none" else "***"})"

    companion object {
        fun fromEnvironment(env: (String) -> String? = System::getenv): DatabaseConfig {
            fun required(name: String): String {
                val value = env(name)
                require(!value.isNullOrBlank()) { "Set the $name environment variable" }
                return value.trim()
            }
            val url = required("DATABASE_URL")
            require(url.startsWith("jdbc:postgresql:")) {
                "DATABASE_URL must be a PostgreSQL JDBC URL starting with jdbc:postgresql:"
            }
            return DatabaseConfig(
                url = url,
                user = required("DATABASE_USER"),
                password = env("DATABASE_PASSWORD")?.takeIf { it.isNotEmpty() },
            )
        }
    }
}
