package com.fitsync.data.stats

import com.fitsync.data.db.ActivityEntity
import com.fitsync.data.db.DailySummaryEntity
import com.fitsync.data.db.SleepSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * 周报汇总口径测试。
 *
 * 这一版只呈现最近 7 天自身的数据，不做任何环比；重点钉住
 * 「主账号优先 + 缺失字段另一区补齐」「活动只按主账号不重复计数」两条口径。
 */
class WeeklyReportTest {

    private val today = LocalDate.of(2026, 12, 31)
    private val zone = ZoneId.systemDefault()
    private val primary = 1L
    private val secondary = 2L

    private fun ms(date: LocalDate, hour: Int = 8): Long =
        date.atStartOfDay(zone).plusHours(hour.toLong()).toInstant().toEpochMilli()

    private fun daily(
        date: LocalDate,
        accountId: Long = primary,
        steps: Int = 0,
        restingHr: Int = 0,
        hrvMs: Int = 0,
        stressAvg: Int = 0,
        bodyBatteryMin: Int = 0,
        bodyBatteryMax: Int = 0,
    ) = DailySummaryEntity(
        accountId = accountId,
        date = date.toString(),
        steps = steps,
        restingHr = restingHr,
        hrvMs = hrvMs,
        stressAvg = stressAvg,
        bodyBatteryMin = bodyBatteryMin,
        bodyBatteryMax = bodyBatteryMax,
    )

    private fun sleep(
        date: LocalDate,
        accountId: Long = primary,
        minutes: Int = 0,
        score: Int = 0,
        debtMin: Int = 0,
        externalId: String = "s",
    ) = SleepSessionEntity(
        accountId = accountId,
        externalId = externalId,
        startTimeMs = ms(date, 23),
        endTimeMs = ms(date.plusDays(1), 7),
        totalSleepMin = minutes,
        sleepScore = score,
        sleepDebtMin = debtMin,
    )

    private fun activity(
        date: LocalDate,
        accountId: Long = primary,
        sport: String = "running",
        durationSec: Long = 1800,
        distanceM: Double = 5000.0,
        calories: Double = 300.0,
        elevationGainM: Double = 40.0,
        externalId: String = "a",
    ) = ActivityEntity(
        accountId = accountId,
        externalId = externalId,
        sport = sport,
        startTimeMs = ms(date, 9),
        durationSec = durationSec,
        distanceM = distanceM,
        calories = calories,
        elevationGainM = elevationGainM,
    )

    @Test
    fun `无数据时是七天全空且不出现除零`() {
        val report = WeeklyReport.build(emptyMap(), emptyMap(), emptyList(), primary, today)
        assertEquals(7, report.days.size)
        assertEquals("2026-12-25", report.startDate)
        assertEquals("2026-12-31", report.endDate)
        assertEquals(0, report.avgSteps)
        assertEquals(0, report.avgSleepMinutes)
        assertEquals(0, report.avgRestingHr)
        assertEquals(0, report.avgHrvMs)
        assertFalse(report.hasData)
        assertNull(report.longestActivity)
    }

    @Test
    fun `只有最近七天入选且八天前的数据被排除`() {
        val report = WeeklyReport.build(
            dailyByAccount = mapOf(
                primary to listOf(
                    daily(today.minusDays(8), steps = 99999),
                    daily(today, steps = 8000),
                ),
            ),
            sleepByAccount = emptyMap(),
            activities = listOf(activity(today.minusDays(8), externalId = "old")),
            primaryAccountId = primary,
            today = today,
        )
        assertEquals(8000, report.steps)
        assertEquals(1, report.activeDays)
        assertEquals(0, report.activityCount)
        assertTrue(report.hasData)
    }

    @Test
    fun `主账号优先缺失字段由另一区补齐`() {
        val day = today.minusDays(1)
        val report = WeeklyReport.build(
            dailyByAccount = mapOf(
                primary to listOf(daily(day, steps = 9000, restingHr = 0, hrvMs = 0)),
                secondary to listOf(daily(day, accountId = secondary, steps = 3000, restingHr = 58, hrvMs = 62)),
            ),
            sleepByAccount = emptyMap(),
            activities = emptyList(),
            primaryAccountId = primary,
            today = today,
        )
        val row = report.days.single { it.date == day.toString() }
        assertEquals(9000, row.steps)   // 主账号赢
        assertEquals(58, row.restingHr) // 主账号缺，另一区补
        assertEquals(62, row.hrvMs)
    }

    @Test
    fun `同一晚多条睡眠取最长且字段按主账号优先补齐`() {
        val day = today.minusDays(2)
        val report = WeeklyReport.build(
            dailyByAccount = emptyMap(),
            sleepByAccount = mapOf(
                primary to listOf(
                    sleep(day, minutes = 120, score = 0, externalId = "nap"),
                    sleep(day, minutes = 440, score = 0, debtMin = 0, externalId = "night"),
                ),
                secondary to listOf(
                    sleep(day, accountId = secondary, minutes = 410, score = 86, debtMin = 30, externalId = "other"),
                ),
            ),
            activities = emptyList(),
            primaryAccountId = primary,
            today = today,
        )
        val row = report.days.single { it.date == day.toString() }
        assertEquals(440, row.sleepMinutes) // 主账号当晚最长
        assertEquals(86, row.sleepScore)    // 主账号没有评分，用另一区补
        assertEquals(30, row.sleepDebtMin)
    }

    @Test
    fun `活动只算主账号且按运动类型汇总`() {
        val report = WeeklyReport.build(
            dailyByAccount = emptyMap(),
            sleepByAccount = emptyMap(),
            activities = listOf(
                activity(today, sport = "running", durationSec = 2400, distanceM = 8000.0, externalId = "r1"),
                activity(today, sport = "running", durationSec = 1800, distanceM = 5000.0, externalId = "r2"),
                activity(today.minusDays(1), sport = "cycling", durationSec = 3600, distanceM = 20000.0, externalId = "c1"),
                // 同一场活动被互传到了另一个区：不能重复计数
                activity(today, accountId = secondary, sport = "running", externalId = "r1-copy"),
            ),
            primaryAccountId = primary,
            today = today,
        )
        assertEquals(3, report.activityCount)
        assertEquals(7800, report.activityDurationSec)
        assertEquals(33.0, report.activityDistanceKm, 0.001)
        assertEquals(2, report.sportBreakdown.size)
        assertEquals("running", report.sportBreakdown.first().sport)
        assertEquals(2, report.sportBreakdown.first().count)
        assertEquals(3600L, report.longestActivity?.durationSec)
        assertEquals("cycling", report.longestActivity?.sport)
    }

    @Test
    fun `平均值只统计有值的日期身体电量取区间`() {
        val report = WeeklyReport.build(
            dailyByAccount = mapOf(
                primary to listOf(
                    daily(today, restingHr = 60, hrvMs = 70, stressAvg = 25, bodyBatteryMin = 20, bodyBatteryMax = 90),
                    daily(today.minusDays(1), restingHr = 0, hrvMs = 0, stressAvg = 0, bodyBatteryMin = 30, bodyBatteryMax = 80),
                ),
            ),
            sleepByAccount = emptyMap(),
            activities = emptyList(),
            primaryAccountId = primary,
            today = today,
        )
        assertEquals(60, report.avgRestingHr)
        assertEquals(70, report.avgHrvMs)
        assertEquals(25, report.avgStressAvg)
        assertEquals(20, report.bodyBatteryMin)
        assertEquals(90, report.bodyBatteryMax)
    }
}
