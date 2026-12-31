package com.fitsync.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fitsync.data.stats.WeeklyReport
import com.fitsync.feature.home.HomeViewModel
import com.fitsync.ui.components.MiuixCard
import com.fitsync.ui.components.MiuixDivider
import com.fitsync.ui.components.MiuixRow
import com.fitsync.ui.components.MiuixSectionTitle
import com.fitsync.ui.components.formatDuration
import com.fitsync.ui.components.formatDurationSeconds
import com.fitsync.ui.components.sportLabel
import com.fitsync.ui.theme.MiuiGreen
import com.fitsync.ui.theme.MiuiText1
import com.fitsync.ui.theme.MiuixPrimary
import com.fitsync.ui.theme.MiuixSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import top.yukonga.miuix.kmp.basic.Text

/**
 * 周报：最近 7 天自身的数据汇总，不做环比。
 *
 * 概览页的 WeekCard 只给了四项数字，点进来能看睡眠、心率与恢复、运动构成和逐日明细；
 * 口径沿用首页（健康主账号优先、缺失另一区补齐；活动只按主账号），页面里写明。
 */
@Composable
fun WeeklyReportScreen(
    onBack: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val summary by viewModel.weeklyReport.collectAsState()
    val context = LocalContext.current
    WeeklyReportContent(
        summary = summary,
        onBack = onBack,
        onShare = { WeeklyReportCard.share(context, summary) },
    )
}

/** 纯展示层：不依赖 ViewModel，方便 Robolectric 直接渲染各种状态。 */
@Composable
internal fun WeeklyReportContent(
    summary: WeeklyReport.Summary,
    onBack: () -> Unit,
    onShare: () -> Unit = {},
) {
    val fmt = DateTimeFormatter.ofPattern("M 月 d 日")
    val range = runCatching {
        "${LocalDate.parse(summary.startDate).format(fmt)} - ${LocalDate.parse(summary.endDate).format(fmt)}"
    }.getOrDefault("最近 7 天")

    DataActionPage(
        title = "周报",
        subtitle = range,
        onBack = onBack,
        actions = {
            Text(
                text = "分享",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onShare() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        },
    ) {
        if (!summary.hasData) {
            item {
                MiuixSectionTitle("本周")
                MiuixCard {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Text("本周还没有数据", fontSize = 15.sp, color = MiuiText1)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "回到概览页下拉同步一次，或点「补齐历史记录」把更早的数据下载下来。",
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = MiuixSummary,
                        )
                    }
                }
            }
        }

        item {
            MiuixSectionTitle("步数")
            MiuixCard {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text(
                        text = if (summary.steps > 0) "%,d".format(summary.steps) else "—",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuiText1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "最近 7 天累计步数",
                        fontSize = 12.sp,
                        color = MiuixSummary,
                    )
                    Spacer(Modifier.height(14.dp))
                    StatRow(
                        items = listOf(
                            "日均步数" to if (summary.avgSteps > 0) "%,d".format(summary.avgSteps) else "—",
                            "有记录天数" to "${summary.activeDays} 天",
                        ),
                    )
                }
            }
        }

        item {
            MiuixSectionTitle("睡眠")
            MiuixCard {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text(
                        text = if (summary.avgSleepMinutes > 0) formatDuration(summary.avgSleepMinutes) else "—",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuiText1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("有睡眠记录日的日均时长", fontSize = 12.sp, color = MiuixSummary)
                    Spacer(Modifier.height(14.dp))
                    StatRow(
                        items = listOf(
                            "累计睡眠" to formatDuration(summary.sleepMinutesTotal),
                            "平均评分" to if (summary.avgSleepScore > 0) "${summary.avgSleepScore}" else "—",
                            "累计睡眠债" to if (summary.sleepDebtMin > 0) formatDuration(summary.sleepDebtMin) else "—",
                        ),
                    )
                    if (summary.days.any { it.sleepMinutes > 0 }) {
                        Spacer(Modifier.height(14.dp))
                        BarStrip(
                            values = summary.days.map { it.sleepMinutes.toDouble() },
                            labels = summary.days.map { it.date.takeLast(2) },
                            color = MiuiGreen,
                        )
                    }
                }
            }
        }

        item {
            MiuixSectionTitle("心率与恢复")
            MiuixCard {
                val battery = when {
                    summary.bodyBatteryMin > 0 && summary.bodyBatteryMax > 0 ->
                        "${summary.bodyBatteryMin} - ${summary.bodyBatteryMax}"
                    summary.bodyBatteryMax > 0 -> "${summary.bodyBatteryMax}"
                    else -> "—"
                }
                MiuixRow(
                    title = "日均静息心率",
                    trailing = {
                        Text(
                            if (summary.avgRestingHr > 0) "${summary.avgRestingHr} bpm" else "—",
                            fontSize = 15.sp,
                            color = MiuixSummary,
                        )
                    },
                )
                MiuixDivider(startIndent = 72)
                MiuixRow(
                    title = "日均 HRV",
                    trailing = {
                        Text(
                            if (summary.avgHrvMs > 0) "${summary.avgHrvMs} ms" else "—",
                            fontSize = 15.sp,
                            color = MiuixSummary,
                        )
                    },
                )
                MiuixDivider(startIndent = 72)
                MiuixRow(
                    title = "日均压力",
                    trailing = {
                        Text(
                            if (summary.avgStressAvg > 0) "${summary.avgStressAvg}" else "—",
                            fontSize = 15.sp,
                            color = MiuixSummary,
                        )
                    },
                )
                MiuixDivider(startIndent = 72)
                MiuixRow(
                    title = "身体电量区间",
                    trailing = {
                        Text(battery, fontSize = 15.sp, color = MiuixSummary)
                    },
                )
            }
        }

        item {
            MiuixSectionTitle("运动")
            MiuixCard {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    StatRow(
                        items = listOf(
                            "次数" to "${summary.activityCount} 次",
                            "总时长" to formatDurationSeconds(summary.activityDurationSec),
                            "总距离" to if (summary.activityDistanceKm > 0) "%.1f km".format(summary.activityDistanceKm) else "—",
                            "总爬升" to if (summary.elevationGainM > 0) "%.0f m".format(summary.elevationGainM) else "—",
                        ),
                    )
                    if (summary.sportBreakdown.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        MiuixDivider(startIndent = 0)
                        summary.sportBreakdown.forEach { row ->
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(sportLabel(row.sport), fontSize = 13.sp, color = MiuiText1)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${row.count} 次",
                                    fontSize = 12.sp,
                                    color = MiuixSummary,
                                    modifier = Modifier.weight(1f),
                                )
                                val detail = buildList {
                                    if (row.distanceKm > 0) add("%.1f km".format(row.distanceKm))
                                    if (row.durationSec > 0) add(formatDurationSeconds(row.durationSec))
                                }.joinToString(" · ")
                                Text(detail, fontSize = 12.sp, color = MiuixSummary)
                            }
                        }
                    }
                    val longest = summary.longestActivity
                    if (longest != null) {
                        Spacer(Modifier.height(12.dp))
                        MiuixDivider(startIndent = 0)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "最长一场：${sportLabel(longest.sport)} " +
                                formatDurationSeconds(longest.durationSec) +
                                if (longest.distanceM > 0) " · %.1f km".format(longest.distanceM / 1000.0) else "",
                            fontSize = 12.sp,
                            color = MiuixSummary,
                        )
                    }
                }
            }
        }

        item {
            MiuixSectionTitle("七日明细")
            MiuixCard(modifier = Modifier.testTag("weekly-days")) {
                summary.days.forEachIndexed { index, day ->
                    if (index > 0) MiuixDivider(startIndent = 18)
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = day.date,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuiText1,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (day.steps > 0) "%,d 步".format(day.steps) else "— 步",
                                fontSize = 13.sp,
                                color = MiuiText1,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        val parts = buildList {
                            if (day.sleepMinutes > 0) add("睡眠 ${formatDuration(day.sleepMinutes)}")
                            if (day.activities > 0) add("${day.activities} 场运动")
                            if (day.restingHr > 0) add("静息 ${day.restingHr}")
                            if (day.hrvMs > 0) add("HRV ${day.hrvMs}")
                        }.joinToString(" · ")
                        Text(
                            text = parts.ifEmpty { "当天没有记录" },
                            fontSize = 11.5.sp,
                            color = MiuixSummary,
                        )
                    }
                }
            }
        }

        item {
            MiuixSectionTitle("统计口径")
            MiuixCard {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Text(
                        text = "与首页同口径：健康数据以主账号为准，缺失字段由另一区补齐；" +
                            "运动活动只统计主账号，避免两区互传后重复计数。这里只展示最近 7 天本身的数据。",
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = MiuixSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatRow(items: List<Pair<String, String>>) {
    Column {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pair.forEach { (label, value) ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontSize = 11.5.sp, color = MiuixSummary)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            value,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MiuiText1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun BarStrip(
    values: List<Double>,
    labels: List<String>,
    color: androidx.compose.ui.graphics.Color,
) {
    val max = values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { index, v ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .height(56.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Spacer(
                        Modifier
                            .width(14.dp)
                            .height((56.0 * (v / max)).toInt().coerceAtLeast(2).dp)
                            .background(color, RoundedCornerShape(4.dp)),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(labels.getOrNull(index) ?: "", fontSize = 10.sp, color = MiuixSummary)
            }
        }
    }
}
