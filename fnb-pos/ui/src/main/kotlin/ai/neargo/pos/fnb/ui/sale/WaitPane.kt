package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.OnScan
import ai.neargo.pos.core.ui.QrCard
import ai.neargo.pos.core.ui.QrState
import ai.neargo.pos.feature.sale.ScanPhase
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 等顾客出示付款码；枪和扫描头扫到都进 [OnScan] */
@Composable
internal fun ScanPane(desk: CheckoutDesk, s: PayStep.Scan) {
    val ui by s.c.ui.collectAsState()
    val unsure by s.c.unsure.collectAsState()
    val total = s.from.bill.total
    val other = PayAction(stringResource(R.string.fnb_sale_other_method), quiet = true, onClick = desk::leaveScan)
    OnScan { s.c.scanned(it) }
    when {
        ui.phase == ScanPhase.Processing -> ProcessingPane(total)
        ui.phase == ScanPhase.Failed && unsure -> UnknownPane(total, busy = false, onQuery = s.c::query)
        ui.phase == ScanPhase.Failed -> PayFrame(total, { PayButtons(other) }) {
            // 不用按「再收一次」：直接再扫就是
            ResultCard("x", Tone.Bad, stringResource(R.string.fnb_sale_failed), total, ui.error)
            PosNotice(stringResource(R.string.fnb_sale_scan_retry), icon = "scan")
        }
        else -> PayFrame(total, { PayButtons(PayAction(stringResource(R.string.fnb_sale_leave), quiet = true, onClick = desk::leaveScan)) }) {
            ResultCard("scan", Tone.Neutral, stringResource(R.string.fnb_sale_scan_wait), total, stringResource(R.string.fnb_sale_scan_aim))
        }
    }
}

/** 显示收款码，顾客自己扫。付完自动往下走 */
@Composable
internal fun ShowPane(desk: CheckoutDesk, s: PayStep.Show, online: Boolean, notices: @Composable () -> Unit) {
    val stage by s.c.stage.collectAsState()
    val ui by s.c.ui.collectAsState()
    val total = s.from.bill.total
    when (stage) {
        QrStage.Confirming -> ProcessingPane(total)
        QrStage.Unknown -> UnknownPane(total, busy = false, note = stringResource(PosR.string.left_qr_look), onNext = desk::nextCustomer, onLeave = desk::leaveAnyway, onQuery = s.c::query)
        QrStage.Failed -> PayFrame(total, {
            PayButtons(PayAction(stringResource(R.string.fnb_sale_again), enabled = online, onClick = s.c::again), PayAction(stringResource(R.string.fnb_sale_other_method), onClick = s.c::leave))
        }) { ResultCard("x", Tone.Bad, stringResource(R.string.fnb_sale_failed), total, ui.error ?: stringResource(R.string.fnb_sale_failed_body)) }
        QrStage.Making, QrStage.Waiting, QrStage.Checking -> PayFrame(total, {
            PayButtons(PayAction(stringResource(R.string.fnb_sale_leave), enabled = stage == QrStage.Waiting, busy = stage == QrStage.Checking, busyText = stringResource(R.string.fnb_sale_querying), quiet = true, onClick = s.c::leave))
        }) {
            notices()
            ResultCard("qr", Tone.Neutral, stringResource(if (stage == QrStage.Making) PosR.string.sale_qr_making else PosR.string.sale_qr_ask), total, stringResource(R.string.fnb_sale_show_wait)) {
                ui.qr?.let { QrCard(it.content, if (stage == QrStage.Waiting) QrState.Valid else QrState.Confirming, secondsLeft = ui.left, size = 260.dp) }
            }
        }
    }
}

/** 已经送出、等结果：什么都不能按 */
@Composable
internal fun ProcessingPane(total: Money) = PayFrame(total, { PayButtons(PayAction(stringResource(R.string.fnb_sale_processing), enabled = false) {}) }) {
    ResultCard("clock", Tone.Neutral, stringResource(R.string.fnb_sale_processing), total, stringResource(R.string.fnb_sale_processing_body))
}

/** 可能已经收到钱：这一笔只能查，不能再收、不能换方式。[onNext]「先收下一位」：放着去收别的单，提醒还在；[onLeave]「仍要離開」：回去给这一单换方式 */
@Composable
internal fun UnknownPane(total: Money, busy: Boolean, canQuery: Boolean = true, note: String? = null, onNext: (() -> Unit)? = null, onLeave: (() -> Unit)? = null, onQuery: () -> Unit) = PayFrame(total, {
    PayButtons(
        PayAction(stringResource(R.string.fnb_sale_query), enabled = canQuery, busy = busy, busyText = stringResource(R.string.fnb_sale_querying), onClick = onQuery),
        onNext?.let { PayAction(stringResource(PosR.string.unsure_next), onClick = it) },
    )
}) {
    ResultCard("alert", Tone.Warn, stringResource(R.string.fnb_sale_unknown), total, stringResource(R.string.fnb_sale_unknown_body))
    note?.let { PosNotice(it, tone = Tone.Warn, icon = if (canQuery) "alert" else "wifix") }
    onLeave?.let { PosButton(stringResource(PosR.string.left_qr_leave), it, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary) }
}
