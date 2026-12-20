@file:Suppress("PropertyName")

import convention.android.emulator.AndroidSdkHelper
import java.io.ByteArrayOutputStream

plugins {
    id("androidEmulatorConvention")
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.detekt)
}

allprojects {
    apply(from = "$rootDir/ktlint.gradle.kts")
    apply(plugin = "io.gitlab.arturbosch.detekt")
    detekt {
        parallel = true
        ignoreFailures = false
    }
}

val CI_GRADLE = "CI_GRADLE"

tasks.register("setupAndroidCli") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    doLast { injected.androidSdkHelper().setupAndroidCli() }
}

tasks.register("listAndroidSdkPackages") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    doLast { injected.androidSdkHelper().listSdkPackages() }
}

abstract class Injected {

    @get:Inject abstract val execOperations: ExecOperations

    @get:Inject abstract val projectLayout: ProjectLayout

    fun runExec(commands: List<String>): String = object : ByteArrayOutputStream() {
        override fun write(p0: ByteArray, p1: Int, p2: Int) {
            print(String(p0, p1, p2))
            super.write(p0, p1, p2)
        }
    }.let { resultOutputStream ->
        execOperations.exec {
            commandLine = commands
            workingDir = projectLayout.projectDirectory.asFile
            standardOutput = resultOutputStream
            println("commandLine: ${this.commandLine.joinToString(separator = " ")}")
        }.apply { println("ExecResult: $this") }
        String(resultOutputStream.toByteArray())
    }

    fun androidSdkHelper() = AndroidSdkHelper(
        projectLayout = projectLayout,
        execWrapper = object : convention.android.emulator.ExecWrapper {
            override fun exec(commandLine: List<String>): String = runExec(commands = commandLine)
        }
    )
}
