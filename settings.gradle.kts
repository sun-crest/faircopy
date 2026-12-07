rootProject.name = "faircopy"

pluginManagement {
    repositories {
        maven(url = uri("https://maven.aliyun.com/repository/gradle-plugin"))
        maven(url = uri("https://maven.aliyun.com/repository/public"))
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(url = uri("https://maven.aliyun.com/repository/public"))
        mavenCentral()
    }
}

include(
    ":modules:identity",
    ":modules:org",
    ":modules:project",
    ":modules:content",
    ":modules:spec",
    ":modules:search",
    ":modules:attachment",
    ":modules:audit",
    ":modules:operator",
    ":modules:portal",
    ":apps:server",
)
