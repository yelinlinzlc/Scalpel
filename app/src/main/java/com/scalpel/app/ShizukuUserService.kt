package com.scalpel.app

import android.content.Context
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Runs inside a process spawned by the Shizuku server (uid 0 or 2000 depending on how Shizuku was started).
 * Commands are executed through `sh -c` and the exit code is appended to the output.
 */
@Keep
class ShizukuUserService : IUserService.Stub {

    constructor() : super()

    @Keep
    constructor(context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun run(cmd: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            output + "\n__SC_EXIT__=" + code
        } catch (t: Throwable) {
            "\n__SC_EXIT__=127\n" + (t.message ?: t.javaClass.simpleName)
        }
    }
}
