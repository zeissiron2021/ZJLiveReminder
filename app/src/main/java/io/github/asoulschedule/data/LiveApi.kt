package io.github.asoulschedule.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 直播间推流状态。liveStatus：0 未开播 / 1 直播中（推流）/ 2 轮播中（回放循环，非推流）。 */
data class LiveStatus(
    val memberId: String,
    val roomId: Long,
    val title: String,
    val liveStatus: Int,
    val online: Int,
    val liveTime: Long
) {
    val isLive: Boolean get() = liveStatus == 1
}

/**
 * B站直播房间状态批量接口（无需登录态/WBI 签名，已实测）：
 *   GET https://api.live.bilibili.com/room/v1/Room/get_status_info_by_uids?uids[]=...
 * 仅用于前台轮询当日有日程的成员直播间。
 */
object LiveApi {
    private const val BASE = "https://api.live.bilibili.com/room/v1/Room/get_status_info_by_uids"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val REFERER = "https://live.bilibili.com/"

    /** 抓取指定成员的推流状态，返回以成员 id 为键的映射；失败抛 ScheduleException。 */
    @Throws(ScheduleException::class)
    fun fetch(memberIds: Collection<String>): Map<String, LiveStatus> {
        val members = Member.values().filter { it.id in memberIds }
        if (members.isEmpty()) return emptyMap()
        val uids = members.joinToString("&") { "uids[]=${it.uid}" }
        val conn = (URL("$BASE?$uids").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", REFERER)
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw ScheduleException("直播状态接口返回异常（HTTP $code），请稍后重试。")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parse(text)
        } catch (e: ScheduleException) {
            throw e
        } catch (e: Exception) {
            throw ScheduleException("直播状态获取失败（${e.message ?: e.javaClass.simpleName}）", e)
        } finally {
            conn.disconnect()
        }
    }

    /** 解析批量状态响应；无法映射到成员的 uid 直接跳过。 */
    fun parse(json: String): Map<String, LiveStatus> {
        val root = JSONObject(json)
        if (root.optInt("code", -1) != 0) {
            throw ScheduleException("直播状态接口返回失败（code=${root.optInt("code")}）")
        }
        val data = root.optJSONObject("data") ?: return emptyMap()
        val out = HashMap<String, LiveStatus>()
        val keys = data.keys()
        while (keys.hasNext()) {
            val uidStr = keys.next()
            val o = data.optJSONObject(uidStr) ?: continue
            val member = Member.values().firstOrNull { it.uid.toString() == uidStr } ?: continue
            out[member.id] = LiveStatus(
                memberId = member.id,
                roomId = o.optLong("room_id", member.roomId),
                title = o.optString("title", ""),
                liveStatus = o.optInt("live_status", 0),
                online = o.optInt("online", 0),
                liveTime = o.optLong("live_time", 0L)
            )
        }
        return out
    }
}