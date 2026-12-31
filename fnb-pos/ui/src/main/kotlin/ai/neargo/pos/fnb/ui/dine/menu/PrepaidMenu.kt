package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.feature.dine.DinePrepaidRepository
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.NO_PAY_HINT
import ai.neargo.pos.feature.dine.PREPAID_OFFLINE
import ai.neargo.pos.feature.dine.PrepaidOrderController
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.takeoutPostpay
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.canStartCheckout
import ai.neargo.pos.fnb.ui.dine.check.DealCard
import ai.neargo.pos.fnb.ui.dine.check.DealSheets
import ai.neargo.pos.fnb.ui.dine.check.rememberDeals
import ai.neargo.pos.fnb.ui.dine.rememberApprove
import ai.neargo.pos.fnb.ui.dine.rememberDineNotify
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SidePage
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** A13、A14 先建单的点菜：先付桌、店员代下的外带。上一次结果不明时只能再确认，不会变成两张 */
@Composable
internal fun PrepaidMenu(nav: DineNav, tableId: String?) {
    val notify = rememberDineNotify(); val say = rememberSay(); val repo = koinInject<DinePrepaidRepository>(); val caps = koinInject<DineRepository>().caps
    val on = rememberOnline(); val online by rememberUpdatedState(on)
    val deal = if (tableId != null && caps.prepaidDeal) rememberDeals(stringResource(R.string.fnb_dine_table_no, tableId), notify, rememberApprove()) else null
    val c = rememberController(tableId) { PrepaidOrderController(get(), it, notify, tableId, { online }, say, deal) }
    DisposableEffect(c) { onDispose(c::leave) }
    val ui by c.ui.collectAsState()
    // 单子送出去了，结果还没回来：已选不留，照上一张单再确认
    val drafts = koinInject<MenuDrafts>(); LaunchedEffect(ui.unsure != null) { if (ui.unsure != null) drafts.forget(tableId) }
    ui.unsure?.let { return UnsureOrder(nav, c, it) }
    if (tableId == null && repo.namedTakeout && caps.takeoutPostpay) return TakeoutMenu(nav, c)
    val deals = c.deals; val quote = deals?.ui?.collectAsState()?.value
    val submit = MenuSubmit(
        prepaidTitle(tableId), { sum, picks -> stringResource(R.string.fnb_dine_pre_place, (quote?.quote?.due?.takeIf { ui.pricedFor == picks } ?: sum).format()) },
        if (on) null else PREPAID_OFFLINE, ui.busy || quote?.busy == true, plain = tableId == null && repo.namedTakeout, placing = ui.busy,
        tail = deals?.let { d -> { picks -> DealCard(d, on, ui.busy, unpriced = ui.pricedFor != picks, withMember = caps.prepaidMember, onOpen = { c.openDeals(picks) }) } },
    ) { picks, note -> c.place(picks, note) { drafts.forget(tableId); nav.open(DineStep.Prepaid, it) } }
    MenuScreen(nav, tableId, submit, onCharge = {})
    if (deals != null) DealSheets(deals, false, { listOf(stringResource(DineR.string.dine_deal_fees) to it.fee) }, prepaid = true, withMember = caps.prepaidMember, onAgree = c::agree)
}

@Composable
private fun prepaidTitle(tableId: String?) = if (tableId == null) stringResource(R.string.fnb_dine_takeout_new) else stringResource(R.string.fnb_dine_pre_table, tableId)

/** 外带可以选付法：预设跟门店，收不了款的帐号只能后付 */
@Composable
private fun TakeoutMenu(nav: DineNav, c: PrepaidOrderController) {
    val repo = koinInject<DinePrepaidRepository>(); val ui by c.ui.collectAsState(); val online = rememberOnline(); val pay = canCollect() && canStartCheckout()
    val drafts = koinInject<MenuDrafts>()
    var chosen by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var party by rememberSaveable { mutableStateOf("") }
    val storePrepays by produceState<Boolean?>(null) { value = repo.storePrepays() }
    val postpay = takeoutPostpay(chosen, storePrepays, pay)
    val label = stringResource(if (postpay) DineR.string.dine_postpaid_send else DineR.string.dine_postpaid_take)
    val submit = MenuSubmit(
        prepaidTitle(null), { sum, _ -> "$label ${sum.format()}" }, if (!online) PREPAID_OFFLINE else if (!postpay && !pay) NO_PAY_HINT else null, ui.busy, plain = true, placing = ui.busy,
        top = { PayModeTop(postpay) { chosen = it } }, tail = { PartyNameField(party) { party = it } },
    ) { picks, note -> c.place(picks, note, party, postpay, { drafts.forget(null); nav.open(DineStep.Postpaid, it) }) { drafts.forget(null); nav.open(DineStep.Prepaid, it, collect = true) } }
    MenuScreen(nav, null, submit, onCharge = {})
}

/** 送出了、还没收到结果：再确认一次，或说没有这张单重新点 */
@Composable
private fun UnsureOrder(nav: DineNav, c: PrepaidOrderController, picks: List<DishPick>) {
    val ui by c.ui.collectAsState(); val online = rememberOnline(); var giveUp by remember { mutableStateOf(false) }
    val repo = koinInject<DineRepository>()
    val menu by produceState(emptyList<ai.neargo.pos.feature.dine.Dish>()) { (repo.board() as? ai.neargo.pos.core.common.AppResult.Ok)?.let { value = it.value.menu } }
    val wide = Modifier.fillMaxWidth()
    SidePage(prepaidTitle(c.tableId), nav::floor, Load.Ready(picks), {}, side = { PosCard { PosText(stringResource(R.string.fnb_dine_pre_unsure_side), TextRole.SecondarySub) } }, buttons = {
        PosButton(stringResource(R.string.fnb_dine_pre_none), { giveUp = true }, wide, kind = ButtonKind.Secondary, enabled = !ui.busy)
        PosButton(stringResource(R.string.fnb_dine_pre_confirm), { c.place(picks, onPostpaid = { nav.open(DineStep.Postpaid, it) }) { nav.open(DineStep.Prepaid, it) } }, wide, enabled = online, loading = ui.busy)
    }) {
        PosNotice(if (online) stringResource(R.string.fnb_dine_pre_unsure) else PREPAID_OFFLINE, tone = Tone.Warn, icon = "clock")
        ListCard(picks) { p, divider -> PosListItem("${DineRules.dishName(menu, p.dishId)} ×${p.qty}", divider = divider) }
    }
    if (giveUp) PosDialog(stringResource(R.string.fnb_dine_pre_again), stringResource(if (ui.postpaid) DineR.string.dine_postpaid_giveup else R.string.fnb_dine_pre_again_body), stringResource(R.string.fnb_dine_pre_again_go), onConfirm = { giveUp = false; c.forget() }, onDismiss = { giveUp = false })
}
