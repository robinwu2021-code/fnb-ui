package ai.neargo.pos.fnb.ui.dine.regroup

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.GiftLogRepository
import ai.neargo.pos.feature.dine.GiftSheetController
import ai.neargo.pos.feature.dine.GiftSheetUi
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RegroupWhy
import ai.neargo.pos.feature.dine.TableController
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.feature.printer.line
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.UnsureCheck
import ai.neargo.pos.fnb.ui.kit.WhyOther
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

@Composable
internal fun rememberGiftSheet(c: TableController): GiftSheetController {
    val notify = rememberNotify(); val say = rememberSay(); val gate = rememberGiftGate(); val net = koinInject<NetworkStatus>()
    return rememberController(c) { GiftSheetController(get(), get(), it, notify, say, c.tableId, { c.board }, c::show, { c.reload() }, gate, { net.online.value }, { c.writeLock }) }
}

/** 点桌单上「贈送」的那一行：看谁送的、为什么；送错了可以撤销 */
@Composable
internal fun GiftSheet(c: GiftSheetController, b: DineBoard, settling: Boolean) {
    val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    if (ui.giftNo == null) return
    val l = c.line(b); val name = l?.let { DineFloorRules.lineName(b.menu, it) }.orEmpty()
    PosSheet(c::close, title = if (name.isEmpty()) stringResource(DineR.string.dine_gift_title) else stringResource(DineR.string.dine_gift_of, name)) {
        when {
            ui.unsure -> UnsureCheck(stringResource(DineR.string.dine_gift_undo_unsure), stringResource(DineR.string.dine_regroup_recheck), busy, onAgain = c::revoke)
            l == null -> PosNotice(stringResource(DineR.string.dine_gift_gone), icon = "info")
            else -> GiftBody(c, b, l, ui, settling, busy)
        }
    }
}

@Composable
private fun GiftBody(c: GiftSheetController, b: DineBoard, l: OrderLine, ui: GiftSheetUi, settling: Boolean, busy: Boolean) {
    val log = koinInject<GiftLogRepository>(); val r = ui.record.value
    val amount = if (r != null) log.money(r.minor, r.currency) else DineRules.lineAmount(b.menu, l)?.format()
    SheetScroll {
        if (r != null) GiftDetail(r, TaiwanTime.zone, log::money)
        else {
            KeyValue(stringResource(DineR.string.dine_gift_qty), stringResource(DineR.string.dine_gift_portions, "${l.pick.qty}"))
            amount?.let { KeyValue(stringResource(DineR.string.dine_gift_waived), it) }
            if (ui.record is Load.Failed) PosText(stringResource(DineR.string.dine_gift_no_detail), TextRole.Caption)
        }
        if (ui.revoking) {
            RegroupWhyField(DineR.string.dine_gift_revoke_why, RegroupWhy.REVOKE, ui.why, WhyOther(ui.other, DineR.string.dine_regroup_why_hint, c::other), ui.miss, c::why)
            amount?.let { PosText(stringResource(DineR.string.dine_gift_undo_cost, it), TextRole.Caption) }
            if (c.needsManager) PosNotice(stringResource(DineR.string.dine_regroup_manager), tone = Tone.Warn, icon = "lock")
        }
    }
    if (settling) PosNotice(stringResource(DineR.string.dine_gift_undo_settling), icon = "lock")
    else if (ui.revoking) PosButton(stringResource(DineR.string.dine_gift_undo), c::revoke, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, loading = busy)
    else PosButton(stringResource(DineR.string.dine_gift_undo), c::startRevoke, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
}
