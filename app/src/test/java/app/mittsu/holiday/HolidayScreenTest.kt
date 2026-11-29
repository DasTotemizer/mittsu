package app.mittsu.holiday

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.ui.theme.MittsuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HolidayScreenTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 11, 28)

    @Test fun neverClaimsVacationModeWithoutWaniKaniSayingSo() {
        var opened = false
        var checked = false
        compose.setContent {
            MittsuTheme {
                HolidayScreen(
                    HolidayUiState(today = today, connected = true),
                    HolidayActions(onOpenVacationSettings = { opened = true }, onCheckVacation = { checked = true }),
                )
            }
        }
        compose.onNodeWithTag("vacation-status").assertTextContains("Not on, according to WaniKani's account data.")
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("vacation-link"))
        compose.onNodeWithTag("vacation-link").performClick()
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("check-vacation"))
        compose.onNodeWithTag("check-vacation").performClick()
        assertTrue("link opened", opened)
        assertTrue("checked again", checked)
        compose.onNodeWithTag("holiday-title").assertTextContains("No holiday planned")
    }

    @Test fun showsVacationModeWhenConfirmed() {
        compose.setContent {
            MittsuTheme { HolidayScreen(HolidayUiState(today = today, connected = true, vacationSince = Instant.parse("2026-11-20T09:00:00Z")), HolidayActions()) }
        }
        compose.onNodeWithTag("vacation-status").assertTextContains("On, confirmed by WaniKani", substring = true)
    }

    @Test fun cannotSaveWithoutDates() {
        compose.setContent { MittsuTheme { HolidayScreen(HolidayUiState(today = today, connected = true), HolidayActions()) } }
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("save-holiday"))
        compose.onNodeWithTag("save-holiday").assertIsNotEnabled()
    }

    @Test fun awayShowsTheDayAndBackEarly() {
        val plan = HolidayPlan.of(today.minusDays(2), today.plusDays(4), keepWarm = 5)
        var ended = false
        var keepWarm = -1
        compose.setContent {
            MittsuTheme {
                HolidayScreen(
                    HolidayUiState(today = today, connected = true, saved = plan, status = plan.status(today),
                        draft = HolidayDraft(plan.startDate, plan.endDate, 5, true), reviewsWaitingOnReturn = 42),
                    HolidayActions(onEndNow = { ended = true }, onKeepWarm = { keepWarm = it }),
                )
            }
        }
        compose.onNodeWithTag("holiday-title").assertTextContains("Enjoy your break")
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("keep-warm-10"))
        compose.onNodeWithTag("keep-warm-10").performClick()
        assertEquals(10, keepWarm)
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("holiday-forecast"))
        compose.onNodeWithTag("holiday-forecast").assertTextContains("About 42 reviews", substring = true)
        compose.onNodeWithTag("holiday").performScrollToNode(hasTestTag("end-holiday"))
        compose.onNodeWithTag("save-holiday").assertIsEnabled()
        compose.onNodeWithTag("end-holiday").performClick()
        assertTrue(ended)
    }
}
