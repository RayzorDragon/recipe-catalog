import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

// Convention plugins can't use the generated `libs.…` accessors, so they look names up in the catalog.

private val Project.catalog get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

/** The library [alias] in gradle/libs.versions.toml, e.g. `koin.core`. */
fun Project.lib(alias: String): Provider<MinimalExternalModuleDependency> = catalog.findLibrary(alias).get()

/** The version [alias] in gradle/libs.versions.toml, e.g. `android.minSdk`. */
fun Project.versionOf(alias: String): Int = catalog.findVersion(alias).get().requiredVersion.toInt()
