pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PixelRelay"
include(":core")

// The app needs the Android SDK. The core module builds and tests without it.
if (file("local.properties").exists() || System.getenv("ANDROID_HOME") != null) {
    include(":app")
}
