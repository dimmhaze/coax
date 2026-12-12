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
        maven("https://jitpack.io")
    }
}

rootProject.name = "Daze"

include(":shared")
project(":shared").projectDir = file("app/shared")
include(":sharedUi")
project(":sharedUi").projectDir = file("app/shared/ui")
// One desktop app for Windows, macOS and Linux; per-system parts live in app/desktop/{windows,macos,linux}.
include(":app:desktop")

val androidSdk: String? = file("local.properties")
    .takeIf { it.isFile }
    ?.let { f -> java.util.Properties().apply { f.inputStream().use(::load) } }
    ?.getProperty("sdk.dir")
    ?.trim()
    ?: System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")

if (androidSdk != null && file(androidSdk).isDirectory) {
    include(":sharedAndroid")
    project(":sharedAndroid").projectDir = file("app/shared/android")
    include(":mobile")
    project(":mobile").projectDir = file("app/android/mobile")
    include(":tv")
    project(":tv").projectDir = file("app/android/tv")
} else {
    logger.lifecycle("No Android SDK found: building the desktop targets only.")
}
