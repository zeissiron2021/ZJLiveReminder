package io.github.asoulschedule

import android.app.Application
import com.google.android.material.color.DynamicColors

/**
 * 应用入口：仅在 Android 12+ 启用 Material You 动态取色。
 * 本应用无后台组件，所有网络抓取均由 Activity 前台触发。
 */
class ScheduleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 先应用用户持久化的外观偏好（浅色/深色/跟随系统），再叠加动态取色
        Appearance.applyMode(Appearance.mode(this))
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}