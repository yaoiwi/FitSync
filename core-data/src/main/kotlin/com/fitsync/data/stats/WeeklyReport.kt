package com.fitsync.data.stats

import com.fitsync.data.db.ActivityEntity
import com.fitsync.data.db.DailySummaryEntity
import com.fitsync.data.db.SleepSessionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 周报汇总：最近 7 天（含今天）的自身数据，不做任何环比或对比。
 *
 * 口径与首页一致：
 * - 健康日汇总、睡眠：主账号优先，缺失字段由另一区补齐（避免某一区当天只传了部分字段）；
 * - 活动：只按主账号，两个区各自有独立的活动 ID，同一场运动合并会重复计数。
 *
 * 这是一段纯逻辑，不碰数据库和 Android API，方便直接单测钉住口径。
 */
object WeeklyReport {

    const val DAYS = 7

    data class Day(
        val date: String,
        val steps: Int = 0,
        val sleepMinutes: Int = 0,
        val sleepScore: Int = 0,
        val sleepDebtMin: Int = 0,
        val restingHr: Int = 0,
        val hrvMs: Int = 0,
        val stressAvg: Int = 0,
        val bodyBatteryMin: Int = 0,
        val bodyBatteryMax: Int = 0,
        val distanceKm: Double = 0.0,
        val activities: Int = 0,
    )

    data class SportCount(
        val sport: String,
        val count: Int,
        val distanceKm: Double = 0.0,
        val durationSec: Long = 0,
    )

    data class Highlight(
        val sport: String,
        val distanceM: Double = 0.0,
        val durationSec: Long = 0,
        val calories: Double = 0.0,
        val startTimeMs: Long = 0,
    )

    data class Summary(
        val startDate: String,
        val endDate: String,
        val days: List<Day>,
        val steps: Int = 0,
        val avgSteps: Int = 0,
        val activeDays: Int = 0,
        val sleepMinutesTotal: Int = 0,
        val avgSleepMinutes: Int = 0,
        val avgSleepScore: Int = 0,
        val sleepDebtMin: Int = 0,
        val avgRestingHr: Int = 0,
        val avgHrvMs: Int = 0,
        val avgStressAvg: Int = 0,
        val bodyBatteryMin: Int = 0,
        val bodyBatteryMax: Int = 0,
        val activityCount: Int = 0,
        val activityDurationSec: Long = 0,
        val activityDistanceKm: Double = 0.0,
        val activityCalories: Double = 0.0,
        val elevationGainM: Double = 0.0,
        val sportBreakdown: List<SportCount> = emptyList(),
        val longestActivity: Highlight? = null,
    ) {
        val hasData: Boolean
            get() = days.any {
                it.steps > 0 || it.sleepMinutes > 0 || it.restingHr > 0 ||
                    it.hrvMs > 0 || it.stressAvg > 0 || it.activities > 0
            }
    }

    fun build(
        dailyByAccount: Map<Long, List<DailySummaryEntity>>,
        sleepByAccount: Map<Long, List<SleepSessionEntity>>,
        activities: List<ActivityEntity>,
        primaryAccountId: Long?,
        today: LocalDate = LocalDate.now(),
    ): Summary {
        val dates = (DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val dateSet = dates.map { it.toString() }.toSet()
        val zone = ZoneId.systemDefault()
        val primary = primaryAccountId ?: dailyByAccount.keys.firstOrNull()

        // 主账号优先、缺失字段由另一区补齐，与 FitDataRepositoryImpl.observeMergedLatestDaily 一致
        fun mergedDaily(date: String): DailySummaryEntity? {
            val candidates = dailyByAccount.values.mapNotNull { rows ->
                rows.firstOrNull { it.date == date && it.hasAnyData() }
            }
            if (candidates.isEmpty()) return null
            val p = candidates.firstOrNull { it.accountId == primary } ?: candidates.first()
            val other = candidates.firstOrNull { it.accountId != p.accountId }
                ?: return@mergedDaily p
            return p.copy(
                steps = p.steps.takeIf { it > 0 } ?: other.steps,
                distanceM = p.distanceM.takeIf { it > 0 } ?: other.distanceM,
                floors = p.floors.takeIf { it > 0 } ?: other.floors,
                caloriesActive = p.caloriesActive.takeIf { it > 0 } ?: other.caloriesActive,
                caloriesResting = p.caloriesResting.takeIf { it > 0 } ?: other.caloriesResting,
                standMin = p.standMin.takeIf { it > 0 } ?: other.standMin,
                restingHr = p.restingHr.takeIf { it > 0 } ?: other.restingHr,
                hrvMs = p.hrvMs.takeIf { it > 0 } ?: other.hrvMs,
                respiratoryRate = p.respiratoryRate.takeIf { it > 0 } ?: other.respiratoryRate,
                stressAvg = p.stressAvg.takeIf { it > 0 } ?: other.stressAvg,
                stressMax = p.stressMax.takeIf { it > 0 } ?: other.stressMax,
                bodyBatteryMin = p.bodyBatteryMin.takeIf { it > 0 } ?: other.bodyBatteryMin,
                bodyBatteryMax = p.bodyBatteryMax.takeIf { it > 0 } ?: other.bodyBatteryMax,
                spo2Avg = p.spo2Avg.takeIf { it > 0 } ?: other.spo2Avg,
            )
        }

        // 同一晚可能有多条（午睡/分段），每账号取最长那条，再按主账号优先补齐字段
        fun mergedSleep(date: String): SleepSessionEntity? {
            val bestByAccount = sleepByAccount.mapValues { (_, rows) ->
                rows.filter { dayOf(it.startTimeMs, zone) == date }
                    .maxByOrNull { it.totalSleepMin }
                    ?.takeIf { it.totalSleepMin > 0 }
            }
            val p = bestByAccount[primary]?.takeIf { it.totalSleepMin > 0 }
                ?: bestByAccount.values.firstOrNull { it != null && it.totalSleepMin > 0 }
                ?: return null
            val other = bestByAccount.values.firstOrNull { it != null && it.accountId != p.accountId }
                ?: return p
            return p.copy(
                totalSleepMin = p.totalSleepMin.takeIf { it > 0 } ?: other.totalSleepMin,
                inBedMin = p.inBedMin.takeIf { it > 0 } ?: other.inBedMin,
                sleepScore = p.sleepScore.takeIf { it > 0 } ?: other.sleepScore,
                sleepDebtMin = p.sleepDebtMin.takeIf { it > 0 } ?: other.sleepDebtMin,
                avgHr = p.avgHr.takeIf { it > 0 } ?: other.avgHr,
                avgSpo2 = p.avgSpo2.takeIf { it > 0 } ?: other.avgSpo2,
                avgBreathing = p.avgBreathing.takeIf { it > 0 } ?: other.avgBreathing,
            )
        }

        // 活动只按主账号，与首页 Dashboard 一致
        val weekActivities = activities.filter { it.accountId == primary && dayOf(it.startTimeMs, zone) in dateSet }
        val countByDate = weekActivities.groupBy { dayOf(it.startTimeMs, zone) }
            .mapValues { (_, list) -> list.size }

        val days = dates.map { date ->
            val key = date.toString()
            val d = mergedDaily(key)
            val s = mergedSleep(key)
            Day(
                date = key,
                steps = d?.steps ?: 0,
                sleepMinutes = s?.totalSleepMin ?: 0,
                sleepScore = s?.sleepScore ?: 0,
                sleepDebtMin = (s?.sleepDebtMin ?: 0).coerceAtLeast(0),
                restingHr = d?.restingHr ?: 0,
                hrvMs = d?.hrvMs ?: 0,
                stressAvg = d?.stressAvg ?: 0,
                bodyBatteryMin = d?.bodyBatteryMin ?: 0,
                bodyBatteryMax = d?.bodyBatteryMax ?: 0,
                distanceKm = weekActivities.filter { dayOf(it.startTimeMs, zone) == key }
                    .sumOf { it.distanceM } / 1000.0,
                activities = countByDate[key] ?: 0,
            )
        }

        val sportBreakdown = weekActivities
            .groupBy { it.sport }
            .map { (sport, list) ->
                SportCount(
                    sport = sport,
                    count = list.size,
                    distanceKm = list.sumOf { it.distanceM } / 1000.0,
                    durationSec = list.sumOf { it.durationSec },
                )
            }
            .sortedByDescending { it.count }

        val longest = weekActivities.maxByOrNull { it.durationSec }?.let {
            Highlight(
                sport = it.sport,
                distanceM = it.distanceM,
                durationSec = it.durationSec,
                calories = it.calories,
                startTimeMs = it.startTimeMs,
            )
        }

        return Summary(
            startDate = dates.first().toString(),
            endDate = dates.last().toString(),
            days = days,
            steps = days.sumOf { it.steps },
            avgSteps = avgOf(days.map { it.steps }),
            activeDays = days.count { it.steps > 0 || it.activities > 0 },
            sleepMinutesTotal = days.sumOf { it.sleepMinutes },
            avgSleepMinutes = avgOf(days.map { it.sleepMinutes }),
            avgSleepScore = avgOf(days.map { it.sleepScore }),
            sleepDebtMin = days.sumOf { it.sleepDebtMin },
            avgRestingHr = avgOf(days.map { it.restingHr }),
            avgHrvMs = avgOf(days.map { it.hrvMs }),
            avgStressAvg = avgOf(days.map { it.stressAvg }),
            bodyBatteryMin = days.map { it.bodyBatteryMin }.filter { it > 0 }.minOrNull() ?: 0,
            bodyBatteryMax = days.map { it.bodyBatteryMax }.maxOrNull() ?: 0,
            activityCount = weekActivities.size,
            activityDurationSec = weekActivities.sumOf { it.durationSec },
            activityDistanceKm = weekActivities.sumOf { it.distanceM } / 1000.0,
            activityCalories = weekActivities.sumOf { it.calories },
            elevationGainM = weekActivities.sumOf { it.elevationGainM },
            sportBreakdown = sportBreakdown,
            longestActivity = longest,
        )
    }

    private fun avgOf(values: List<Int>): Int {
        val valid = values.filter { it > 0 }
        return if (valid.isEmpty()) 0 else valid.average().toInt()
    }

    private fun dayOf(epochMs: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()

    private fun DailySummaryEntity.hasAnyData(): Boolean =
        steps > 0 || distanceM > 0 || floors > 0 || caloriesActive > 0 || caloriesResting > 0 ||
            standMin > 0 || restingHr > 0 || hrvMs > 0 || respiratoryRate > 0 ||
            stressAvg > 0 || stressMax > 0 || bodyBatteryMin > 0 || bodyBatteryMax > 0 || spo2Avg > 0
}
