pluginManagement {
    repositories {
        google()
        // 注意：不要加 gradlePluginPortal()/mavenCentral()——
        // 它们会把构件重定向到 repo.maven.apache.org / repo1.maven.org，
        // 本机 DNS 无法解析，导致插件解析连锁失败。
        // 阿里云 public 仓库代理了 Maven Central，Kotlin/JUnit 系构件从这里走。
        maven { url = uri("https://maven.aliyun.com/repository/public") }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://maven.aliyun.com/repository/public") }
    }
}

rootProject.name = "AsoulSchedule"
include(":app")