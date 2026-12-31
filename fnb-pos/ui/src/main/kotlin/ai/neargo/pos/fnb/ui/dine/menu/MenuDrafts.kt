package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.feature.dine.MenuPickController
import ai.neargo.pos.fnb.ui.dine.rememberDineNotify
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 哪个人（门店＋员工）在哪张桌点的；[tableId] 为 null 是外带 */
internal data class DraftKey(val owner: String?, val tableId: String?, val plain: Boolean)

/** 一张桌正在点的菜。离开点菜页还留着，送厨送到一半离开也照样送完 */
internal class MenuDraft(repo: DineRepository, val key: DraftKey) {
    var notify: (String) -> Unit = {}
    var canPay: () -> Boolean = { true }
    /** 点菜页开着；关着时送完了不翻页 */
    var open = true
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val held = HeldMenu(repo, { c.ui.value.picks }, ::fresh)
    val c: MenuPickController = MenuPickController(held, scope, { notify(it) }, key.tableId, { canPay() }, key.plain)
    val gone get() = held.gone
    val picks get() = c.ui.value.picks
    /** 上次留下来的菜；改过就不再提醒 */
    var left: List<DishPick> = emptyList(); private set
    private val _checking = MutableStateFlow(false)
    /** 还没确认桌上是不是同一组客人，先不能送 */
    val checking: StateFlow<Boolean> = _checking.asStateFlow()
    private var party: String? = null

    fun resume() { open = true; left = picks; if (picks.isNotEmpty()) { party = partyOf(c.board); _checking.value = true } }
    fun reload() { c.reload() }
    fun show(b: DineBoard) = c.show(held.keep(b))
    fun partyOf(b: DineBoard?): String = key.tableId?.let { b?.orders?.get(it) }?.let { it.checkNo ?: it.openedAt }.orEmpty()

    /** 读到新的看板：桌上换了一组客人就不留 */
    private fun fresh(b: DineBoard) {
        if (!_checking.value) return
        val same = partyOf(b) == party
        scope.launch { if (!same) clear(); _checking.value = false }
    }

    fun clear() { repeat(picks.size) { c.setQty(0, 0) }; c.orderNote(""); c.round(null); left = emptyList() }
    fun tidy() { open = false; c.closeSheet(); c.keyword("") }
    fun close() = scope.cancel()
}

/** 点到一半的菜，全应用一份。按人、按桌分开放；只在内存里，关掉应用就没了 */
class MenuDrafts internal constructor(private val checkout: DineCheckout, private val owner: () -> String?) {
    private val kept = mutableMapOf<DraftKey, MenuDraft>()

    internal fun open(tableId: String?, plain: Boolean, repo: () -> DineRepository): MenuDraft {
        val key = DraftKey(owner(), tableId, plain)
        return kept[key]?.also { it.resume() } ?: MenuDraft(repo(), key).also { kept[key] = it }
    }

    /** 离开点菜页：没点东西、已经交给收银的不留 */
    internal fun leave(d: MenuDraft) {
        d.tidy()
        val charged = (checkout.pending.value as? DineCharge.TakeoutOrder)?.picks == d.picks && d.key.tableId == null
        if (d.key.owner == null || charged || d.picks.isEmpty() && !d.c.busy.value) drop(d)
    }

    /** 已经下单的先付单、外带：不能再留着，免得又下一次 */
    internal fun forget(tableId: String?) = kept.values.filter { it.key.owner == owner() && it.key.tableId == tableId }.forEach { it.clear(); if (!it.open) drop(it) }

    private fun drop(d: MenuDraft) { if (kept[d.key] === d) kept.remove(d.key); d.close() }

    /** 这张桌还有几份没送；桌上换了客人的不算 */
    internal fun unsent(tableId: String, b: DineBoard): Int =
        kept[DraftKey(owner(), tableId, false)]?.takeIf { it.partyOf(it.c.board) == it.partyOf(b) }?.c?.count() ?: 0
}

/** 点菜页取自己的那一份 */
@Composable
internal fun rememberMenuDraft(tableId: String?, plain: Boolean, canPay: () -> Boolean): MenuDraft {
    val koin = getKoin(); val drafts = koinInject<MenuDrafts>(); val notify = rememberDineNotify()
    val d = remember(koin, tableId, plain) { drafts.open(tableId, plain) { koin.get() } }
    SideEffect { d.notify = notify; d.canPay = canPay }
    DisposableEffect(d) { onDispose { drafts.leave(d) } }
    return d
}
