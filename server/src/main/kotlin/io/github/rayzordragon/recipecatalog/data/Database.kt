package io.github.rayzordragon.recipecatalog.data

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway

/**
 * Opens a connection pool and brings the schema up to date by running the
 * Flyway migrations: SQL in `src/main/resources/db/migration`, and Kotlin
 * ones (for logic SQL can't test well) in the `data.migration` package.
 *
 * Startup waits for the database for up to about two minutes (it may still be
 * starting after a NAS reboot). After that, the pool replaces broken
 * connections on its own, so a database restart needs no server restart.
 *
 * @param migrate false leaves the schema as it is, for a command that only reads.
 */
fun openDatabase(config: DatabaseConfig, migrate: Boolean = true): HikariDataSource {
    val dataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.url
            username = config.user
            password = config.password
            maximumPoolSize = 5
            poolName = "recipe-catalog"
            // While the database is down, fail requests after 5 s instead of 30.
            connectionTimeout = 5_000
            // Don't fail on start if the database is down: Flyway's retries
            // below decide how long to wait.
            initializationFailTimeout = -1
        },
    )
    if (!migrate) return dataSource
    try {
        Flyway.configure()
            .dataSource(dataSource)
            .locations(*MIGRATION_LOCATIONS)
            .connectRetries(12)
            .connectRetriesInterval(10)
            .load()
            .migrate()
    } catch (e: Exception) {
        dataSource.close()
        throw e
    }
    return dataSource
}

/** Where Flyway finds the migrations, SQL and Kotlin. */
internal val MIGRATION_LOCATIONS = arrayOf(
    "classpath:db/migration",
    "classpath:io/github/rayzordragon/recipecatalog/data/migration",
)
