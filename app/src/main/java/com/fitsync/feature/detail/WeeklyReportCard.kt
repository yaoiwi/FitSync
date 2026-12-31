package com.fitsync.feature.detail

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.core.content.FileProvider
import com.fitsync.data.stats.WeeklyReport
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 周报长图。
 *
 * 和 [ShareCard] 一样用原生 Canvas 画固定尺寸 PNG，不依赖 Compose 截图：
 * 分享图可能被系统裁剪或缩放，固定 1080×1350 最稳，深浅主题也不影响配色。
 */
object WeeklyReportCard {

    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    fun share(context: Context, summary: WeeklyReport.Summary) {
        runCatching {
            val bitmap = render(summary)
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(dir, "fitsync-weekly-${summary.endDate}.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(send, "分享周报").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Toast.makeText(context, "生成周报图失败：${it.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun render(summary: WeeklyReport.Summary): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawRect(
            0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, HEIGHT.toFloat(),
                    intArrayOf(0xFF0E1116.toInt(), 0xFF1B2533.toInt()),
                    null,
                    Shader.TileMode.CLAMP,
                )
            },
        )

        val primary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val secondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF9AA4B2.toInt()
        }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6AA9FF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val hairline = Paint().apply { color = 0x33FFFFFF }
        val bar = Paint().apply { color = 0xFF6AA9FF.toInt() }
        val barEmpty = Paint().apply { color = 0x22FFFFFF }

        val fmt = DateTimeFormatter.ofPattern("M 月 d 日")
        val start = LocalDate.parse(summary.startDate).format(fmt)
        val end = LocalDate.parse(summary.endDate).format(fmt)

        primary.textSize = 36f
        canvas.drawText("FitSync", 80f, 120f, primary)
        secondary.textSize = 28f
        canvas.drawText("本周总结", 80f, 168f, secondary)
        secondary.textSize = 24f
        canvas.drawText("$start — $end", WIDTH - 80f - secondary.measureText("$start — $end"), 120f, secondary)

        // 主数字：本周步数
        val stepsText = "%,d".format(summary.steps)
        primary.textSize = 132f
        canvas.drawText(stepsText, 80f, 330f, primary)
        secondary.textSize = 32f
        canvas.drawText("步", 80f + primary.measureText(stepsText) + 16f, 330f, secondary)
        secondary.textSize = 26f
        canvas.drawText(
            "日均 ${if (summary.avgSteps > 0) "%,d".format(summary.avgSteps) else "—"} · 有记录 ${summary.activeDays} 天",
            80f, 386f, secondary,
        )

        canvas.drawRect(80f, 430f, WIDTH - 80f, 432f, hairline)

        // 2×2 核心指标
        val metrics = listOf(
            "日均睡眠" to formatMin(summary.avgSleepMinutes),
            "运动次数" to "${summary.activityCount} 次",
            "运动距离" to if (summary.activityDistanceKm > 0) "%.1f km".format(summary.activityDistanceKm) else "—",
            "日均静息心率" to if (summary.avgRestingHr > 0) "${summary.avgRestingHr} bpm" else "—",
        )
        metrics.forEachIndexed { index, (label, value) ->
            val x = if (index % 2 == 0) 80f else 580f
            val y = if (index < 2) 540f else 700f
            secondary.textSize = 26f
            canvas.drawText(label, x, y - 52f, secondary)
            primary.textSize = 54f
            canvas.drawText(value, x, y, primary)
        }

        canvas.drawRect(80f, 760f, WIDTH - 80f, 762f, hairline)

        // 恢复与健康
        secondary.textSize = 26f
        canvas.drawText("睡眠与恢复", 80f, 825f, secondary)
        val health = listOf(
            "睡眠评分" to if (summary.avgSleepScore > 0) "${summary.avgSleepScore}" else "—",
            "累计睡眠债" to if (summary.sleepDebtMin > 0) formatMin(summary.sleepDebtMin) else "—",
            "HRV" to if (summary.avgHrvMs > 0) "${summary.avgHrvMs} ms" else "—",
            "压力均值" to if (summary.avgStressAvg > 0) "${summary.avgStressAvg}" else "—",
        )
        health.forEachIndexed { index, (label, value) ->
            val x = if (index % 2 == 0) 80f else 580f
            val y = if (index < 2) 910f else 990f
            secondary.textSize = 24f
            canvas.drawText(label, x, y - 40f, secondary)
            primary.textSize = 44f
            canvas.drawText(value, x, y, primary)
        }

        canvas.drawRect(80f, 1040f, WIDTH - 80f, 1042f, hairline)

        // 七天步数条
        secondary.textSize = 24f
        canvas.drawText("最近 7 天步数", 80f, 1100f, secondary)
        val maxSteps = summary.days.maxOfOrNull { it.steps }?.coerceAtLeast(1) ?: 1
        val slot = (WIDTH - 160f) / summary.days.size
        summary.days.forEachIndexed { index, day ->
            val x = 80f + index * slot
            val h = 120f * day.steps / maxSteps
            canvas.drawRect(x + 12f, 1260f - h, x + slot - 12f, 1260f, if (day.steps > 0) bar else barEmpty)
            val label = day.date.takeLast(2)
            accent.textSize = 20f
            canvas.drawText(label, x + 12f, 1300f, accent)
        }

        secondary.textSize = 22f
        canvas.drawText("由 FitSync 生成 · 与首页同口径", 80f, 1332f, secondary)

        return bitmap
    }

    private fun formatMin(minutes: Int): String =
        if (minutes <= 0) "—" else "${minutes / 60}h${minutes % 60}m"
}
