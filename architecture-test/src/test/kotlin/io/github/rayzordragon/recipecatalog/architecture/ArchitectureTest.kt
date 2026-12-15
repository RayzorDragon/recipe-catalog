package io.github.rayzordragon.recipecatalog.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Checks the rules in docs/architecture.md that can be read from the source.
 *
 * Each test collects every violation and fails with one message that names
 * the rule and each file and import that breaks it. The checks read import
 * lines, so a fully qualified name written inline is not caught; code review
 * covers that.
 */
class ArchitectureTest {

    @Test
    fun viewModels_inAppShared_importNoUiTypes() {
        val viewModelFiles = appProductionFiles.filter { file ->
            file.classes().any { cls ->
                cls.name.endsWith("ViewModel") || cls.parents().any { it.name == "ViewModel" }
            }
        }
        requireFound(viewModelFiles, "ViewModel files in app/shared")

        assertNoImports(
            rule = "ViewModels and their UiState use no UI types (ADR 1 and 2): " +
                "no Compose UI, foundation or material, and no Compose resources",
            files = viewModelFiles,
            forbidden = UI_IMPORTS,
        )
    }

    @Test
    fun dataPackage_inAppShared_importsNoUiOrFeatureCode() {
        val dataFiles = appProductionFiles.filter { it.appSubpackage() == DATA }
        requireFound(dataFiles, "files in the app's data package")

        val violations = dataFiles.flatMap { file ->
            file.imports.map { it.name }
                .filter { name ->
                    UI_IMPORTS.any { it.matches(name) } ||
                        name.startsWith("androidx.lifecycle.") ||
                        importedAppSubpackage(name)?.let { it !in NON_FEATURE_PACKAGES } == true
                }
                .map { "${file.relativePath()} imports $it" }
        }
        assertNone(
            rule = "The data layer uses no UI, ViewModel or feature code (ADR 2)",
            violations = violations,
        )
    }

    @Test
    fun featurePackages_inAppShared_importNoOtherFeature() {
        val featureFiles = appProductionFiles.filter { file ->
            file.appSubpackage().let { it != null && it !in NON_FEATURE_PACKAGES }
        }
        requireFound(featureFiles, "feature package files in app/shared")

        val violations = featureFiles.flatMap { file ->
            val ownFeature = file.appSubpackage()
            file.imports.map { it.name }
                .filter { name ->
                    val imported = importedAppSubpackage(name)
                    imported != null && imported !in NON_FEATURE_PACKAGES && imported != ownFeature
                }
                .map { "${file.relativePath()} (feature '$ownFeature') imports $it" }
        }
        assertNone(
            rule = "A feature never imports another feature; navigation at the app root connects them (ADR 3 and 5)",
            violations = violations,
        )
    }

    @Test
    fun core_productionSource_importsNoComposeKtorDatabaseOrPlatformApis() {
        val coreFiles = productionFiles.filter { it.relativePath().startsWith("core/") }
        requireFound(coreFiles, "files in :core")

        assertNoImports(
            rule = ":core holds only the API contract and pure shared logic (ADR 3): " +
                "no Compose, Ktor, Exposed, Android, iOS or JVM platform APIs",
            files = coreFiles,
            forbidden = CORE_FORBIDDEN_IMPORTS,
        )
    }

    @Test
    fun coreBuildFile_dependencies_declareNoComposeKtorOrAndroidLibraries() {
        val buildFile = File(projectRoot, "core/build.gradle.kts")
        val violations = buildFile.readLines()
            .mapIndexedNotNull { index, line ->
                val dependency = Regex("""libs\.([\w.]+)""").find(line)?.groupValues?.get(1)
                    ?: return@mapIndexedNotNull null
                val isPlugin = line.contains("libs.plugins.")
                if (!isPlugin && CORE_FORBIDDEN_DEPENDENCY.containsMatchIn(dependency)) {
                    "core/build.gradle.kts:${index + 1} depends on libs.$dependency"
                } else {
                    null
                }
            }
        assertNone(
            rule = ":core depends on no Compose, Ktor or AndroidX library (ADR 3)",
            violations = violations,
        )
    }

    @Test
    fun testFunctions_allModules_followSubjectSituationExpectedNames() {
        val testFunctions = testFiles.flatMap { file ->
            file.functions(includeNested = true, includeLocal = false)
                .filter { function -> function.annotations.any { it.name == "Test" } }
                .map { file to it }
        }
        requireFound(testFunctions.map { it.first }.distinct(), "test files with @Test functions")

        val violations = testFunctions
            .filterNot { (_, function) -> TEST_NAME.matches(function.name) }
            .map { (file, function) -> "${file.relativePath()}: ${function.name}" }
        assertNone(
            rule = "Test names are subject_situation_expectedResult: three lowerCamelCase parts " +
                "joined by single underscores, e.g. formatText_noTextProvided_returnsEmptyString (ADR 6)",
            violations = violations,
        )
    }

    @Test
    fun testFiles_allModules_importNoMockingLibrary() {
        requireFound(testFiles, "test files")

        assertNoImports(
            rule = "Tests use hand-written fakes, not a mocking library (ADR 6): " +
                "no MockK, Mockito, Mokkery or Mockative",
            files = testFiles,
            forbidden = MOCKING_IMPORTS,
        )
    }

    private fun assertNoImports(rule: String, files: List<KoFileDeclaration>, forbidden: List<Regex>) {
        val violations = files.flatMap { file ->
            file.imports.map { it.name }
                .filter { name -> forbidden.any { it.matches(name) } }
                .map { "${file.relativePath()} imports $it" }
        }
        assertNone(rule, violations)
    }

    private fun assertNone(rule: String, violations: List<String>) {
        assertTrue(
            violations.isEmpty(),
            "Architecture rule broken: $rule\n" + violations.joinToString("\n") { "  - $it" },
        )
    }

    /**
     * Fails if a scope is empty, so a rule can't pass just because Konsist
     * found no files (for example after a folder or source set moves).
     */
    private fun requireFound(files: List<KoFileDeclaration>, what: String) {
        if (files.isEmpty()) fail("Found no $what to check; update ArchitectureTest if the code moved")
    }

    /** The first package segment under the root package, e.g. `data` or `recipes`; null for the root package. */
    private fun KoFileDeclaration.appSubpackage(): String? =
        packagee?.name?.let(::subpackageOf)

    /** The app subpackage an import points into, or null if it's outside the app's packages. */
    private fun importedAppSubpackage(import: String): String? =
        subpackageOf(import.substringBeforeLast('.'))

    private fun subpackageOf(packageName: String): String? =
        packageName.removePrefix("$ROOT_PACKAGE.")
            .takeIf { it != packageName }
            ?.substringBefore('.')

    private companion object {
        const val ROOT_PACKAGE = "io.github.rayzordragon.recipecatalog"
        const val DATA = "data"

        /** App packages shared by all features; every other subpackage is a feature. */
        val NON_FEATURE_PACKAGES = setOf(DATA, "designsystem", "platform", "navigation")

        val UI_IMPORTS = listOf(
            Regex("""androidx\.compose\.(ui|foundation|material|material3)\..+"""),
            Regex("""org\.jetbrains\.compose\.resources\..+"""),
            Regex(""".+\.generated\.resources\..+"""),
        )

        val CORE_FORBIDDEN_IMPORTS = listOf(
            Regex("""(android|androidx)\..+"""),
            Regex("""org\.jetbrains\.compose\..+"""),
            Regex("""io\.ktor\..+"""),
            Regex("""org\.jetbrains\.exposed\..+"""),
            Regex("""platform\..+"""),
            Regex("""(java|javax)\..+"""),
        )

        val TEST_NAME = Regex("""^[a-z][a-zA-Z0-9]*_[a-z][a-zA-Z0-9]*_[a-z][a-zA-Z0-9]*$""")

        val MOCKING_IMPORTS = listOf(
            Regex("""io\.mockk\..+"""),
            Regex("""org\.mockito\..+"""),
            Regex("""dev\.mokkery\..+"""),
            Regex("""io\.mockative\..+"""),
        )

        val CORE_FORBIDDEN_DEPENDENCY = Regex("""^(compose|ktor|androidx)\b""")

        val projectRoot: File by lazy {
            generateSequence(File("").absoluteFile) { it.parentFile }
                .first { File(it, "settings.gradle.kts").isFile }
        }

        val productionFiles: List<KoFileDeclaration> by lazy {
            Konsist.scopeFromProduction().files.filterNot { it.path.contains("/build/") }
        }

        val testFiles: List<KoFileDeclaration> by lazy {
            Konsist.scopeFromTest().files.filterNot { it.path.contains("/build/") }
        }

        val appProductionFiles: List<KoFileDeclaration> by lazy {
            productionFiles.filter { it.relativePath().startsWith("app/shared/") }
        }

        fun KoFileDeclaration.relativePath(): String =
            File(path).relativeTo(projectRoot).invariantSeparatorsPath
    }
}
