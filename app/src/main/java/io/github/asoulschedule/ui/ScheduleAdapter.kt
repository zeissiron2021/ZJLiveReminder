package io.github.asoulschedule.ui

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import io.github.asoulschedule.R
import io.github.asoulschedule.data.CalendarEvent
import io.github.asoulschedule.data.LiveStatus
import io.github.asoulschedule.data.Member
import io.github.asoulschedule.data.Weeks
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * 日程列表：按天分组的表头 + 事件卡片 + 「已结束」折叠组头三种 ViewType。
 * 数据量小（一周约 20~30 条），直接 notifyDataSetChanged 即可。
 * 折叠规则（v1.4）：只折叠「今天之前」的已结束日程；今天已开始的事件留在主列表按时间排；
 * 纯往期周（视图内无今天）保持平铺不折叠。
 * 行样式参照精简设计：时间 | 成员色条（多人多色分段） | 标题 + 「类型 · 简介」；
 * 最近的一场未开始日程高亮为「下一场 · 还有 X」倒计时行；
 * 主播（host，即直播间主人）正在推流时标题右侧显示「直播中」徽标（点击跳直播间）。
 */
class ScheduleAdapter(
    private val onEventClick: (CalendarEvent) -> Unit,
    private val onEventLongClick: (CalendarEvent) -> Unit,
    private val onLiveRoomClick: (Long) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class Item {
        data class Header(val label: String, val weekday: String, val count: Int, val today: Boolean) : Item()
        data class Section(val count: Int, val expanded: Boolean) : Item()
        data class Event(val event: CalendarEvent, val next: Boolean, val countdown: String?) : Item()
    }

    private var events: List<CalendarEvent> = emptyList()
    private var now: LocalDateTime = LocalDateTime.now(Weeks.ZONE)
    private var live: Map<String, LiveStatus> = emptyMap()
    private var pastExpanded = false
    private var items: List<Item> = emptyList()

    fun setData(newEvents: List<CalendarEvent>, now: LocalDateTime, live: Map<String, LiveStatus> = emptyMap()) {
        events = newEvents
        this.now = now
        this.live = live
        rebuild()
    }

    private fun rebuild() {
        val today = now.toLocalDate()
        // 折叠范围：仅「今天之前」的已结束日程；今天的（含已开始）留在主列表
        val viewHasToday = events.any { it.beijingDate == today }
        val nextEvent = events.minByOrNull { it.startBeijing }
            ?.takeIf { it.startBeijing.isAfter(now) }
        fun isFolded(e: CalendarEvent) =
            viewHasToday && !e.startBeijing.isAfter(now) && e.beijingDate < today
        val foldable = events.filter(::isFolded)
        val out = ArrayList<Item>()
        // 主列表：视图含今天时 = 今天及以后的全部（含今天已开始的）；纯往期周 = 全部平铺
        appendGrouped(out, events.filterNot(::isFolded), nextEvent)
        if (foldable.isNotEmpty()) {
            out.add(Item.Section(foldable.size, pastExpanded))
            if (pastExpanded) appendGrouped(out, foldable, null)
        }
        items = out
        notifyDataSetChanged()
    }

    private fun appendGrouped(
        out: MutableList<Item>,
        list: List<CalendarEvent>,
        next: CalendarEvent?
    ) {
        list.groupBy { it.beijingDate }.toSortedMap().forEach { (date, evs) ->
            val wd = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.SIMPLIFIED_CHINESE)
            out.add(Item.Header(dateLabel(date), wd, evs.size, date == now.toLocalDate()))
            evs.forEach {
                out.add(Item.Event(it, it == next, if (it == next) countdownLabel(it.startBeijing) else null))
            }
        }
    }

    private fun dateLabel(d: LocalDate): String = "${d.monthValue}月${d.dayOfMonth}日"

    private fun countdownLabel(target: LocalDateTime): String {
        val mins = Duration.between(now, target).toMinutes()
        val d = mins / 1440
        val h = (mins % 1440) / 60
        val m = mins % 60
        return when {
            d > 0 -> "${d} 天 ${h} 小时"
            h > 0 -> "${h} 小时 ${m} 分"
            else -> "${m} 分钟"
        }
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        is Item.Section -> TYPE_SECTION
        is Item.Event -> TYPE_EVENT
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(inflater.inflate(R.layout.item_day_header, parent, false))
            TYPE_SECTION -> SectionHolder(inflater.inflate(R.layout.item_section_header, parent, false))
            else -> EventHolder(inflater.inflate(R.layout.item_event, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderHolder).bind(item)
            is Item.Section -> (holder as SectionHolder).bind(item) { togglePast() }
            is Item.Event -> (holder as EventHolder).bind(item)
        }
    }

    private fun togglePast() {
        pastExpanded = !pastExpanded
        rebuild()
    }

    class HeaderHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val text: TextView = view.findViewById(R.id.headerText)
        private val weekdayText: TextView = view.findViewById(R.id.weekdayText)
        private val pill: View = view.findViewById(R.id.todayPill)
        private val count: TextView = view.findViewById(R.id.countText)
        fun bind(item: Item.Header) {
            text.text = item.label
            weekdayText.text = item.weekday
            pill.visibility = if (item.today) View.VISIBLE else View.GONE
            count.text = itemView.context.getString(R.string.day_count, item.count)
        }
    }

    class SectionHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val text: TextView = view.findViewById(R.id.sectionText)
        fun bind(item: Item.Section, onToggle: () -> Unit) {
            val arrow = if (item.expanded) " ▾" else " ▸"
            text.text = itemView.context.getString(R.string.past_section, item.count) + arrow
            text.setOnClickListener { onToggle() }
        }
    }

    inner class EventHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val card: MaterialCardView = view.findViewById(R.id.eventCard)
        private val colorStrip: LinearLayout = view.findViewById(R.id.colorStrip)
        private val timeText: TextView = view.findViewById(R.id.timeText)
        private val countdownText: TextView = view.findViewById(R.id.countdownText)
        private val titleText: TextView = view.findViewById(R.id.titleText)
        private val subText: TextView = view.findViewById(R.id.subText)
        private val liveBadge: TextView = view.findViewById(R.id.liveBadge)

        fun bind(item: Item.Event) {
            val ctx = itemView.context
            val event = item.event

            // 成员色条：host 在前，其余参演成员依序分段着色
            colorStrip.removeAllViews()
            val members = (listOfNotNull(event.host) + event.performers).distinct()
            val colors = if (members.isEmpty()) {
                listOf(ContextCompat.getColor(ctx, R.color.member_unknown))
            } else {
                members.map { ContextCompat.getColor(ctx, memberColorRes(it)) }
            }
            for (color in colors) {
                val segment = View(ctx)
                segment.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
                segment.setBackgroundColor(color)
                colorStrip.addView(segment)
            }

            timeText.text = event.timeLabel

            // 下一场：红色倒计时行（卡片整体高亮在 MainActivity 之外保持默认底色）
            if (item.next && item.countdown != null) {
                countdownText.text = ctx.getString(R.string.next_countdown, item.countdown)
                countdownText.visibility = View.VISIBLE
            } else {
                countdownText.visibility = View.GONE
            }

            titleText.text = event.title
            subText.text = buildString {
                if (event.type.isNotBlank()) append(event.type)
                if (event.description.isNotBlank()) {
                    if (event.type.isNotBlank()) append(" · ")
                    append(event.description)
                }
            }
            subText.visibility = if (subText.text.isBlank()) View.GONE else View.VISIBLE

            // 直播中徽标：按主播（直播间主人，即卡片跳转目标）判定；
            // 联动节目不因嘉宾开播而点亮，避免「主播没播却显示直播中」的误解
            val liveMemberId = (if (event.host.isNotBlank()) listOf(event.host) else event.performers)
                .mapNotNull { Member.fromId(it)?.id }
                .firstOrNull { live[it]?.isLive == true }
            if (!event.isCancelled && liveMemberId != null) {
                liveBadge.visibility = View.VISIBLE
                liveBadge.setOnClickListener { onLiveRoomClick(live[liveMemberId]?.roomId ?: 0L) }
            } else {
                liveBadge.visibility = View.GONE
                liveBadge.setOnClickListener(null)
            }

            // 已取消：置灰 + 删除线（详情面板中另有状态说明）
            val strike = if (event.isCancelled) Paint.STRIKE_THRU_TEXT_FLAG else 0
            titleText.paintFlags = (titleText.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()) or strike
            timeText.paintFlags = (timeText.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()) or strike
            card.alpha = if (event.isCancelled) 0.55f else 1f

            card.setOnClickListener { onEventClick(event) }
            // 长按打开详情面板（单击=直跳直播间）
            card.setOnLongClickListener {
                onEventLongClick(event)
                true
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_EVENT = 1
        private const val TYPE_SECTION = 2
    }
}