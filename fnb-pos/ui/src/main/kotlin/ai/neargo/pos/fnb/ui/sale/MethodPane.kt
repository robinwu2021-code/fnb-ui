package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.ManagerGate
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.OptionCard
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.sale.descWord
import ai.neargo.pos.feature.sale.word
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 选方式时要看的：能收什么、有没有连线、开班没有 */
internal class PayScene(val pay: PadPay, val online: Boolean, val shift: ShiftState, val gate: ManagerGate, val openShift: () -> Unit, val toBill: () -> Unit)

/** 第二步：选收款方式。现金直接在下面收，其他的按「收款」再到下一页。[notices] 前面有一笔刚查到已经记上，要让店员看到，免得又收一次 */
@Composable
internal fun MethodPane(desk: CheckoutDesk, s: PayStep.Choose, chosen: PadMethod?, scene: PayScene, notices: @Composable () -> Unit) {
    val cash by s.cash.ui.collectAsState()
    val blocks = scene.pay.methods.associateWith { it.blockedBy(scene.pay, scene.online, rememberSlot(it.need).enabled, scene.shift) }
    // 选好之后才断网、被撤权：不能接着收
    val live = chosen?.takeIf { blocks[it] == null }
    val total = s.bill.total.format()
    PayFrame(s.bill.total, {
        val main = when (live) {
            null -> PayAction(stringResource(R.string.fnb_sale_pick_first), enabled = false) {}
            PadMethod.Cash -> PayAction(stringResource(R.string.fnb_sale_confirm_cash, total), s.cash.canConfirm, cash.busy, stringResource(PosR.string.sale_collecting)) { scene.gate.guard(live.need) { desk.go() } }
            else -> PayAction(stringResource(R.string.fnb_sale_collect, total)) { scene.gate.guard(live.need) { desk.go() } }
        }
        PayButtons(main, PayAction(stringResource(if (s.bill.dine != null) R.string.fnb_sale_back_bill else R.string.fnb_sale_edit_amount), enabled = !cash.busy) { desk.toAmount(); if (s.bill.dine != null) scene.toBill() })
    }) {
        if (!scene.online) PosNotice(stringResource(R.string.fnb_sale_offline), tone = Tone.Warn, icon = "wifix")
        notices()
        PosCard {
            PosText(stringResource(R.string.fnb_sale_left), TextRole.SecondarySub, Modifier.align(Alignment.CenterHorizontally))
            BigAmount(s.bill.total, Modifier.align(Alignment.CenterHorizontally), size = AmountSize.L, rolling = false)
        }
        GroupTitle(stringResource(R.string.fnb_sale_methods))
        MethodGrid(blocks, live, enabled = !cash.busy, onPick = desk::pick)
        ShiftNotice(blocks[PadMethod.Cash], live, scene)
        when (live) {
            PadMethod.Cash -> CashPanel(s.cash, cash)
            PadMethod.Scan -> PosNotice(stringResource(R.string.fnb_sale_scan_tip), icon = "scan")
            PadMethod.Show -> PosNotice(stringResource(R.string.fnb_sale_show_tip), icon = "qr")
            else -> Unit
        }
    }
}

@Composable
private fun MethodGrid(blocks: Map<PadMethod, MethodBlock?>, chosen: PadMethod?, enabled: Boolean, onPick: (PadMethod) -> Unit) = blocks.keys.chunked(2).forEach { pair ->
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        pair.forEach { m ->
            val block = blocks[m]
            OptionCard(m.pay.word, { onPick(m) }, Modifier.weight(1f).fillMaxHeight(), icon = m.pay.icon, subtitle = block?.word() ?: m.pay.descWord, selected = m == chosen, enabled = enabled && block == null)
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** 没开班收的现金不算进任何一班：先去开班。问不到有没有开班的，只提醒 */
@Composable
private fun ShiftNotice(cash: MethodBlock?, chosen: PadMethod?, scene: PayScene) {
    if (cash == MethodBlock.NoShift) PosNotice(stringResource(R.string.fnb_sale_no_shift), tone = Tone.Warn, actionText = stringResource(PosR.string.cash_open_shift), onAction = scene.openShift)
    else if (chosen == PadMethod.Cash && scene.shift == ShiftState.Unknown) PosNotice(stringResource(PosR.string.online_shift_unknown))
}

@Composable
private fun MethodBlock.word(): String = stringResource(when (this) {
    MethodBlock.Offline -> R.string.fnb_sale_block_offline
    MethodBlock.NoPermission -> R.string.fnb_sale_block_perm
    MethodBlock.NoShift -> R.string.fnb_sale_block_shift
    MethodBlock.NoCard -> R.string.fnb_sale_block_card
    MethodBlock.Checking -> R.string.fnb_sale_block_checking
})
