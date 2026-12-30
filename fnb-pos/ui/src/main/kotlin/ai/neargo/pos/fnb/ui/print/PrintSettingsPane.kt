package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.TagChevron
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingSwitch
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.hardware.PrinterStatus
import ai.neargo.pos.core.printing.OnPrinterDown
import ai.neargo.pos.core.printing.PrintSettings
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.PrinterUi
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.printer.statusTag
import ai.neargo.pos.fnb.ui.kit.ChipLine
import ai.neargo.pos.fnb.ui.kit.TwoPanes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource

/** K01：哪些单自动出、几份、印表机坏了还收不收款。改了马上生效 */
@Composable
internal fun PrintSettingsPane(c: PrinterController, onPrinters: () -> Unit) {
    val ui by c.ui.collectAsState()
    TwoPanes(left = { ReceiptPrinter(ui, onPrinters); AutoPrintCard(ui.settings, c) }) {
        GroupTitle(stringResource(PosR.string.prt_copies_title))
        PosCard {
            ChipLine(stringResource(PosR.string.prt_copies), listOf("1", "2", "3"), ui.settings.copies - 1) { c.setCopies(it + 1) }
            KeyValue(stringResource(PosR.string.prt_cash_drawer), "", switch = ui.settings.drawer, onSwitch = { c.setDrawer(it) })
        }
        GroupTitle(stringResource(PosR.string.prt_down))
        PosChipRow(OnPrinterDown.entries.map { it.word }, ui.settings.onPrinterDown.ordinal, { c.setOnPrinterDown(OnPrinterDown.entries[it]) })
    }
}

/** 小票现在走哪台、好不好；不好时说清楚收款会怎样 */
@Composable
private fun ReceiptPrinter(ui: PrinterUi, onPrinters: () -> Unit) {
    val p = ui.receiptPrinter; val st = ui.statusOf(p)
    PosCard(padding = CardPadding.List) {
        if (p == null) PosListItem(stringResource(PosR.string.prw_e_none), icon = "print", onClick = onPrinters, divider = false)
        else PosListItem(
            printWord(p.name), subtitle = "${printWord(p.address)} · ${p.paper.mm} mm", icon = p.connection.icon, onClick = onPrinters, divider = false,
            trailing = { TagChevron(listOf(statusTag(st))) },
        )
    }
    ui.receiptNotice?.let { PosNotice(it, tone = if (p == null || st == PrinterStatus.Offline) Tone.Bad else Tone.Warn, icon = "alert") }
}

@Composable
private fun AutoPrintCard(s: PrintSettings, c: PrinterController) {
    val a = s.auto
    GroupTitle(stringResource(PosR.string.prt_auto))
    PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(PosR.string.prt_auto_receipt), icon = "receipt", onClick = { c.setAuto(receipt = !a.receipt) }, trailing = { TrailingSwitch(a.receipt) })
        PosListItem(stringResource(PosR.string.prt_auto_refund), icon = "refund", onClick = { c.setAuto(refund = !a.refund) }, trailing = { TrailingSwitch(a.refund) })
        PosListItem(stringResource(PosR.string.prt_auto_report), icon = "close", onClick = { c.setAuto(report = !a.report) }, trailing = { TrailingSwitch(a.report) })
        PosListItem(stringResource(PosR.string.prw_k_invoice), icon = "list", onClick = { c.setAuto(invoice = !a.invoice) }, trailing = { TrailingSwitch(a.invoice) }, divider = false)
    }
}
