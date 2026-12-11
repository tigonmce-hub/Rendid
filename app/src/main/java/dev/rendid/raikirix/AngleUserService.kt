package dev.rendid.raikirix

import android.os.RemoteException
import java.io.BufferedReader
import java.io.InputStreamReader

class AngleUserService : IAngleService.Stub() {
    @Throws(RemoteException::class)
    override fun exec(command: String): String {
        require(command.length <= 4096) { "Comando muito longo" }
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
        val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
        val code = process.waitFor()
        if (code != 0) throw RemoteException(stderr.ifBlank { "Comando terminou com código $code" })
        return stdout
    }

    override fun destroy() {
        System.exit(0)
    }
}
