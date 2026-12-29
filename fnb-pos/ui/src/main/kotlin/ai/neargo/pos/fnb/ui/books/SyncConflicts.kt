package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.catalog.CatalogActions
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.common.unreadable
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextAction
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingActions
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.orders.actions
import ai.neargo.pos.feature.sale.ABANDON_ORDER
import ai.neargo.pos.feature.sale.ConflictCard
import ai.neargo.pos.feature.sale.ConflictChoice
import ai.neargo.pos.feature.sale.ConflictKind
import ai.neargo.pos.feature.sale.LegacyItem
import ai.neargo.pos.feature.sale.LegacyState
import ai.neargo.pos.feature.sale.R as SaleR
import ai.neargo.pos.feature.sale.SyncConflictController
import ai.neargo.pos.feature.sale.SyncController
import ai.neargo.pos.feature.sale.note
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 一个冲突：说明和处理按钮；动帐的要有权限的人 */
@Composable
internal fun ConflictRow(card: ConflictCard, c: SyncConflictController, onAsk: (SyncAsk) -> Unit) {
    val gate = LocalGate.current; val notify = rememberNotify(); val ask = abandonAsk(card, c)
    PosCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PosText(card.title, TextRole.ListTitle, modifier = Modifier.weight(1f))
            PosTag(if (card.kind.info) word(SaleR.string.sl_cf_notice) else stringResource(PosR.string.after_sale_status_applied), tone = if (card.kind.info) Tone.Neutral else Tone.Bad)
        }
        PosText(card.detail, TextRole.Caption, modifier = Modifier.padding(vertical = 10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            card.actions.forEachIndexed { k, a ->
                PosButton(if (card.kind == ConflictKind.PaidTwice && a.choice == ConflictChoice.Abandon) stringResource(PosR.string.sync_over_done) else a.label, {
                    when {
                        a.choice == ConflictChoice.Abandon -> onAsk(ask)
                        a.choice == ConflictChoice.Hold || card.kind.info -> notify(c.resolve(card.taskId, a))
                        else -> gate.guard(CatalogActions.EditGoods, label = "處理同步衝突") { notify(c.resolve(card.taskId, a)) }
                    }
                }, Modifier.weight(1f), kind = if (k == 0) ButtonKind.Primary else ButtonKind.Secondary, size = PosSize.S)
            }
        }
    }
}

/** 放弃一张离线单，或确认多收的钱已经处理；授权人和说明都记下来 */
@Composable
private fun abandonAsk(card: ConflictCard, c: SyncConflictController): SyncAsk {
    val gate = LocalGate.current; val notify = rememberNotify(); val twice = card.kind == ConflictKind.PaidTwice
    val submit = { why: String -> gate.guard(AdminActions.ManageDevice, label = ABANDON_ORDER) { a -> notify(c.abandon(card.taskId, a?.name, why)) } }
    val how = word(SaleR.string.sl_cf_how); val needed = word(SaleR.string.sl_cf_need_note)
    return if (twice) SyncAsk(stringResource(PosR.string.sync_over_ask), card.detail + "\n" + stringResource(PosR.string.sync_over_ask_body), stringResource(PosR.string.sync_over_done), how, stringResource(PosR.string.sync_over_note_hint), needed, submit)
    else SyncAsk(word(SaleR.string.sl_cf_give_title), word(SaleR.string.sl_cf_give_body, card.detail), stringResource(PosR.string.rf_give_up), how, word(SaleR.string.sl_cf_how_hint), needed, submit)
}

/** 旧现金单：有装置管理权限才列出来，认领到这家店或作废 */
@Composable
internal fun LegacyRows(st: LegacyState, c: SyncController, onAsk: (SyncAsk) -> Unit) {
    val gate = LocalGate.current; val notify = rememberNotify(); var shown by remember { mutableStateOf(false) }; val pending = st.pending
    if (st.readFailed) PosNotice(word(SaleR.string.sl_old_read_failed), tone = Tone.Warn, icon = "shield")
    if (pending.isEmpty()) return
    if (!shown) return PosNotice(word(SaleR.string.sl_old_notice, pending.size), tone = Tone.Warn, icon = "shield", actionText = stringResource(PosR.string.olist_view),
        onAction = { gate.guard(AdminActions.ManageDevice, label = "查看舊現金單") { shown = true } })
    GroupTitle(word(SaleR.string.sl_old_title))
    PosCard(padding = CardPadding.List) {
        pending.forEachIndexed { i, x ->
            val ask = voidAsk(x, c); val claim = word(SaleR.string.sl_old_claim); val drop = stringResource(PosR.string.pos_void)
            PosListItem("#${x.record.localNo.takeLast(4)} · ${Money(x.record.total).format()}", subtitle = x.note(), icon = "cash", divider = i < pending.lastIndex, trailing = {
                TrailingActions(buildList {
                    if (!x.unreadable && !x.interrupted) add(TextAction(claim) { gate.guard(AdminActions.ManageDevice, x.what(), label = "認領舊現金單") { c.claim(x.key, notify) } })
                    if (!x.unreadable) add(TextAction(drop, danger = true) { onAsk(ask) })
                })
            })
        }
    }
}

private fun LegacyItem.what() = "#${record.localNo} ${Money(record.total).format()}"

@Composable
private fun LegacyItem.note(): String = when {
    unreadable -> word(SaleR.string.sl_old_cant_read)
    interrupted -> TaiwanTime.hhmm(record.atMs) + word(SaleR.string.sl_old_wait_cloud)
    else -> TaiwanTime.date(record.atMs) + " " + TaiwanTime.hhmm(record.atMs) + (sale?.staffName?.takeIf(String::isNotBlank)?.let { " · $it" } ?: "")
}

@Composable
private fun voidAsk(x: LegacyItem, c: SyncController): SyncAsk {
    val gate = LocalGate.current; val notify = rememberNotify()
    return SyncAsk(word(SaleR.string.sl_old_void_title, x.record.localNo.takeLast(4)), word(SaleR.string.sl_old_void_body), stringResource(PosR.string.pos_void), word(SaleR.string.sl_old_void_reason), word(SaleR.string.sl_old_void_hint), word(SaleR.string.sl_old_reason)) { why ->
        gate.guard(AdminActions.ManageDevice, "${x.what()} · $why", label = "作廢舊現金單") { c.void(x.key, why, notify) }
    }
}
