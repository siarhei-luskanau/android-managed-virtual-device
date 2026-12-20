package convention.android.emulator

interface ExecWrapper {
    fun exec(commandLine: List<String>): String
}
