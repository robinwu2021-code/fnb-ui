package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.sale.StoreQr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 出示过、还没让店员知道结果的收款码。[paid] 后来查到收到了，等店员看过再拿掉 */
data class ShownQr(val payOrderNo: String, val storeNo: String, val yuan: Long, val atMs: Long, val paid: Boolean = false) {
    val amount get() = Money(yuan)
    fun line() = listOf(payOrderNo, storeNo, yuan, atMs, if (paid) 1 else 0).joinToString("|")

    companion object {
        /** 旧存档只有四栏，没有「收到了」 */
        fun of(line: String?): ShownQr? = line?.split("|")?.takeIf { it.size == 4 || it.size == 5 }?.let { p ->
            ShownQr(p[0].ifEmpty { return null }, p[1], p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: return null, p.getOrNull(4) == "1")
        }
    }
}

/** 升级前平板自己记的收款码。新的都记在脚手架的 `ShownQrs`；这里只把旧的读出来提醒完，之后可以删 */
class QrMemo(private val read: suspend () -> String?, private val write: suspend (String) -> Unit, private val clock: () -> Long = System::currentTimeMillis) {
    constructor(settings: SettingsRepository) : this({ settings.getString(KEY) }, { settings.putString(KEY, it) })

    private val state = MutableStateFlow<List<ShownQr>>(emptyList())
    val left: StateFlow<List<ShownQr>> = state.asStateFlow()
    private val lock = Mutex()
    private var loaded = false

    suspend fun load() = lock.withLock { fill() }
    suspend fun shown(qr: StoreQr, total: Money) = change { l -> l + ShownQr(qr.id, qr.storeNo.orEmpty(), total.yuan, clock()) }
    /** 有结果、店员也知道了 */
    suspend fun settled(payOrderNo: String) = change { l -> l.filter { it.payOrderNo != payOrderNo } }
    /** 离开之后才查到收到了：留着告诉店员 */
    suspend fun paid(q: ShownQr) = change { l -> l.filter { it.payOrderNo != q.payOrderNo } + q.copy(paid = true) }

    /** 太久的不再提醒：码早就失效，要到后台对帐 */
    private suspend fun fill() {
        if (loaded) return
        state.value = read().orEmpty().lines().mapNotNull(ShownQr::of).filter { clock() - it.atMs < KEEP_MS }
        loaded = true
    }

    private suspend fun change(by: (List<ShownQr>) -> List<ShownQr>) = lock.withLock {
        fill()
        val next = by(state.value)
        if (next != state.value) { state.value = next; write(next.joinToString("\n") { it.line() }) }
    }

    private companion object { const val KEY = "pad_shown_qr"; const val KEEP_MS = 24 * 3600_000L }
}
