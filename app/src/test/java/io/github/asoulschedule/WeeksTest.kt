package io.github.asoulschedule

import io.github.asoulschedule.data.Weeks
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeeksTest {

    @Test
    fun mondayOf() {
        // 周六属于本周一
        assertEquals(LocalDate.of(2026, 12, 14), Weeks.mondayOf(LocalDate.of(2026, 12, 19)))
        // 周一本身不变
        assertEquals(LocalDate.of(2026, 12, 14), Weeks.mondayOf(LocalDate.of(2026, 12, 14)))
        // 周日仍属于上一个周一开始的那一周（站点口径：周一为一周起点）
        assertEquals(LocalDate.of(2026, 12, 14), Weeks.mondayOf(LocalDate.of(2026, 12, 20)))
        // 跨年：2027-01-01（周五）回退到 2026-12-28
        assertEquals(LocalDate.of(2026, 12, 28), Weeks.mondayOf(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun label() {
        assertEquals("2026.12.14–12.20", Weeks.label(LocalDate.of(2026, 12, 14)))
        // 跨年周展示完整年份
        assertEquals("2026.12.28–2027.01.03", Weeks.label(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun dayLabel() {
        assertEquals("12月19日 · 周六", Weeks.dayLabel(LocalDate.of(2026, 12, 19)))
    }
}