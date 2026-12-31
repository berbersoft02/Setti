package com.example.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.AlarmScreen
import com.example.SettiFlowScaffold
import com.example.data.HydrationAnalytics
import com.example.data.UserSettings
import com.example.data.WaterLog
import com.example.ui.components.DrinkScreeniOS
import com.example.ui.components.HistoryScreen
import com.example.ui.components.SettingsScreen
import com.example.ui.theme.SettiFlowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettiAppUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun scaffold_navigatesAcrossAllThreeTabs() {
        var activeTab by mutableIntStateOf(0)
        val settings = UserSettings(onboardingCompleted = true)

        composeTestRule.setContent {
            SettiFlowTheme {
                SettiFlowScaffold(
                    activeTab = activeTab,
                    userSettings = settings,
                    todayLogs = emptyList(),
                    allLogs = emptyList(),
                    showReminderDialog = false,
                    onTabSelected = { activeTab = it },
                    onDrinkWater = {},
                    onUndoLast = {},
                    onSaveSettings = {},
                    onOpenReminder = {},
                    onConfirmReminderDrink = {},
                    onSnoozeReminder = {},
                    onCloseReminderDialog = {},
                    onFinishOnboarding = {}
                )
            }
        }

        // Starts on Drink tab
        composeTestRule.onNodeWithTag("drink_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_boire").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_historique").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_reglages").assertIsDisplayed()

        // Navigate to History tab
        composeTestRule.onNodeWithTag("tab_historique").performClick()
        composeTestRule.onNodeWithTag("history_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_stats_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reminder_bell_button").assertIsDisplayed()

        // Navigate to Settings tab
        composeTestRule.onNodeWithTag("tab_reglages").performClick()
        composeTestRule.onNodeWithTag("settings_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_safety_card").performScrollTo().assertIsDisplayed()

        // Navigate back to Drink tab
        composeTestRule.onNodeWithTag("tab_boire").performClick()
        composeTestRule.onNodeWithTag("drink_button").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_editsQuietHoursAndEmergencyPhone_andSavesSanitizedSettings() {
        var savedSettings: UserSettings? = null
        val initial = UserSettings(
            userName = "Setti",
            quietHoursStart = 21,
            quietHoursEnd = 9,
            emergencyContactPhone = ""
        )

        composeTestRule.setContent {
            SettiFlowTheme {
                SettingsScreen(
                    userSettings = initial,
                    onSaveSettings = { savedSettings = it }
                )
            }
        }

        // Update user name
        composeTestRule.onNodeWithTag("input_user_name").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("input_user_name").performTextInput("  Mamie Azza  ")

        // Adjust quiet hours: 21 -> 22, 9 -> 8
        composeTestRule.onNodeWithTag("btn_quiet_start_plus").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("btn_quiet_end_minus").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("text_quiet_start").assertTextEquals("22h")
        composeTestRule.onNodeWithTag("text_quiet_end").assertTextEquals("08h")
        composeTestRule.onNodeWithTag("quiet_hours_summary").assertTextEquals("Silence actif de 22h à 8h")

        // Enter emergency contact phone
        composeTestRule.onNodeWithTag("input_emergency_phone").performScrollTo().performTextInput(" +33699887766 ")

        // Save settings
        composeTestRule.onNodeWithTag("btn_save_settings").performScrollTo().performClick()

        val result = savedSettings
        assertEquals("Mamie Azza", result?.userName)
        assertEquals(22, result?.quietHoursStart)
        assertEquals(8, result?.quietHoursEnd)
        assertEquals("+33699887766", result?.emergencyContactPhone)
    }

    @Test
    fun drinkScreen_showsUndoButtonOnlyWhenLogsExist_andTriggersUndo() {
        var logsState by mutableStateOf(emptyList<WaterLog>())
        var undoneId: Int? = null

        composeTestRule.setContent {
            SettiFlowTheme {
                DrinkScreeniOS(
                    userSettings = UserSettings(dailyGoalGlasses = 8, glassSizeMl = 250),
                    todayLogs = logsState,
                    onDrinkWater = {},
                    onUndoLast = { undoneId = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("btn_undo_last_drink").assertDoesNotExist()

        logsState = listOf(
            WaterLog(id = 42, amountMl = 250, timestamp = System.currentTimeMillis())
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("btn_undo_last_drink").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_undo_last_drink").performClick()
        assertEquals(42, undoneId)
    }

    @Test
    fun historyScreen_validatesManualEntryDialogAndSubmitsAmount() {
        var addedAmount: Int? = null
        val todayStr = HydrationAnalytics.formatDate(System.currentTimeMillis())

        composeTestRule.setContent {
            SettiFlowTheme {
                HistoryScreen(
                    userSettings = UserSettings(dailyGoalGlasses = 8, glassSizeMl = 250),
                    allLogs = listOf(WaterLog(id = 1, amountMl = 500, dateString = todayStr)),
                    onDeleteLog = {},
                    onAddCustomLog = { addedAmount = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("btn_add_manual_log").performClick()
        composeTestRule.onNodeWithTag("input_manual_amount").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").assertIsEnabled()

        // Clearing input disables confirm button
        composeTestRule.onNodeWithTag("input_manual_amount").performTextClearance()
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").assertIsNotEnabled()

        // Zero amount disables confirm button
        composeTestRule.onNodeWithTag("input_manual_amount").performTextInput("0")
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").assertIsNotEnabled()

        // Valid amount enables confirm and triggers callback
        composeTestRule.onNodeWithTag("input_manual_amount").performTextClearance()
        composeTestRule.onNodeWithTag("input_manual_amount").performTextInput("350")
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").assertIsEnabled()
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").performClick()

        assertEquals(350, addedAmount)
    }

    @Test
    fun scaffold_reminderDialogTriggersConfirmAndSnooze() {
        var confirmedDrink = false
        var snoozed = false
        var openedReminder = false
        var showDialog by mutableStateOf(false)

        composeTestRule.setContent {
            SettiFlowTheme {
                SettiFlowScaffold(
                    activeTab = 1,
                    userSettings = UserSettings(onboardingCompleted = true, userName = "Setti"),
                    todayLogs = emptyList(),
                    allLogs = emptyList(),
                    showReminderDialog = showDialog,
                    onTabSelected = {},
                    onDrinkWater = {},
                    onUndoLast = {},
                    onSaveSettings = {},
                    onOpenReminder = {
                        openedReminder = true
                        showDialog = true
                    },
                    onConfirmReminderDrink = { confirmedDrink = true },
                    onSnoozeReminder = { snoozed = true },
                    onCloseReminderDialog = { showDialog = false },
                    onFinishOnboarding = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("reminder_bell_button").performClick()
        assertTrue(openedReminder)

        composeTestRule.onNodeWithTag("reminder_dialog_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_confirm_drink").performScrollTo().performClick()
        assertTrue(confirmedDrink)

        composeTestRule.onNodeWithTag("btn_snooze_reminder").performScrollTo().performClick()
        assertTrue(snoozed)
    }

    @Test
    fun historyScreen_displaysWeeklyChartAndFiltersLogsAndSupportsQuickPresets() {
        var addedAmount: Int? = null
        val now = System.currentTimeMillis()
        val todayStr = HydrationAnalytics.formatDate(now)
        val threeDaysAgoMs = now - TimeUnit.DAYS.toMillis(3)
        val threeDaysAgoStr = HydrationAnalytics.formatDate(threeDaysAgoMs)
        val tenDaysAgoMs = now - TimeUnit.DAYS.toMillis(10)
        val tenDaysAgoStr = HydrationAnalytics.formatDate(tenDaysAgoMs)

        val logs = listOf(
            WaterLog(id = 10, amountMl = 2000, timestamp = now, dateString = todayStr),
            WaterLog(id = 11, amountMl = 500, timestamp = threeDaysAgoMs, dateString = threeDaysAgoStr),
            WaterLog(id = 12, amountMl = 300, timestamp = tenDaysAgoMs, dateString = tenDaysAgoStr)
        )

        composeTestRule.setContent {
            SettiFlowTheme {
                HistoryScreen(
                    userSettings = UserSettings(dailyGoalGlasses = 8, glassSizeMl = 250),
                    allLogs = logs,
                    onDeleteLog = {},
                    onAddCustomLog = { addedAmount = it }
                )
            }
        }

        // Stats and weekly chart are rendered
        composeTestRule.onNodeWithTag("best_streak_count").assertTextEquals("🏆 1 j")
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("weekly_chart_card"))
        composeTestRule.onNodeWithTag("weekly_chart_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("day_bar_$todayStr").assertIsDisplayed()

        // Default ALL filter displays all 3 logs
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("log_item_12"))
        composeTestRule.onNodeWithTag("log_item_12").assertIsDisplayed()

        // Switch to WEEK filter -> hides 10-day-old log, keeps today & 3-day-old
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("filter_week"))
        composeTestRule.onNodeWithTag("filter_week").performClick()
        composeTestRule.onNodeWithTag("log_item_12").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("log_item_11"))
        composeTestRule.onNodeWithTag("log_item_11").assertIsDisplayed()

        // Switch to TODAY filter -> keeps only today's log
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("filter_today"))
        composeTestRule.onNodeWithTag("filter_today").performClick()
        composeTestRule.onNodeWithTag("log_item_11").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("log_item_10"))
        composeTestRule.onNodeWithTag("log_item_10").assertIsDisplayed()

        // Open manual add dialog and tap quick-add 500 ml preset
        composeTestRule.onNodeWithTag("history_list").performScrollToNode(hasTestTag("btn_add_manual_log"))
        composeTestRule.onNodeWithTag("btn_add_manual_log").performClick()
        composeTestRule.onNodeWithTag("preset_amount_500").performClick()
        composeTestRule.onNodeWithTag("btn_confirm_manual_log").performClick()

        assertEquals(500, addedAmount)
    }

    @Test
    fun alarmScreen_personalizesGreetingAndTriggersDrinkSnoozeDismissCallbacks() {
        var confirmed = false
        var snoozed = false
        var dismissed = false

        composeTestRule.setContent {
            SettiFlowTheme {
                AlarmScreen(
                    userName = "  Mamie Azza  ",
                    glassSizeMl = 350,
                    onConfirmDrink = { confirmed = true },
                    onSnooze = { snoozed = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("alarm_greeting")
            .assertTextEquals("Mamie Azza,\nc'est l'heure\nde boire !")
        composeTestRule.onNodeWithText("J'ai bu (+350 ml)").assertIsDisplayed()

        composeTestRule.onNodeWithTag("btn_alarm_drink").performScrollTo().performClick()
        assertTrue(confirmed)

        composeTestRule.onNodeWithTag("btn_alarm_snooze").performScrollTo().performClick()
        assertTrue(snoozed)

        composeTestRule.onNodeWithTag("btn_alarm_dismiss").performScrollTo().performClick()
        assertTrue(dismissed)
    }

    @Test
    fun alarmScreen_fallsBackToSettiWhenUserNameIsBlank() {
        composeTestRule.setContent {
            SettiFlowTheme {
                AlarmScreen(
                    userName = "   ",
                    glassSizeMl = 250,
                    onConfirmDrink = {},
                    onSnooze = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("alarm_greeting")
            .assertTextEquals("Setti,\nc'est l'heure\nde boire !")
        composeTestRule.onNodeWithText("J'ai bu (+250 ml)").assertIsDisplayed()
    }
}
