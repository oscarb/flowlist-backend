pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven { url = uri("https://repo.spring.io/snapshot") }
        gradlePluginPortal()
    }
}
rootProject.name = "flowlist"

include("app")

include("user")
include("notification")
include("conversation")
include("link")
include("common")