package io.github.asoulschedule

import io.github.asoulschedule.monitor.MonitorPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** 直播监控调度决策单测：10 分钟对齐、20 分钟提速窗口、跨天落点、开播跳变去重。 */
class MonitorPolicyTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ms(ldt: LocalDateTime): Long = ldt.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun alignsToTenMinuteTicksFromMidnight() {
        // 00:03 → 00:10（以 0 点为基准的下一个 10 分钟刻度）
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 23, 0, 10)),
            MonitorPolicy.nextPollEpochMs(ms(LocalDateTime.of(2026, 12, 23, 0, 3)), emptyList(), zone)
        )
        // 整点命中也推到下一个刻度
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 23, 20, 10)),
            MonitorPolicy.nextPollEpochMs(ms(LocalDateTime.of(2026, 12, 23, 20, 0, 0)), emptyList(), zone)
        )
    }

    @Test
    fun rollsOverToNextMidnight() {
        // 23:57 之后没有当日刻度 → 次日 00:00
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 24, 0, 0)),
            MonitorPolicy.nextPollEpochMs(ms(LocalDateTime.of(2026, 12, 23, 23, 57)), emptyList(), zone)
        )
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 24, 0, 0)),
            MonitorPolicy.nextMidnightEpochMs(ms(LocalDateTime.of(2026, 12, 23, 15, 0)), zone)
        )
    }

    @Test
    fun speedsUpWithinTwentyMinutesBeforeEvent() {
        // 距 20:30 日程还有 15 分钟（≤20）→ +5 分钟
        val start = LocalDateTime.of(2026, 12, 23, 20, 30)
        val now = ms(LocalDateTime.of(2026, 12, 23, 20, 15))
        assertEquals(now + 5 * 60_000L, MonitorPolicy.nextPollEpochMs(now, listOf(start), zone))
    }

    @Test
    fun boundaryExactlyTwentyMinutesBeforeStillSpeedsUp() {
        // 恰好 20 分钟 → 仍算窗口内
        val start = LocalDateTime.of(2026, 12, 23, 20, 30)
        val now = ms(LocalDateTime.of(2026, 12, 23, 20, 10))
        assertEquals(now + 5 * 60_000L, MonitorPolicy.nextPollEpochMs(now, listOf(start), zone))
    }

    @Test
    fun normalRhythmOutsideWindow() {
        val start = LocalDateTime.of(2026, 12, 23, 20, 30)
        // 距日程 25 分钟（>20）→ 正常 10 分钟对齐
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 23, 20, 10)),
            MonitorPolicy.nextPollEpochMs(ms(LocalDateTime.of(2026, 12, 23, 20, 5)), listOf(start), zone)
        )
        // 日程已开始 → 回到 10 分钟对齐
        assertEquals(
            ms(LocalDateTime.of(2026, 12, 23, 20, 40)),
            MonitorPolicy.nextPollEpochMs(ms(LocalDateTime.of(2026, 12, 23, 20, 31)), listOf(start), zone)
        )
    }

    @Test
    fun usesNearestUpcomingEvent() {
        // 两场日程：一场已开始、一场 10 分钟后 → 按最近未开始者提速
        val now = ms(LocalDateTime.of(2026, 12, 23, 20, 50))
        val starts = listOf(
            LocalDateTime.of(2026, 12, 23, 20, 30),
            LocalDateTime.of(2026, 12, 23, 21, 0)
        )
        assertEquals(now + 5 * 60_000L, MonitorPolicy.nextPollEpochMs(now, starts, zone))
    }

    @Test
    fun newlyLiveDetectsTransitionsOnly() {
        // false→true：通知
        assertEquals(
            setOf("diana"),
            MonitorPolicy.newlyLive(mapOf("diana" to false), mapOf("diana" to true))
        )
        // prev 缺失视为未开播：首次查到已开播也通知
        assertEquals(
            setOf("diana"),
            MonitorPolicy.newlyLive(emptyMap(), mapOf("diana" to true))
        )
        // true→true / true→false / false→false：不通知
        assertTrue(MonitorPolicy.newlyLive(mapOf("diana" to true), mapOf("diana" to true)).isEmpty())
        assertTrue(MonitorPolicy.newlyLive(mapOf("diana" to true), mapOf("diana" to false)).isEmpty())
        assertTrue(MonitorPolicy.newlyLive(mapOf("diana" to false), mapOf("diana" to false)).isEmpty())
    }
}