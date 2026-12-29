package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosProgress
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingSpinner
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.hardware.CheckLevel
import ai.neargo.pos.core.hardware.CheckRow
import ai.neargo.pos.core.hardware.SelfCheckState
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** D01：进来就逐项测，拔掉哪一台，哪一行就变异常 */
@Composable
internal fun DeviceCheckPane() {
    val check = rememberController { _ -> DeviceCheck(get(), get(), get()) }
    val items = remember(check) { check.items() }
    val runner = remember(items) { check.runner(items) }
    val scope = rememberCoroutineScope()
    val ui by runner.ui.collectAsState()
    LaunchedEffect(runner) { runner.start(scope) }
    PaneColumn(Modifier.fillMaxSize()) {
        if (ui.done) Summary(ui) else PosProgress(ui.progress)
        PosCard(padding = CardPadding.List) { ui.rows.forEachIndexed { i, r -> CheckLine(items[i], r, i < ui.rows.lastIndex) } }
        PosButton(stringResource(PosR.string.dev_check_again), { runner.start(scope) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "refresh", enabled = ui.done)
    }
}

private fun CheckLevel.tone() = when (this) { CheckLevel.Ok -> Tone.Ok; CheckLevel.Warn -> Tone.Warn; CheckLevel.Bad -> Tone.Bad }

@Composable
private fun Summary(ui: SelfCheckState) {
    val text = when (ui.level) {
        CheckLevel.Ok -> stringResource(R.string.fnb_check_ok)
        CheckLevel.Warn -> stringResource(R.string.fnb_check_warn, ui.warn)
        CheckLevel.Bad -> stringResource(R.string.fnb_check_bad, ui.bad)
    }
    PosNotice(text, tone = ui.level.tone(), icon = if (ui.level == CheckLevel.Ok) "check" else "alert")
}

@Composable
private fun CheckLine(item: CheckItem, r: CheckRow, divider: Boolean) {
    val res = r.result
    PosListItem(
        item.name, subtitle = res?.text ?: stringResource(PosR.string.dev_checking), icon = item.icon, divider = divider,
        hint = res?.hint, hintTone = res?.level?.tone(), trailing = { if (res == null) TrailingSpinner() else StatusCircle(res.level.tone(), size = 28.dp) },
    )
}
