package com.Yunmeng.love.core.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 写作统计的日期口径。
 *
 * 统一按设备本地时区取自然日，键格式 yyyy-MM-dd，与 writing_stats.dateKey 对齐。
 */
object WritingDay {

    private val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun keyOf(timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        LocalDate.ofInstant(Instant.ofEpochMilli(timestamp), zone).format(FORMATTER)

    fun todayKey(zone: ZoneId = ZoneId.systemDefault()): String =
        LocalDate.now(zone).format(FORMATTER)

    /** 返回最近 [count] 天的日期键，按时间升序排列，末位是今天。 */
    fun recentKeys(count: Int, zone: ZoneId = ZoneId.systemDefault()): List<String> {
        if (count <= 0) return emptyList()
        val today = LocalDate.now(zone)
        return (count - 1 downTo 0).map { offset -> today.minusDays(offset.toLong()).format(FORMATTER) }
    }

    /** 只保留月日，用于横轴标签。 */
    fun shortLabel(dateKey: String): String =
        if (dateKey.length >= 10) dateKey.substring(5) else dateKey
}
