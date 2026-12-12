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
        // One library the Wireless debugging experiment depends on is published only here.
        maven("https://jitpack.io") { content { includeGroup("com.github.Flyfish233") } }
    }
}

rootProject.name = "PixelRelay"
include(":core")

// The app needs the Android SDK. The core module builds and tests without it.
if (file("local.properties").exists() || System.getenv("ANDROID_HOME") != null) {
    include(":app")
}
