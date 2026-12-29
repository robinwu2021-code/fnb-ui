package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.printing.DocKind
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.PrinterUi
import ai.neargo.pos.feature.printer.ROUTED_KINDS
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.printer.statusTag
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** K06：哪类单走哪台。厨房单不在这里：只由厨房列印主機印，两边都能印就会出两张 */
@Composable
internal fun RoutingPane(c: PrinterController) {
    val ui by c.ui.collectAsState()
    var picking by rememberSaveable { mutableStateOf<DocKind?>(null) }
    val none = stringResource(PosR.string.prw_e_none); val no = stringResource(PosR.string.sh_none_word)
    PaneColumn(Modifier.fillMaxSize()) {
        ui.routeNotice?.let { PosNotice(it, tone = Tone.Warn, icon = "alert") }
        PosCard(padding = CardPadding.List) {
            ROUTED_KINDS.forEachIndexed { i, k ->
                val p = ui.printerFor(k)
                PosListItem(
                    k.word, subtitle = p?.let { "${printWord(it.name)} · ${it.paper.mm} mm" } ?: none, icon = k.icon, onClick = { picking = k }, divider = i < ROUTED_KINDS.lastIndex,
                    trailing = { TagsChevron(listOf(if (p == null) TagSpec(no, Tone.Bad) else statusTag(ui.statusOf(p)))) },
                )
            }
        }
    }
    picking?.let { k -> RouteSheet(ui, k, c) { picking = null } }
}

@Composable
private fun RouteSheet(ui: PrinterUi, k: DocKind, c: PrinterController, onClose: () -> Unit) {
    val notify = rememberNotify()
    // 没确认过出纸的选了也不会走，不列
    val list = ui.printers.filter { it.accepts(k) && it.verified }
    val current = ui.printerFor(k)?.id; val none = stringResource(PosR.string.prt_test_confirm)
    PosSheet(onClose, title = stringResource(PosR.string.prt_route_pick, k.word)) {
        if (list.isEmpty()) return@PosSheet PosNotice(none, tone = Tone.Warn, icon = "alert")
        PosCard(padding = CardPadding.List) {
            list.forEachIndexed { i, p ->
                val done = stringResource(PosR.string.prt_route_set, k.word, printWord(p.name))
                PosListItem(
                    printWord(p.name), subtitle = if (p.isDefault) stringResource(PosR.string.prt_default_mm, p.paper.mm) else "${p.paper.mm} mm", icon = p.connection.icon,
                    onClick = { c.setRoute(k, p.id); onClose(); notify(done) }, divider = i < list.lastIndex,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { TrailingTags(listOf(statusTag(ui.statusOf(p)))); TrailingCheck(current == p.id) }
                    },
                )
            }
        }
    }
}
