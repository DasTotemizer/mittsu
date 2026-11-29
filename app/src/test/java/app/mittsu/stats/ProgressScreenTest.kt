package app.mittsu.stats

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.ui.theme.MittsuTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ProgressScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsLevelStreakAndWeakSubjects() {
        var practised = false
        compose.setContent { MittsuTheme { StatsScreen(ProgressUiState.Ready(ProgressSamples.stats()), ProgressActions(onPractiseWeak = { practised = true })) } }
        compose.onNodeWithText("5 more kanji to pass").assertExists()
        compose.onNodeWithText("day streak").assertExists()
        compose.onNodeWithTag("progress").performScrollToNode(hasTestTag("progress-history-summary"))
        compose.onNodeWithTag("progress-history-summary").assertTextContains("answered right first time", substring = true)
        compose.onNodeWithTag("progress").performScrollToNode(hasTestTag("practise-weak"))
        compose.onNodeWithTag("practise-weak").performClick()
        assertTrue(practised)
    }

    @Test fun asksToConnectWhenNotConnected() {
        var connect = false
        compose.setContent { MittsuTheme { StatsScreen(ProgressUiState.NotConnected, ProgressActions(onConnect = { connect = true })) } }
        compose.onNodeWithText("Connect WaniKani").performClick()
        assertTrue(connect)
    }
}
