pluginManagement {
    repositories {
        maven("https://mirrors.cloud.tencent.com/gradle/") { name = "TencentGradle" }
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/") { name = "TencentPublic" }
        maven("https://maven.aliyun.com/repository/google") { name = "AliGoogle" }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Miuix 0.9.5-rc05 只发布在 Maven Central，排最前
        mavenCentral()
        maven("https://maven.aliyun.com/repository/google") { name = "AliGoogle" }
        maven("https://maven.aliyun.com/repository/public") { name = "AliPublic" }
        google()
    }
}

rootProject.name = "JgCampus"
include(":app")
include(":core")
