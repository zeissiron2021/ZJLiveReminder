package io.github.asoulschedule

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * 外观偏好（浅色 / 深色 / 跟随系统）：SharedPreferences 持久化。
 * 默认「跟随系统」；用户手动选择后通过 AppCompatDelegate 强制夜模式开关。
 * 两个方向的配色均由 Material3 DayNight 主题属性驱动（浅色=白底深字，深色=深底浅字），
 * 不存在硬编码的白字/白底，对比度由主题成对属性保证。
 */
object Appearance {
    const val FOLLOW_SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2

    private const val PREFS = "appearance"
    private const val KEY_MODE = "theme_mode"

    fun mode(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_MODE, FOLLOW_SYSTEM)

    fun applyMode(mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    fun setMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MODE, mode).apply()
        applyMode(mode)
    }
}