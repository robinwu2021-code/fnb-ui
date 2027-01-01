package ai.neargo.pos.fnb.ui.dine.setup

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.printing.PrintOutcome
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.ui.QrCard
import ai.neargo.pos.core.ui.QrState
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.feature.dine.DineTableQrRepository
import ai.neargo.pos.feature.dine.FreshQr
import ai.neargo.pos.feature.dine.QrAsk
import ai.neargo.pos.feature.dine.QrTable
import ai.neargo.pos.feature.dine.TableQrController
import ai.neargo.pos.feature.dine.TableQrHolder
import ai.neargo.pos.feature.dine.TableQrUi
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableQrSlip
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.PageColumn
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

/** B14 桌碼：按桌更换或停用。后端不给旧码内容，所以只显示刚换的那一张，要马上印 */
@Composable
internal fun TableQrPane() {
    val repo = koinInject<DineTableQrRepository>(); val notify = rememberNotify()
    // 新桌码只看得到这一次：转屏、去印表机设定再回来都要还在
    val holder = viewModel { TableQrHolder(repo) }
    SideEffect { holder.notify = notify }
    val c = holder.controller
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState()
    val lock = if (!rememberOnline()) stringResource(R.string.fnb_dine_qr_offline) else planWriteLock(Feature.SCAN_ORDER)
    val fresh = ui.fresh
    if (fresh != null) FreshQrPane(c, fresh, ui.busy) else LoadPane(load, { c.reload() }) { load.value?.let { QrList(c, it, ui, lock) } }
    val t = ui.open
    if (t != null && fresh == null) QrSheet(c, t, ui, lock)
    if (ui.leaving) PosDialog(
        stringResource(R.string.fnb_dine_qr_leave), stringResource(R.string.fnb_dine_qr_leave_body), stringResource(R.string.fnb_dine_qr_leave_go), onConfirm = c::leaveAnyway, onDismiss = c::stay, dismissText = stringResource(R.string.fnb_dine_qr_stay),
    )
}

@Composable
private fun QrList(c: TableQrController, all: List<QrTable>, ui: TableQrUi, lock: String?) = PaneColumn(Modifier.fillMaxSize()) {
    if (all.isEmpty()) return@PaneColumn EmptyState(stringResource(R.string.fnb_dine_tables_none), icon = "grid")
    LockNotice(lock)
    val areas = all.map { it.area }.distinct(); val area = ui.area?.takeIf { it in areas } ?: areas.first()
    if (areas.size > 1) SegmentedControl(areas, areas.indexOf(area), { c.area(areas[it]) })
    PosText(stringResource(R.string.fnb_dine_qr_note), TextRole.Caption)
    val shown = all.filter { it.area == area }
    ListCard(shown) { t, divider ->
        PosListItem(stringResource(R.string.fnb_dine_table_no, t.id), divider = divider, leading = { IconAvatar("qr") }, onClick = { c.open(t) }, trailing = {
            ui.changed[t.tableNo]?.let { TrailingTags(listOf(TagSpec(it, Tone.Ok))) } ?: TrailingValue("", chevron = true)
        })
    }
}

@Composable
private fun QrSheet(c: TableQrController, t: QrTable, ui: TableQrUi, lock: String?) {
    val can = lock == null && !ui.busy
    PosSheet(c::close, title = stringResource(R.string.fnb_dine_qr_of, t.id), dismissible = !ui.busy) {
        PosListItem(stringResource(R.string.fnb_dine_qr_new), subtitle = stringResource(R.string.fnb_dine_qr_new_sub), icon = "refresh", enabled = can, onClick = { c.ask(QrAsk.Rotate) })
        PosListItem(stringResource(R.string.fnb_dine_qr_off), subtitle = stringResource(R.string.fnb_dine_qr_off_sub), icon = "lock", divider = false, enabled = can, onClick = { c.ask(QrAsk.Revoke) })
        LockNotice(lock)
    }
    val ask = ui.ask ?: return; val rotate = ask == QrAsk.Rotate
    PosDialog(
        stringResource(if (rotate) R.string.fnb_dine_qr_new_ask else R.string.fnb_dine_qr_off_ask, t.id), stringResource(if (rotate) R.string.fnb_dine_qr_new_body else R.string.fnb_dine_qr_off_body),
        stringResource(if (rotate) R.string.fnb_dine_qr_new else R.string.fnb_dine_qr_off), onConfirm = c::confirm, onDismiss = c::dismissAsk,
    )
}

@Composable
private fun FreshQrPane(c: TableQrController, f: FreshQr, busy: Boolean) {
    val printing = koinInject<Printing>(); val res = LocalContext.current.resources
    val print = {
        c.keep { x ->
            when (val r = printing.print(tableQrSlip(x))) {
                is PrintOutcome.Printed -> true to res.getString(R.string.fnb_dine_qr_printed, x.table.id)
                is PrintOutcome.Failed -> false to res.getString(R.string.fnb_dine_qr_unprinted, r.reason)
                is PrintOutcome.Unsure -> false to res.getString(R.string.fnb_dine_qr_unsure)
            }
        }
    }
    PageColumn(stringResource(R.string.fnb_dine_qr_fresh, f.table.id), c::leaveFresh) {
        if (f.kept) PosNotice(stringResource(R.string.fnb_dine_qr_test), tone = Tone.Ok) else PosNotice(stringResource(R.string.fnb_dine_qr_once), tone = Tone.Warn)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCard(f.code.text, QrState.Valid) }
        PosButton(stringResource(R.string.fnb_dine_qr_print), print, Modifier.fillMaxWidth(), loading = busy, icon = "print")
    }
}
