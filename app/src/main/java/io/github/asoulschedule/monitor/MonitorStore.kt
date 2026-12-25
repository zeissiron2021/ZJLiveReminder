package io.github.asoulschedule.monitor

import android.content.Context
import java.time.LocalDate

/**
 * 监控状态持久化（SharedPreferences）：
 * 开关、上一轮开播状态（通知去重用）、状态日期（跨天自动重置，避免昨日状态误判跳变）。
 */
object MonitorStore {
    private const val PREFS = "live_monitor"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_STATES = "live_states" // 元素形如 "diana:1" / "bella:0"
    private const val KEY_DATE = "state_date"    // ISO 日期

    fun isEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    /** 当日的上一轮开播状态；存储日期与给定日期不符（跨天）时返回空表。 */
    fun liveStates(ctx: Context, date: LocalDate): Map<String, Boolean> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString(KEY_DATE, "") != date.toString()) return emptyMap()
        return p.getStringSet(KEY_STATES, emptySet()).orEmpty().mapNotNull { entry ->
            val idx = entry.lastIndexOf(':')
            if (idx <= 0) null else entry.substring(0, idx) to (entry.substring(idx + 1) == "1")
        }.toMap()
    }

    fun saveLiveStates(ctx: Context, date: LocalDate, states: Map<String, Boolean>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_DATE, date.toString())
            .putStringSet(
                KEY_STATES,
                states.entries.map { (m, live) -> "$m:${if (live) "1" else "0"}" }.toSet()
            )
            .apply()
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}