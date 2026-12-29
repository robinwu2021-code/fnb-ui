package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.LocalOfflineCash
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.TextAction
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingActions
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.sync.TradeWritebackIssues
import ai.neargo.pos.core.sync.WritebackIssue
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.dine.Load
import ai.neargo.pos.feature.dine.d
import ai.neargo.pos.feature.dine.hint
import ai.neargo.pos.feature.dine.o
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.sale.R as SaleR
import ai.neargo.pos.feature.sale.SyncConflictController
import ai.neargo.pos.feature.sale.SyncController
import ai.neargo.pos.feature.sale.SyncScopeFilter
import ai.neargo.pos.feature.sale.SyncTrigger
import ai.neargo.pos.feature.sale.SyncUi
import ai.neargo.pos.feature.sale.WRITEBACK_ABANDON
import ai.neargo.pos.feature.sale.writebackWord
import ai.neargo.pos.fnb.ui.dine.DinePage
import ai.neargo.pos.fnb.ui.dine.rememberOnline
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 要写原因、要授权的一步：放弃、作废 */
internal class SyncAsk(val title: String, val body: String, val ok: String, val label: String, val hint: String, val needed: String, val submit: (String) -> Unit)

/** 離線與待同步：左边是没传上去的，右边是笔数和「立即同步」；冲突也在左边直接处理 */
@Composable
fun SyncScreen(onBack: () -> Unit) {
    val koin = getKoin(); val net = koinInject<NetworkStatus>(); val notify = rememberNotify(); val scope = rememberCoroutineScope()
    val trigger = remember { koin.getOrNull<SyncTrigger>() ?: SyncTrigger.None }
    val c = remember { SyncController(koin.getOrNull(), koin.getOrNull(), net, trigger, koin.getOrNull<SyncScopeFilter>() ?: SyncScopeFilter.All, koin.getOrNull(), scope, koin.getOrNull<TradeWritebackIssues>()) }
    val fix = remember { SyncConflictController(koin.getOrNull(), net, trigger, scope) }
    val ui by c.ui.collectAsState(); val cards by fix.cards.collectAsState(); var ask by remember { mutableStateOf<SyncAsk?>(null) }
    DinePage(word(SaleR.string.sl_sync_title), onBack, if (ui.loaded) Load.Ready(ui) else Load.Loading, {}, side = { SyncFacts(ui) }, buttons = {
        PosButton(word(SaleR.string.sl_sync_now), { notify(c.syncNow()) }, Modifier.fillMaxWidth(), enabled = ui.pending > 0, icon = "upload")
    }) {
        if (ui.engineMissing) PosNotice(word(SaleR.string.sl_sync_off), tone = Tone.Warn, icon = "shield")
        if (cards.isNotEmpty()) { GroupTitle(word(SaleR.string.sl_cf_title)); cards.forEach { ConflictRow(it, fix) { a -> ask = a } } }
        SyncFailures(ui, c) { ask = it }
        SyncDocs(ui)
        LegacyRows(ui.legacy, c) { ask = it }
        if (ui.outstanding == 0 && ui.drafts.isEmpty()) EmptyState(word(SaleR.string.sl_sync_nothing), icon = "check")
        PosNotice(word(SaleR.string.sl_sync_foot), icon = "shield")
    }
    ask?.let { SyncAskDialog(it) { ask = null } }
}

/** 同步的字在收款那一包里 */
@Composable
internal fun word(res: Int, vararg args: Any) = stringResource(res, *args)

@Composable
private fun SyncFacts(ui: SyncUi) {
    val online = rememberOnline()
    PosCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusCircle(if (online) Tone.Ok else Tone.Bad, icon = if (online) "wifi" else "wifix", size = 48.dp)
            Column(Modifier.weight(1f)) {
                PosText(word(if (online) SaleR.string.sl_sync_online else SaleR.string.sl_sync_offline), TextRole.CardTitle)
                PosText(word(if (online) SaleR.string.sl_sync_online_note else if (LocalOfflineCash.current) SaleR.string.sl_sync_offline_note else SaleR.string.sl_sync_offline_closed), TextRole.Caption)
            }
        }
        KeyValue(word(SaleR.string.sl_sync_count, ui.outstanding), "")
    }
    val open = ui.categories.filter { it.count > 0 }
    if (open.isNotEmpty()) PosCard(padding = CardPadding.List) { open.forEachIndexed { i, x -> PosListItem(x.title, subtitle = x.hint, icon = x.icon, divider = i < open.lastIndex, trailing = { PosTag("${x.count}", tone = Tone.Warn) }) } }
}

/** 传不上去的：可以重试；收款已入帐、只是桌单没更新的，也可以放弃 */
@Composable
private fun SyncFailures(ui: SyncUi, c: SyncController, onAsk: (SyncAsk) -> Unit) {
    val notify = rememberNotify(); val retry = stringResource(PosR.string.after_sale_retry)
    if (ui.failed.isNotEmpty()) {
        GroupTitle(word(SaleR.string.sl_sync_failed))
        PosCard(padding = CardPadding.List) { ui.failed.forEachIndexed { i, f -> PosListItem(f.title, subtitle = f.reason, icon = "alert", divider = i < ui.failed.lastIndex, trailing = { TrailingActions(listOf(TextAction(retry) { notify(c.retry(f.id)) })) }) } }
    }
    if (ui.writebackUnreadable.isNotEmpty()) PosNotice(word(SaleR.string.sl_wb_unreadable), tone = Tone.Warn, icon = "shield")
    if (ui.writebackFailed.isEmpty()) return
    val give = stringResource(PosR.string.rf_give_up)
    GroupTitle(word(SaleR.string.sl_wb_refused))
    PosCard(padding = CardPadding.List) {
        ui.writebackFailed.forEachIndexed { i, f ->
            val ask = giveUpAsk(f, c)
            PosListItem(writebackWord(f.title), subtitle = writebackWord(f.reason), icon = "alert", divider = i < ui.writebackFailed.lastIndex,
                trailing = { TrailingActions(listOf(TextAction(retry) { c.retryWriteback(f, notify) }, TextAction(give, danger = true) { onAsk(ask) })) })
        }
    }
}

@Composable
private fun giveUpAsk(f: WritebackIssue, c: SyncController): SyncAsk {
    val gate = LocalGate.current; val notify = rememberNotify()
    return SyncAsk(word(SaleR.string.sl_wb_give_title), word(SaleR.string.sl_wb_give_body, writebackWord(f.title), word(SaleR.string.sl_trade_dine)), stringResource(PosR.string.rf_give_up),
        word(SaleR.string.sl_cf_how), word(SaleR.string.sl_wb_how_hint), word(SaleR.string.sl_cf_need_note)) { why ->
        gate.guard(AdminActions.ManageDevice, "${f.title} · $why", label = WRITEBACK_ABANDON) { c.abandonWriteback(f, it?.name, why, notify) }
    }
}

@Composable
private fun SyncDocs(ui: SyncUi) {
    ui.waitingOthers.forEach { PosNotice(it, icon = "user") }
    if (ui.orders.isNotEmpty()) {
        GroupTitle(word(SaleR.string.sl_sync_orders))
        PosCard(padding = CardPadding.List) { ui.orders.forEachIndexed { i, o -> PosListItem(o.title, subtitle = o.subtitle, icon = o.icon, divider = i < ui.orders.lastIndex, trailing = { TrailingAmount(Money(o.amount ?: 0).format()) }) } }
    }
    if (ui.drafts.isNotEmpty()) {
        GroupTitle(word(SaleR.string.sl_sync_drafts))
        PosCard(padding = CardPadding.List) { ui.drafts.forEachIndexed { i, d -> PosListItem(d.title, subtitle = d.subtitle, icon = "note", divider = i < ui.drafts.lastIndex, trailing = { PosTag(word(SaleR.string.sl_sync_unsent), tone = Tone.Warn) }) } }
    }
}

@Composable
private fun SyncAskDialog(a: SyncAsk, onClose: () -> Unit) {
    var why by remember(a) { mutableStateOf("") }; var missing by remember(a) { mutableStateOf(false) }
    PosDialog(a.title, a.body, a.ok, onConfirm = { if (why.isBlank()) missing = true else { onClose(); a.submit(why.trim()) } }, onDismiss = onClose) {
        PosTextField(why, { why = it; missing = false }, label = a.label, hint = a.hint, error = if (missing) a.needed else null)
    }
}
