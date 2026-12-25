import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

sourceSets {
    main {
        resources.srcDir(rootProject.file("assets"))
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.example.a24_hr_clock.desktop.MainKt"

        // Low-RAM, zero-GPU, low-JIT-overhead profile for an always-on desktop clock widget.
        jvmArgs += listOf(
            "-Xms16m",
            "-Xmx96m",
            "-XX:+UseSerialGC",
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=20",
            "-XX:MaxMetaspaceSize=64m",
            "-XX:TieredStopAtLevel=1",
            "-XX:ReservedCodeCacheSize=24m",
            "-Dsun.java2d.d3d=false",
            "-Dsun.java2d.opengl=false",
            "-Dskiko.renderApi=SOFTWARE_FAST"
        )

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "24-Hour Clock"
            packageVersion = "1.0.0"
            description = "24-Hour Circadian Clock & Event Sync Widget"

            windows {
                iconFile.set(rootProject.file("assets/app_icon.ico"))
                menuGroup = "24-Hour Clock"
                shortcut = true
            }
            macOS {
                iconFile.set(rootProject.file("assets/app_icon.png"))
            }
            linux {
                iconFile.set(rootProject.file("assets/app_icon.png"))
            }
        }
    }
}
