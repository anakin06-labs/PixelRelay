plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)
}

// What the tests of the app need as well.
sourceSets["test"].java.srcDir("src/testShared/kotlin")

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    // Unpacks LZMA, for compressed disc images. 0BSD.
    implementation("org.tukaani:xz:1.13")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    // Some tests read files outside this module. Named here, a change to one runs the tests again.
    inputs.files(rootDir.resolve("../server/windows"), rootDir.resolve("../docs"), rootDir.resolve("../README.md"), rootDir.resolve("qa/emulator-list.py"), rootDir.resolve("app/src/main")).withPathSensitivity(PathSensitivity.RELATIVE)
    // A throwaway RomM to try the app against, when server/try-romm.py has started one.
    inputs.property("tryRomm", System.getenv("PIXELRELAY_TRY_ROMM").orEmpty())
    // The tests make many folders. They go to one place of their own, emptied before and after, and not to the computer's temporary files.
    val temp = layout.buildDirectory.dir("tmp/test/files").get().asFile
    systemProperty("java.io.tmpdir", temp.path)
    doFirst { temp.deleteRecursively(); temp.mkdirs() }
    doLast { temp.deleteRecursively() }
}

// Developer tool: run the backup logic on a PC against a real server. See DesktopCheck.kt.
tasks.register<JavaExec>("desktopCheck") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("io.github.anakin06labs.pixelrelay.core.DesktopCheckKt")
    args = (project.findProperty("checkArgs") as String? ?: "").split("|").filter { it.isNotBlank() }
}
