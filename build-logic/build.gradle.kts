// The build settings the app's modules share, as convention plugins, so each
// module's own build file lists only what is special about it (RC-114).
plugins {
    `kotlin-dsl`
}

/** The library that holds a Gradle plugin, so the convention plugins can apply it. */
fun plugin(alias: Provider<PluginDependency>) = alias.map { "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version}" }

dependencies {
    implementation(plugin(libs.plugins.kotlinMultiplatform))
    implementation(plugin(libs.plugins.kotlinSerialization))
    implementation(plugin(libs.plugins.androidMultiplatformLibrary))
    implementation(plugin(libs.plugins.composeMultiplatform))
    implementation(plugin(libs.plugins.composeCompiler))
}
