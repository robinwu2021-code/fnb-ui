package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.catalog.CatalogActions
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
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.ExceptionAction
import ai.neargo.pos.feature.dine.ExceptionItem
import ai.neargo.pos.feature.dine.ExceptionKind
import ai.neargo.pos.feature.dine.ExceptionsUi
import ai.neargo.pos.feature.dine.LeftWork
import ai.neargo.pos.feature.dine.OrderException
import ai.neargo.pos.feature.dine.OrderExceptionsController
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.feature.orders.actions
import ai.neargo.pos.feature.printer.agent.dishes
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.sale.note
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.ReloadOnResume
import ai.neargo.pos.fnb.ui.dine.canReview
import ai.neargo.pos.fnb.ui.dine.rememberOnline
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.shift.SidePane
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/** 訂單異常：没送到厨房、缺货没退钱、别处退过款……逐笔处理；没有权限的只能看 */
@Composable
internal fun ExceptionsPane(nav: OrderNav, toDine: ToDine) {
    val notify = rememberNotify(); val net = koinInject<NetworkStatus>(); val can by rememberUpdatedState(canReview())
    val c = rememberController { OrderExceptionsController(get(), it, notify, { net.online.value }) { can } }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState(); val paging by c.paging.collectAsState(); val waiting by c.open.collectAsState()
    val s = load.ready; val e = ui.sheet
    OrderFrame(nav, load, { c.reload() }, e?.let { x -> { ExceptionSide(c, x, busy, can, toDine) } }, R.string.fnb_dine_ord_exc_pick, head = {
        SegmentedControl(listOf(stringResource(R.string.fnb_dine_ord_todo) + (waiting?.let { " $it" } ?: ""), stringResource(R.string.fnb_dine_ord_handled)), ui.tab, c::tab)
    }) {
        if (s == null) return@OrderFrame
        if (!can && ui.tab == 0) PosNotice(stringResource(DineR.string.dine_exc_view_only), icon = "lock")
        if (s.items.isEmpty()) return@OrderFrame EmptyState(stringResource(if (ui.tab == 0) R.string.fnb_dine_ord_exc_none else R.string.fnb_dine_ord_exc_none_done), icon = "check")
        PosCard(padding = CardPadding.List) {
            s.items.forEachIndexed { i, x ->
                PosListItem(x.title, subtitle = listOf(x.at, x.dishes()).filter { it.isNotBlank() }.joinToString(" · "), divider = i < s.items.lastIndex, leading = { IconAvatar(x.kind.icon) }, onClick = { c.open(x) },
                    trailing = { TrailingTags(listOf(if (x.handled) TagSpec(x.result ?: stringResource(R.string.fnb_dine_ord_handled), Tone.Neutral) else TagSpec(x.kind.word(), Tone.Warn))) })
            }
        }
        if (s.more) PosButton(stringResource(DineR.string.dine_record_more), c::more, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, loading = paging)
    }
    if (e != null) ExceptionAsk(c, ui, e, busy)
}

@Composable
private fun OrderException.dishes() = items.map { "${it.label()} ×${it.qty}" }.joinToString("、")

@Composable
private fun ExceptionItem.label() = name ?: stringResource(R.string.fnb_dine_ord_item, sku.takeLast(4))

@Composable
private fun ExceptionKind.word() = stringResource(when (this) {
    ExceptionKind.KitchenOverdue -> R.string.fnb_dine_ord_exc_kitchen
    ExceptionKind.ShortageUnrefunded -> R.string.fnb_dine_ord_exc_short
    ExceptionKind.RefundedElsewhere -> R.string.fnb_dine_ord_exc_refunded
    ExceptionKind.PreorderNotSent -> R.string.fnb_dine_ord_exc_pre
    ExceptionKind.Other -> R.string.fnb_dine_ord_exc_other
})

@Composable
private fun ExceptionSide(c: OrderExceptionsController, e: OrderException, busy: Boolean, can: Boolean, toDine: ToDine) = SidePane({ ExceptionButtons(c, e, busy, can, toDine) }) {
    PosText("${e.title} · ${e.kind.word()}", TextRole.RowTitle)
    PosCard {
        e.items.forEach { KeyValue(it.label(), "×${it.qty}", num = true) }
        (e.batchNo ?: e.checkNo)?.let { DocumentNumberRow(stringResource(R.string.fnb_dine_ord_no), it) }
        if (e.at.isNotBlank()) KeyValue(stringResource(R.string.fnb_dine_ord_time), e.at, num = true)
        e.refund?.let { KeyValue(stringResource(PosR.string.pos_refund), it.format(), num = true) }
        if (!e.handled) e.fullyRefunded?.let { KeyValue(stringResource(PosR.string.dine_refund_scope), stringResource(if (it) PosR.string.dine_refund_all else PosR.string.dine_refund_some)) }
        if (e.handled) {
            KeyValue(stringResource(R.string.fnb_dine_ord_result), e.result ?: stringResource(R.string.fnb_dine_ord_handled))
            e.handledAt?.let { KeyValue(stringResource(R.string.fnb_dine_ord_handled_at), it, num = true) }
            e.reason?.let { KeyValue(stringResource(PosR.string.rf_reason), it) }
        }
    }
    if (e.handled) return@SidePane
    PosNotice(e.kind.staffNote?.takeIf { !can }?.let { stringResource(it) } ?: e.note, icon = "info")
    LeftWorks(c, e.left, busy)
    e.refusal?.let { PosNotice(it, tone = Tone.Warn) }
    if (!can) PosNotice(stringResource(DineR.string.dine_exc_locked), tone = Tone.Warn, icon = "lock")
}

@Composable
private fun ExceptionButtons(c: OrderExceptionsController, e: OrderException, busy: Boolean, can: Boolean, toDine: ToDine) {
    val online = rememberOnline()
    if (e.handled) { if (e.returnNo != null) PosButton(stringResource(R.string.fnb_dine_returns), { toDine.go { go(DineStep.Returns) } }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary) }
    else if (can) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        e.actions.forEachIndexed { i, a -> PosButton(e.label(a), { c.ask(a) }, Modifier.fillMaxWidth(), kind = if (i == 0) ButtonKind.Primary else ButtonKind.Secondary, enabled = online && !busy) }
    }
}

/** 整单退完后还没了结的菜：没开始的停做、做了的报损；没权限的看得到、按不了 */
@Composable
private fun LeftWorks(c: OrderExceptionsController, left: List<LeftWork>, busy: Boolean) {
    if (left.isEmpty()) return
    val access = rememberAccess(); val on = rememberOnline() && !busy; val loss = access.allows(CatalogActions.MoveStock); val stop = canReview()
    PosCard(padding = CardPadding.List) {
        left.forEachIndexed { i, w ->
            val can = if (w.started) loss else stop
            PosListItem("${w.name.orEmpty()} ×${w.qtyText}", subtitle = stringResource(if (w.started) PosR.string.dine_left_started else PosR.string.dine_left_waiting), divider = i < left.lastIndex,
                trailing = if (can) ({ PosButton(stringResource(if (w.started) PosR.string.dine_left_loss else PosR.string.dine_left_stop), { c.askStop(w) }, size = PosSize.S, kind = ButtonKind.Danger, enabled = on) }) else null)
        }
    }
    if (!loss && left.any { it.started }) PosNotice(stringResource(PosR.string.dine_left_loss_denied), icon = "lock")
}

@Composable
private fun ExceptionAsk(c: OrderExceptionsController, ui: ExceptionsUi, e: OrderException, busy: Boolean) {
    val missing = if (ui.missing) stringResource(R.string.fnb_dine_ord_need_why) else null; val why = stringResource(PosR.string.rf_reason)
    val field: @Composable ColumnScope.() -> Unit = { PosTextField(ui.reason, c::reason, label = why, error = missing) }
    val w = ui.work; val a = ui.ask
    if (w != null) PosDialog(
        stringResource(if (w.started) PosR.string.dine_left_loss_ask else PosR.string.dine_left_stop_ask, w.name.orEmpty(), w.qtyText), stringResource(if (w.started) PosR.string.dine_left_loss_body else PosR.string.dine_left_stop_body),
        if (busy) stringResource(R.string.fnb_dine_ord_working) else stringResource(if (w.started) PosR.string.dine_left_loss else PosR.string.dine_left_stop), onConfirm = c::stop, onDismiss = c::dismissAsk, content = field,
    )
    else if (a != null) PosDialog(
        e.ask(a), e.body(a), if (busy) stringResource(R.string.fnb_dine_ord_working) else e.label(a), onConfirm = c::handle, onDismiss = c::dismissAsk,
        danger = a == ExceptionAction.Return || a == ExceptionAction.Cooked, content = field.takeIf { a == ExceptionAction.Close || a == ExceptionAction.Return },
    )
}
