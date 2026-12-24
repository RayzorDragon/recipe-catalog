package io.github.rayzordragon.recipecatalog.testing

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Runs screen tests under Robolectric. Native graphics makes text measure and
 * wrap as on a device, so layout checks (such as long text at large sizes)
 * mean the same here as on iOS.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
actual abstract class ScreenTest actual constructor()
