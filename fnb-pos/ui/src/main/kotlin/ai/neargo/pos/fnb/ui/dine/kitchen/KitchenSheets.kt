package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.core.ui.CatalogSwitch
import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.catalog.CatalogActions
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineAdminRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.KitchenParts
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.REMAKE_REASONS
import ai.neargo.pos.feature.dine.RemakeDraft
import ai.neargo.pos.feature.dine.Takeout
import ai.neargo.pos.feature.dine.TicketRef
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.feature.printer.line
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.word
import ai.neargo.pos.fnb.ui.kit.biz.word
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.SmallChip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun KitchenSheets(s: KitchenScene) {
    s.ui.short?.let { ShortageSheet(s, it) }
    s.ui.trouble?.let { TroubleSheet(s, it) }
    s.ui.remake?.let { RemakeSheet(s, it) }
}

private fun KitchenScene.name(l: OrderLine) = "${KitchenParts.name(l, ui.parts[l.id], b.menu)} ×${l.pick.qty}"

/** 哪道菜有問題：没开始做的报缺货，在做、做好的重做 */
@Composable
private fun TroubleSheet(s: KitchenScene, t: KitchenTicket) = PosSheet({ s.c.troubleSheet(null) }, title = stringResource(DineR.string.dine_kds_trouble_title)) {
    val lines = DineAdminRules.troubled(s.b, s.ui.station, t).filter { s.canShort || it.state != LineState.Wait }
    SheetScroll {
        Column {
            lines.forEachIndexed { i, l ->
                val wait = l.state == LineState.Wait
                PosListItem(
                    s.name(l), icon = if (wait) "alert" else "refresh", divider = i < lines.lastIndex, onClick = { if (wait) s.c.troubleShort(l) else s.c.remakeSheet(l) },
                    subtitle = listOf(l.state.word(), DineRules.optionText(s.b.menu, l.pick)).filter { it.isNotBlank() }.joinToString(" · "),
                    trailing = { TrailingTags(listOf(if (wait) TagSpec(stringResource(R.string.fnb_dine_ln_short)) else TagSpec(stringResource(DineR.string.dine_kds_remake), Tone.Warn))) },
                )
            }
        }
    }
    PosText(stringResource(DineR.string.dine_kds_trouble_note), TextRole.Caption)
}

private val REMAKE_WORDS = listOf(DineR.string.dine_kds_remake_spilt, DineR.string.dine_kds_remake_spoilt, DineR.string.dine_kds_remake_wrong)

@Composable
private fun RemakeSheet(s: KitchenScene, d: RemakeDraft) {
    val c = s.c; val done = stringResource(DineR.string.dine_kds_remake_done, d.qty)
    PosSheet({ c.remakeSheet(null) }, title = stringResource(DineR.string.dine_kds_remake_title, KitchenParts.name(d.line, s.ui.parts[d.line.id], s.b.menu))) {
        PosListItem(stringResource(DineR.string.dine_kds_remake_qty), divider = false, trailing = { QuantityStepper(d.qty, c::remakeQty, min = 1, max = d.line.pick.qty) })
        GroupTitle(stringResource(DineR.string.dine_kds_remake_why))
        ChipFlow { REMAKE_REASONS.forEachIndexed { i, r -> SmallChip(stringResource(REMAKE_WORDS[i]), d.reason == r) { c.remakeReason(r) } } }
        if (d.asked && d.reason == null) PosNotice(stringResource(DineR.string.dine_kds_remake_pick), tone = Tone.Bad)
        PosNotice(stringResource(DineR.string.dine_kds_remake_note, d.qty), icon = "info")
        PosButton(stringResource(DineR.string.dine_kds_remake_go, d.qty), { c.remake(done) }, Modifier.fillMaxWidth(), loading = s.busy)
    }
}

/** 哪道菜缺貨：只列还没开始做的；有商品权限的可以顺便沽清 */
@Composable
private fun ShortageSheet(s: KitchenScene, t: KitchenTicket) = PosSheet({ s.c.shortSheet(null) }, title = stringResource(R.string.fnb_dine_kds_short_title, t.word())) {
    val c = s.c; val lines = t.lines.filter { it.state == LineState.Wait }; val paid = t.ref is TicketRef.Takeout || t.ref is TicketRef.Prepaid
    Column {
        lines.forEachIndexed { i, l ->
            PosListItem(s.name(l), subtitle = DineRules.optionText(s.b.menu, l.pick).ifBlank { null }, divider = i < lines.lastIndex, onClick = { c.shortPick(l.id) }, trailing = { TrailingCheck(l.id == s.ui.shortLine) })
        }
    }
    if (rememberAccess().offers(CatalogActions.EditGoods)) PosCard(padding = CardPadding.List) {
        CatalogSwitch(stringResource(R.string.fnb_dine_kds_short_off), s.ui.shortSoldOut, c::shortSoldOut, sub = stringResource(R.string.fnb_dine_kds_short_off_sub), divider = false)
    }
    if (paid) {
        val later = s.b.takeouts.any { it.no == (t.ref as? TicketRef.Takeout)?.no && it.postpaid }
        PosNotice(stringResource(if (later) DineR.string.dine_postpaid_stop_note else R.string.fnb_dine_kds_short_paid), tone = Tone.Warn, icon = "refund")
    }
    PosButton(stringResource(if (paid) R.string.fnb_dine_kds_stop else R.string.fnb_dine_kds_stop_tell), c::shortage, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = s.ui.shortLine != null, loading = s.busy)
}
