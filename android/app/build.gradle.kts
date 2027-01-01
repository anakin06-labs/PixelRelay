import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The checks on GitHub run the app's tests in several jobs at the same time, each with one of these groups: -PtestGroup=engine. A class that is in
// none of them is in "others", so that a new one always runs. Without the property all of them run, as ever.
val testGroups = mapOf(
    "engine" to listOf("EngineRulesTest"),
    "settings" to listOf("SettingsScreenTest", "HeaderStaysFreeTest"),
    "lists" to listOf("EmulatorScreenTest", "HomeScreenTest"),
    "pages" to listOf("GameScreenTest", "HighlightPathTest", "SetupScreenTest", "GameLibraryScreenTest", "CalmStatusTest"),
)

android {
    // Several libraries ship the same license notes at the same path; keep one copy of each.
    packaging {
        resources.pickFirsts += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }

    namespace = "io.github.anakin06labs.pixelrelay.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.anakin06labs.pixelrelay"
        minSdk = 33
        targetSdk = 36
        // The one place the app's version is written.
        versionCode = 3
        versionName = "0.2.1"
    }

    // The release build is signed with a key that is never in the repository. Its location and
    // passwords are read from android/keystore.properties (git-ignored), with the lines
    // storeFile=, storePassword=, keyAlias= and keyPassword=. Without that file the release build
    // still compiles, unsigned.
    val keystoreFile = rootProject.file("keystore.properties")
    val keystore = Properties().apply { if (keystoreFile.isFile) keystoreFile.inputStream().use { load(it) } }
    signingConfigs {
        if (keystoreFile.isFile) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
        // A second copy of the debug app that installs beside the first, for trying first launch on a
        // device without disturbing the one already set up.
        create("fresh") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".fresh"
            matchingFallbacks += "debug"
        }
        // The app as users get it, not as a debug build runs, signed with the debug key so it installs over the
        // debug app and keeps its data: for judging how fast and smooth the screens are.
        create("quick") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    sourceSets.getByName("test").kotlin.srcDir(rootProject.file("core/src/testShared/kotlin"))

    buildFeatures {
        compose = true
    }

    // The app's engine is tested on a PC, on a stand-in for Android: see app/src/test.
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.logging", "stdout")
            val order = providers.gradleProperty("order").orNull
            providers.gradleProperty("testGroup").orNull?.let { group ->
                fun files(classes: List<String>) = classes.map { name -> "**/$name.class" }
                // In another order the group is told to the one class that runs its tests: see OtherOrder in the tests.
                if (order != null) it.systemProperty(if (group == "others") "orderNot" else "orderOf", (if (group == "others") testGroups.values.flatten() else testGroups.getValue(group)).joinToString(","))
                else if (group == "others") it.exclude(files(testGroups.values.flatten())) else it.include(files(testGroups.getValue(group)))
            }
            // -Porder=<number>: every test once, classes and tests shuffled by that number. Without it, in the usual order.
            if (order != null) { it.systemProperty("order", order); it.include("**/OtherOrder.class") } else it.exclude("**/OtherOrder*.class")
            // For a look at what every test leaves behind: it is written to this file, and no test fails for it (see Alone in the tests).
            providers.gradleProperty("alone").orNull?.let { file -> it.systemProperty("alone", file) }
            // The tests make many folders. They go to one place of their own, emptied before and after, and not to the computer's temporary files.
            val temp = layout.buildDirectory.dir("tmp/${it.name}/files").get().asFile
            it.systemProperty("java.io.tmpdir", temp.path)
            // Android as the tests stand on it is fetched once, by Gradle, and kept with everything else it fetches. Each test asking for it by itself is turned away by the server.
            it.dependsOn("androidForTests")
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("android-for-tests").get().asFile.path)
            it.doFirst { temp.deleteRecursively(); temp.mkdirs() }
            it.doLast { temp.deleteRecursively() }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The Windows helper that sets up a server is not carried inside the app: it is downloaded on the PC from the project's page,
// so that a change to it needs no new app and an older app hands out no older helper (PR-SETUP-4).

// As Robolectric 4.14.1 names them: the Android of the tests' @Config(sdk = [34]), and the newest it knows, which it reads beside it. Each by itself,
// as Gradle would keep only the newer of two versions.
val androidForTests = listOf("14-robolectric-10818077-i7", "15-robolectric-12650502-i7").map {
    configurations.detachedConfiguration(project.dependencies.create("org.robolectric:android-all-instrumented:$it")).apply { isTransitive = false }
}
tasks.register<Sync>("androidForTests") {
    from(androidForTests)
    into(layout.buildDirectory.dir("android-for-tests"))
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // A debugging client, used to reach emulator folders Android hides from other apps. Apache-2.0.
    implementation("com.flyfishxu:kadb:2.1.5")
    // Draws the QR codes shown during setup. Apache-2.0.
    implementation("com.google.zxing:core:3.5.3")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    // A stand-in for Android that runs on a PC. MIT.
    testImplementation("org.robolectric:robolectric:4.14.1")
    // Runs the app's own screens in a test, on a PC: what a page shows and what a press does. Apache-2.0. Not in the app itself.
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
