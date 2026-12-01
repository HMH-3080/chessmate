import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.3.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21"
    id("org.jetbrains.compose") version "1.12.2"
}

group = "dev.chessmate"
version = "1.3.1"

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Hermetic: never read or write the user's preferences, never make noise, and keep Skiko's
    // extracted natives inside the build directory (works with a read-only home).
    systemProperty("chess.noPrefs", "true")
    systemProperty("chess.noSound", "true")
    systemProperty("skiko.data.path", layout.buildDirectory.dir("skiko-test").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = false
    }
}

/** Renders the UI off-screen to build/screenshots for visual review. */
tasks.register<JavaExec>("screenshot") {
    group = "verification"
    description = "Render the app UI off-screen into build/screenshots"
    dependsOn("testClasses")
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("chess.ui.ScreenshotHarnessKt")
    args(layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
    systemProperty("skiko.data.path", layout.buildDirectory.dir("skiko").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
    systemProperty("chess.noPrefs", "true")
    systemProperty("chess.noSound", "true")
}

compose.desktop {
    application {
        mainClass = "chess.ui.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "ChessMate"
            packageVersion = "1.3.1"
            description = "A chess game built with Compose Multiplatform"
            vendor = "dev.chessmate"
            linux {
                iconFile.set(project.file("icons/chess.png"))
                menuGroup = "Games"
                appCategory = "Game"
            }
        }
    }
}
