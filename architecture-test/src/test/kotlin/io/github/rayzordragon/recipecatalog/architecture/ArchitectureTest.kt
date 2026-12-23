package io.github.rayzordragon.recipecatalog.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun appKotlinSource_outsideDesignsystem_hardCodesNoColorsOrSizes() {
        val appKotlinFiles = productionFiles.filter { file ->
            file.relativePath().startsWith("app/") && file.appSubpackage() != DESIGNSYSTEM
        }
        requireFound(appKotlinFiles, "app Kotlin files outside the designsystem package")

        val violations = appKotlinFiles.flatMap { file ->
            hardCodedThemeValues(file.text, KOTLIN_THEME_LITERALS).map { "${file.relativePath()}:$it" }
        }
        assertNone(
            rule = "Colors, text styles, spacing and shapes come from the theme (RC-56, RC-58): " +
                "write color values, dp and sp sizes, fonts and text styles only in the designsystem " +
                "package, and read them through MaterialTheme.colorScheme, .typography, .shapes and .spacing",
            violations = violations,
        )
    }

    @Test
    fun iosAndAndroidResources_exceptTheLaunchBackground_defineNoColors() {
        val swiftFiles = File(projectRoot, "app/iosApp").walkTopDown().filter { it.extension == "swift" }.toList()
        val androidValues = File(projectRoot, "app/androidApp/src").walkTopDown()
            .filter { it.extension == "xml" && it.parentFile.name.startsWith("values") }
            .toList()
        val iosColorSets = File(projectRoot, "app/iosApp").walkTopDown()
            .filter { it.name == "Contents.json" && it.parentFile.extension == "colorset" }
            .toList()
        if (swiftFiles.isEmpty()) fail("Found no Swift files in app/iosApp; update ArchitectureTest if the code moved")
        if (iosColorSets.isEmpty()) fail("Found no color sets in app/iosApp; update ArchitectureTest if they moved")

        val violations = swiftFiles.flatMap { file ->
            hardCodedThemeValues(file.readText(), SWIFT_COLORS).map { "${file.relativeTo(projectRoot).path}:$it" }
        } + androidValues.flatMap { file ->
            val path = file.relativeTo(projectRoot).invariantSeparatorsPath
            hardCodedThemeValues(file.readText(), ANDROID_COLOR_RESOURCE)
                .filterNot { path in ANDROID_LAUNCH_COLORS && "name=\"launch_background\"" in it }
                .map { "$path:$it" }
        } + iosColorSets.flatMap { file ->
            val path = file.relativeTo(projectRoot).invariantSeparatorsPath
            if (path == IOS_LAUNCH_COLOR) {
                emptyList()
            } else {
                hardCodedThemeValues(file.readText(), IOS_COLOR_SET_VALUE).map { "$path:$it" }
            }
        }
        assertNone(
            rule = "Native code and Android resources define no colors (ADR 1 and RC-56): native views " +
                "get colors from the shared theme as parameters. Only the launch screen's background is " +
                "copied, in launch_colors.xml and LaunchBackground.colorset",
            violations = violations,
        )
    }

    @Test
    fun authEmulator_appSource_isSwitchedOnOnlyInDebugCode() {
        val sources = File(projectRoot, "app").walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.extension == "kt" || it.extension == "swift" }
            .toList()
        val mentioning = sources.filter { "useEmulator" in it.readText() }
        if (mentioning.isEmpty()) fail("Found no Auth Emulator code in app/; update ArchitectureTest if it moved")

        val violations = mentioning
            .map { it.relativeTo(projectRoot).invariantSeparatorsPath to it }
            .filterNot { (path, file) ->
                path.startsWith("app/androidApp/src/debug/") ||
                    path == ANDROID_AUTH_SERVICE ||
                    (file.extension == "swift" && isWhollyDebugOnly(file.readText()))
            }
            .map { it.first }
        assertNone(
            rule = "Only debug code turns on the Firebase Auth Emulator (RC-122): Android in " +
                "app/androidApp/src/debug/, Swift in a file wholly inside #if DEBUG",
            violations = violations,
        )
    }

    @Test
    fun isWhollyDebugOnly_swiftFiles_acceptsOnlyAFileWrappedInIfDebug() {
        val wrapped = "#if DEBUG\nimport FirebaseAuth\nfunc on() { Auth.auth().useEmulator(withHost: \"localhost\", port: 9099) }\n#endif\n"
        val partly = "import FirebaseAuth\n#if DEBUG\nfunc on() {}\n#endif\nfunc off() { Auth.auth().useEmulator(withHost: \"localhost\", port: 9099) }\n"

        val results = listOf(isWhollyDebugOnly(wrapped), isWhollyDebugOnly(partly))

        assertEquals(listOf(true, false), results)
    }

    @Test
    fun hardCodedThemeValues_colorsAndSizesInCode_findsEachLine() {
        val source = """
            val a = Color(0xFF336699)
            val b = Color.Red
            Modifier.padding(16.dp)
            Spacer(Modifier.height(0.5.dp))
            Text("Hi", fontSize = 18.sp)
            Text("Hi", fontWeight = FontWeight.Bold)
            val style = TextStyle(letterSpacing = 1.5.em)
            Text("Hi", fontFamily = FontFamily.Serif)
            val bigger = MaterialTheme.typography.bodyLarge.copy(lineHeight = x)
        """.trimIndent()

        val found = hardCodedThemeValues(source, KOTLIN_THEME_LITERALS)

        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9), found.map { it.substringBefore(':').toInt() })
    }

    @Test
    fun hardCodedThemeValues_themeTokensAndComments_findsNothing() {
        val source = """
            // A comment may say Color(0xFF000000) or 16.dp.
            /** KDoc too: Color.Red */
            val color = MaterialTheme.colorScheme.primary
            val gap = MaterialTheme.spacing.medium
            Text("Hi", style = MaterialTheme.typography.titleMedium)
            val none = Color.Unspecified
            val clear = Color.Transparent
            fun recipeColor(color: Color) = color
        """.trimIndent()

        val found = hardCodedThemeValues(source, KOTLIN_THEME_LITERALS)

        assertEquals(emptyList(), found)
    }

    @Test
    fun hardCodedThemeValues_swiftColor_findsIt() {
        val source = """
            Text("Hi").foregroundColor(Color(red: 0.2, green: 0.4, blue: 0.6))
            view.backgroundColor = UIColor.systemRed
            ComposeView().ignoresSafeArea()
        """.trimIndent()

        val found = hardCodedThemeValues(source, SWIFT_COLORS)

        assertEquals(listOf(1, 2), found.map { it.substringBefore(':').toInt() })
    }

    /**
     * Lines of [source] (1-based, with the line's text) that match one of
     * [patterns], ignoring `//` comments and KDoc/block-comment lines.
     */
    private fun hardCodedThemeValues(source: String, patterns: List<Regex>): List<String> =
        source.lines().mapIndexedNotNull { index, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("*") || trimmed.startsWith("/*")) return@mapIndexedNotNull null
            val code = line.substringBefore("//")
            if (patterns.any { it.containsMatchIn(code) }) "${index + 1}: $trimmed" else null
        }

    private fun assertNoImports(rule: String, files: List<KoFileDeclaration>, forbidden: List<Regex>) {
        val violations = files.flatMap { file ->
            file.imports.map { it.name }
                .filter { name -> forbidden.any { it.matches(name) } }
                .map { "${file.relativePath()} imports $it" }
        }
        assertNone(rule, violations)
    }

    /**
     * True when every line of Swift [source] outside comments sits between a
     * first `#if DEBUG` and a last `#endif`, so release builds leave it out.
     */
    private fun isWhollyDebugOnly(source: String): Boolean {
        val code = source.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("//") }
        return code.firstOrNull() == "#if DEBUG" && code.lastOrNull() == "#endif" &&
            code.drop(1).dropLast(1).none { it.startsWith("#else") || it.startsWith("#elseif") }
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

    internal companion object {
        const val ROOT_PACKAGE = "io.github.rayzordragon.recipecatalog"

        /** Defines `useEmulator`, which only the debug build calls (RC-122). */
        const val ANDROID_AUTH_SERVICE =
            "app/shared/src/androidMain/kotlin/io/github/rayzordragon/recipecatalog/platform/FirebaseAuthService.kt"
        const val DATA = "data"
        const val DESIGNSYSTEM = "designsystem"

        /** App packages shared by all features; every other subpackage is a feature. */
        val NON_FEATURE_PACKAGES = setOf(DATA, DESIGNSYSTEM, "platform", "navigation")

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

        /**
         * Theme values written in place: a Color constructor, a named Color
         * constant (Unspecified and Transparent mean "no color" and are fine),
         * a color scheme built outside the theme, a dp or sp size, or a text
         * style, font or font setting written in place of the type scale.
         */
        val KOTLIN_THEME_LITERALS = listOf(
            Regex("""\bColor\s*\("""),
            Regex("""\bColor\.(?!Unspecified\b|Transparent\b)[A-Z]\w*"""),
            Regex("""\b(light|dark)ColorScheme\s*\("""),
            Regex("""\b\d+(\.\d+)?\.dp\b"""),
            Regex("""\b\d+(\.\d+)?\.(sp|em)\b"""),
            Regex("""\b(TextStyle|FontFamily|FontWeight|Font)\s*[(.]"""),
            Regex("""\b(fontSize|fontWeight|fontFamily|fontStyle|letterSpacing|lineHeight)\s*="""),
        )

        /** SwiftUI and UIKit colors: initialisers and named or system colors. */
        val SWIFT_COLORS = listOf(
            Regex("""\bColor\s*\("""),
            Regex("""\bColor\.[a-z]\w*"""),
            Regex("""\bUIColor\b"""),
        )

        /** A `<color>` entry in an Android values resource. */
        val ANDROID_COLOR_RESOURCE = listOf(Regex("""<color\b"""))

        /** A color value in an iOS color set; an empty set, like AccentColor's, has none. */
        val IOS_COLOR_SET_VALUE = listOf(Regex(""""color"\s*:"""))

        /**
         * The launch screen's background, the one color native resources may
         * copy from the theme: it shows before shared code runs (ADR 1).
         */
        val ANDROID_LAUNCH_COLORS = setOf(
            "app/androidApp/src/main/res/values/launch_colors.xml",
            "app/androidApp/src/main/res/values-night/launch_colors.xml",
        )
        const val IOS_LAUNCH_COLOR = "app/iosApp/iosApp/Assets.xcassets/LaunchBackground.colorset/Contents.json"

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
