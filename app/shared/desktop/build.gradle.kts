import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

dependencies {
    implementation(project(":sharedUi"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

compose.desktop {
    application {
        mainClass = "app.daze.night.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Daze"
            packageVersion = (rootProject.extra["dazeVersionName"] as String).substringBefore('-')
            macOS {
                bundleID = "app.daze.night"
                iconFile.set(file("../../desktop/macos/icon.icns"))
            }
            windows {
                menuGroup = "Daze"
                iconFile.set(file("../../desktop/windows/icon.ico"))
            }
            linux {
                iconFile.set(file("../../desktop/linux/icon.png"))
            }
        }
    }
}
