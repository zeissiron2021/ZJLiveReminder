package io.github.asoulschedule.monitor

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 直播监控的纯逻辑决策：轮询节奏、开播跳变、次日落点。
 * 不依赖 Android API，可直接单测（见 MonitorPolicyTest）。
 */
object MonitorPolicy {

    /** 基准轮询间隔：10 分钟 */
    const val POLL_NORMAL_MS = 10 * 60_000L

    /** 距最近未开始日程 ≤20 分钟时的提速间隔：5 分钟 */
    const val POLL_NEAR_MS = 5 * 60_000L

    /** 提速窗口：日程开始前 20 分钟 */
    const val NEAR_WINDOW_MS = 20 * 60_000L

    /**
     * 计算下一次轮询时刻（epoch 毫秒）：
     * - 存在未开始日程且当前处于其前 20 分钟窗口内 → now + 5 分钟；
     * - 否则对齐到「自当日 0 点起的下一个 10 分钟整点」（跨天则落到次日 00:00），
     *   保证「以每日 0 点为基准、每 10 分钟一次」的节奏。
     */
    fun nextPollEpochMs(nowEpochMs: Long, upcomingStarts: List<LocalDateTime>, zone: ZoneId): Long {
        val now = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDateTime()
        val nearest = upcomingStarts.filter { it.isAfter(now) }.minOrNull()
        if (nearest != null) {
            val diffMs = Duration.between(now, nearest).toMillis()
            if (diffMs in 1..NEAR_WINDOW_MS) return nowEpochMs + POLL_NEAR_MS
        }
        return nextAlignedTickEpochMs(nowEpochMs, zone)
    }

    /** 当日 0 点起的下一个 10 分钟整点（严格晚于 now）；跨天落到次日 00:00。 */
    fun nextAlignedTickEpochMs(nowEpochMs: Long, zone: ZoneId): Long {
        val zdt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
        val secsOfDay = zdt.toLocalTime().let { it.hour * 3600L + it.minute * 60L + it.second }
        val nextSlotSecs = (secsOfDay / 600L + 1L) * 600L
        val midnightMs = zdt.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        return if (nextSlotSecs < 86_400L) {
            midnightMs + nextSlotSecs * 1000L
        } else {
            // 跨天：次日 00:00（Asia/Shanghai 无夏令时，直接按日历日推进）
            zdt.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        }
    }

    /** 次日 0 点（北京时间）：当日无日程时直接睡到这里，不发任何网络请求。 */
    fun nextMidnightEpochMs(nowEpochMs: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
            .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** 从「未开播 → 开播」跳变的成员 id（prev 缺失视为未开播）；通知去重的核心。 */
    fun newlyLive(prev: Map<String, Boolean>, now: Map<String, Boolean>): Set<String> =
        now.filterValues { it }.keys.filter { prev[it] != true }.toSet()
}