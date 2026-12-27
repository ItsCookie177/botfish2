package com.fishbot.ui.render

import androidx.compose.ui.test.SemanticsNodeInteraction
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File

/** Akar repo, dicari dari working directory test (modul app atau root repo). */
val REPO_ROOT: File = generateSequence(File("").absoluteFile) { it.parentFile }
    .firstOrNull { File(it, "app/src/main").isDirectory }
    ?: File("").absoluteFile

val APP_DIR: File = File(REPO_ROOT, "app")
val RENDER_OUTPUT_DIR: File = File(APP_DIR, "build/outputs/roborazzi")
val RENDER_RAW_DIR: File = File(APP_DIR, "build/tmp/roborazzi-raw")

/**
 * Merekam node Compose yang sudah dirender oleh Roborazzi/Robolectric.
 * File ditulis absolut ke folder output supaya tidak tergantung strategi path.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun SemanticsNodeInteraction.recordPng(fileName: String, dir: File = RENDER_OUTPUT_DIR) {
    dir.mkdirs()
    captureRoboImage(
        filePath = File(dir, fileName).absolutePath,
        roborazziOptions = RoborazziOptions(
            taskType = RoborazziTaskType.Record,
            recordOptions = RoborazziOptions.RecordOptions(),
        ),
    )
}
