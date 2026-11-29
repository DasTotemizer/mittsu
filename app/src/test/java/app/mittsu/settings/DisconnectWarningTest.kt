package app.mittsu.settings

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onFirst
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.domain.model.ConnectionState
import app.mittsu.domain.model.WaniKaniUser
import app.mittsu.navigation.OfflineBanner
import app.mittsu.ui.theme.MittsuTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DisconnectWarningTest {
    @get:Rule val compose = createComposeRule()
    private val user = WaniKaniUser("testlearner", 14, 60, "lifetime", true, null, null, null)

    private fun show(unsent: Int, onDisconnect: () -> Unit = {}) {
        compose.setContent {
            MittsuTheme {
                SettingsScreen(
                    settings = AppSettings(), onTheme = {}, onDifficulty = {}, onReviewMode = {}, onDailyTarget = {},
                    onOpenWaniKaniAccount = {}, connection = ConnectionState.Connected(user), onDisconnect = onDisconnect, unsent = unsent,
                )
            }
        }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasTestTag("settings-disconnect"))
        compose.onNodeWithTag("settings-disconnect").performClick()
    }

    @Test fun warnsThatUnsentAnswersWouldBeLost() {
        var disconnected = false
        show(unsent = 3) { disconnected = true }
        compose.onNodeWithTag("disconnect-message").assertTextContains("3 answers haven't reached WaniKani yet", substring = true)
        compose.onNodeWithTag("confirm-disconnect").assertTextContains("Disconnect anyway").performClick()
        assertTrue(disconnected)
    }

    @Test fun noWarningWhenEverythingIsSent() {
        show(unsent = 0)
        compose.onNodeWithTag("disconnect-message").assertTextContains("This removes your token", substring = true)
        compose.onNodeWithTag("confirm-disconnect").assertTextContains("Disconnect")
    }

    @Test fun offlineBannerExplainsAnswersAreKept() {
        compose.setContent { MittsuTheme { OfflineBanner() } }
        compose.onNodeWithText("saved and sent when you're back online", substring = true).assertExists()
    }
}
