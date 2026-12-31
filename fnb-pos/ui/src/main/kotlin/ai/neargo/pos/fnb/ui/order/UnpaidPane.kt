package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RecordOf
import ai.neargo.pos.feature.dine.UnpaidCheck
import ai.neargo.pos.feature.dine.UnpaidChecksController
import ai.neargo.pos.feature.dine.UnpaidRelease
import ai.neargo.pos.feature.dine.UnpaidUi
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.printer.agent.dishes
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.canReview
import ai.neargo.pos.fnb.ui.dine.canStartCheckout
import ai.neargo.pos.fnb.ui.dine.check.DealCard
import ai.neargo.pos.fnb.ui.dine.check.DealRows
import ai.neargo.pos.fnb.ui.dine.check.DealSheets
import ai.neargo.pos.fnb.ui.dine.check.rememberDeals
import ai.neargo.pos.fnb.ui.dine.records.canSeeRecords
import ai.neargo.pos.fnb.ui.dine.rememberApprove
import ai.neargo.pos.fnb.ui.dine.rememberDinePay
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.MoreButton
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.cancel
import org.koin.compose.koinInject

/** 沒結的帳單：客人走了、桌子放出来了，帐单还开着。还收得到就补收，确定收不到才作废 */
@Composable
internal fun UnpaidPane(nav: OrderNav, toDine: ToDine, toPay: () -> Unit) {
    val notify = rememberNotify(); val say = rememberSay(); val net = koinInject<NetworkStatus>(); val checkout = koinInject<DineCheckout>()
    val collectOk = koinInject<DineRepository>().caps.release && canCollect() && canStartCheckout()
    val can by rememberUpdatedState(canReview()); val pay by rememberUpdatedState(collectOk)
    val deal = rememberDeals(stringResource(R.string.fnb_dine_ord_unpaid), notify, rememberApprove())
    val c = rememberController { UnpaidChecksController(get(), it, notify, { net.online.value }, { can }, say, checkout, { pay }, deal) }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val paging by c.paging.collectAsState(); val paid by checkout.unpaidPaid.collectAsState()
    val s = load.value; val x = ui.sheet; val till = rememberDinePay(toPay)
    ListDetailPage(
        null, load, { c.reload() }, orderTabs(nav),
        side = x?.let { b -> { UnpaidSide(UnpaidScene(c, ui, b, can, collectOk, b.no in paid, till::collect), toDine) } },
        empty = { OrderHint(R.string.fnb_dine_ord_unpaid_pick) },
    ) {
        if (s == null) return@ListDetailPage
        if (s.items.isEmpty()) return@ListDetailPage EmptyState(stringResource(R.string.fnb_dine_ord_unpaid_none), icon = "check")
        ListCard(s.items) { b, divider ->
            PosListItem(b.heading(), subtitle = listOfNotNull(b.release?.at ?: b.date, stringResource(R.string.fnb_dine_people_n, b.people), b.release?.owes()).filter { it.isNotBlank() }.joinToString(" · "),
                divider = divider, leading = { IconAvatar("receipt") }, onClick = { c.open(b) }, trailing = { TrailingTags(listOf(b.state(b.no in paid))) })
        }
        if (s.more) MoreButton(paging, c::more)
    }
    if (x != null) UnpaidAsk(c, ui)
}

/** 右边要用的一整组；[paid] 刚补收、等结清 */
internal class UnpaidScene(val c: UnpaidChecksController, val ui: UnpaidUi, val x: UnpaidCheck, val canVoid: Boolean, val canCollect: Boolean, val paid: Boolean, val charge: (DineCharge) -> Unit) {
    val deals get() = c.deals.takeIf { canCollect && !x.settling && !paid }
}

@Composable
private fun UnpaidCheck.heading() = release?.tables?.takeIf { it.isNotEmpty() }?.let { stringResource(DineR.string.dine_unpaid_table, it.joinToString("、")) + " · #${no.takeLast(4)}" } ?: "#${no.takeLast(4)}"

/** 欠多少；旧后端不给就不写 */
@Composable
private fun UnpaidRelease.owes() = owed.let { m -> if (m == null) stringResource(DineR.string.dine_unpaid_unknown) else if (m.isZero) stringResource(DineR.string.dine_unpaid_none) else stringResource(DineR.string.dine_unpaid_owed, m.format()) }

@Composable
private fun UnpaidCheck.state(paid: Boolean) = if (paid) TagSpec(stringResource(DineR.string.dine_release_collect_paid), Tone.Warn)
    else TagSpec(stringResource(if (settling) R.string.fnb_dine_st_settling else R.string.fnb_dine_ord_not_settled), Tone.Warn)

@Composable
private fun UnpaidSide(s: UnpaidScene, toDine: ToDine) {
    val deals = s.deals; val deal = deals?.ui?.collectAsState()?.value; val busy by s.c.busy.collectAsState(); val x = s.x; val fee = stringResource(DineR.string.dine_deal_fees)
    SidePane({ UnpaidButtons(s, busy) }) {
        PosText(x.heading(), TextRole.RowTitle)
        UnpaidFacts(s, showDue = deal?.quote == null)
        if (deals != null) {
            DealCard(deals, rememberOnline(), busy)
            deal?.quote?.let { q -> PosCard { DealRows(q, deal.deal.manual, listOf(fee to q.fee)) } }
        }
        if (canSeeRecords()) PosCard(padding = CardPadding.List) {
            PosListItem(stringResource(DineR.string.dine_record_title), icon = "list", divider = false, onClick = { toDine.go { log(RecordOf.Check, x.no, x.release?.tables.orEmpty().joinToString("、")) } })
        }
        if (s.ui.dishesFailed) PosNotice(stringResource(R.string.fnb_dine_ord_no_dishes), tone = Tone.Warn)
        PosNotice(stringResource(if (s.paid) DineR.string.dine_release_collect_paid else if (x.settling) DineR.string.dine_release_collect_settling else DineR.string.dine_release_collect_note), tone = if (s.paid) Tone.Warn else Tone.Neutral, icon = "info")
    }
    if (deals != null && deal?.sheet != null) DealSheets(deals, false, { listOf(fee to it.fee) }) { s.c.agree(s.charge) }
}

@Composable
private fun UnpaidFacts(s: UnpaidScene, showDue: Boolean) = PosCard {
    val x = s.x; val gone = stringResource(R.string.fnb_dine_ln_void)
    s.ui.dishes.orEmpty().forEach { KeyValue(it.name, if (it.voided) gone else "×${it.qty}", num = true) }
    DocumentNumberRow(stringResource(R.string.fnb_dine_ord_no), x.no)
    KeyValue(stringResource(R.string.fnb_dine_people), stringResource(R.string.fnb_dine_people_n, x.people), num = true)
    val r = x.release ?: return@PosCard
    r.at?.let { KeyValue(stringResource(DineR.string.dine_unpaid_at), it, num = true) }
    r.reason?.let { KeyValue(stringResource(DineR.string.dine_unpaid_reason), it) }
    // 有试算时以应收为准，这里的欠款是优惠前的
    if (showDue) KeyValue(stringResource(DineR.string.dine_unpaid_due), r.owed?.format() ?: stringResource(DineR.string.dine_unpaid_unknown), big = true, topBorder = true, num = true)
    if (r.owed == null) PosText(stringResource(DineR.string.dine_unpaid_unknown_note), TextRole.Caption)
}

@Composable
private fun UnpaidButtons(s: UnpaidScene, busy: Boolean) {
    if (s.paid) return
    val online = rememberOnline(); val settling = s.x.settling
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.canCollect) PosButton(stringResource(if (settling) DineR.string.dine_release_collect_go else DineR.string.dine_release_collect), { s.c.collect(s.charge) }, Modifier.fillMaxWidth(), enabled = online, loading = busy)
        if (settling) { if (canStartCheckout()) PosButton(stringResource(DineR.string.dine_release_collect_undo), s.c::undo, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = online && !busy) }
        else if (koinInject<DineRepository>().caps.checkCancel) {
            if (s.canVoid) PosButton(stringResource(R.string.fnb_dine_ord_void), s.c::ask, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = online && !busy)
            else PosNotice(stringResource(R.string.fnb_dine_ord_void_denied), tone = Tone.Warn, icon = "lock")
        }
    }
}

/** 先照没有欠款送；服务端说还欠钱，再请店员确认一次「不收了」 */
@Composable
private fun UnpaidAsk(c: UnpaidChecksController, ui: UnpaidUi) {
    if (!ui.ask) return
    val busy by c.busy.collectAsState(); val working = stringResource(R.string.fnb_dine_ord_working)
    if (ui.owes) PosDialog(stringResource(R.string.fnb_dine_ord_owe_ask), stringResource(R.string.fnb_dine_ord_owe_body, ui.reason.trim()), if (busy) working else stringResource(R.string.fnb_dine_ord_owe_ok), onConfirm = c::cancel, onDismiss = c::dismissAsk)
    else PosDialog(stringResource(R.string.fnb_dine_ord_void_ask), stringResource(R.string.fnb_dine_ord_void_body), if (busy) working else stringResource(R.string.fnb_dine_ord_void), onConfirm = c::cancel, onDismiss = c::dismissAsk,
        content = { PosTextField(ui.reason, c::reason, label = stringResource(PosR.string.rf_reason), error = if (ui.missing) stringResource(R.string.fnb_dine_ord_need_why) else null) })
}
