package io.github.asoulschedule

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.snackbar.Snackbar
import io.github.asoulschedule.data.CalendarEvent
import io.github.asoulschedule.data.EventParser
import io.github.asoulschedule.data.LiveApi
import io.github.asoulschedule.data.LiveStatus
import io.github.asoulschedule.data.Member
import io.github.asoulschedule.data.Recording
import io.github.asoulschedule.data.ScheduleApi
import io.github.asoulschedule.data.ScheduleException
import io.github.asoulschedule.data.ScheduleRepository
import io.github.asoulschedule.data.WeekCache
import io.github.asoulschedule.data.Weeks
import io.github.asoulschedule.monitor.LiveMonitor
import io.github.asoulschedule.monitor.MonitorStore
import io.github.asoulschedule.ui.ScheduleAdapter
import io.github.asoulschedule.ui.memberCnNames
import io.github.asoulschedule.ui.memberColorRes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * 唯一的界面：打开即抓取当周日程。
 * 数据流：进程内存 → 磁盘缓存（旧数据先渲染）→ 网络（到达后替换）。
 * 直播监控（可选后台）：用户开启后由 AlarmManager 闹钟链轮询，见 monitor 包；本界面仅负责开关与权限引导。
 */
class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var appBar: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var memberChipGroup: ChipGroup
    private lateinit var typeChipGroup: ChipGroup
    private lateinit var staleBanner: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var recycler: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var errorView: View
    private lateinit var errorText: TextView
    private lateinit var emptyView: TextView
    private lateinit var adapter: ScheduleAdapter

    private var currentMonday: LocalDate = Weeks.mondayOf(LocalDate.now(Weeks.ZONE))
    private var displayedEvents: List<CalendarEvent> = emptyList()

    /** 当前列表展示的事件 = 选中周 + （若选中周>=本周）后续最多 3 周的未来日程拼接 */
    private var mergedEvents: List<CalendarEvent> = emptyList()
    private val selectedMembers = HashSet<String>()
    private var selectedType: String? = null

    /** 直播间推流状态（成员 id → 状态）；仅前台轮询当日有日程的成员 */
    private var liveStatus: Map<String, LiveStatus> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        appBar = findViewById(R.id.appBar)
        toolbar = findViewById(R.id.toolbar)
        memberChipGroup = findViewById(R.id.memberChipGroup)
        typeChipGroup = findViewById(R.id.typeChipGroup)
        staleBanner = findViewById(R.id.staleBanner)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        recycler = findViewById(R.id.recycler)
        progress = findViewById(R.id.progress)
        errorView = findViewById(R.id.errorView)
        errorText = findViewById(R.id.errorText)
        emptyView = findViewById(R.id.emptyView)

        adapter = ScheduleAdapter(
            onEventClick = { event ->
                // 直播日程：单击直跳 bilibili 客户端直播间；已取消/无对应房间 → 详情面板
                val roomId = if (event.isCancelled) null else liveRoomIdOf(event)
                if (roomId != null) openLiveRoom(roomId) else showEventDetail(event)
            },
            onEventLongClick = { showEventDetail(it) },
            onLiveRoomClick = { roomId -> openLiveRoom(roomId) }
        )
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        setupChips()
        setupToolbar()

        swipeRefresh.setOnRefreshListener {
            swipeRefresh.isRefreshing = true
            loadWeek(currentMonday, force = true)
        }
        findViewById<View>(R.id.retryButton).setOnClickListener {
            loadWeek(currentMonday, force = true)
        }

        applyInsets()
        loadWeek(currentMonday, force = false)
    }

    override fun onStart() {
        super.onStart()
        // 前台可见时才轮询直播状态（UI 徽标用）
        mainHandler.postDelayed(liveTick, LIVE_POLL_MS)
        // 后台监控自愈：force-stop 会清掉闹钟，重新打开应用即重排
        LiveMonitor.rescheduleIfEnabled(this)
    }

    override fun onStop() {
        mainHandler.removeCallbacks(liveTick)
        super.onStop()
    }

    private val liveTick = object : Runnable {
        override fun run() {
            pollLive()
            mainHandler.postDelayed(this, LIVE_POLL_MS)
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- UI 装配

    private fun setupToolbar() {
        toolbar.inflateMenu(R.menu.menu_main)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_next_week -> { shiftWeek(1); true }
                R.id.action_this_week -> { backToThisWeek(); true }
                R.id.action_theme -> { showThemeDialog(); true }
                R.id.action_monitor -> { toggleMonitor(); true }
                else -> false
            }
        }
        toolbar.setNavigationOnClickListener { shiftWeek(-1) }
        val tv = android.util.TypedValue()
        theme.resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, tv, true)
        val iconTint = ColorStateList.valueOf(tv.data)
        toolbar.navigationIcon?.setTintList(iconTint)
        for (i in 0 until toolbar.menu.size()) {
            toolbar.menu.getItem(i)?.icon?.setTintList(iconTint)
        }
    }

    /** 外观选择：跟随系统 / 浅色（白底）/ 深色；选择后持久化并触发 Activity 重建 */
    private fun showThemeDialog() {
        val labels = arrayOf(
            getString(R.string.theme_follow_system),
            getString(R.string.theme_light),
            getString(R.string.theme_dark)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_title)
            .setSingleChoiceItems(labels, Appearance.mode(this)) { dialog, which ->
                dialog.dismiss()
                Appearance.setMode(this, which)
            }
            .setNegativeButton(R.string.theme_cancel, null)
            .show()
    }

    // ---------------------------------------------------------------- 直播监控开关

    /** 菜单「直播监控」：已开启→确认关闭；未开启→权限检查→确认开启 */
    private fun toggleMonitor() {
        if (MonitorStore.isEnabled(this)) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.monitor_disable_title)
                .setMessage(R.string.monitor_disable_message)
                .setPositiveButton(R.string.monitor_disable_confirm) { _, _ ->
                    LiveMonitor.disable(this)
                    Toast.makeText(this, R.string.monitor_off_toast, Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton(R.string.theme_cancel, null)
                .show()
            return
        }
        // Android 13+：通知运行时权限（拒绝也可开启监控，只是通知不显示）
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_POST_NOTIFS)
            return // 结果在 onRequestPermissionsResult 里继续开启流程
        }
        confirmEnableMonitor()
    }

    /** 开启前确认：Android 12+ 未授权精确闹钟时先引导（可退级非精确模式继续） */
    private fun confirmEnableMonitor() {
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
        if (!exactOk) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.monitor_exact_title)
                .setMessage(R.string.monitor_exact_message)
                .setPositiveButton(R.string.monitor_exact_settings) { _, _ ->
                    runCatching {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        })
                    }
                }
                .setNegativeButton(R.string.monitor_exact_continue) { _, _ -> doEnableMonitor() }
                .show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.monitor_enable_title)
            .setMessage(R.string.monitor_enable_message)
            .setPositiveButton(R.string.monitor_enable_confirm) { _, _ -> doEnableMonitor() }
            .setNegativeButton(R.string.theme_cancel, null)
            .show()
    }

    private fun doEnableMonitor() {
        LiveMonitor.enable(this)
        Toast.makeText(this, R.string.monitor_on_toast, Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_POST_NOTIFS) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Toast.makeText(this, R.string.monitor_notify_denied_toast, Toast.LENGTH_LONG).show()
            }
            confirmEnableMonitor()
        }
    }

    private fun setupChips() {
        for (i in 0 until memberChipGroup.childCount) {
            val chip = memberChipGroup.getChildAt(i) as? Chip ?: continue
            val member = Member.fromId(chip.tag as? String) ?: continue
            chip.chipIcon = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setSize(dp(10), dp(10))
                setColor(ContextCompat.getColor(this@MainActivity, memberColorRes(member.id)))
            }
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedMembers.add(member.id) else selectedMembers.remove(member.id)
                applyFilters()
            }
        }
        for (i in 0 until typeChipGroup.childCount) {
            val chip = typeChipGroup.getChildAt(i) as? Chip ?: continue
            chip.setOnCheckedChangeListener { _, checked ->
                if (!checked) return@setOnCheckedChangeListener
                selectedType = if (chip.tag == "all") null else chip.tag as? String
                applyFilters()
            }
        }
    }

    private fun applyInsets() {
        val root = findViewById<View>(R.id.rootView)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            appBar.setPadding(bars.left, bars.top, bars.right, appBar.paddingBottom)
            recycler.setPadding(recycler.paddingLeft, recycler.paddingTop, recycler.paddingRight, bars.bottom + dp(24))
            insets
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- 数据加载

    private fun shiftWeek(delta: Long) {
        currentMonday = currentMonday.plusWeeks(delta)
        loadWeek(currentMonday, force = false)
    }

    private fun backToThisWeek() {
        currentMonday = Weeks.mondayOf(LocalDate.now(Weeks.ZONE))
        loadWeek(currentMonday, force = false)
    }

    private fun thisMonday(): LocalDate = Weeks.mondayOf(LocalDate.now(Weeks.ZONE))

    private fun loadWeek(monday: LocalDate, force: Boolean) {
        // 滚动拼接：选中本周或未来周时，连带抓取后续最多 3 周，把未来日程拼成一条列表；
        // 往期周（选中周早于本周一）只展示单周
        val ahead = if (monday >= thisMonday()) (1L..3L).map { monday.plusWeeks(it) } else emptyList()

        if (!force) {
            ScheduleRepository.get(monday)?.let { primary ->
                mergedEvents = primary.events + ahead.mapNotNull { ScheduleRepository.get(it) }
                    .flatMap { it.events }
                renderSnapshot(primary, stale = false)
                return
            }
        }

        // 磁盘缓存先行渲染（标记为旧数据），网络结果到达后替换
        var diskRendered = false
        var primarySnap: ScheduleRepository.WeekSnapshot? = null
        val diskJson = WeekCache.load(this, monday)
        if (diskJson != null) {
            val diskEvents = runCatching { EventParser.parseArray(diskJson) }.getOrNull()
            if (!diskEvents.isNullOrEmpty()) {
                primarySnap = ScheduleRepository.WeekSnapshot(
                    monday, diskJson, diskEvents, WeekCache.fetchedAt(this, monday) ?: 0L, false
                )
                ScheduleRepository.put(primarySnap)
                diskRendered = true
            }
        }
        val aheadDisk = ahead.mapNotNull { w ->
            val json = WeekCache.load(this, w) ?: return@mapNotNull null
            val events = runCatching { EventParser.parseArray(json) }.getOrNull().orEmpty()
            if (events.isEmpty()) {
                null
            } else {
                ScheduleRepository.WeekSnapshot(
                    w, json, events, WeekCache.fetchedAt(this, w) ?: 0L, false
                ).also { ScheduleRepository.put(it) }
            }
        }
        if (diskRendered) {
            mergedEvents = primarySnap!!.events + aheadDisk.flatMap { it.events }
            renderSnapshot(primarySnap, stale = true)
        } else {
            showState(loading = true)
        }

        executor.execute {
            val outcome = runCatching {
                val raw = ScheduleApi.fetchWeekRaw(monday)
                raw to EventParser.parseArray(raw)
            }
            // 未来周依次抓取；遇到第一周无日程（站点返回空数组）即停止
            val aheadFresh = ArrayList<ScheduleRepository.WeekSnapshot>()
            if (outcome.isSuccess) {
                for (w in ahead) {
                    val fetched = runCatching {
                        val raw = ScheduleApi.fetchWeekRaw(w)
                        raw to EventParser.parseArray(raw)
                    }.getOrNull() ?: break
                    if (fetched.second.isEmpty()) break
                    WeekCache.save(this, w, fetched.first)
                    val snap = ScheduleRepository.WeekSnapshot(
                        w, fetched.first, fetched.second, System.currentTimeMillis(), true
                    )
                    ScheduleRepository.put(snap)
                    aheadFresh.add(snap)
                }
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                swipeRefresh.isRefreshing = false
                outcome.onSuccess { (raw, events) ->
                    WeekCache.save(this, monday, raw)
                    val snapshot = ScheduleRepository.WeekSnapshot(
                        monday, raw, events, System.currentTimeMillis(), true
                    )
                    ScheduleRepository.put(snapshot)
                    if (monday == currentMonday) {
                        // 未来周优先用本轮新鲜结果，没抓到的回退磁盘/内存缓存
                        val aheadSnaps = ahead.mapNotNull { w ->
                            aheadFresh.firstOrNull { it.monday == w } ?: ScheduleRepository.get(w)
                        }
                        mergedEvents = snapshot.events + aheadSnaps.flatMap { it.events }
                        renderSnapshot(snapshot, stale = false)
                    }
                }.onFailure { e ->
                    if (monday != currentMonday) return@onFailure
                    val msg = if (e is ScheduleException) {
                        e.message ?: "刷新失败，请稍后重试"
                    } else {
                        "刷新失败，请稍后重试"
                    }
                    if (diskRendered) {
                        Snackbar.make(recycler, "$msg · 当前显示缓存数据", Snackbar.LENGTH_LONG).show()
                    } else {
                        showError(msg)
                    }
                }
            }
        }
    }

    private fun renderSnapshot(snapshot: ScheduleRepository.WeekSnapshot, stale: Boolean) {
        displayedEvents = mergedEvents
        toolbar.subtitle = buildString {
            append(Weeks.label(snapshot.monday))
            if (stale) {
                append(" · ")
                append(getString(R.string.cached_suffix))
            }
        }
        if (stale) {
            staleBanner.visibility = View.VISIBLE
            staleBanner.text = if (snapshot.fetchedAt > 0L) {
                val time = Instant.ofEpochMilli(snapshot.fetchedAt).atZone(ZoneId.systemDefault())
                getString(R.string.stale_banner, STALE_FORMATTER.format(time))
            } else {
                getString(R.string.offline_only)
            }
        } else {
            staleBanner.visibility = View.GONE
        }
        applyFilters()
        pollLive() // 渲染完成后触发一次直播状态轮询（只查当日有日程的成员）
    }

    // ---------------------------------------------------------------- 直播状态

    /** 当日有日程的成员（host + performers），轮询范围仅限这些人的直播间 */
    private fun todayLiveMemberIds(): Set<String> {
        val today = LocalDate.now(Weeks.ZONE)
        return displayedEvents
            .filter { it.beijingDate == today }
            .flatMap { listOfNotNull(it.host) + it.performers }
            .mapNotNull { Member.fromId(it)?.id }
            .toSet()
    }

    private fun pollLive() {
        val members = todayLiveMemberIds()
        if (members.isEmpty()) {
            // 当日无人开播可查：清掉旧状态，不打请求
            if (liveStatus.isNotEmpty()) {
                liveStatus = emptyMap()
                applyFilters()
            }
            return
        }
        executor.execute {
            val outcome = runCatching { LiveApi.fetch(members) }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                // 失败静默：保留上一次状态，不打扰用户
                outcome.onSuccess {
                    liveStatus = it
                    applyFilters() // 同步卡片上的「直播中」徽标
                }
            }
        }
    }

    private fun applyFilters() {
        val filtered = displayedEvents.filter { e ->
            val memberOk = selectedMembers.isEmpty() ||
                selectedMembers.any { m -> e.host == m || e.performers.contains(m) }
            val typeOk = selectedType == null || e.type == selectedType
            memberOk && typeOk
        }
        // 分组与「已结束」折叠逻辑在 adapter 内完成（now 取当前北京时间）
        adapter.setData(filtered, LocalDateTime.now(Weeks.ZONE), liveStatus)
        when {
            displayedEvents.isEmpty() -> {
                emptyView.setText(R.string.empty_week)
                showState(empty = true)
            }
            filtered.isEmpty() -> {
                emptyView.setText(R.string.filter_empty)
                showState(empty = true)
            }
            else -> showState()
        }
    }

    private fun showState(loading: Boolean = false, error: Boolean = false, empty: Boolean = false) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        errorView.visibility = if (error) View.VISIBLE else View.GONE
        emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        recycler.visibility = if (loading || error || empty) View.GONE else View.VISIBLE
        swipeRefresh.isEnabled = !loading && !error
    }

    private fun showError(msg: String) {
        errorText.text = msg
        showState(error = true)
    }

    // ---------------------------------------------------------------- 详情与跳转

    private fun showEventDetail(event: CalendarEvent) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_event, null)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.sheetTitle).text = event.title
        view.findViewById<TextView>(R.id.sheetTime).text =
            "${Weeks.dayLabel(event.beijingDate)} ${event.timeLabel}（北京时间）"

        val typePill = view.findViewById<TextView>(R.id.sheetType)
        typePill.text = event.type.ifBlank { event.format }
        typePill.visibility = if (typePill.text.isBlank()) View.GONE else View.VISIBLE

        view.findViewById<TextView>(R.id.sheetStatus).visibility =
            if (event.isCancelled) View.VISIBLE else View.GONE

        val membersText = view.findViewById<TextView>(R.id.sheetMembers)
        membersText.text = memberCnNames(event.host, event.performers)
        membersText.setTextColor(ContextCompat.getColor(this, memberColorRes(event.host)))

        val desc = view.findViewById<TextView>(R.id.sheetDesc)
        desc.text = event.description
        desc.visibility = if (event.description.isBlank()) View.GONE else View.VISIBLE

        val sourceNote = view.findViewById<TextView>(R.id.sheetSourceNote)
        sourceNote.text = when (event.source) {
            "reservation" -> getString(R.string.source_reservation)
            "asoul_official" -> getString(R.string.source_official)
            "zhijiang" -> getString(R.string.source_zhijiang)
            else -> if (event.source.isBlank()) "" else getString(R.string.source_other, event.source)
        }
        sourceNote.visibility = if (sourceNote.text.isBlank()) View.GONE else View.VISIBLE

        val sourceBtn = view.findViewById<MaterialButton>(R.id.sheetSource)
        if (event.source == "reservation" && event.sourceId != null) {
            sourceBtn.visibility = View.VISIBLE
            sourceBtn.setOnClickListener { openUrl("https://t.bilibili.com/${event.sourceId}") }
        }

        val recHeader = view.findViewById<TextView>(R.id.sheetRecHeader)
        val recList = view.findViewById<LinearLayout>(R.id.sheetRecList)
        if (event.recordings.isEmpty()) {
            recHeader.visibility = View.GONE
            recList.visibility = View.GONE
        } else {
            recHeader.visibility = View.VISIBLE
            recList.visibility = View.VISIBLE
            for (rec in event.recordings) {
                val row = layoutInflater.inflate(R.layout.item_recording, recList, false) as TextView
                row.text = "▶ ${rec.title}"
                row.setOnClickListener { openRecording(rec) }
                recList.addView(row)
            }
        }
    }

    private fun openRecording(rec: Recording) {
        openUrl("https://www.bilibili.com/video/${rec.id}")
    }

    /** 日程对应的直播间号：主持优先，其次首位参演成员 */
    private fun liveRoomIdOf(event: CalendarEvent): Long? =
        (listOf(event.host) + event.performers)
            .firstNotNullOfOrNull { Member.fromId(it)?.roomId }

    /** 唤起 bilibili 客户端直达直播间；未安装或 scheme 不可用时逐级回退网页版 */
    private fun openLiveRoom(roomId: Long) {
        val scheme = Uri.parse("bilibili://live/$roomId")
        for (pkg in listOf("tv.danmaku.bili", null)) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, scheme).apply {
                    if (pkg != null) setPackage(pkg)
                })
                return
            } catch (e: Exception) {
                // 客户端未安装或 scheme 未注册，继续回退
            }
        }
        openUrl("https://live.bilibili.com/$roomId")
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.toast_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private val STALE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        private const val LIVE_POLL_MS = 60_000L
        private const val REQ_POST_NOTIFS = 1001
    }
}