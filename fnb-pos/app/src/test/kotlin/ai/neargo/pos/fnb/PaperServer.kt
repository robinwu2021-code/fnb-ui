package ai.neargo.pos.fnb

import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** 假的网口印表机，走真的 TCP：回状态查询，收下的单一张张留着 */
class PaperServer {
    private val server = ServerSocket(0)
    val address = "127.0.0.1:${server.localPort}"
    val slips = CopyOnWriteArrayList<ByteArray>()
    @Volatile var noPaper = false

    init { thread(isDaemon = true) { while (!server.isClosed) try { val s = server.accept(); thread(isDaemon = true) { serve(s) } } catch (e: java.io.IOException) { break } } }

    private fun serve(s: Socket) = try {
        s.use {
            val slip = ByteArrayOutputStream(); val input = s.getInputStream()
            while (true) {
                val b = input.read(); if (b < 0) break
                // DLE EOT n：问状态
                if (b == 0x10) { input.read(); val n = input.read(); s.getOutputStream().run { write(if (noPaper && n == 4) 0x72 else 0x12); flush() } } else slip.write(b)
            }
            if (slip.size() > 0) slips += slip.toByteArray()
        }
    } catch (e: java.io.IOException) { }

    fun close() = server.close()
}

/** 进「列印與周邊」，再到其中一页 */
fun PadRule.openPrint(page: String? = null) { toManage(); tap("列印與周邊"); waitFor("打印設定"); page?.let { tap(it) } }
