package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.feature.dine.GiftSheetController
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckMemory
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.PAID_OFFLINE_HINT
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.feature.dine.ReleaseController
import ai.neargo.pos.feature.dine.ReturnRules
import ai.neargo.pos.feature.dine.paidTable
import ai.neargo.pos.feature.dine.TableController
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.TableSheet
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineLinks
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.canReview
import ai.neargo.pos.fnb.ui.dine.guarded
import ai.neargo.pos.fnb.ui.dine.menu.MenuDrafts
import ai.neargo.pos.fnb.ui.dine.regroup.GiftSheet
import ai.neargo.pos.fnb.ui.dine.regroup.rememberGiftSheet
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice
import ai.neargo.pos.fnb.ui.kit.biz.TableLineActions
import ai.neargo.pos.fnb.ui.kit.biz.TableLines
import ai.neargo.pos.fnb.ui.kit.biz.tableTitle
import ai.neargo.pos.fnb.ui.kit.biz.tone
import ai.neargo.pos.fnb.ui.kit.biz.word
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.fnb.ui.kit.rememberStaffName
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/** 桌单页要一直看着的东西，几块一起用 */
internal class TableScene(
    val nav: DineNav, val c: TableController, val b: DineBoard, val o: TableOrder, val busy: Boolean, val canPay: Boolean, val pendingSync: Boolean,
    val links: DineLinks, val release: ReleaseController, val gift: GiftSheetController,
) {
    /** 结帐中、付清了、离线收过的都不能改菜 */
    val editable get() = !o.settling && !o.paid && !pendingSync && !o.prepay
}

/** A3 桌单侧栏：每道菜走到哪、催菜上菜、去加菜和结帐。桌台页右边常驻 */
@Composable
internal fun TableSide(nav: DineNav, tableId: String, links: DineLinks, onBoard: (DineBoard) -> Unit) {
    val notify = rememberNotify(); val staff = rememberStaffName()
    val review by rememberUpdatedState(canReview()); val pay by rememberUpdatedState(canCollect())
    val c = rememberController(tableId) { TableController(get(), it, notify, tableId, { pay }, { review }, staff) }.guarded()
    ReloadOnResume(tableId) { c.reload() }
    LiveBoard(c::show)
    val load by c.load.collectAsState(); val busy by c.busy.collectAsState()
    LaunchedEffect(load) { load.value?.let(onBoard) }
    val offline by koinInject<DineCheckout>().offline.collectAsState()
    LoadPane(load, { c.reload() }) {
        val b = load.value ?: return@LoadPane
        val o = b.seated(tableId) ?: return@LoadPane SideHint(R.string.fnb_dine_pick_table, "grid")
        val s = TableScene(nav, c, b, o, busy, pay, (o.tables + tableId).any(offline::paidTable), links, rememberRelease(c), rememberGiftSheet(c))
        SidePane({ TableButtons(s) }) { TableHead(s); TableNotices(s); SceneLines(s); TableAmount(s) }
        TableSheets(s)
        TableRelease(s)
        GiftSheet(s.gift, b, o.settling)
    }
}

@Composable
private fun TableHead(s: TableScene) = PosCard {
    val o = s.o; val state = s.b.tables.firstOrNull { it.id == s.c.tableId }?.let(s.b::state) ?: TableState.Dining
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PosText(tableTitle(s.c.tableId, o), TextRole.AmountM, modifier = Modifier.weight(1f), maxLines = 1)
        PosTag(if (s.pendingSync) stringResource(R.string.fnb_dine_tag_sync) else if (o.paid) stringResource(R.string.fnb_dine_paid) else state.word(), tone = if (o.paid) Tone.Ok else state.tone)
    }
    KeyValue(stringResource(R.string.fnb_dine_people), stringResource(R.string.fnb_dine_people_min, o.people, DineRules.minutesSince(o.openedAt, s.b.nowMin)), num = true)
    KeyValue(stringResource(R.string.fnb_dine_opened), listOf(o.openedAt, o.openedBy).filter { it.isNotBlank() }.joinToString("  "), num = true)
    if (o.note.isNotBlank()) KeyValue(stringResource(R.string.fnb_dine_note), o.note)
}

@Composable
private fun TableNotices(s: TableScene) {
    val o = s.o; val c = s.c
    val reload = stringResource(R.string.fnb_dine_reload)
    MissingNotice(s.b, ai.neargo.pos.feature.dine.DinePart.Menu)
    when {
        s.pendingSync -> PosNotice(PAID_OFFLINE_HINT, tone = Tone.Warn, icon = "wifix")
        o.paid -> PosNotice(stringResource(R.string.fnb_dine_paid_note), icon = "check")
        o.settling -> PosNotice(stringResource(R.string.fnb_dine_settling_note), tone = Tone.Warn, icon = "lock")
        o.prepay -> PosNotice(stringResource(R.string.fnb_dine_prepay_note))
        else -> LockNotice(c.writeLock ?: planWriteLock(Feature.FNB_ORDERING))
    }
    val unsent = koinInject<MenuDrafts>().unsent(c.tableId, s.b)
    if (unsent > 0 && !o.paid) PosNotice(stringResource(R.string.fnb_dine_unsent_left, unsent), tone = Tone.Warn, icon = "note")
    if (o.unsettled && !o.paid) PosNotice(stringResource(R.string.fnb_dine_unsettled), tone = Tone.Warn, icon = "clock", actionText = reload, onAction = { c.reload() })
    if (o.linesMissing) PosNotice(stringResource(R.string.fnb_dine_lines_missing), tone = Tone.Warn, actionText = reload, onAction = { c.reload() })
    val returns = ReturnRules.of(s.b, c.tableId); val short = returns.count { it.shortage }
    if (short > 0) PosNotice(stringResource(R.string.fnb_dine_short_n, short), tone = Tone.Bad, icon = "alert")
    if (returns.size > short) PosNotice(stringResource(R.string.fnb_dine_return_wait), tone = Tone.Warn, icon = "refund", actionText = stringResource(R.string.fnb_dine_see).takeIf { s.links.returns != null }, onAction = s.links.returns)
}

/** 桌单行接到这一页的控制器 */
@Composable
private fun SceneLines(s: TableScene) {
    val ui by s.c.ui.collectAsState(); val c = s.c
    val on = TableLineActions(c::startPick, c::pickAll, c::togglePick, c::fireRound, c::holdRound, c::openShort, s.gift::open)
    TableLines(s.b.menu, s.o, ui.picking, s.busy, on)
}

@Composable
private fun TableAmount(s: TableScene) {
    val o = s.o; val b = s.b
    if (o.paid || o.lines.none { it.live }) return
    if (!DineRules.priced(b, o)) return PosNotice(stringResource(R.string.fnb_dine_price_later), icon = "info")
    val bill = s.c.bill(b, o)
    PosCard {
        KeyValue(stringResource(R.string.fnb_dine_goods), bill.subtotal.format(), num = true, big = !b.settings.feesKnown)
        if (!b.settings.feesKnown) { PosText(stringResource(R.string.fnb_dine_fees_later), TextRole.Caption); return@PosCard }
        if (!bill.service.isZero) KeyValue(stringResource(R.string.fnb_dine_service, b.settings.serviceRate), bill.service.format(), num = true)
        if (!bill.tea.isZero) KeyValue(stringResource(R.string.fnb_dine_tea), bill.tea.format(), num = true)
        KeyValue(stringResource(R.string.fnb_dine_expected), bill.total.format(), num = true, big = true, topBorder = true)
        if (!bill.paid.isZero) KeyValue(stringResource(R.string.fnb_dine_left), bill.left.format(), num = true)
    }
}

/** 选了菜就换成对这几道菜做的事；没选是加菜和结帐 */
@Composable
private fun TableButtons(s: TableScene) {
    val ui by s.c.ui.collectAsState(); val c = s.c; val o = s.o
    val memory = koinInject<DineCheckMemory>()
    if (ui.picking != null) return PickButtons(s)
    if (o.paid) return PosButton(stringResource(R.string.fnb_dine_clean), { c.sheet(TableSheet.Clean) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = s.b.caps.clean && !s.busy)
    if (s.pendingSync) return
    val toBill = { c.openBill({ s.nav.go(DineStep.Check) }) { memory.board = it; s.nav.go(DineStep.Check) } }
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        if (s.editable) PosButton(stringResource(R.string.fnb_dine_add), { c.add { s.nav.go(DineStep.Menu) } }, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = planWriteLock(Feature.FNB_ORDERING) == null)
        PosButton(stringResource(R.string.fnb_dine_more), { c.sheet(TableSheet.More) }, Modifier.weight(1f), kind = ButtonKind.Secondary)
    }
    PosButton(stringResource(if (o.settling) R.string.fnb_dine_see_bill else R.string.fnb_dine_checkout), toBill, Modifier.fillMaxWidth(), enabled = o.settling || o.lines.any { it.live })
}

@Composable
private fun PickButtons(s: TableScene) {
    val ui by s.c.ui.collectAsState(); val c = s.c
    val picked = ui.picking.orEmpty(); val can = picked.isNotEmpty() && !s.busy
    val held = c.picked { it.state == LineState.Held }.size
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PosButton(stringResource(R.string.fnb_dine_rush), c::rush, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = can && held < picked.size)
        if (held > 0) PosButton(stringResource(R.string.fnb_dine_fire), c::fire, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = can)
        else PosButton(stringResource(R.string.fnb_dine_hold), c::hold, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = can)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PosButton(stringResource(R.string.fnb_dine_pick_cancel), c::cancelPick, Modifier.weight(1f), kind = ButtonKind.Secondary)
        PosButton(stringResource(R.string.fnb_dine_serve_n, c.picked { it.inKitchen }.size), c::serve, Modifier.weight(1.6f), enabled = can && held < picked.size, loading = s.busy)
    }
}

@Composable
private fun rememberRelease(c: TableController): ReleaseController {
    val notify = rememberNotify(); val say = rememberSay(); val net = koinInject<NetworkStatus>()
    return rememberController(c) { ReleaseController(get(), get(), it, notify, say, c.tableId, { c.board }, c::show, { net.online.value }, { c.writeLock }) }
}

@Composable
private fun TableRelease(s: TableScene) {
    val c = s.c; val memory = koinInject<DineCheckMemory>(); val shut = s.release::close
    val go = ReleaseGo(
        bill = { shut(); memory.board = s.b; s.nav.go(DineStep.Check) }, returns = { shut(); s.links.returns?.invoke() }, void = { shut(); c.sheet(TableSheet.Void()) },
        serve = { ids -> shut(); c.startPick(); ids.forEach(c::togglePick) }, reload = { c.reload() }, done = { c.reload() },
    )
    ReleaseSheet(s.release, s.b, c.tableId, s.b.caps.clean, go)
}
