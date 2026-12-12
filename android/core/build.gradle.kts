plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

// Developer tool: run the backup logic on a PC against a real server. See DesktopCheck.kt.
tasks.register<JavaExec>("desktopCheck") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.anakin06labs.pixelrelay.core.DesktopCheckKt")
    args = (project.findProperty("checkArgs") as String? ?: "").split("|").filter { it.isNotBlank() }
}
