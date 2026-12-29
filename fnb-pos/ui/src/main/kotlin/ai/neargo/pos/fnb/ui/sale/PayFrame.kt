package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.toneBg
import ai.neargo.pos.core.designsystem.components.toneFg
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.core.designsystem.wide.WideBreak
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** 收款各步共用的版面：左边账单不变，右边换内容，按钮一直在右下。窄屏账单收成一行放上面 */
@Composable
internal fun PayFrame(total: Money?, buttons: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Pos.colors.bg).padding(PosDims.gap)) {
        if (WideBreak.isTwoPane(maxWidth)) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            Box(Modifier.width(WideBreak.sideWidth(this@BoxWithConstraints.maxWidth)).fillMaxHeight()) { BillCard(total) }
            PayColumn(Modifier.weight(1f), buttons, content)
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            if (total != null) BillCard(total)
            PayColumn(Modifier.weight(1f), buttons, content)
        }
    }
}

@Composable
private fun PayColumn(modifier: Modifier, buttons: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1f).fillMaxWidth(), content)
        buttons()
    }

/** 正在收的那一笔；左边的帐单照它列菜品 */
internal val LocalBill = compositionLocalOf<Bill?> { null }

/** 手输金额只有一行；餐饮帐单列出每道菜 */
@Composable
private fun BillCard(total: Money?) = PosCard {
    PosText(stringResource(R.string.fnb_sale_bill), TextRole.RowTitle)
    if (total == null) PosText(stringResource(R.string.fnb_sale_bill_empty), TextRole.SecondarySub)
    else {
        val dine = LocalBill.current?.takeIf { it.dine != null }
        if (dine == null) KeyValue(stringResource(R.string.fnb_sale_manual), total.format(), num = true)
        else {
            PosText(dine.dine?.memo.orEmpty(), TextRole.SecondarySub)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                dine.lines.forEach { KeyValue(if (it.qty > 1) "${it.name} ×${it.qty}" else it.name, it.amount.format(), num = true) }
            }
        }
        KeyValue(stringResource(PosR.string.order_pay_due), total.format(), num = true, big = true, topBorder = true)
    }
}

/** 底部两颗：左边次要、右边主要。[left] 为 null 就只有一颗 */
@Composable
internal fun PayButtons(main: PayAction, left: PayAction? = null) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
    left?.let { PosButton(it.text, it.onClick, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = it.enabled, loading = it.busy) }
    PosButton(main.text, main.onClick, Modifier.weight(1.6f), kind = if (main.quiet) ButtonKind.Secondary else ButtonKind.Primary, enabled = main.enabled, loading = main.busy, loadingText = main.busyText)
}

/** [quiet] 不是要店员按的那颗，例如等付款时的「不收了」 */
internal class PayAction(val text: String, val enabled: Boolean = true, val busy: Boolean = false, val busyText: String? = null, val quiet: Boolean = false, val onClick: () -> Unit)

/** 等待、结果不明、失败、收到：图标、一句标题、金额、说明 */
@Composable
internal fun ResultCard(icon: String, tone: Tone, title: String, amount: Money, text: String?, content: @Composable ColumnScope.() -> Unit = {}) = PosCard {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        IconAvatar(icon, size = 56.dp, bg = toneBg(tone), tint = toneFg(tone), radius = 18.dp)
        PosText(title, TextRole.AmountXS)
        BigAmount(amount, size = AmountSize.XL, rolling = false)
        content()
        text?.let { PosText(it, TextRole.SecondarySub, align = TextAlign.Center) }
    }
}
