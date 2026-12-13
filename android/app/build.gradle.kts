import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    // Several libraries ship the same licence notes at the same path; keep one copy of each.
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
        // The version lives in the repository's pyproject.toml until the Python package is retired.
        versionCode = 1
        versionName = "0.1.0"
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
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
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
}
