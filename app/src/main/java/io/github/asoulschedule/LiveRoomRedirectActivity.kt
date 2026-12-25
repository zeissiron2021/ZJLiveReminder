package io.github.asoulschedule

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * 直播间跳转中转页（透明、无界面、不入任务栈）。
 *
 * 直播监控通知的 contentIntent 指向本页而非直接网页链接，由这里执行
 * [openLiveRoomFallback] 的三级回退：优先唤起 B 站客户端直播间，
 * 未安装客户端时再回退网页版。这样通知点击就能直达客户端而非默认浏览器。
 */
class LiveRoomRedirectActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val roomId = intent.getLongExtra(EXTRA_ROOM_ID, -1L)
        if (roomId > 0) {
            openLiveRoomFallback(this, roomId)
        }
        finish()
    }

    companion object {
        const val EXTRA_ROOM_ID = "extra_room_id"
    }
}

/**
 * 唤起 bilibili 客户端直达直播间；未安装或 scheme 不可用时逐级回退网页版。
 * 供 [LiveRoomRedirectActivity]（通知点击）与 MainActivity（日程内直播徽标）共用。
 */
fun openLiveRoomFallback(context: Context, roomId: Long) {
    val scheme = Uri.parse("bilibili://live/$roomId")
    for (pkg in listOf("tv.danmaku.bili", null)) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, scheme).apply {
                if (pkg != null) setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            return
        } catch (e: Exception) {
            // 客户端未安装或 scheme 未注册，继续回退
        }
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://live.bilibili.com/$roomId"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        Toast.makeText(context, R.string.toast_open_failed, Toast.LENGTH_SHORT).show()
    }
}