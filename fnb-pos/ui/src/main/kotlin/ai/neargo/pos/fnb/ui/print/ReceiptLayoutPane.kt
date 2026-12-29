package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TrailingSwitch
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.printing.PrintSettingsStore
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.printing.ReceiptLayout
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.ReceiptPaper
import ai.neargo.pos.core.ui.previewLines
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.LayoutToggle
import ai.neargo.pos.feature.printer.ReceiptLayoutEditor
import ai.neargo.pos.feature.printer.ReceiptSampleSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** 脚手架的小票模板没有画 Logo，开关放出来也没有用（05 清单） */
private val TOGGLES = LayoutToggle.entries - LayoutToggle.Logo

/** K04：左边改，右边就是印出来的样子（同一份模板） */
@Composable
internal fun ReceiptLayoutPane() {
    val store = koinInject<PrintSettingsStore>(); val printing = koinInject<Printing>()
    val editor = remember(store) { ReceiptLayoutEditor(store) }
    val settings by store.settings.collectAsState()
    val doc = remember(settings) { ReceiptLayoutEditor.preview(ReceiptSampleSource.DEMO, settings) }
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var busy by remember { mutableStateOf(false) }
    TwoPanes(left = { LayoutForm(settings.layout, editor) }) {
        ReceiptPaper(remember(doc) { doc.previewLines() })
        PosText(stringResource(PosR.string.prt_preview_demo), TextRole.Caption, Modifier.fillMaxWidth(), align = TextAlign.Center)
        PosButton(stringResource(PosR.string.prt_layout_test), {
            busy = true; scope.launch { try { notify(printing.print(doc).word) } finally { busy = false } }
        }, Modifier.fillMaxWidth(), icon = "print", loading = busy, loadingText = stringResource(PosR.string.sh_printing))
    }
}

@Composable
private fun LayoutForm(l: ReceiptLayout, editor: ReceiptLayoutEditor) {
    PosCard {
        PosTextField(l.header, editor::setHeader, Modifier.fillMaxWidth(), label = stringResource(PosR.string.prt_header), hint = stringResource(PosR.string.prt_store))
        PosTextField(l.footer, editor::setFooter, Modifier.fillMaxWidth(), label = stringResource(PosR.string.prt_footer), hint = stringResource(PosR.string.prt_footer_hint))
    }
    PosCard(padding = CardPadding.List) {
        TOGGLES.forEachIndexed { i, t ->
            val sub = when (t) {
                LayoutToggle.TaxId -> l.taxId.takeIf { it.isNotBlank() }
                LayoutToggle.Barcode -> stringResource(PosR.string.prt_barcode_use)
                else -> null
            }
            // 统编还没有来源（装发票那批才有），没有号码就不给开
            PosListItem(t.label, subtitle = sub, onClick = { editor.toggle(t) }, enabled = t != LayoutToggle.TaxId || sub != null, trailing = { TrailingSwitch(t.get(l) && (t != LayoutToggle.TaxId || sub != null)) }, divider = i < TOGGLES.lastIndex)
        }
    }
}
