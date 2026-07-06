package com.example.freemusic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class AppLaunchTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenShowsChineseLabels() {
        composeRule.onNodeWithText("晚上好").assertIsDisplayed()
        composeRule.onNodeWithText("霓虹二次元播放器 · 自适应布局").assertIsDisplayed()
        composeRule.onNodeWithText("在线曲库").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("资料库").assertIsDisplayed()
    }

    @Test
    fun tappingTrackShowsMiniPlayer() {
        composeRule.onNodeWithTag("home-list").performScrollToNode(hasTestTag("track-mozart-violin-3"))
        composeRule.onNodeWithTag("track-mozart-violin-3").performClick()
        composeRule.onAllNodesWithText("Wolfgang Amadeus Mozart").onFirst().assertIsDisplayed()
    }

    @Test
    fun searchScreenShowsAnimatedSourceTabs() {
        composeRule.onNodeWithText("搜索").performClick()
        composeRule.onNodeWithTag("source-tabs").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()
        composeRule.onNodeWithText("在线").assertIsDisplayed()
        composeRule.onNodeWithText("本地").assertIsDisplayed()
    }
}
