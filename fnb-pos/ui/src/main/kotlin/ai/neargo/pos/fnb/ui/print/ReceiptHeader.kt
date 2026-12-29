package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.core.printing.PrintSettingsStore
import ai.neargo.pos.core.printing.ReceiptLayout
import ai.neargo.pos.fnb.ui.session.StoreTitle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull

/**
 * 小票抬头跟着门店：抬头、页脚、统编每家店各记各的，换店时整组换掉，不会印到下一家的小票上。
 * 没改过抬头就用店名。示范模式自带的示范店名和假统编要清掉。份数、要不要印条码这些是这台机器的，换店不变。
 * Pocket 的同一段在它的应用里，脚手架收进去后删掉这个文件。
 */
class ReceiptHeader(private val prints: PrintSettingsStore, private val settings: SettingsRepository, private val title: StoreTitle) {
    /** 一直跟着跑：换店、改店名都会再来一次 */
    suspend fun follow() {
        title.now.mapNotNull { c -> c?.let { it.no to it.name.orEmpty().trim().take(MAX) } }.distinctUntilChanged().collect { (no, name) -> align(no, name) }
    }

    /** 按门店编号判断有没有换店：两家店可以同名。店名还没读到也要先换掉上一家的 */
    private suspend fun align(no: String, name: String) {
        val from = settings.getString(STORE)?.takeIf { it.isNotEmpty() }
        val moved = from != null && from != no
        if (!moved && name.isEmpty()) return
        val last = settings.getString(LAST)
        if (!moved) prints.update { it.copy(layout = apply(it.layout, name, last)) }
        else {
            settings.putString(KEPT + from, Kept.of(prints.settings.value.layout, last).line())
            val mine = Kept.read(settings.getString(KEPT + no))
            prints.update { it.copy(layout = apply(mine.on(it.layout), name, mine.auto)) }
        }
        settings.putString(LAST, name)
        settings.putString(STORE, no)
    }

    /** 一家店自己的那几栏。[auto] 当时自动填的店名；没来过的店全空，页脚用缺省 */
    internal data class Kept(val header: String = "", val footer: String = ReceiptLayout().footer, val taxId: String = "", val auto: String = "") {
        fun on(l: ReceiptLayout) = l.copy(header = header, footer = footer, taxId = taxId)
        fun line() = listOf(header, footer, taxId, auto).joinToString(CUT)

        companion object {
            private const val CUT = "\u001F"
            fun of(l: ReceiptLayout, auto: String?) = Kept(l.header, l.footer, l.taxId, auto.orEmpty())
            fun read(line: String?) = line?.split(CUT)?.takeIf { it.size == 4 }?.let { (h, f, t, a) -> Kept(h, f, t, a) } ?: Kept()
        }
    }

    companion object {
        /** 上次自动填的店名、现在这份抬头属于哪家店、各家店各自的 */
        private const val LAST = "pad_receipt_header"
        private const val STORE = "pad_receipt_store"
        private const val KEPT = "pad_receipt_of_"
        private const val MAX = 24
        private val SAMPLE = ReceiptLayout.DEMO

        /** [last]：上次自动填的店名，也算没改过 */
        fun apply(l: ReceiptLayout, store: String, last: String?) = l.copy(
            header = if (l.header.isBlank() || l.header == SAMPLE.header || l.header == last) store else l.header,
            taxId = if (l.taxId == SAMPLE.taxId) "" else l.taxId,
        )
    }
}
