package io.github.asoulschedule.monitor

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.asoulschedule.LiveRoomRedirectActivity
import io.github.asoulschedule.R
import io.github.asoulschedule.data.CalendarEvent
import io.github.asoulschedule.data.EventParser
import io.github.asoulschedule.data.LiveApi
import io.github.asoulschedule.data.Member
import io.github.asoulschedule.data.ScheduleApi
import io.github.asoulschedule.data.ScheduleRepository
import io.github.asoulschedule.data.WeekCache
import io.github.asoulschedule.data.Weeks
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 直播监控编排器：AlarmManager 精确闹钟链（无前后台服务、无常驻进程）。
 *
 * 每次闹钟触发 → [pollOnce] 做一次批量查询 → 立即安排下一枚闹钟
 * （10 分钟基准 / 日程前 20 分钟内提速 5 分钟 / 无日程日直接睡到次日 0 点），
 * 进程用完即可被系统回收——这是安卓上最省电的后台轮询架构。
 */
object LiveMonitor {

    const val ACTION_TICK = "io.github.asoulschedule.monitor.ALARM_TICK"
    const val CHANNEL_ID = "live_monitor"
    private const val REQ_CODE = 2026

    /** 轮询 Wakelock 超时上限（仅覆盖一次网络请求，用完即释） */
    const val WAKE_LOCK_TIMEOUT_MS = 60_000L

    /** 日程新鲜度阈值：超过 6 小时在轮询时顺带重新抓取 */
    private const val SCHEDULE_STALE_MS = 6 * 60 * 60_000L

    // ---------------------------------------------------------------- 开关

    fun enable(ctx: Context) {
        MonitorStore.setEnabled(ctx, true)
        ensureChannel(ctx)
        // 首次轮询立即执行一次，之后由接收器按日程自动计算节奏
        scheduleNext(ctx, System.currentTimeMillis() + 1_000L)
    }

    fun disable(ctx: Context) {
        MonitorStore.setEnabled(ctx, false)
        cancel(ctx)
        MonitorStore.clear(ctx)
    }

    /**
     * 幂等重排（应用启动 / 开机后调用）：对齐到下一个 10 分钟整点。
     * force-stop 会清掉闹钟，用户重新打开应用即自愈。
     */
    fun rescheduleIfEnabled(ctx: Context) {
        if (!MonitorStore.isEnabled(ctx)) return
        scheduleNext(ctx, MonitorPolicy.nextAlignedTickEpochMs(System.currentTimeMillis(), Weeks.ZONE))
    }

    fun cancel(ctx: Context) {
        val pi = alarmIntent(ctx) ?: return
        runCatching { alarmManager(ctx).cancel(pi) }
    }

    // ---------------------------------------------------------------- 闹钟调度

    private fun alarmManager(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    private fun alarmIntent(ctx: Context): PendingIntent? = runCatching {
        PendingIntent.getBroadcast(
            ctx, REQ_CODE,
            Intent(ctx, MonitorReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }.getOrNull()

    /** 安排下一枚闹钟：优先精确（Doze 下也可触发）；Android 12+ 未授权精确闹钟时退级为非精确。 */
    fun scheduleNext(ctx: Context, triggerAtMs: Long) {
        val pi = alarmIntent(ctx) ?: return
        val am = alarmManager(ctx)
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exactOk) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        }
    }

    // ---------------------------------------------------------------- 轮询主流程（MonitorReceiver 后台线程调用）

    fun pollOnce(ctx: Context) {
        if (!MonitorStore.isEnabled(ctx)) return
        ensureChannel(ctx)
        val zone = Weeks.ZONE
        val nowMs = System.currentTimeMillis()
        val today = LocalDate.now(zone)

        val todayEvents = todayEvents(ctx, today).orEmpty()
        val monitorEvents = todayEvents.filter { !it.isCancelled && it.beijingDate == today }

        if (monitorEvents.isEmpty()) {
            // 当日无日程：不发任何网络请求，直接睡到次日 0 点（省电关键路径）
            scheduleNext(ctx, MonitorPolicy.nextMidnightEpochMs(nowMs, zone))
            return
        }

        val memberIds = monitorEvents
            .flatMap { listOfNotNull(it.host) + it.performers }
            .mapNotNull { Member.fromId(it)?.id }
            .toSet()

        val prevStates = MonitorStore.liveStates(ctx, today)
        val outcome = runCatching { LiveApi.fetch(memberIds) }
        outcome.onFailure {
            // 网络失败：保留上次状态、不打扰用户，下一枚闹钟再试
            scheduleNext(ctx, MonitorPolicy.nextPollEpochMs(nowMs, upcomingStarts(monitorEvents, nowMs, zone), zone))
            return
        }
        val statuses = outcome.getOrNull().orEmpty()
        val nowStates = memberIds.associateWith { statuses[it]?.isLive == true }
        MonitorStore.saveLiveStates(ctx, today, nowStates)

        // 开播跳变 → 推送通知（去重逻辑见 MonitorPolicy.newlyLive）
        for (memberId in MonitorPolicy.newlyLive(prevStates, nowStates)) {
            val member = Member.fromId(memberId) ?: continue
            val related = monitorEvents.firstOrNull { it.host == memberId || it.performers.contains(memberId) }
            notifyLive(ctx, member, related)
        }

        scheduleNext(ctx, MonitorPolicy.nextPollEpochMs(nowMs, upcomingStarts(monitorEvents, nowMs, zone), zone))
    }

    private fun upcomingStarts(events: List<CalendarEvent>, nowMs: Long, zone: java.time.ZoneId): List<LocalDateTime> {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDateTime()
        return events.map { it.startBeijing }.filter { it.isAfter(now) }
    }

    /** 当日日程：内存 → 网络（缺失或过旧时）→ 磁盘缓存，逐级回退。 */
    private fun todayEvents(ctx: Context, today: LocalDate): List<CalendarEvent>? {
        val monday = Weeks.mondayOf(today)
        val nowMs = System.currentTimeMillis()
        var snap = ScheduleRepository.get(monday)
        if (snap == null || nowMs - snap.fetchedAt > SCHEDULE_STALE_MS) {
            runCatching {
                val raw = ScheduleApi.fetchWeekRaw(monday)
                val parsed = EventParser.parseArray(raw)
                WeekCache.save(ctx, monday, raw)
                ScheduleRepository.put(
                    ScheduleRepository.WeekSnapshot(monday, raw, parsed, nowMs, true)
                )
            } // 失败静默：沿用旧快照/磁盘缓存，下一枚闹钟再试
            snap = ScheduleRepository.get(monday)
        }
        if (snap == null) {
            val json = WeekCache.load(ctx, monday) ?: return null
            val parsed = runCatching { EventParser.parseArray(json) }.getOrNull() ?: return null
            snap = ScheduleRepository.WeekSnapshot(
                monday, json, parsed, WeekCache.fetchedAt(ctx, monday) ?: 0L, false
            )
            ScheduleRepository.put(snap)
        }
        return snap.events
    }

    // ---------------------------------------------------------------- 通知

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.monitor_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        )
        nm.createNotificationChannel(channel)
    }

    private fun notifyLive(ctx: Context, member: Member, event: CalendarEvent?) {
        val title = ctx.getString(R.string.monitor_notify_title, member.cn)
        val body = event?.title?.takeIf { it.isNotBlank() }
            ?: ctx.getString(R.string.monitor_notify_body_fallback)
        // 指向中转页而非网页链接：由中转页优先唤起 B 站客户端直播间，未装客户端再回退网页
        val contentIntent = PendingIntent.getActivity(
            ctx, member.roomId.toInt(),
            Intent(ctx, LiveRoomRedirectActivity::class.java)
                .putExtra(LiveRoomRedirectActivity.EXTRA_ROOM_ID, member.roomId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_monitor)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        // 通知权限未授予时 notify 会静默失败/不显示，不影响监控链条本身
        runCatching { NotificationManagerCompat.from(ctx).notify(member.roomId.toInt(), notification) }
    }
}