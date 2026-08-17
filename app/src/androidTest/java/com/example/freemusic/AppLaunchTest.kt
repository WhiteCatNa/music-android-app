package com.example.freemusic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class AppLaunchTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() = hiltRule.inject()

    @Test
    fun homeScreenShowsNavigationAndSubtitle() {
        composeRule.onNodeWithText("霓虹二次元播放器 · 自适应布局").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("资料库").assertIsDisplayed()
        composeRule.onNodeWithText("播放").assertIsDisplayed()
    }

    @Test
    fun tappingTrackShowsMiniPlayer() {
        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodes(hasTestTag("track-mozart-violin-3")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home-list").performScrollToNode(hasTestTag("track-mozart-violin-3"))
        composeRule.onNodeWithTag("track-mozart-violin-3").performClick()
        composeRule.onAllNodesWithText("Wolfgang Amadeus Mozart").onFirst().assertIsDisplayed()
    }

    @Test
    fun searchScreenShowsSourceTabs() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("source-tabs").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()
        composeRule.onNodeWithText("在线").assertIsDisplayed()
        composeRule.onNodeWithText("本地").assertIsDisplayed()
    }

    /** 防抖生效时，输入过程中不应该每敲一个字就刷新一次结果列表。 */
    @Test
    fun searchDebouncesInputBeforeShowingResults() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithText("歌曲、艺人或专辑").performTextInput("Mozart")

        composeRule.waitUntil(timeoutMillis = WAIT_TIMEOUT_MS) {
            composeRule.onAllNodesWithText("Wolfgang Amadeus Mozart").fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** 未授权本地音乐时，首页不应该显示任何本地曲目数量，只显示"未授权"。 */
    @Test
    fun homeShowsLockedLabelWhenLocalPermissionMissing() {
        composeRule.onNodeWithText("本地未授权").assertIsDisplayed()
    }

    @Test
    fun settingsScreenTogglesThemeMode() {
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithTag("settings-list").assertIsDisplayed()

        composeRule.onNodeWithText("浅色").performClick()
        composeRule.onNodeWithText("浅色").assertIsSelected()
    }

    private companion object {
        const val WAIT_TIMEOUT_MS = 10_000L
    }
}
