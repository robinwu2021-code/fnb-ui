package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.hardware.PrinterStatus
import ai.neargo.pos.core.printing.Connection
import ai.neargo.pos.core.printing.Paper
import ai.neargo.pos.core.printing.PrinterConfig
import ai.neargo.pos.core.printing.Protocol
import ai.neargo.pos.core.printing.TextEncoding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.PrinterUi
import ai.neargo.pos.feature.printer.ok
import ai.neargo.pos.feature.printer.text
import ai.neargo.pos.feature.printer.tone
import ai.neargo.pos.feature.printer.troubleHint
import ai.neargo.pos.fnb.ui.kit.ChipLine
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** 一台印表机：状态、设定、试印。外接的改了设定要重新试印才算数 */
@Composable
internal fun PrinterDetail(c: PrinterController, ui: PrinterUi, p: PrinterConfig, test: TestPrint) {
    val st = ui.statusOf(p)
    StatusCard(p, st)
    troubleHint(st)?.let { PosNotice(it, tone = if (st == PrinterStatus.Offline) Tone.Bad else Tone.Warn, icon = "alert") }
    if (p.connection == Connection.Builtin) BuiltinCard(p, c) else ExternalCard(p, c)
    if (p.protocol != Protocol.Tspl) PosCard {
        KeyValue(stringResource(PosR.string.prt_cutter), "", switch = p.cutter, onSwitch = { v -> c.edit(p.id) { it.copy(cutter = v) } })
        KeyValue(stringResource(PosR.string.prt_has_drawer), "", switch = p.drawer, onSwitch = { v -> c.edit(p.id) { it.copy(drawer = v) } })
    }
    Actions(c, p, st, test)
}

@Composable
private fun StatusCard(p: PrinterConfig, st: PrinterStatus?) = PosCard {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatusCircle(st.tone(), size = 48.dp, icon = if (st.ok) "check" else if (st == null) "info" else "alert")
        Column(Modifier.weight(1f)) { PosText(printWord(p.name), TextRole.RowTitle); PosText("${st.text()} · ${printWord(p.address)}", TextRole.Caption) }
    }
}

@Composable
private fun BuiltinCard(p: PrinterConfig, c: PrinterController) = PosCard {
    KeyValue(stringResource(PosR.string.prt_type), stringResource(PosR.string.prt_type_builtin))
    KeyValue(stringResource(PosR.string.prt_protocol), stringResource(PosR.string.prt_sdk))
    PaperLine(p, c)
}

@Composable
private fun ExternalCard(p: PrinterConfig, c: PrinterController) = PosCard {
    val tspl = p.protocol == Protocol.Tspl
    KeyValue(stringResource(PosR.string.prt_type), p.connection.word)
    ChipLine(stringResource(PosR.string.prt_protocol), listOf(Protocol.EscPos.word, Protocol.Tspl.word), if (tspl) 1 else 0) { c.setProtocol(p.id, if (it == 1) Protocol.Tspl else Protocol.EscPos) }
    if (!tspl) PaperLine(p, c)
    ChipLine(stringResource(PosR.string.prt_charset), TextEncoding.entries.map { it.charsetName }, p.encoding.ordinal) { i -> c.edit(p.id) { it.copy(encoding = TextEncoding.entries[i]) } }
}

@Composable
private fun PaperLine(p: PrinterConfig, c: PrinterController) =
    ChipLine(stringResource(PosR.string.prt_width), Paper.entries.map { "${it.mm} mm" }, p.paper.ordinal) { c.setPaper(p.id, Paper.entries[it]) }

@Composable
private fun Actions(c: PrinterController, p: PrinterConfig, st: PrinterStatus?, test: TestPrint) {
    val scope = rememberCoroutineScope(); val notify = rememberNotify(); val gate = LocalGate.current
    var checking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    val connected = stringResource(PosR.string.home_connected); val still = stringResource(PosR.string.prt_still_off)
    PosButton(stringResource(PosR.string.prt_test), { test.run(p.id) }, Modifier.fillMaxWidth(), icon = "print", loading = test.busy, loadingText = stringResource(PosR.string.sh_printing))
    if (!st.ok) PosButton(stringResource(PosR.string.prt_reconnect), {
        checking = true
        scope.launch { try { c.refresh(p.id); notify(if (c.ui.value.status[p.id].ok) connected else still) } finally { checking = false } }
    }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "refresh", loading = checking, loadingText = stringResource(PosR.string.setp_connecting))
    if (p.verified && !p.isDefault) PosButton(stringResource(PosR.string.prt_set_default), { notify(c.setDefault(p.id)) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
    if (p.connection != Connection.Builtin) PosButton(stringResource(PosR.string.sale_remove), { removing = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, icon = "trash")
    if (removing) PosDialog(
        stringResource(PosR.string.prt_remove_q, printWord(p.name)), stringResource(PosR.string.prt_remove_b), stringResource(PosR.string.sale_remove),
        onConfirm = { removing = false; gate.guard(AdminActions.ManageDevice, label = "移除印表機") { c.remove(p.id)?.let(notify) } }, onDismiss = { removing = false },
    )
}
