package io.github.asoulschedule.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** 站点成员（asoul.love 使用的内部 id）+ B站直播间号/主播 uid（经多源核对）。 */
enum class Member(val id: String, val cn: String, val roomId: Long, val uid: Long) {
    BELLA("bella", "贝拉", 22632424L, 672353429L),
    DIANA("diana", "嘉然", 22637261L, 672328094L),
    EILEEN("eileen", "乃琳", 22625027L, 672342685L),
    FIONA("fiona", "心宜", 30849777L, 3537115310721181L),
    GLADYS("gladys", "思诺", 30858592L, 3537115310721781L);

    companion object {
        fun fromId(id: String?): Member? = values().firstOrNull { it.id == id }
    }
}

/** 直播回放（bilibili）。 */
data class Recording(
    val id: String,          // BV 号
    val title: String,
    val pubdate: Long,       // unix 秒
    val memberId: String
)

/** 一条日程（字段与 /api/calendar-week 返回一致，startTime 已转北京时间）。 */
data class CalendarEvent(
    val id: String,
    val title: String,
    val description: String,
    val type: String,            // 节目/日常/突击/2D/联动…
    val format: String,          // live…
    val startTimeUtc: String,    // 原始 UTC ISO-8601
    val startBeijing: LocalDateTime,
    val host: String,
    val performers: List<String>,
    val status: String,          // published/cancelled
    val source: String,          // reservation/asoul_official/zhijiang
    val sourceId: String?,
    val recordings: List<Recording>
) {
    val isCancelled: Boolean get() = status == "cancelled"
    val beijingDate: LocalDate get() = startBeijing.toLocalDate()

    /** 北京时间 HH:mm */
    val timeLabel: String
        get() = String.format(java.util.Locale.ROOT, "%02d:%02d", startBeijing.hour, startBeijing.minute)
}

/** /api/calendar-week JSON 解析。 */
object EventParser {
    val ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 解析事件数组；单条解析失败（时间非法等）时跳过该条而不是整体失败。 */
    fun parseArray(json: String): List<CalendarEvent> {
        val arr = JSONArray(json)
        val out = ArrayList<CalendarEvent>(arr.length())
        for (i in 0 until arr.length()) {
            parseEvent(arr.optJSONObject(i))?.let { out.add(it) }
        }
        return out.sortedBy { it.startBeijing }
    }

    fun parseEvent(o: JSONObject?): CalendarEvent? {
        if (o == null) return null
        val startUtc = o.optString("startTime", "")
        val startBeijing = try {
            OffsetDateTime.parse(startUtc).atZoneSameInstant(ZONE).toLocalDateTime()
        } catch (e: Exception) {
            return null // 时间缺失/非法的条目无法排期，跳过
        }
        val recordings = mutableListOf<Recording>()
        (o.optJSONArray("recordings") ?: JSONArray()).let { arr ->
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                recordings.add(
                    Recording(
                        id = r.optString("id", ""),
                        title = r.optString("title", ""),
                        pubdate = r.optLong("pubdate", 0L),
                        memberId = r.optString("memberId", "")
                    )
                )
            }
        }
        val performers = mutableListOf<String>()
        (o.optJSONArray("performers") ?: JSONArray()).let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { performers.add(it) }
            }
        }
        return CalendarEvent(
            id = o.optString("id", ""),
            title = o.optString("title", ""),
            description = o.optString("description", ""),
            type = o.optString("type", ""),
            format = o.optString("format", ""),
            startTimeUtc = startUtc,
            startBeijing = startBeijing,
            host = o.optString("host", ""),
            performers = performers,
            status = o.optString("status", "published"),
            source = o.optString("source", ""),
            sourceId = if (o.isNull("sourceId")) null else o.optString("sourceId", "").takeIf { it.isNotBlank() },
            recordings = recordings
        )
    }
}