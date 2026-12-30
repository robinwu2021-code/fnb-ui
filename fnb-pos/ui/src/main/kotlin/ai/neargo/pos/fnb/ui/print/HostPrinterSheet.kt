package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.printagent.PrinterHealth
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.printer.agent.EditStage
import ai.neargo.pos.feature.printer.agent.PrinterEdit
import ai.neargo.pos.feature.printer.agent.PrinterEditor
import ai.neargo.pos.feature.printer.agent.W
import ai.neargo.pos.feature.printer.agent.healthTag
import ai.neargo.pos.fnb.ui.kit.ButtonPair
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

/** 加厨房打印机、改名称与位址：填好 → 试印 → 问印好了没有 → 收下 */
@Composable
internal fun HostPrinterSheet(e: PrinterEditor) {
    val sheet by e.sheet.collectAsState()
    val s = sheet ?: return
    if (s.stage == EditStage.Bad) return NotPrinted(e, s)
    PosSheet(e::close, title = if (s.index < 0) W.add else W.printer) {
        Fields(e, s)
        s.error?.let { PosNotice(it, tone = Tone.Bad, icon = "alert") }
        if (s.stage == EditStage.Ask) { PosNotice(W.asked, icon = "print"); ButtonPair(W.bad, e::bad, W.good, e::accept, busy = s.busy) }
        else PosButton(W.`try`, { e.address(lanAddress(s.address)); e.tryPrint() }, Modifier.fillMaxWidth(), loading = s.busy)
    }
}

@Composable
private fun Fields(e: PrinterEditor, s: PrinterEdit) {
    if (s.fixed) { KeyValue(W.name, s.name); KeyValue(W.address, s.address); return }
    PosTextField(s.name, e::name, Modifier.fillMaxWidth(), label = W.name, hint = W.nameHint, enabled = !s.busy)
    if (s.index < 0 || rememberSlot(PrintActions.EditAddress).enabled) PosTextField(s.address, e::address, Modifier.fillMaxWidth(), label = W.address, hint = W.addressHint, keyboard = KeyboardType.Uri, enabled = !s.busy)
    else { KeyValue(W.address, s.address); PosText(W.addressLocked, TextRole.Caption) }
}

@Composable
private fun NotPrinted(e: PrinterEditor, s: PrinterEdit) = PosSheet(e::close, title = W.bad) {
    s.health?.takeIf { it != PrinterHealth.Ready }?.let { PosNotice(healthTag(it).text, tone = Tone.Bad, icon = "alert") }
    PosCard { KeyValue(W.badNone, W.badNoneFix); KeyValue(W.badFaint, W.badFaintFix); KeyValue(W.badCut, W.badCutFix) }
    ButtonPair(W.useAnyway, e::accept, W.tryAgain, e::tryPrint, busy = s.busy)
}
