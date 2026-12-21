// 根构建脚本：仅声明插件版本（apply false），由 :app 模块实际应用
// 注：AGP 9.0+ 内置 Kotlin 支持，无需（也不允许）再应用 org.jetbrains.kotlin.android 插件
plugins {
    id("com.android.application") version "9.5.3" apply false
}