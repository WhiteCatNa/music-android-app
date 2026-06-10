package com.example.freemusic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class AppLaunchTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenShowsChineseLabels() {
        composeRule.onNodeWithText("晚上好").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("搜索").assertIsDisplayed()
        composeRule.onNodeWithText("资料库").assertIsDisplayed()
    }

    @Test
    fun tappingTrackShowsMiniPlayer() {
        composeRule.onNodeWithText("小提琴协奏曲 3 号 第一乐章").performClick()
        composeRule.onNodeWithText("Wolfgang Amadeus Mozart").assertIsDisplayed()
    }
}
