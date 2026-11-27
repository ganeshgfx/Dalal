package ganesh.gfx.dalal.shizuku

import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Runs in Shizuku's privileged process (shell UID 2000 or root UID 0).
 * Executes pm commands to enable/disable packages.
 */
class PackageManagerServiceImpl() : IPackageManagerService.Stub() {

    companion object {
        private const val TAG = "PkgMgrService"
        private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*$")
    }

    override fun enablePackage(packageName: String, userId: Int): OperationResult {
        return executeCommand("pm", "enable", "--user", userId.toString(), packageName)
    }

    override fun disablePackage(packageName: String, userId: Int): OperationResult {
        return executeCommand("pm", "disable-user", "--user", userId.toString(), packageName)
    }

    override fun isPackageEnabled(packageName: String, userId: Int): Boolean {
        val result = executeCommand("pm", "list", "packages", "--user", userId.toString(), "-e", packageName)
        return result.success && result.message.contains(packageName)
    }

    override fun readTextFile(path: String): String? {
        return try {
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "readTextFile failed: $path", e)
            null
        }
    }

    override fun writeTextFile(path: String, content: String): Boolean {
        return try {
            val file = File(path)
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
            true
        } catch (e: Exception) {
            Log.e(TAG, "writeTextFile failed: $path", e)
            false
        }
    }

    override fun destroy() {
        Log.i(TAG, "UserService destroy requested")
        System.exit(0)
    }

    private fun executeCommand(vararg args: String): OperationResult {
        // Validate package name argument (last arg for enable/disable, specific arg for list)
        val packageArg = args.lastOrNull().orEmpty()
        if (args[0] == "pm" && (args[1] == "enable" || args[1] == "disable-user")) {
            if (!PACKAGE_NAME_REGEX.matches(packageArg)) {
                return OperationResult(
                    success = false,
                    exitCode = -1,
                    message = "Invalid package name: $packageArg"
                )
            }
        }

        return try {
            Log.d(TAG, "Executing: ${args.joinToString(" ")}")
            val process = Runtime.getRuntime().exec(args)
            val stdout = BufferedReader(InputStreamReader(process.inputStream)).readText().trim()
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).readText().trim()
            val exitCode = process.waitFor()

            val output = buildString {
                if (stdout.isNotEmpty()) append(stdout)
                if (stderr.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append(stderr)
                }
            }

            Log.d(TAG, "Exit code: $exitCode, output: $output")

            OperationResult(
                success = exitCode == 0,
                exitCode = exitCode,
                message = output.ifEmpty { if (exitCode == 0) "Success" else "Unknown error" }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Command execution failed", e)
            OperationResult(
                success = false,
                exitCode = -1,
                message = "Exception: ${e.message}"
            )
        }
    }
}
