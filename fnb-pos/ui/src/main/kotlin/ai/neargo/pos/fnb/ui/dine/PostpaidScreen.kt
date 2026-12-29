package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.starter.rememberController

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.ui.allowWork
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.core.common.PosPage
import ai.neargo.pos.core.designsystem.layout.LoadState
import ai.neargo.pos.core.designsystem.components.ActionBar
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.layout.PosScaffold
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.OnScan
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.koin.compose.koinInject


/** F04 外带最上面：先付款／后付款（原型 dtopay） */
@Composable
internal fun PayModeTop(postpay: Boolean, onChange: (Boolean) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SegmentedControl(listOf(stringResource(DineR.string.dine_postpaid_mode_first), stringResource(DineR.string.dine_postpaid_mode_later)), if (postpay) 1 else 0, { onChange(it == 1) })
    if (postpay) PosNotice(stringResource(DineR.string.dine_postpaid_mode_note), icon = "info")
}

/** 已选下面：称呼，可以不填 */
@Composable
internal fun PartyNameField(name: String, onChange: (String) -> Unit) = PosCard {
    PosTextField(name, { onChange(it.take(PARTY_NAME_MAX)) }, label = stringResource(DineR.string.dine_postpaid_party), hint = stringResource(DineR.string.dine_postpaid_party_hint))
}

@Composable
private fun billTag(b: PostpaidBill): TagSpec = when {
    b.writtenOff -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_void), Tone.Bad)
    b.unpaid && b.settling -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_settling), Tone.Warn)
    b.step == PostpaidStep.Gone -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_gone), if (b.unpaid) Tone.Bad else Tone.Neutral)
    b.step == PostpaidStep.Ready -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_ready), Tone.Ok)
    else -> TagSpec(stringResource(if (b.step == PostpaidStep.ToPack) DineR.string.dine_postpaid_tag_pack else DineR.string.dine_postpaid_tag_cooking), Tone.Warn)
}

/** 后付外带单这一页各块一起用的 */
private class PostpaidScene(val c: PostpaidController, val b: PostpaidBill, val ui: PostpaidUi, val on: Boolean, val pay: Boolean, val undo: Boolean, val manage: Boolean, val confirming: Boolean, val quote: DineQuote?, val collect: () -> Unit) {
    val owe get() = b.unpaid && !confirming
    val deals get() = c.deals
    val now get() = quote?.due ?: b.owed
}

/**
 * A14 后付外带单：还没收 → 收款；正在收款 → 继续收或取消；可取餐 → 交餐（没收款时先收，有售后权限可以写原因先交）；
 * 客人不来拿 → 作废。不能加菜。
 */
@Composable
internal fun PostpaidScreen(nav: DineNav, batchNo: String, pay: DinePay) {
    val notify = rememberNotify(); val say = rememberSay(); val access = rememberAccess(); val on = rememberOnline()
    val undo = canStartCheckout(); val canPay = canCollect() && undo; val manage = access.allows(DineActions.ReviewReturns)
    val online by rememberUpdatedState(on); val payNow by rememberUpdatedState(canPay); val manageNow by rememberUpdatedState(manage)
    val deal = rememberDeals("外帶 ${takeoutShortNo(batchNo)}", notify, rememberApprove())
    val c = rememberController(batchNo) { PostpaidController(get(), get(), get(), it, notify, say, batchNo, { online }, { payNow }, deal) { manageNow } }
    ReloadOnResume(batchNo) { c.refresh() }
    LiveBoard { c.refresh() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState()
    val paid by koinInject<DineCheckout>().postpaidPaid.collectAsState()
    val quote = c.deals?.ui?.collectAsState()?.value?.quote
    val s = load.ready?.let { b ->
        val confirming = c.confirming(b, paid)
        PostpaidScene(c, b, ui, on, canPay, undo, manage, confirming, quote.takeIf { b.unpaid && !confirming && on && !b.settling }) { c.collect(pay::collect) }
    }
    LaunchedEffect(s?.confirming) { if (s?.confirming == true) repeat(10) { delay(3000); c.refresh() } }
    DinePage(stringResource(DineR.string.dine_postpaid_title, takeoutShortNo(batchNo)), nav::floor, load, c::refresh, side = { if (s != null) PostpaidMoney(s) }, buttons = { if (s != null) PostpaidButtons(s) }) {
        if (s != null) { PostpaidNotices(s); PostpaidInfo(s); PostpaidLines(s); PostpaidMore(s) }
    }
    if (s != null) PostpaidSheets(s, nav::floor)
    c.deals?.let { d -> DealSheets(d, true, { listOf(stringResource(DineR.string.dine_deal_packing) to it.fee) }) { c.agree(pay::collect) } }
    if (ui.confirmUndo) PosDialog(stringResource(DineR.string.dine_postpaid_undo_title), stringResource(DineR.string.dine_postpaid_undo_body), stringResource(DineR.string.dine_postpaid_undo), onConfirm = c::undo, onDismiss = c::dismissUndo, danger = false,
        dismissText = stringResource(DineR.string.dine_postpaid_back))
}

@Composable
private fun PostpaidNotices(s: PostpaidScene) {
    val b = s.b
    if (!s.on) PosNotice(OFFLINE_HINT, tone = Tone.Warn, icon = "wifix")
    else s.ui.failed?.let { PosNotice(it, tone = Tone.Bad, actionText = stringResource(DineR.string.dine_postpaid_retry), onAction = { s.c.refresh() }) }
    when {
        b.writtenOff -> PosNotice(stringResource(DineR.string.dine_postpaid_is_void), tone = Tone.Bad)
        s.confirming -> PosNotice(stringResource(DineR.string.dine_postpaid_confirming), tone = Tone.Warn, icon = "clock")
        s.owe && b.settling -> PosNotice(stringResource(DineR.string.dine_postpaid_settling_note), tone = Tone.Warn, icon = "lock")
        s.owe && b.step == PostpaidStep.Gone -> PosNotice(stringResource(DineR.string.dine_postpaid_gone_unpaid), tone = Tone.Warn)
    }
    if (s.owe && !s.pay) PosNotice(NO_PAY_HINT, icon = "lock")
}

@Composable
private fun PostpaidInfo(s: PostpaidScene) = PosCard {
    val b = s.b
    // 后付外带都是店员代下的
    val code = rememberPickupCode(b.batchNo, !b.writtenOff && b.step != PostpaidStep.Gone)
    KeyValue(stringResource(DineR.string.dine_postpaid_no), takeoutShortNo(b.batchNo), tag = billTag(b))
    b.partyName?.let { KeyValue(stringResource(DineR.string.dine_postpaid_name), it) }
    code?.let { KeyValue(stringResource(DineR.string.dine_postpaid_code), it, num = true) }
    if (b.at.isNotBlank()) KeyValue(stringResource(DineR.string.dine_postpaid_ordered), b.at)
    KeyValue(stringResource(DineR.string.dine_postpaid_method), stringResource(DineR.string.dine_postpaid_method_later))
    b.release?.let { r ->
        KeyValue(stringResource(DineR.string.dine_postpaid_release_at), listOf(r.at, r.by).filter { it.isNotBlank() }.joinToString(" · "))
        if (r.reason.isNotBlank()) KeyValue(stringResource(DineR.string.dine_postpaid_reason), r.reason)
    }
}

@Composable
private fun PostpaidLines(s: PostpaidScene) {
    val b = s.b; val lines = b.lines.filter { it.state != LineState.Void }
    if (lines.isNotEmpty()) PosCard(padding = CardPadding.List) {
        lines.forEachIndexed { i, l ->
            // 只剩打包，菜都做好了
            val tag = if (b.step == PostpaidStep.Gone) null else lineTag(if (b.step == PostpaidStep.ToPack) LineState.Ready else l.state, b.step == PostpaidStep.Ready)
            PosListItem("${l.name} ×${l.qty}", subtitle = l.options.ifBlank { null }, divider = i < lines.lastIndex,
                trailing = { l.amount?.let { TrailingAmount(it.format(), tags = listOfNotNull(tag)) } ?: tag?.let { TrailingTags(listOf(it)) } })
        }
    }
}

@Composable
private fun PostpaidMore(s: PostpaidScene) {
    if (s.owe && !s.b.settling && s.manage) PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(DineR.string.dine_postpaid_void), subtitle = stringResource(DineR.string.dine_postpaid_void_sub), icon = "x", divider = false, enabled = s.on && !s.ui.working, onClick = { s.c.open(PostpaidSheet.Void) })
    }
}

@Composable
private fun PostpaidMoney(s: PostpaidScene) {
    val b = s.b; val got = koinInject<DineCheckout>().postpaidGot(b.batchNo); val deals = s.deals
    if (deals != null && s.owe && s.pay) DealCard(deals, s.on, s.ui.working, b.discounts.takeIf { b.settling }, s.undo)
    val q = s.quote
    if (q != null && deals != null) {
        val manual = deals.ui.collectAsState().value.deal.manual
        return PosCard { DealRows(q, manual, listOf(stringResource(DineR.string.dine_deal_packing) to q.fee), stringResource(DineR.string.dine_deal_owed)) }
    }
    val (label, amount) = when {
        s.owe -> DineR.string.dine_postpaid_owed to b.owed
        got != null && !b.writtenOff -> DineR.string.dine_postpaid_got to got
        // 收了多少只有收款的那台知道；这里写下单时的金额
        else -> DineR.string.dine_postpaid_order_amount to b.total
    }
    amount?.let { PosCard { if (s.owe && b.settling) DiscountRows(b.discounts); KeyValue(stringResource(label), it.format(), big = true) } }
}

/** 主要的那颗放最下面；欠钱时先收款，交餐、打包放上面 */
@Composable
private fun PostpaidButtons(s: PostpaidScene) {
    val b = s.b; val access = rememberAccess(); val money = s.now.format(); val debt = s.owe && s.pay
    if (s.owe && b.settling) {
        if (s.undo && s.pay) PageButton(s, DineR.string.dine_postpaid_undo, false, s.c::askUndo)
        if (s.pay) PageButton(s, DineR.string.dine_postpaid_collect_more, true, s.collect, money)
        return
    }
    if (b.step == PostpaidStep.ToPack && access.offers(CommonActions.PickupReceive)) PageButton(s, DineR.string.dine_postpaid_pack, !debt, s.c::pack)
    if (b.step == PostpaidStep.Ready && access.offers(CommonActions.PickupVerify) && !s.confirming) PageButton(s, DineR.string.dine_postpaid_pick, !debt, { s.c.open(PostpaidSheet.Pick) })
    if (debt) PageButton(s, DineR.string.dine_postpaid_collect, true, s.collect, money)
}

@Composable
private fun PageButton(s: PostpaidScene, text: Int, main: Boolean, go: () -> Unit, vararg args: Any) =
    PosButton(stringResource(text, *args), go, Modifier.fillMaxWidth(), kind = if (main) ButtonKind.Primary else ButtonKind.Secondary, enabled = s.on && !s.ui.working, loading = main && s.ui.working)

@Composable
private fun lineTag(s: LineState, ready: Boolean): TagSpec = when {
    ready || s == LineState.Ready || s == LineState.Served -> TagSpec(stringResource(if (ready) DineR.string.dine_postpaid_tag_ready else DineR.string.dine_postpaid_line_done), Tone.Ok)
    s == LineState.Cooking -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_cooking), Tone.Warn)
    else -> TagSpec(stringResource(DineR.string.dine_postpaid_line_wait))
}

@Composable
private fun PostpaidSheets(s: PostpaidScene, onDone: () -> Unit) = when (s.ui.sheet) {
    PostpaidSheet.Pick -> PickUpSheet(s, onDone)
    PostpaidSheet.Release -> EarlySheet(s)
    PostpaidSheet.Void -> VoidTakeoutSheet(s, onDone)
    null -> Unit
}

@Composable
private fun PickUpSheet(s: PostpaidScene, onDone: () -> Unit) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_pick_title, takeoutShortNo(s.b.batchNo))) {
    val c = s.c; val ui = s.ui; val wide = Modifier.fillMaxWidth()
    s.b.partyName?.let { KeyValue(stringResource(DineR.string.dine_postpaid_name), it) }
    if (!s.b.unpaid) {
        CodeField(c, ui)
        return@PosSheet PosButton(stringResource(DineR.string.dine_postpaid_pick), { c.handOver(onDone) }, wide, enabled = s.on, loading = ui.working)
    }
    KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.now.format(), big = true)
    PosNotice(stringResource(if (s.manage) DineR.string.dine_postpaid_pay_first else DineR.string.dine_postpaid_pay_first_ask), tone = Tone.Warn)
    if (s.pay) PosButton(stringResource(DineR.string.dine_postpaid_collect, s.now.format()), s.collect, wide, enabled = s.on, loading = ui.working)
    if (s.manage) PosListItem(stringResource(DineR.string.dine_postpaid_release_entry), subtitle = stringResource(DineR.string.dine_postpaid_release_entry_sub), icon = "hold", divider = false, enabled = s.on && !ui.working, onClick = { c.open(PostpaidSheet.Release) })
}

/** 没收款先交餐：要写原因，钱还是欠着 */
@Composable
private fun EarlySheet(s: PostpaidScene) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_release_title)) {
    val c = s.c; val ui = s.ui
    if (ui.unsure) return@PosSheet Unsure(DineR.string.dine_postpaid_release_unsure, ui.working, s.on, c::release)
    SheetScroll {
        if (ui.stale) PosNotice(stringResource(DineR.string.dine_postpaid_release_stale), tone = Tone.Warn, icon = "refresh")
        KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.b.owed.format(), big = true)
        CodeField(c, ui)
        WhyField(c, ui, PickupReason.entries)
        PosText(stringResource(DineR.string.dine_postpaid_release_note), TextRole.Caption)
    }
    PosButton(stringResource(DineR.string.dine_postpaid_release_go), c::release, Modifier.fillMaxWidth(), enabled = s.on, loading = ui.working)
}

@Composable
private fun VoidTakeoutSheet(s: PostpaidScene, onDone: () -> Unit) = PosSheet(s.c::close, title = stringResource(DineR.string.dine_postpaid_void_title, takeoutShortNo(s.b.batchNo))) {
    val c = s.c; val ui = s.ui
    if (ui.unsure) return@PosSheet Unsure(DineR.string.dine_postpaid_void_unsure, ui.working, s.on) { c.void(onDone) }
    SheetScroll {
        if (ui.stale) PosNotice(stringResource(DineR.string.dine_postpaid_void_stale), tone = Tone.Warn, icon = "refresh")
        KeyValue(stringResource(DineR.string.dine_postpaid_owed), s.b.owed.format(), big = true)
        PosNotice(stringResource(if (s.b.step == PostpaidStep.Gone) DineR.string.dine_postpaid_void_note_gone else DineR.string.dine_postpaid_void_note), tone = Tone.Warn)
        if (s.b.step == PostpaidStep.Cooking) PosText(stringResource(DineR.string.dine_postpaid_void_cooking), TextRole.Caption)
        WhyField(c, ui, VoidReason.entries)
    }
    PosButton(stringResource(DineR.string.dine_postpaid_void_go), { c.void(onDone) }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = s.on, loading = ui.working)
}

@Composable
private fun Unsure(text: Int, busy: Boolean, on: Boolean, again: () -> Unit) {
    PosNotice(stringResource(text), tone = Tone.Warn, icon = "clock")
    PosButton(stringResource(DineR.string.dine_postpaid_recheck), again, Modifier.fillMaxWidth(), enabled = on, loading = busy)
}

@Composable
private fun CodeField(c: PostpaidController, ui: PostpaidUi) {
    OnScan { c.scanned(it) }
    PosTextField(ui.code, c::code, label = stringResource(DineR.string.dine_postpaid_code), hint = stringResource(DineR.string.dine_postpaid_code_hint), keyboard = KeyboardType.Number, error = ui.codeError?.let { stringResource(it) })
}

@Composable
private fun WhyField(c: PostpaidController, ui: PostpaidUi, all: List<PostpaidReason>) {
    GroupTitle(stringResource(DineR.string.dine_postpaid_reason))
    ChipFlow { all.forEach { r -> SmallChip(stringResource(r.label), ui.reason == r) { c.reason(r) } } }
    val missing = if (ui.missing) stringResource(DineR.string.dine_postpaid_reason_missing) else null
    if (ui.reason?.let { it.sent == null } == true) PosTextField(ui.other, c::other, hint = stringResource(DineR.string.dine_postpaid_reason_hint), error = missing)
    else missing?.let { PosNotice(it, tone = Tone.Bad) }
}

