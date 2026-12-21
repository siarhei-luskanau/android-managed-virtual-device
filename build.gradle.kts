@file:Suppress("PropertyName")

import convention.android.emulator.AndroidSdkHelper
import java.io.ByteArrayOutputStream
import java.util.Properties
import org.apache.tools.ant.taskdefs.condition.Os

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

tasks.register("ciBuildAndTest") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    doLast {
        injected.gradlew(
            "clean",
            "ktlintCheck",
            "detekt",
            "lint",
            "assembleDebug"
        )
    }
}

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

tasks.register("installManagedDeviceImage") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    val apiLevel = providers.gradleProperty("apiLevel").map(String::toInt)
    doLast { injected.androidSdkHelper().installManagedDeviceImage(apiLevel = apiLevel.get()) }
}

tasks.register("devAll") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    doLast {
        injected.gradlew(
            "clean",
            "ktlintFormat",
            "ciBuildAndTest"
        )
    }
}

tasks.register("devEmulatorAll") {
    group = CI_GRADLE
    val injected = project.objects.newInstance<Injected>()
    doLast {
        injected.gradlew("setupAndroidCli")
        injected.gradlew("listAndroidSdkPackages")
        injected.gradlew("cleanManagedDevices", "--unused-only")
        (27..35).forEach { apiLevelIt ->
            injected.gradlew("installManagedDeviceImage", "-PapiLevel=$apiLevelIt")
            val name =
                listOf(
                    "managedVirtualDevice",
                    apiLevelIt.toString()
                ).joinToString(separator = "")
            injected.gradlew(
                "${name}DebugAndroidTest",
                "-Pandroid.testInstrumentationRunnerArguments.class=" +
                    "siarhei.luskanau.managed.virtual.device.ExampleInstrumentedTest",
                "-Pandroid.testoptions.manageddevices.emulator.gpu=swiftshader_indirect",
                "--enable-display"
            )
        }
        injected.gradlew("cleanManagedDevices")
    }
}

abstract class Injected {

    @get:Inject abstract val fs: FileSystemOperations

    @get:Inject abstract val execOperations: ExecOperations

    @get:Inject abstract val projectLayout: ProjectLayout

    fun gradlew(vararg tasks: String, addToSystemProperties: Map<String, String>? = null) {
        execOperations.exec {
            commandLine = mutableListOf<String>().also { mutableArgs ->
                mutableArgs.add(
                    projectLayout.projectDirectory.file(
                        if (Os.isFamily(Os.FAMILY_WINDOWS)) "gradlew.bat" else "gradlew"
                    ).asFile.path
                )
                mutableArgs.addAll(tasks)
                addToSystemProperties?.toList()?.map { "-D${it.first}=${it.second}" }?.let {
                    mutableArgs.addAll(it)
                }
                mutableArgs.add("--stacktrace")
            }
            val sdkDirPath = Properties().apply {
                val propertiesFile = projectLayout.projectDirectory.file("local.properties").asFile
                if (propertiesFile.exists()) {
                    load(propertiesFile.inputStream())
                }
            }.getProperty("sdk.dir")
            if (sdkDirPath != null) {
                val platformToolsDir = "$sdkDirPath${File.separator}platform-tools"
                val pathEnvironment = System.getenv("PATH").orEmpty()
                if (!pathEnvironment.contains(platformToolsDir)) {
                    environment = environment.toMutableMap().apply {
                        put("PATH", "$platformToolsDir:$pathEnvironment")
                    }
                }
            }
            if (System.getenv("JAVA_HOME") == null) {
                System.getProperty("java.home")?.let { javaHome ->
                    environment = environment.toMutableMap().apply {
                        put("JAVA_HOME", javaHome)
                    }
                }
            }
            if (System.getenv("ANDROID_HOME") == null && sdkDirPath != null) {
                environment = environment.toMutableMap().apply {
                    put("ANDROID_HOME", sdkDirPath)
                }
            }
            println("commandLine: ${this.commandLine}")
        }.apply { println("ExecResult: ${this.exitValue}") }
    }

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
