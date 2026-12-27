package com.swordfish.lemuroid.app.mobile

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.swordfish.lemuroid.app.mobile.feature.main.Banner
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.search.SearchField
import com.swordfish.lemuroid.app.mobile.feature.settings.general.AboutSettings
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsContent
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.ConfirmResetDialog
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws the main screens to `build/pictures`, to be looked at. Fails only if one cannot be drawn. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class ScreenPicturesTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun settings() = picture("settings") { Settings() }

    @Test
    @Config(qualifiers = "+night")
    fun settingsDark() = picture("settings-dark") { Settings() }

    /** Every section at once, on a screen as tall as the page. */
    @Test
    @Config(qualifiers = "+h2100dp")
    fun settingsWhole() = picture("settings-whole") { Settings() }

    /** Too narrow for the tagline, so the name moves to the middle of the icon. */
    @Test
    @Config(qualifiers = "+w360dp")
    fun narrow() = picture("narrow") { Settings() }

    @Test
    @Config(qualifiers = "+h1300dp")
    fun largeText() = picture("large-text", fontScale = 1.5f) { Settings() }

    @Test
    fun about() =
        picture("about") {
            LemuroidSettingsPage(title = "Advanced settings", onBack = {}) { AboutSettings(initiallyOpen = true) }
        }

    @Test
    fun search() =
        picture("search") {
            Column {
                Banner(MainRoute.SEARCH) {}
                SearchField("star", {}, Modifier.padding(16.dp))
            }
        }

    @Test
    fun resetQuestion() =
        picture("reset-question") {
            ConfirmResetDialog("Reset RetroFork?", listOf("What goes.", "What stays."), {}, {})
        }

    @Test
    fun message() =
        picture("message") {
            val state = remember { SnackbarHostState() }
            LaunchedEffect(Unit) { state.showSnackbar("Please close the current game before starting another") }
            SnackbarHost(state, Modifier.height(80.dp))
        }

    @Composable
    private fun Settings() {
        Column {
            Banner(MainRoute.SETTINGS) {}
            SettingsContent(
                state = SettingsViewModel.State(isSaveSyncSupported = true),
                scanInProgress = false,
                indexingInProgress = false,
                onChangeFolder = {},
                navController = rememberNavController(),
            )
        }
    }

    private fun picture(
        name: String,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        rule.setContent { AppTheme(content) }
        rule.waitForIdle()
        captureScreenRoboImage("build/pictures/$name.png")
    }
}

private const val PHONE = "w412dp-h915dp-xhdpi"
