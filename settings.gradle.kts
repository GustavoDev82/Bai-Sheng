pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Bai-Sheng"
include(":app", ":core:domain", ":core:ipc", ":core:data", ":core:shizuku", ":feature:overlay", ":feature:bsse")
