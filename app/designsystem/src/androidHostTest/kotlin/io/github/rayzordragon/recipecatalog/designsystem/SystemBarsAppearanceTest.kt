package io.github.rayzordragon.recipecatalog.designsystem

import android.app.UiModeManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.core.app.ApplicationProvider
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.robolectric.Shadows.shadowOf

/** Android 12+ remembers the app's theme for its next splash screen (RC-61). */
@OptIn(ExperimentalTestApi::class)
class SystemBarsAppearanceTest : ScreenTest() {

    private val uiModeManager =
        ApplicationProvider.getApplicationContext<Context>().getSystemService(UiModeManager::class.java)

    @Test
    fun systemBarsAppearance_darkChosen_asksForADarkSplashScreen() = runComposeUiTest {
        setContent { SystemBarsAppearance(darkTheme = true, followSystem = false) }

        waitForIdle()

        assertEquals(UiModeManager.MODE_NIGHT_YES, shadowOf(uiModeManager).applicationNightMode)
    }

    @Test
    fun systemBarsAppearance_backToThePhonesSetting_clearsTheChoice() = runComposeUiTest {
        var followSystem by mutableStateOf(false)
        setContent { SystemBarsAppearance(darkTheme = false, followSystem = followSystem) }
        waitForIdle()

        followSystem = true
        waitForIdle()

        assertEquals(UiModeManager.MODE_NIGHT_AUTO, shadowOf(uiModeManager).applicationNightMode)
    }
}
