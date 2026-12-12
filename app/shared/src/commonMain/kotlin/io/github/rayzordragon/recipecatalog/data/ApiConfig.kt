package io.github.rayzordragon.recipecatalog.data

/**
 * Base URL of the recipe server for local development on this platform.
 *
 * Each platform reaches the developer's machine differently, so the value is
 * platform-specific. Pass another URL to [KtorRecipeRepository] to point the
 * app at a deployed server.
 */
expect val defaultApiBaseUrl: String
