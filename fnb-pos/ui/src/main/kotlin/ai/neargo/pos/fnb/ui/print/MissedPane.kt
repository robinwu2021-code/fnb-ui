package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.ChoiceFlow
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.printer.agent.DeadHost
import ai.neargo.pos.feature.printer.agent.MissGroup
import ai.neargo.pos.feature.printer.agent.MissedController
import ai.neargo.pos.feature.printer.agent.MissedRow
import ai.neargo.pos.feature.printer.agent.W
import ai.neargo.pos.feature.printer.agent.dishes
import ai.neargo.pos.feature.printer.agent.sceneName
import ai.neargo.pos.feature.printer.agent.where
import ai.neargo.pos.fnb.ui.kit.Every
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private class Asks(val skip: (MissedRow) -> Unit, val reprint: (MissedRow) -> Unit)

/** K09：厨房没印出来的单。每张能做什么照服务端给的，平板不自己决定 */
@Composable
internal fun MissedPane(onHost: () -> Unit) {
    val device = rememberSlot(PrintActions.ManagePrinters).enabled; val notify = rememberNotify()
    val c = rememberController(device) { scope -> MissedController(get(), device, scope, notify) }
    val ui by c.ui.collectAsState()
    var skip by remember { mutableStateOf<MissedRow?>(null) }
    var again by remember { mutableStateOf<MissedRow?>(null) }
    val asks = Asks({ skip = it }) { again = it }
    Every(15_000, c) { c.refresh() }
    when {
        ui.loading -> PosSkeleton(SkeletonShape.ListRows)
        ui.failed -> PosNotice(W.readFailed, tone = Tone.Bad, icon = "alert", actionText = W.reload, onAction = { c.reload() })
        else -> PaneColumn(Modifier.fillMaxSize()) {
            ui.dead?.let { HostSilent(it, device, onHost) }
            if (ui.rows.isEmpty() && ui.dead == null) EmptyState(W.allPrinted, icon = "receipt")
            MissGroup.entries.forEach { g ->
                val rows = ui.of(g)
                if (rows.isNotEmpty()) GroupTitle("${g.title()} ${rows.size}")
                rows.forEach { TicketCard(it, ui.busy, c, asks) }
            }
        }
    }
    skip?.let { r -> PosDialog(W.skipQ, r.line() + "\n" + W.skipBody, W.skip, onConfirm = { skip = null; c.skip(r.ticket) }, onDismiss = { skip = null }) }
    again?.let { r -> WhySheet(r, { again = null }) { why -> again = null; c.reprint(r.ticket, why) } }
}

private fun MissGroup.title() = when (this) { MissGroup.Unsure -> W.gUnsure; MissGroup.Waiting -> W.gWaiting; MissGroup.Stale -> W.gStale; MissGroup.Failed -> W.gFailed }

private fun MissedRow.line() = listOfNotNull(face?.where() ?: sceneName(ticket.scene), face?.dishes()?.takeIf { it.isNotEmpty() }).joinToString(" · ")

/** 列印主機一直没回应：能管设备的可以改由这台印 */
@Composable
private fun HostSilent(x: DeadHost, device: Boolean, onHost: () -> Unit) {
    val at = TaiwanTime.hhmm(x.since)
    PosNotice(W.dead + "\n" + (x.name?.let { W.deadNamed(it, at) } ?: W.deadUnnamed(at)), tone = Tone.Bad, icon = "alert", actionText = if (device) W.takeOver else null, onAction = onHost)
    if (!device) PosText(W.deadAsk, TextRole.Caption)
}

@Composable
private fun TicketCard(r: MissedRow, busy: String?, c: MissedController, asks: Asks) = PosCard {
    val t = r.ticket
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        r.face?.where()?.let { PosText(it, TextRole.Num) }
        PosText(sceneName(t.scene), TextRole.Caption, Modifier.weight(1f))
        PosText("${r.printer} · ${TaiwanTime.hhmm(t.createdAt)}", TextRole.Caption)
    }
    r.face?.dishes()?.takeIf { it.isNotEmpty() }?.let { PosText(it, TextRole.Body, Modifier.padding(top = 4.dp)) }
    when (t.group) {
        MissGroup.Unsure -> Unsure(r, busy, c)
        MissGroup.Stale -> Buttons(W.skip.takeIf { "CANCEL" in t.actions }, { asks.skip(r) }, W.reprint.takeIf { "RELEASE" in t.actions }, { c.release(t) }, busy, t.jobNo)
        MissGroup.Failed -> Buttons(null, {}, W.reprint.takeIf { "REPRINT" in t.actions }, { asks.reprint(r) }, busy, t.jobNo)
        MissGroup.Waiting -> Unit
    }
}

/** 不知道印了没有：先去厨房看，没回答之前这台不会印下一张 */
@Composable
private fun Unsure(r: MissedRow, busy: String?, c: MissedController) {
    val t = r.ticket
    PosText(W.didPrint, TextRole.Num, Modifier.padding(top = 10.dp))
    PosText(W.goLook(r.printer), TextRole.Caption)
    if ("CONFIRM" in t.actions) Buttons(W.yes, { c.answer(t, true) }, W.no, { c.answer(t, false) }, busy, t.jobNo)
    else PosText(W.needBoss, TextRole.Caption, Modifier.padding(top = 8.dp), tone = TextTone.Warn)
}

@Composable
private fun Buttons(first: String?, onFirst: () -> Unit, main: String?, onMain: () -> Unit, busy: String?, job: String) {
    if (first == null && main == null) return
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        first?.let { PosButton(it, onFirst, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = busy == null) }
        main?.let { PosButton(it, onMain, Modifier.weight(1f), enabled = busy == null || busy == job, loading = busy == job) }
    }
}

/** 试了几次都没成的再补，要选原因，票上会印「補打」 */
@Composable
private fun WhySheet(r: MissedRow, onClose: () -> Unit, onReprint: (String) -> Unit) {
    var why by remember(r) { mutableStateOf<String?>(null) }
    PosSheet(onClose, title = W.reprint) {
        PosText(r.line(), TextRole.Body)
        GroupTitle(W.why)
        ChoiceFlow { listOf(W.whyFixed, W.whyChanged, W.whyMissing).forEach { x -> PosChip(x, why == x, { why = x }) } }
        PosText(W.reprintMark, TextRole.Caption)
        PosButton(W.reprint, { why?.let(onReprint) }, Modifier.fillMaxWidth(), enabled = why != null)
    }
}
