package dev.rendid.raikirix

import android.os.RemoteException
import java.io.BufferedReader
import java.io.InputStreamReader

class AngleUserService : IAngleService.Stub() {
    @Throws(RemoteException::class)
    override fun exec(command: String): String {
        require(command.length <= 4096) { "Comando muito longo" }
        val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        val code = process.waitFor()
        if (code != 0) throw RemoteException(output.ifBlank { "Comando terminou com código $code" })
        return output
    }

    override fun destroy() {
        System.exit(0)
    }
}
