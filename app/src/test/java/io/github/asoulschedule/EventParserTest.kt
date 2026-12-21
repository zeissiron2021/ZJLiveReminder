package io.github.asoulschedule

import io.github.asoulschedule.data.EventParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EventParserTest {

    private fun loadFixture(name: String): String =
        javaClass.getResourceAsStream("/fixtures/$name")!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun parseWeek20261214() {
        val events = EventParser.parseArray(loadFixture("week_2026-12-14.json"))
        assertEquals(24, events.size)
        // 按北京时间升序
        assertEquals(events, events.sortedBy { it.startBeijing })

        val first = events.first { it.id == "20261214-1100-eileen" }
        assertEquals("乃琳突击", first.title)
        assertEquals(LocalDate.of(2026, 12, 14), first.beijingDate)
        assertEquals("11:00", first.timeLabel) // UTC 03:00 → 北京 11:00
        assertEquals("eileen", first.host)
        assertEquals("突击", first.type)
        assertEquals("1280793573106647063", first.sourceId)
        assertEquals(1, first.recordings.size)
        assertEquals("BV1inC9z6ErK", first.recordings[0].id)
        assertEquals(1797231472L, first.recordings[0].pubdate)

        assertEquals(1, events.count { it.isCancelled })
    }

    @Test
    fun parseMultiWeeks() {
        // 一次请求两周（多个 week= 参数）：2026-12-14 与 2026-12-21 两周一并返回
        val events = EventParser.parseArray(loadFixture("multi_weeks.json"))
        assertEquals(25, events.size)
        assertEquals(1, events.count { it.isCancelled })
        val dates = events.map { it.beijingDate }
        assertEquals(LocalDate.of(2026, 12, 14), dates.min())
        assertTrue(dates.max() >= LocalDate.of(2026, 12, 21))
        assertTrue(dates.max() <= LocalDate.of(2026, 12, 27))
    }

    @Test
    fun parseWeek20261207() {
        val events = EventParser.parseArray(loadFixture("week_2026-12-07.json"))
        assertEquals(25, events.size)
        assertEquals(3, events.count { it.type == "联动" })
        assertEquals(0, events.count { it.isCancelled })
    }

    @Test
    fun invalidEntriesSkipped() {
        // 缺时间/坏时间的条目跳过而不是整体失败
        val arr =
            """[{"id":"x","title":"无时间"},{"id":"y","title":"坏时间","startTime":"not-a-date"},{"id":"ok","title":"正常","startTime":"2026-12-14T03:00:00.000Z"}]"""
        val events = EventParser.parseArray(arr)
        assertEquals(1, events.size)
        assertEquals("ok", events[0].id)
        assertNull(EventParser.parseEvent(null))
    }

    @Test
    fun blankSourceIdBecomesNull() {
        val e = EventParser.parseEvent(
            JSONObject("""{"id":"z","startTime":"2026-12-14T03:00:00.000Z","sourceId":""}""")
        )
        assertNotNull(e)
        assertNull(e?.sourceId)
    }
}