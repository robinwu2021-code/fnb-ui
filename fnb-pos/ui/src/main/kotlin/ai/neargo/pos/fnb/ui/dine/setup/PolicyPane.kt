package ai.neargo.pos.fnb.ui.dine.setup

import ai.neargo.pos.core.ui.CatalogSwitch
import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.feature.dine.DineEmptyTableStore
import ai.neargo.pos.feature.dine.DinePolicy
import ai.neargo.pos.feature.dine.DinePolicyController
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.HoldDraft
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.util.Locale
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private class PolicyScene(val c: DinePolicyController, val p: DinePolicy, val lock: String?, val busy: Boolean) { val editable get() = lock == null && !busy }

/** B15 點餐設定：先吃后付还是先付后吃、客人扫码怎么入桌、预订留桌多久 */
@Composable
internal fun PolicyPane() {
    val notify = rememberNotify(); val c = rememberController { DinePolicyController(get(), it, notify) }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState()
    val lock = c.lock(rememberOnline(), planWriteLock(Feature.FNB_TABLES))
    LoadPane(load, { c.reload() }) {
        val p = load.value ?: return@LoadPane
        val s = PolicyScene(c, p, lock, ui.busy)
        PaneColumn(Modifier.fillMaxSize()) {
            LockNotice(lock)
            PayPolicy(s)
            if (p.version == 0L) return@PaneColumn PosNotice(stringResource(R.string.fnb_dine_pl_first), tone = Tone.Warn)
            if (!p.prepay) EmptyMinutes()
            if (hasScanOrder() && !p.prepay) ScanPolicy(s)
            if (koinInject<DineRepository>().caps.reservationHold) HoldPolicy(s)
        }
        ui.hold?.let { HoldSheet(it, p.holdMinutes, ui.busy, c) }
    }
    val to = ui.confirmPay ?: return
    PosDialog(
        stringResource(if (to == DinePolicy.PREPAY) R.string.fnb_dine_pl_to_pre else R.string.fnb_dine_pl_to_post), stringResource(R.string.fnb_dine_pl_to_body), stringResource(R.string.fnb_dine_pl_change),
        onConfirm = c::confirmPay, onDismiss = c::dismissPay, danger = false,
    )
}

@Composable
private fun PayPolicy(s: PolicyScene) {
    val p = s.p; val c = s.c
    GroupTitle(stringResource(R.string.fnb_dine_pl_pay))
    PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(R.string.fnb_dine_pl_post), subtitle = stringResource(R.string.fnb_dine_pl_post_sub), onClick = { if (s.editable) c.askPay(DinePolicy.POSTPAY) }, trailing = { TrailingCheck(p.payPolicy == DinePolicy.POSTPAY) })
        PosListItem(
            stringResource(R.string.fnb_dine_pl_pre), subtitle = stringResource(if (p.prepayOpened) R.string.fnb_dine_pl_pre_sub else R.string.fnb_dine_pl_pre_shut), enabled = p.prepayOpened || p.prepay, divider = false,
            onClick = { if (s.editable && p.prepayOpened) c.askPay(DinePolicy.PREPAY) }, trailing = { TrailingCheck(p.prepay) },
        )
    }
}

/** 开了桌多久没点菜要提醒；只存在这台平板 */
@Composable
private fun EmptyMinutes() {
    val store = koinInject<DineEmptyTableStore>(); val scope = rememberCoroutineScope(); val all = DineEmptyTableStore.OPTIONS
    val now by remember(store) { store.minutes }.collectAsState(DineEmptyTableStore.DEFAULT)
    GroupTitle(stringResource(R.string.fnb_dine_pl_empty))
    SegmentedControl(all.map { stringResource(R.string.fnb_dine_min_n, it) }, all.indexOf(now), { i -> scope.launch { store.save(all[i]) } })
}

@Composable
private fun ScanPolicy(s: PolicyScene) {
    val p = s.p; val c = s.c; val review = koinInject<DineRepository>().caps.joinReview
    GroupTitle(stringResource(R.string.fnb_dine_pl_scan))
    SegmentedControl(listOf(stringResource(R.string.fnb_dine_pl_scan_ask), stringResource(R.string.fnb_dine_pl_scan_auto)), if (p.autoJoin) 1 else 0, { if (s.editable) c.autoJoin(it == 1) })
    if (!p.autoJoin && !review) PosNotice(stringResource(R.string.fnb_dine_pl_scan_note), tone = Tone.Warn)
    PosCard(padding = CardPadding.List) {
        CatalogSwitch(stringResource(R.string.fnb_dine_pl_guest), p.guestOpen, c::toggleGuestOpen, sub = stringResource(R.string.fnb_dine_pl_guest_sub), divider = false, enabled = s.editable)
    }
}

@Composable
private fun HoldPolicy(s: PolicyScene) {
    GroupTitle(stringResource(DineR.string.dine_hold_group))
    PosCard(padding = CardPadding.List) {
        PosListItem(
            stringResource(DineR.string.dine_hold_title), subtitle = stringResource(if (s.p.holdMinutes == 0) DineR.string.dine_hold_sub_none else DineR.string.dine_hold_sub), icon = "clock", divider = false,
            onClick = { if (s.editable) s.c.openHold() }, trailing = { TrailingValue(holdText(s.p.holdMinutes), chevron = s.editable) },
        )
    }
}

/** 0 分钟＝到预订时间才留 */
@Composable
private fun holdText(minutes: Int): String {
    val h = minutes / 60; val m = minutes % 60
    return when {
        minutes == 0 -> stringResource(DineR.string.dine_hold_none)
        h == 0 -> stringResource(DineR.string.dine_hold_min, m)
        m == 0 -> stringResource(DineR.string.dine_hold_hour, h)
        else -> stringResource(DineR.string.dine_hold_hour_min, h, m)
    }
}

/** 例句：18:00 有预订的桌从几点开始不给现场客人坐 */
@Composable
private fun holdExample(minutes: Int): String {
    val from = 18 * 60 - minutes; val at = Math.floorMod(from, 24 * 60).let { "%02d:%02d".format(Locale.ROOT, it / 60, it % 60) }
    return if (minutes == 0) stringResource(DineR.string.dine_hold_ex_none) else stringResource(if (from < 0) DineR.string.dine_hold_ex_prev else DineR.string.dine_hold_ex, at)
}

@Composable
private fun HoldSheet(d: HoldDraft, current: Int, busy: Boolean, c: DinePolicyController) = PosSheet(c::closeHold, title = stringResource(DineR.string.dine_hold_title)) {
    PosText(stringResource(DineR.string.dine_hold_hint), TextRole.Caption)
    if (d.stale) PosNotice(stringResource(DineR.string.dine_hold_stale), tone = Tone.Warn)
    val options = remember(current) { (DinePolicy.HOLD_OPTIONS + current).distinct().sorted() }
    ChipFlow { options.forEach { m -> SmallChip(holdText(m), m == d.pick) { c.pickHold(m) } } }
    PosNotice(holdExample(d.pick), icon = "clock")
    PosText(stringResource(DineR.string.dine_hold_rule_early), TextRole.Caption)
    PosText(stringResource(DineR.string.dine_hold_rule_late), TextRole.Caption)
    PosButton(stringResource(DineR.string.dine_hold_save), c::saveHold, Modifier.fillMaxWidth(), enabled = d.pick != current, loading = busy)
}
