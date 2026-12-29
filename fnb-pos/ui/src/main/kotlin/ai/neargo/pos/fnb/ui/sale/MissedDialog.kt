package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.sale.UnsurePage
import ai.neargo.pos.feature.sale.UnsureView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/**
 * 前面那笔没有记上：钱收了就补记到原来那张单，不用再跟顾客拿；没收就取消那张单。
 * 点旁边只是关掉，什么都不改：「還沒收錢」要自己按
 */
@Composable
internal fun MissedDialog(p: UnsurePage, v: UnsureView) {
    val ui by p.desk.ui.collectAsState()
    PosDialog(
        stringResource(PosR.string.unsure_missing_title), stringResource(PosR.string.unsure_missing_body), stringResource(PosR.string.unsure_record, v.collect.amount.format()),
        onConfirm = { if (p.online) p.desk.record(v) }, onDismiss = p.desk::close, danger = false,
    ) {
        ui.error?.let { PosNotice(it, tone = Tone.Bad) }
        PosButton(stringResource(PosR.string.unsure_not_paid), { p.desk.notPaid(v) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = p.online && !ui.busy, loading = ui.busy)
    }
}
