package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.ui.CatalogSwitch
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.printing.LabelSize
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.printer.LabelSamples
import ai.neargo.pos.feature.printer.PeripheralUi
import ai.neargo.pos.feature.printer.PeripheralsController
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.statusTag
import ai.neargo.pos.feature.printer.text
import ai.neargo.pos.core.access.ShiftActions
import ai.neargo.pos.fnb.ui.kit.ChipLine
import ai.neargo.pos.fnb.ui.kit.TwoPanes
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.starter.rememberController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

/** M07：钱箱与标签机。扫描、感应的设定等装了那些能力再加；「交班點鈔時開」脚手架只存不用，不放 */
@Composable
internal fun PeripheralsPane(printers: PrinterController, onPrinters: () -> Unit) {
    val c = rememberController(printers) { scope -> PeripheralsController(printers, get(), get(), get(), get(), scope) }
    val ui by c.ui.collectAsState()
    TwoPanes(left = { DrawerCard(c, ui, onPrinters) }) { LabelCard(c, ui, onPrinters) }
}

@Composable
private fun DrawerCard(c: PeripheralsController, ui: PeripheralUi, onPrinters: () -> Unit) {
    val scope = rememberCoroutineScope(); val notify = rememberNotify(); val gate = LocalGate.current
    val p = ui.printers.receiptPrinter
    val off = stringResource(PosR.string.prt_drawer_off)
    GroupTitle(stringResource(PosR.string.prt_drawer))
    PosCard(padding = CardPadding.List) {
        PosListItem(
            stringResource(PosR.string.prt_drawer_on), subtitle = p?.let { "${printWord(it.name)} · ${ui.printers.statusOf(it).text()}" } ?: stringResource(PosR.string.prw_e_none),
            icon = "cash", onClick = onPrinters, trailing = if (p != null && !p.drawer) ({ TrailingTags(listOf(TagSpec(off, Tone.Warn))) }) else null,
        )
        CatalogSwitch(stringResource(PosR.string.prt_drawer_cash), ui.drawerOnCash, { c.setDrawerOnCash(!ui.drawerOnCash) })
        PosListItem(
            stringResource(PosR.string.prt_drawer_test), enabled = rememberSlot(ShiftActions.CashDrawer).enabled, divider = false,
            onClick = { gate.guard(ShiftActions.CashDrawer) { scope.launch { notify(c.openDrawer()) } } },
        )
    }
}

@Composable
private fun LabelCard(c: PeripheralsController, ui: PeripheralUi, onPrinters: () -> Unit) {
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    val p = ui.labelPrinter
    GroupTitle(stringResource(PosR.string.prt_label_pr))
    PosCard(padding = CardPadding.List) {
        if (p == null) PosListItem(stringResource(PosR.string.prt_no_label), icon = "tag", onClick = onPrinters)
        else PosListItem(printWord(p.name), subtitle = stringResource(PosR.string.prt_tspl, p.address), icon = "tag", onClick = onPrinters, trailing = { TrailingTags(listOf(statusTag(ui.printers.statusOf(p)))) })
        PosListItem(stringResource(PosR.string.prt_test), onClick = { scope.launch { notify(c.testLabel()) } }, enabled = p != null, divider = false)
    }
    PosCard {
        ChipLine(stringResource(PosR.string.prt_label_size), LabelSize.entries.map(LabelSamples::sizeText), ui.hw.labelSize.ordinal) { i -> c.set { it.copy(labelSize = LabelSize.entries[i]) } }
    }
}
