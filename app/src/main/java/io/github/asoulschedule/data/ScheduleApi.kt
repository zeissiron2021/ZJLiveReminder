package io.github.asoulschedule.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

class ScheduleException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * asoul.love 日程接口：
 *   GET https://asoul.love/api/calendar-week?week=<周一日期>&timeZone=Asia/Shanghai
 * week 参数必须为周一（其他日期返回 400）；返回扁平 JSON 数组。
 */
object ScheduleApi {
    private const val BASE = "https://asoul.love/api/calendar-week"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /** 抓取并返回原始 JSON 文本（供缓存）；失败抛 ScheduleException（消息面向用户）。 */
    @Throws(ScheduleException::class)
    fun fetchWeekRaw(monday: LocalDate): String {
        val tz = URLEncoder.encode("Asia/Shanghai", "UTF-8")
        val url = "$BASE?week=$monday&timeZone=$tz"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw ScheduleException(
                    if (code == HttpURLConnection.HTTP_BAD_REQUEST) {
                        "服务器拒绝了请求（HTTP 400），该周暂无数据或日期参数不受支持。"
                    } else {
                        "服务器返回异常状态（HTTP $code），请稍后重试。"
                    }
                )
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            // Cloudflare 拦截等场景会返回 HTML，这里做内容校验
            if (!text.trimStart().startsWith("[")) {
                throw ScheduleException("返回内容不是日程数据（可能被网络服务拦截），请稍后重试。")
            }
            return text
        } catch (e: ScheduleException) {
            throw e
        } catch (e: Exception) {
            throw ScheduleException("网络连接失败，请检查网络后重试（${e.message ?: e.javaClass.simpleName}）", e)
        } finally {
            conn.disconnect()
        }
    }
}

/** 每周原始 JSON + 抓取时间戳的本地缓存（filesDir，仅前台读写）。 */
object WeekCache {
    private fun jsonFile(ctx: android.content.Context, monday: LocalDate) =
        File(ctx.filesDir, "week_${monday}.json")

    private fun timeFile(ctx: android.content.Context, monday: LocalDate) =
        File(ctx.filesDir, "week_${monday}.time")

    fun save(ctx: android.content.Context, monday: LocalDate, rawJson: String) {
        runCatching {
            jsonFile(ctx, monday).writeText(rawJson)
            timeFile(ctx, monday).writeText(System.currentTimeMillis().toString())
        }
    }

    fun load(ctx: android.content.Context, monday: LocalDate): String? =
        runCatching { jsonFile(ctx, monday).takeIf { it.exists() }?.readText() }.getOrNull()

    fun fetchedAt(ctx: android.content.Context, monday: LocalDate): Long? =
        runCatching { timeFile(ctx, monday).readText().trim().toLongOrNull() }.getOrNull()
}

/** 进程级内存缓存：屏幕旋转/周来回切换时避免重复抓取。 */
object ScheduleRepository {
    data class WeekSnapshot(
        val monday: LocalDate,
        val rawJson: String,
        val events: List<CalendarEvent>,
        val fetchedAt: Long,
        val fromNetwork: Boolean
    )

    private val memory = java.util.concurrent.ConcurrentHashMap<LocalDate, WeekSnapshot>()

    fun get(monday: LocalDate): WeekSnapshot? = memory[monday]

    fun put(snapshot: WeekSnapshot) {
        memory[snapshot.monday] = snapshot
    }
}