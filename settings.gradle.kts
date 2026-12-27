pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Suare"
include(":app")
// Yalnızca geliştirme: TV veritabanına örnek "izlemeye devam et" kayıtları yazan test uygulaması.
include(":demofeed")
