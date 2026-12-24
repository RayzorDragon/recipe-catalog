package io.github.rayzordragon.recipecatalog.testing

/**
 * Base class for Compose UI tests of screens (ADR 7).
 *
 * On Android host tests it runs the class with Robolectric, which provides
 * the Android runtime Compose needs; on iOS it does nothing.
 */
expect abstract class ScreenTest()
