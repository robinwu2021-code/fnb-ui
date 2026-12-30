package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.TagChevron
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.printagent.AgentAlert
import ai.neargo.pos.core.printagent.Outcome
import ai.neargo.pos.core.printagent.PrinterHealth
import ai.neargo.pos.feature.printer.agent.HostDesk
import ai.neargo.pos.feature.printer.agent.HostPrinter
import ai.neargo.pos.feature.printer.agent.HostSetupController
import ai.neargo.pos.feature.printer.agent.HostStatusController
import ai.neargo.pos.feature.printer.agent.PrintAgentWords
import ai.neargo.pos.feature.printer.agent.RecentPrint
import ai.neargo.pos.feature.printer.agent.StatusUi
import ai.neargo.pos.feature.printer.agent.W
import ai.neargo.pos.feature.printer.agent.healthTag
import ai.neargo.pos.feature.printer.agent.sceneName
import ai.neargo.pos.feature.printer.agent.where
import ai.neargo.pos.fnb.ui.kit.Every
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.TwoPanes
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import org.koin.compose.koinInject

/** 廚房列印主機：这台就是就看状态（K08），不是就设定（K07）。设好、被别台接手都会自己换过去 */
@Composable
internal fun HostPane(onMissed: () -> Unit) {
    val d = koinInject<HostDesk>(); val notify = rememberNotify()
    val setup = rememberController { scope -> HostSetupController(d, scope, notify) }
    val setting by setup.ui.collectAsState()
    val config by d.vault.config.collectAsState(); val state by d.agent.state.collectAsState()
    LaunchedEffect(d) { d.vault.load() }
    // 一配对成功就算「这台是主机」，打印机还没登记完；这时换画面会把剩下的打断
    if (d.here(config, state) && !setting.busy) HostStatus(onMissed) else HostSetup(setup)
}

@Composable
private fun HostStatus(onMissed: () -> Unit) {
    val notify = rememberNotify()
    val c = rememberController { scope -> HostStatusController(get(), scope, notify) }
    val ui by c.ui.collectAsState()
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    Every(5_000) { c.refresh() }
    TwoPanes(left = { Alerts(ui, onMissed); Printers(ui) { c.editor.open(it) } }) {
        GroupTitle(W.recent)
        if (ui.recent.isEmpty()) EmptyState(W.noRecent, icon = "receipt")
        else ListCard(ui.recent) { r, divider -> RecentRow(r, divider) }
        PosText(W.screenOn, TextRole.Caption, Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
    HostPrinterSheet(c.editor)
}

@Composable
private fun Alerts(ui: StatusUi, onMissed: () -> Unit) {
    if (ui.server == false) PosNotice(PrintAgentWords.alert(AgentAlert(if (ui.gateway) AgentAlert.Kind.Gateway else AgentAlert.Kind.Server)), tone = Tone.Bad, icon = "wifix")
    ui.printers.forEach { p -> alertOf(p)?.let { PosNotice(PrintAgentWords.alert(it), tone = Tone.Bad, icon = "alert") } }
    if (ui.unsure > 0) PosNotice(W.unsureN(ui.unsure), tone = Tone.Warn, icon = "alert", onClick = onMissed)
}

@Composable
private fun Printers(ui: StatusUi, onEdit: (Int) -> Unit) {
    GroupTitle(W.printers)
    PosCard(padding = CardPadding.List) {
        ui.printers.forEachIndexed { i, p ->
            val waiting = ui.waiting[p.printerNo]?.takeIf { it > 0 && p.health != PrinterHealth.Ready }
            PosListItem(
                p.name, subtitle = listOfNotNull(p.address ?: W.addressUnknown, waiting?.let(W::waitingN)).joinToString(" · "), icon = "print",
                onClick = if (p.address != null) ({ onEdit(i) }) else null, trailing = { TagChevron(listOf(healthTag(p.health))) },
            )
        }
        PosListItem(W.add, icon = "plus", onClick = { onEdit(-1) })
        KeyValue(W.server, "", tag = when (ui.server) {
            true -> TagSpec(W.connected, Tone.Ok)
            false -> TagSpec(if (ui.gateway) W.stFault else W.stOffline, Tone.Bad)
            null -> TagSpec(W.stChecking)
        })
    }
}

/** 网口没有出纸回执：送出去只能说「已送出，未確認」 */
@Composable
private fun RecentRow(r: RecentPrint, divider: Boolean) = PosListItem(
    listOfNotNull(r.face?.where(), sceneName(r.face?.scene.orEmpty())).joinToString(" · "), subtitle = "${TaiwanTime.hhmm(r.at)} · ${r.printer}", divider = divider,
    trailing = {
        TrailingTags(listOf(when (r.outcome) { Outcome.Printed -> TagSpec(W.printed, Tone.Ok); Outcome.Unknown -> TagSpec(W.unknown, Tone.Warn); else -> TagSpec(W.sent) }))
    },
)

private fun alertOf(p: HostPrinter): AgentAlert? = when (p.health) {
    PrinterHealth.NoPaper -> AgentAlert.Kind.NoPaper
    PrinterHealth.CoverOpen -> AgentAlert.Kind.CoverOpen
    PrinterHealth.Fault -> AgentAlert.Kind.Fault
    PrinterHealth.Offline -> AgentAlert.Kind.Offline
    PrinterHealth.Ready, null -> null
}?.let { AgentAlert(it, p.name) }
