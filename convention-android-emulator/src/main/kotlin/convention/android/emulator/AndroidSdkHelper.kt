package convention.android.emulator

import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.apache.tools.ant.taskdefs.condition.Os
import org.gradle.api.file.ProjectLayout

class AndroidSdkHelper(projectLayout: ProjectLayout, private val execWrapper: ExecWrapper) {

    private val androidSdkConfig = AndroidSdkConfig(projectLayout = projectLayout)

    fun setupAndroidCli() {
        downloadAndroidCli()
        androidSdkConfig.printSdkPath()
        android("info")
        android("sdk", "install", "platform-tools")
    }

    fun listSdkPackages() {
        android("sdk", "list", "--all")
    }

    fun installManagedDeviceImage(apiLevel: Int) {
        androidSdkConfig.printSdkPath()
        android("sdk", "install", "emulator", systemImageSdkId(apiLevel = apiLevel))
    }

    internal fun systemImageSdkId(apiLevel: Int, tag: String = "google_apis"): String {
        val platform = if (apiLevel >= 37) "$apiLevel.0" else "$apiLevel"
        val abi = when {
            isArm64() -> "arm64-v8a"
            apiLevel >= 30 -> "x86_64"
            else -> "x86"
        }
        return "system-images/android-$platform/$tag/$abi"
    }

    private fun downloadAndroidCli() {
        val androidCli = androidSdkConfig.androidCli
        val url = androidCliUrl()
        androidCli.parentFile.mkdirs()
        println("downloading: $url")
        val tempFile = File(androidCli.parentFile, "${androidCli.name}.download")
        URI(url).toURL().openStream().use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        }
        tempFile.setExecutable(true)
        Files.move(tempFile.toPath(), androidCli.toPath(), StandardCopyOption.REPLACE_EXISTING)
        println("downloaded: $androidCli")
    }

    private fun android(vararg args: String): String = execWrapper.exec(
        commandLine = listOf(
            androidSdkConfig.androidCli.absolutePath,
            "--no-metrics",
            "--sdk=${androidSdkConfig.sdkDirPath}"
        ) + args
    )

    companion object {
        private const val ANDROID_CLI_BASE_URL = "https://dl.google.com/android/cli/latest"

        private fun androidCliUrl(): String {
            val arch = if (isArm64()) "arm64" else "x86_64"
            return when {
                Os.isFamily(Os.FAMILY_WINDOWS) -> "$ANDROID_CLI_BASE_URL/windows_x86_64/android.exe"
                Os.isFamily(Os.FAMILY_MAC) -> "$ANDROID_CLI_BASE_URL/darwin_$arch/android"
                else -> "$ANDROID_CLI_BASE_URL/linux_$arch/android"
            }
        }
    }
}

internal fun isArm64(): Boolean = System.getProperty("os.arch") in setOf("aarch64", "arm64")
