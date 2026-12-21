package io.github.asoulschedule.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** 周计算与展示标签。站点以周一为一周起点，接口 week 参数只接受周一日期。 */
object Weeks {
    val ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

    private val WEEK_CN = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** 周范围标签，如 “2026.12.14–12.20”；跨年时 “2026.12.28–2027.01.03”。 */
    fun label(monday: LocalDate): String {
        val sunday = monday.plusDays(6)
        return if (monday.year == sunday.year) {
            String.format(
                Locale.ROOT, "%d.%02d.%02d–%02d.%02d",
                monday.year, monday.monthValue, monday.dayOfMonth,
                sunday.monthValue, sunday.dayOfMonth
            )
        } else {
            String.format(
                Locale.ROOT, "%d.%02d.%02d–%d.%02d.%02d",
                monday.year, monday.monthValue, monday.dayOfMonth,
                sunday.year, sunday.monthValue, sunday.dayOfMonth
            )
        }
    }

    /** 日分组表头，如 “12月19日 · 周六”。 */
    fun dayLabel(date: LocalDate): String =
        "${date.monthValue}月${date.dayOfMonth}日 · ${WEEK_CN[date.dayOfWeek.value - 1]}"
}