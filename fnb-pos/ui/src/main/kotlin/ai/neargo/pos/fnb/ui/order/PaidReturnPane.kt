package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.fnb.ui.dine.dineWord
import ai.neargo.pos.fnb.ui.dine.rememberClosedTables
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.PaidBill
import ai.neargo.pos.feature.dine.PaidDish
import ai.neargo.pos.feature.dine.PaidReturnController
import ai.neargo.pos.feature.dine.PaidReturnUi
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.ChipFlow
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.ReloadOnResume
import ai.neargo.pos.fnb.ui.dine.SmallChip
import ai.neargo.pos.fnb.ui.dine.rememberOnline
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.shift.SidePane
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 付款後退菜：选一张付过钱的单，再选菜、份数、原因；送出后到「退菜申請」同意才退钱 */
@Composable
internal fun PaidReturnPane(nav: OrderNav, toDine: ToDine) {
    val notify = rememberNotify(); val net = koinInject<NetworkStatus>()
    val c = rememberController { PaidReturnController(get(), it, notify) { net.online.value } }
    ReloadOnResume { c.refresh() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val bills = load.ready; val open = ui.bill
    val tables = rememberClosedTables(bills)
    // 从餐饮订单带单号过来：清单读到后自动打开
    LaunchedEffect(bills != null, nav.picked) { val no = nav.picked; if (no != null && open?.id != no) bills?.firstOrNull { it.id == no }?.let(c::open) }
    OrderFrame(nav, load, { c.refresh() }, open?.let { b -> { PaidReturnSide(c, ui, b, tables.name(b.checkNo) ?: dineWord(b.title), toDine) } }, R.string.fnb_dine_ord_return_pick) {
        if (bills == null) return@OrderFrame
        PosNotice(stringResource(R.string.fnb_dine_ord_return_absent), icon = "info")
        if (bills.isEmpty()) return@OrderFrame EmptyState(stringResource(R.string.fnb_dine_ord_return_none), icon = "refund")
        PosCard(padding = CardPadding.List) {
            bills.forEachIndexed { i, b ->
                PosListItem(tables.name(b.checkNo) ?: dineWord(b.title), subtitle = listOf(b.at, b.text).filter { it.isNotBlank() }.joinToString(" · "), divider = i < bills.lastIndex, onClick = { nav.picked = b.id; c.open(b) },
                    trailing = { TrailingAmount(b.amount?.format()?.let { stringResource(R.string.fnb_dine_ord_at_order, it) }.orEmpty(), tags = if (b.refunded) listOf(TagSpec(stringResource(DineR.string.dine_prepaid_refunded), Tone.Bad)) else emptyList()) })
            }
        }
    }
}

/** 送到后端的原因是繁体，画面照语言写 */
private val WHY = listOf("上錯" to R.string.fnb_dine_ord_why_wrong, "顧客不要" to R.string.fnb_dine_ord_why_unwanted, "品質問題" to R.string.fnb_dine_ord_why_bad, "等太久" to R.string.fnb_dine_ord_why_slow)

@Composable
private fun PaidReturnSide(c: PaidReturnController, ui: PaidReturnUi, b: PaidBill, name: String, toDine: ToDine) = SidePane({
    if (!ui.dishes.isNullOrEmpty()) PosButton(stringResource(if (ui.pending != null) DineR.string.dine_paid_return_again else R.string.fnb_dine_ord_return_send), { c.send { toDine.go { go(DineStep.Returns) } } }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger,
        enabled = rememberOnline() && ui.qty.isNotEmpty() && ui.reason != null, loading = ui.busy)
}) {
    val dishes = ui.dishes; val failed = ui.dishesFailed
    PosText(name, TextRole.RowTitle)
    when {
        failed != null -> PosNotice(failed, tone = Tone.Warn, actionText = stringResource(PosR.string.pos_retry), onAction = { c.open(b) })
        dishes == null -> PosSkeleton(SkeletonShape.ListRows, rows = 3)
        dishes.isEmpty() -> EmptyState(stringResource(R.string.fnb_dine_ord_return_empty), icon = "refund")
        ui.pending != null -> PendingReturn(dishes, ui.reason.orEmpty())
        else -> {
            PosCard(padding = CardPadding.List) {
                dishes.forEachIndexed { i, d ->
                    val n = ui.qty[d.lineId] ?: 0
                    PosListItem(d.name, subtitle = stringResource(R.string.fnb_dine_ord_return_left, d.left), divider = i < dishes.lastIndex, trailing = { QuantityStepper(n, { c.qty(d.lineId, it) }, max = d.left) })
                }
            }
            GroupTitle(stringResource(PosR.string.rf_reason))
            ChipFlow { WHY.forEach { (code, word) -> SmallChip(stringResource(word), ui.reason == code) { c.reason(code) } } }
            PosNotice(stringResource(if (b.checkNo != null) R.string.fnb_dine_ord_return_note else R.string.fnb_dine_ord_return_note_pre), icon = "info")
        }
    }
}

/** 上一次不知道送到没有的申请：只列出来，不能改，只能照原样再送 */
@Composable
private fun PendingReturn(dishes: List<PaidDish>, reason: String) {
    PosNotice(stringResource(DineR.string.dine_paid_return_unsure), tone = Tone.Warn, icon = "alert")
    PosCard(padding = CardPadding.List) {
        dishes.forEachIndexed { i, d -> PosListItem(d.name, divider = i < dishes.lastIndex, trailing = { TrailingValue("×${d.left}") }) }
    }
    KeyValue(stringResource(PosR.string.rf_reason), WHY.firstOrNull { it.first == reason }?.let { stringResource(it.second) } ?: reason)
}
