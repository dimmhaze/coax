package app.daze.night.desktop

import app.daze.night.playback.smart.BeatTracker
import java.nio.file.Files
import java.nio.file.Path

/** The source asset is used by tests without adding the 23 MB model to the Desktop installer. */
internal fun desktopBeatModelSourcePath(): String {
    val root = generateSequence(Path.of(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
        .firstOrNull { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
        ?: error("Could not locate the Daze repository root from ${System.getProperty("user.dir")}")
    val model = root.resolve("app/shared/android/src/main/assets").resolve(BeatTracker.MODEL_ASSET)
    check(Files.isRegularFile(model)) { "The checked-in beat model is missing at $model" }
    return model.toAbsolutePath().toString()
}
