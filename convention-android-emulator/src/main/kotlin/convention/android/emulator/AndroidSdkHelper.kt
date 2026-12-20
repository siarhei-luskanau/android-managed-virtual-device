package convention.android.emulator

import java.io.FileOutputStream
import java.net.URI
import org.apache.tools.ant.taskdefs.condition.Os
import org.gradle.api.file.ProjectLayout

class AndroidSdkHelper(projectLayout: ProjectLayout, private val execWrapper: ExecWrapper) {

    private val androidSdkConfig = AndroidSdkConfig(projectLayout = projectLayout)

    fun setupAndroidCli() {
        downloadAndroidCli()
        android("info")
        android("sdk", "install", "platform-tools")
        android("sdk", "list")
    }

    fun listSdkPackages() {
        android("sdk", "list", "--all")
    }

    private fun downloadAndroidCli() {
        val androidCli = androidSdkConfig.androidCli
        val url = androidCliUrl()
        androidCli.parentFile.mkdirs()
        println("downloading: $url")
        URI(url).toURL().openStream().use { input ->
            FileOutputStream(androidCli).use { output -> input.copyTo(output) }
        }
        androidCli.setExecutable(true)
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
            val arch = when (System.getProperty("os.arch")) {
                "aarch64", "arm64" -> "arm64"
                else -> "x86_64"
            }
            return when {
                Os.isFamily(Os.FAMILY_WINDOWS) -> "$ANDROID_CLI_BASE_URL/windows_x86_64/android.exe"
                Os.isFamily(Os.FAMILY_MAC) -> "$ANDROID_CLI_BASE_URL/darwin_$arch/android"
                else -> "$ANDROID_CLI_BASE_URL/linux_$arch/android"
            }
        }
    }
}
