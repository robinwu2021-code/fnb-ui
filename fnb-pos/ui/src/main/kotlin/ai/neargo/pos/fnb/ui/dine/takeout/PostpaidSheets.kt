package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.UnsureCheck
import ai.neargo.pos.fnb.ui.kit.WhyField
import ai.neargo.pos.fnb.ui.kit.WhyOther

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.OnScan
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType

@Composable
internal fun PostpaidSheets(s: PostpaidScene, onDone: () -> Unit) = when (s.ui.sheet) {
    PostpaidSheet.Pick -> PickUpSheet(s, onDone)
    PostpaidSheet.Release -> EarlySheet(s)
    PostpaidSheet.Void -> VoidTakeoutSheet(s, onDone)
    null -> Unit
}

@Composable
private fun PickUpSheet(s: PostpaidScene, onDone: () -> Unit) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_pick_title, takeoutShortNo(s.b.batchNo))) {
    val c = s.c; val ui = s.ui; val wide = Modifier.fillMaxWidth()
    s.b.partyName?.let { KeyValue(stringResource(DineR.string.dine_postpaid_name), it) }
    if (!s.b.unpaid) {
        CodeField(c, ui)
        return@PosSheet PosButton(stringResource(DineR.string.dine_postpaid_pick), { c.handOver(onDone) }, wide, enabled = s.on, loading = ui.working)
    }
    KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.now.format(), big = true)
    PosNotice(stringResource(if (s.manage) DineR.string.dine_postpaid_pay_first else DineR.string.dine_postpaid_pay_first_ask), tone = Tone.Warn)
    if (s.pay) PosButton(stringResource(DineR.string.dine_postpaid_collect, s.now.format()), s.collect, wide, enabled = s.on, loading = ui.working)
    if (s.manage) PosListItem(stringResource(DineR.string.dine_postpaid_release_entry), subtitle = stringResource(DineR.string.dine_postpaid_release_entry_sub), icon = "hold", divider = false, enabled = s.on && !ui.working, onClick = { c.open(PostpaidSheet.Release) })
}

/** 没收款先交餐：要写原因，钱还是欠着 */
@Composable
private fun EarlySheet(s: PostpaidScene) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_release_title)) {
    val c = s.c; val ui = s.ui
    if (ui.unsure) return@PosSheet Unsure(DineR.string.dine_postpaid_release_unsure, ui.working, s.on, c::release)
    SheetScroll {
        if (ui.stale) PosNotice(stringResource(DineR.string.dine_postpaid_release_stale), tone = Tone.Warn, icon = "refresh")
        KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.b.owed.format(), big = true)
        CodeField(c, ui)
        PostpaidWhy(c, ui, PickupReason.entries)
        PosText(stringResource(DineR.string.dine_postpaid_release_note), TextRole.Caption)
    }
    PosButton(stringResource(DineR.string.dine_postpaid_release_go), c::release, Modifier.fillMaxWidth(), enabled = s.on, loading = ui.working)
}

@Composable
private fun VoidTakeoutSheet(s: PostpaidScene, onDone: () -> Unit) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_void_title, takeoutShortNo(s.b.batchNo))) {
    val c = s.c; val ui = s.ui
    if (ui.unsure) return@PosSheet Unsure(DineR.string.dine_postpaid_void_unsure, ui.working, s.on) { c.void(onDone) }
    SheetScroll {
        if (ui.stale) PosNotice(stringResource(DineR.string.dine_postpaid_void_stale), tone = Tone.Warn, icon = "refresh")
        KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.b.owed.format(), big = true)
        PosNotice(stringResource(if (s.b.step == PostpaidStep.Gone) DineR.string.dine_postpaid_void_note_gone else DineR.string.dine_postpaid_void_note), tone = Tone.Warn)
        if (s.b.step == PostpaidStep.Cooking) PosText(stringResource(DineR.string.dine_postpaid_void_cooking), TextRole.Caption)
        PostpaidWhy(c, ui, VoidReason.entries)
    }
    PosButton(stringResource(DineR.string.dine_postpaid_void_go), { c.void(onDone) }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = s.on, loading = ui.working)
}

@Composable
private fun Unsure(text: Int, busy: Boolean, on: Boolean, again: () -> Unit) =
    UnsureCheck(stringResource(text), stringResource(DineR.string.dine_postpaid_recheck), busy, on, again)

@Composable
private fun CodeField(c: PostpaidController, ui: PostpaidUi) {
    OnScan { c.scanned(it) }
    PosTextField(ui.code, c::code, label = stringResource(DineR.string.dine_postpaid_code), hint = stringResource(DineR.string.dine_postpaid_code_hint), keyboard = KeyboardType.Number, error = ui.codeError?.let { stringResource(it) })
}

@Composable
private fun PostpaidWhy(c: PostpaidController, ui: PostpaidUi, all: List<PostpaidReason>) =
    WhyField(DineR.string.dine_postpaid_reason, all, ui.reason, { it.label }, c::reason,
        WhyOther(ui.other, DineR.string.dine_postpaid_reason_hint, c::other).takeIf { ui.reason?.let { it.sent == null } == true }, DineR.string.dine_postpaid_reason_missing.takeIf { ui.missing })
