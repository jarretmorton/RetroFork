package com.swordfish.lemuroid.app.mobile

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.swordfish.lemuroid.app.mobile.feature.main.Banner
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BannerTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `tapping the name opens the latest release`() {
        rule.setContent { Banner(MainRoute.HOME) {} }
        rule.onNodeWithText("RetroFork", substring = true).performClick()
        rule.waitForIdle()

        val opened = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals("https://github.com/jarretmorton/RetroFork/releases/tag/latest", opened.dataString)
    }
}
