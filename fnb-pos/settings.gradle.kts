pluginManagement {
    // 脚手架在哪：local.properties 的 scaffold.dir（联调自己的一份时用），没写就用 scaffold.version 固定的副本
    val local = java.util.Properties().apply { file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
    val dir = local.getProperty("scaffold.dir")?.let { file(it) } ?: file(".scaffold/${file("scaffold.version").readText().trim()}")
    require(dir.resolve("settings.gradle.kts").exists()) { "找不到脚手架：$dir。先执行 tools/fetch-scaffold.sh" }
    settings.extra["scaffoldDir"] = dir
    includeBuild(dir.resolve("build-logic"))
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
val scaffoldDir = extra["scaffoldDir"] as File
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
    versionCatalogs { create("libs") { from(files(scaffoldDir.resolve("gradle/libs.versions.toml"))) } }
}
rootProject.name = "fnb-pos"
includeBuild(scaffoldDir)   // 按坐标引用脚手架，直接用源码；发布到 Nexus 后去掉这行

include(":app")   // 启动、装配、平板接线
include(":ui")    // 平板页面；每页一个包
