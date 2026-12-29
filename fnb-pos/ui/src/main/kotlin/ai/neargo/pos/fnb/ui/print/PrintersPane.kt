package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.printing.PrinterConfig
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.PrinterUi
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.printer.line
import ai.neargo.pos.feature.printer.statusTag
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

/** 试印：送一张出去，要店员看过纸才算数 */
internal class TestPrint(val busy: Boolean, val run: (String) -> Unit)

@Composable
internal fun rememberTestPrint(c: PrinterController, notify: (String) -> Unit): TestPrint {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<String?>(null) }
    asking?.let { id ->
        PosDialog(
            stringResource(PosR.string.prt_confirm_t), stringResource(PosR.string.prt_confirm_b), stringResource(PosR.string.prt_confirm_ok),
            onConfirm = { asking = null; notify(c.confirmOutput(id)) }, onDismiss = { asking = null }, danger = false,
        )
    }
    return TestPrint(busy) { id ->
        busy = true
        scope.launch { try { notify(c.testPrint(id)); if (c.needsConfirmation(id)) asking = id } finally { busy = false } }
    }
}

/** K02、K03：左边是清单，右边是选中那台的设定 */
@Composable
internal fun PrintersPane(c: PrinterController) {
    val ui by c.ui.collectAsState()
    val notify = rememberNotify(); val gate = LocalGate.current
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val test = rememberTestPrint(c, notify)
    val add = stringResource(PosR.string.auth_do_new_printer)
    val askAdd = { gate.guard(AdminActions.ManageDevice, label = "新增印表機") { adding = true } }
    val p = ui.printer(picked.orEmpty()) ?: ui.receiptPrinter ?: ui.printers.firstOrNull()
    if (ui.printers.isEmpty()) EmptyState(stringResource(PosR.string.prt_setup), icon = "print", actionText = add, onAction = askAdd)
    else TwoPanes(left = {
        GroupTitle(stringResource(PosR.string.prt_printers))
        PrinterList(ui, p?.id) { picked = it }
        PosButton(add, askAdd, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "plus")
    }) { p?.let { PrinterDetail(c, ui, it, test) } }
    if (adding) AddPrinterSheet(c, onDismiss = { adding = false }, onAdded = { notify(it); picked = c.ui.value.printers.lastOrNull()?.id })
}

@Composable
private fun PrinterList(ui: PrinterUi, current: String?, onPick: (String) -> Unit) = PosCard(padding = CardPadding.List) {
    ui.printers.forEachIndexed { i, p ->
        PosListItem(
            printWord(p.name), if (p.id == current) Modifier.background(Pos.colors.fill) else Modifier, subtitle = p.line(), icon = p.connection.icon,
            onClick = { onPick(p.id) }, divider = i < ui.printers.lastIndex, trailing = { TagsChevron(printerTags(ui, p)) },
        )
    }
}

@Composable
private fun printerTags(ui: PrinterUi, p: PrinterConfig) = listOfNotNull(
    if (p.isDefault) TagSpec(stringResource(PosR.string.prt_default), Tone.Primary) else null,
    if (!p.verified) TagSpec(stringResource(PosR.string.prt_untested), Tone.Warn) else null,
    statusTag(ui.statusOf(p)),
)
