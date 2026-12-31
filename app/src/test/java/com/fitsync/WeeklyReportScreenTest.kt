package com.fitsync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.fitsync.data.stats.WeeklyReport
import com.fitsync.feature.detail.WeeklyReportContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 周报页渲染测试。
 *
 * 重点钉住两件事：各分组的关键数字都在语义树里；这一版不做任何环比/对比文案。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w480dp-h4000dp")
class WeeklyReportScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class TestLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry

        init {
            registry.currentState = Lifecycle.State.RESUMED
        }
    }

    private fun render(summary: WeeklyReport.Summary) {
        val owner = TestLifecycleOwner()
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                WeeklyReportContent(summary = summary, onBack = {}, onShare = {})
            }
        }
    }


    /** 周报内容在 LazyColumn 里，靠后的分组不在首屏可视区；只断言语义树存在。 */
    private fun inTree(text: String, substring: Boolean = false) {
        val nodes = composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes()
        assertEquals("周报语义树缺少「$text」", true, nodes.isNotEmpty())
    }

    private fun sample() = WeeklyReport.Summary(
        startDate = "2026-12-25",
        endDate = "2026-12-31",
        days = listOf(
            WeeklyReport.Day("2026-12-25", steps = 6000, sleepMinutes = 430, sleepScore = 82, restingHr = 58, hrvMs = 64, activities = 1),
            WeeklyReport.Day("2026-12-26", steps = 9200, sleepMinutes = 460, restingHr = 57, hrvMs = 66),
            WeeklyReport.Day("2026-12-27", steps = 8100, sleepMinutes = 400, sleepDebtMin = 25),
            WeeklyReport.Day("2026-12-28", steps = 0),
            WeeklyReport.Day("2026-12-29", steps = 7400, sleepMinutes = 450, stressAvg = 28, bodyBatteryMin = 24, bodyBatteryMax = 88),
            WeeklyReport.Day("2026-12-30", steps = 10500, sleepMinutes = 470, sleepScore = 90),
            WeeklyReport.Day("2026-12-31", steps = 8800, sleepMinutes = 440, activities = 1),
        ),
        steps = 50000,
        avgSteps = 8333,
        activeDays = 6,
        sleepMinutesTotal = 2650,
        avgSleepMinutes = 442,
        avgSleepScore = 86,
        sleepDebtMin = 25,
        avgRestingHr = 58,
        avgHrvMs = 65,
        avgStressAvg = 28,
        bodyBatteryMin = 24,
        bodyBatteryMax = 88,
        activityCount = 2,
        activityDurationSec = 5400,
        activityDistanceKm = 13.0,
        activityCalories = 620.0,
        elevationGainM = 80.0,
        sportBreakdown = listOf(WeeklyReport.SportCount("running", 2, 13.0, 5400)),
        longestActivity = WeeklyReport.Highlight("running", 8000.0, 3000, 320.0, 0),
    )

    @Test
    fun `周报展示步数睡眠心率恢复与运动`() {
        render(sample())
        inTree("50,000")
        inTree("7 小时 22 分")
        inTree("日均静息心率")
        inTree("58 bpm")
        inTree("日均 HRV")
        inTree("65 ms")
        inTree("七日明细")
        inTree("统计口径")
        inTree("分享")
    }

    @Test
    fun `周报不出现对比上周或环比文案`() {
        render(sample())
        val banned = listOf("对比上周", "环比", "上周", "+100%", "-100%")
        banned.forEach { text ->
            assertEquals("周报不应出现「$text」", 0, composeRule.onAllNodesWithText(text).fetchSemanticsNodes().size)
        }
        assertTrue(true)
    }

    @Test
    fun `无数据时给出同步引导且不崩溃`() {
        render(WeeklyReport.Summary(startDate = "2026-12-25", endDate = "2026-12-31", days = emptyList()))
        inTree("本周还没有数据")
        inTree("补齐历史记录", substring = true)
    }
}
