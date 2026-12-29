package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.fnb.ui.books.BooksAt
import ai.neargo.pos.fnb.ui.books.BooksMenu
import ai.neargo.pos.fnb.ui.books.BooksNav
import ai.neargo.pos.fnb.ui.books.BooksScreen
import ai.neargo.pos.fnb.ui.books.DayGoing
import ai.neargo.pos.fnb.ui.books.rememberBooksNav
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.fnb.ui.order.OrderNav
import ai.neargo.pos.fnb.ui.order.OrderPage
import ai.neargo.pos.fnb.ui.order.OrdersScreen
import ai.neargo.pos.fnb.ui.order.ToDine
import ai.neargo.pos.fnb.ui.order.rememberOrderNav
import ai.neargo.pos.fnb.ui.print.PadActions
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.access.Slot
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTopBar
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TopBarAction
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.LocalPageDenied
import ai.neargo.pos.core.ui.allowPage
import ai.neargo.pos.core.ui.allowWork
import ai.neargo.pos.core.ui.localizedRoleName
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.core.ui.rememberVerdict
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.auth.staff.roleLabel
import ai.neargo.pos.feature.auth.staff.shownRole
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.ShiftActions
import ai.neargo.pos.feature.shift.ShiftLedger
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.fnb.ui.session.StoreTitle
import ai.neargo.pos.fnb.ui.session.SwitchWay
import ai.neargo.pos.fnb.ui.print.PrintScreen
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.CheckoutScreen
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineScreen
import ai.neargo.pos.fnb.ui.dine.DineSetupScreen
import ai.neargo.pos.fnb.ui.dine.KitchenScreen
import ai.neargo.pos.fnb.ui.dine.canDineSetup
import ai.neargo.pos.fnb.ui.dine.DineTillMessages
import ai.neargo.pos.fnb.ui.dine.rememberDineNav
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.fnb.ui.shift.CountDraft
import ai.neargo.pos.fnb.ui.shift.DayEndScreen
import ai.neargo.pos.fnb.ui.shift.ShiftClosing
import ai.neargo.pos.fnb.ui.shift.ShiftExits
import ai.neargo.pos.fnb.ui.shift.ShiftScreen
import ai.neargo.pos.fnb.ui.staff.MyPinPane
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.glue.StaffIdentity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 店里的几页。[Dine] 桌台、点菜、帐单、外带；[Main] 是管理：人员、班次、列印的入口 */
enum class HomePage { Dine, Kitchen, Orders, Main, Sale, Pin, Shift, DayEnd, Print, DineSetup, Books }

/** 进店后的画面：上面是店名或页名，下面是现在这一页 */
@Composable
fun HomeScreen(flow: SessionFlow, status: @Composable () -> Unit) {
    val title = koinInject<StoreTitle>()
    val storeName = remember(title) { title.now }.collectAsState(null).value?.name ?: stringResource(PosR.string.pos_store)
    val relogin by flow.ownLoginNeeded.collectAsState(false)
    val tabs = homeTabs()
    var page by rememberSaveable { mutableStateOf(tabs.first()) }
    val home = { page = tabs.first() }
    val nav = rememberDineNav(); val orders = rememberOrderNav(); val books = rememberBooksNav()
    // 收款收到一半去开班：返回要回到那张帐
    var paying by rememberSaveable { mutableStateOf(false) }
    val go = { to: HomePage -> paying = to.shift && (paying || page == HomePage.Sale); page = to }
    // 从管理进去的页，返回到管理
    val back = { go(if (page in tabs) tabs.first() else if (paying) HomePage.Sale else HomePage.Main) }
    BackHandler(enabled = page != tabs.first() && page != HomePage.Books, onBack = back)
    DineTillMessages()
    val again = rememberUnlessPaying(go)
    // 令牌还是上一位的：这时动钱会记成别人，先回首页登入
    LaunchedEffect(relogin) { if (relogin && page.money) home() }
    Column(Modifier.fillMaxSize().background(Pos.colors.surface).safeDrawingPadding()) {
        // 帐务那几页自己有标题和返回
        if (page in tabs || page == HomePage.Books) HomeBar(storeName, tabs, page, status, go)
        else PosTopBar(
            page.title() ?: storeName,
            onBack = back, actions = listOf(TopBarAction.content("") { status() }),
        )
        if (relogin) PosNotice(
            StaffIdentity.LOGIN_AS_SELF, Modifier.padding(horizontal = PosDims.gap), tone = Tone.Warn, icon = "user",
            actionText = stringResource(PosR.string.pos_sign_in_again), onAction = { again(flow::signOut) },
        )
        Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalPageDenied provides { home() }) { PageBody(page, flow, !relogin, nav, orders, books, go) } }
    }
}

/** 店名、主要几页、连线状态在同一行：桌台页要留高度给桌子 */
@Composable
private fun HomeBar(store: String, tabs: List<HomePage>, page: HomePage, status: @Composable () -> Unit, go: (HomePage) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = PosDims.gap, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
        PosText(store, TextRole.RowTitle, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (tabs.size > 1) SegmentedControl(tabs.map { it.tab() }, tabs.indexOf(if (page == HomePage.Books) HomePage.Main else page), { go(tabs[it]) }, Modifier.width(112.dp * tabs.size))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { status() }
    }

/** 上面一排切换的几页：能点餐的先看桌台，其他人直接到管理 */
@Composable
private fun homeTabs(): List<HomePage> = buildList {
    if (rememberSlot(WorkActions.DineDesk).shown) { add(HomePage.Dine); add(HomePage.Kitchen) }
    if (rememberSlot(CommonActions.ViewOrders).shown) add(HomePage.Orders)
    add(HomePage.Main)
}

@Composable
private fun HomePage.tab(): String = stringResource(when (this) { HomePage.Dine -> R.string.fnb_dine_tables; HomePage.Kitchen -> R.string.fnb_dine_kitchen; HomePage.Orders -> R.string.fnb_dine_orders; else -> R.string.fnb_dine_manage })

private val HomePage.shift get() = this == HomePage.Shift || this == HomePage.DayEnd
private val HomePage.money get() = this == HomePage.Sale || shift

@Composable
private fun HomePage.title(): String? = when (this) {
    HomePage.Dine, HomePage.Kitchen, HomePage.Orders, HomePage.Main, HomePage.Books -> null
    HomePage.DineSetup -> stringResource(R.string.fnb_dine_setup)
    HomePage.Sale -> stringResource(R.string.fnb_sale_title)
    HomePage.Pin -> stringResource(PosR.string.pin_mine)
    HomePage.Shift -> stringResource(R.string.fnb_shift_title)
    HomePage.DayEnd -> stringResource(PosR.string.sh_day_title)
    HomePage.Print -> stringResource(R.string.fnb_print_title)
}

@Composable
private fun PageBody(page: HomePage, flow: SessionFlow, canPay: Boolean, nav: DineNav, orders: OrderNav, books: BooksNav, go: (HomePage) -> Unit) {
    val menu = @Composable { PaneColumn(Modifier.fillMaxSize()) { StaffMenu(flow, canPay, { books.open(it); go(HomePage.Books) }, go) } }
    val draft = rememberSaveable(koinInject<StaffSession>().current.value?.id, saver = CountDraft.Saver) { CountDraft() }
    val toDine = ToDine { move -> nav.move(); go(HomePage.Dine) }
    val toErrors = if (rememberAccess().allows(CommonActions.ViewOrders)) ({ orders.go(OrderPage.Exceptions); go(HomePage.Orders) }) else null
    when (page) {
        HomePage.Dine -> if (allowWork(WorkActions.DineDesk)) DineScreen(nav, { go(HomePage.Sale) }, toErrors)
        HomePage.Kitchen -> if (allowWork(WorkActions.DineDesk)) KitchenScreen()
        HomePage.Orders -> if (allowPage(CommonActions.ViewOrders)) OrdersScreen(orders, toDine) { go(HomePage.Sale) }
        HomePage.DineSetup -> DineSetupScreen()
        HomePage.Books -> BooksScreen(books, DayGoing(orders, toDine) { go(HomePage.Orders) }) { go(HomePage.Main) }
        HomePage.Main -> WideWorkbench(side = menu, summary = menu) { PermissionList() }
        HomePage.Pin -> WideWorkbench(side = menu, summary = menu) { MyPinPane { go(HomePage.Main) } }
        // 收到一半被收回权限，也要能看到结果
        HomePage.Sale -> if (canPay && (koinInject<CheckoutDesk>().holding || allowWork(WorkActions.Collect))) CheckoutScreen({ go(HomePage.Shift) }) { go(HomePage.Dine) }
        HomePage.Shift -> if (canPay && allowWork(ShiftActions.OwnShift)) ShiftScreen(draft, ShiftExits({ go(HomePage.DayEnd) }, flow::signOut))
        HomePage.DayEnd -> if (canPay && allowWork(ShiftActions.DayEnd)) DayEndScreen { go(HomePage.Shift) }
        HomePage.Print -> if (allowPage(PadActions.Print)) PrintScreen()
    }
}

@Composable
private fun StaffMenu(flow: SessionFlow, canPay: Boolean, toBooks: (BooksAt) -> Unit, go: (HomePage) -> Unit) {
    val me by koinInject<StaffSession>().current.collectAsState()
    val online by koinInject<NetworkStatus>().online.collectAsState()
    var asking by rememberSaveable { mutableStateOf(false) }
    val unlessPaying = rememberUnlessPaying(go)
    PosCard(padding = CardPadding.List) {
        me?.let { PosListItem(it.name, subtitle = "${localizedRoleName(it.shownRole, it.roleLabel)}  ${it.no}".trim(), icon = "user") }
        PosListItem(stringResource(R.string.fnb_switch_staff), icon = "logout", onClick = { unlessPaying { asking = true } })
        MoneyEntry(WorkActions.Collect, stringResource(R.string.fnb_sale_title), "card", canPay) { go(HomePage.Sale) }
        if (rememberShiftInstalled()) {
            MoneyEntry(ShiftActions.OwnShift, stringResource(R.string.fnb_shift_title), "cash", canPay) { go(HomePage.Shift) }
            MoneyEntry(ShiftActions.DayEnd, stringResource(PosR.string.sh_day_title), "receipt", canPay) { go(HomePage.DayEnd) }
        }
        BooksMenu(toBooks)
        if (rememberSlot(PadActions.Print).shown) PosListItem(stringResource(R.string.fnb_print_title), icon = "print", onClick = { go(HomePage.Print) })
        if (canDineSetup()) PosListItem(stringResource(R.string.fnb_dine_setup), icon = "gear", onClick = { go(HomePage.DineSetup) })
        PosListItem(stringResource(PosR.string.pin_mine), icon = "lock", onClick = { go(HomePage.Pin) }, enabled = online)
        PosListItem(stringResource(PosR.string.sh_switch_store), icon = "store", onClick = { unlessPaying(flow::changeStore) }, enabled = online, divider = false)
    }
    if (asking) SwitchDialog(flow) { asking = false }
}

/** 收款、交班还没有结果时不换人、不换店：下一位接不了，结果也会没人看到 */
@Composable
private fun rememberUnlessPaying(go: (HomePage) -> Unit): (() -> Unit) -> Unit {
    val desk = koinInject<CheckoutDesk>(); val shift = koinInject<ShiftClosing>(); val notify = rememberNotify()
    val paying = stringResource(R.string.fnb_sale_hold); val closing = stringResource(R.string.fnb_shift_hold)
    return { then -> if (desk.holding) { notify(paying); go(HomePage.Sale) } else if (shift.busy.value) { notify(closing); go(HomePage.Shift) } else then() }
}

/** 班次能力包现在只有示范模式装了（05 清单 A2），没装就没有入口 */
@Composable
private fun rememberShiftInstalled(): Boolean { val koin = getKoin(); return remember(koin) { koin.getOrNull<ShiftLedger>() != null } }

/** 没权限的不显示；只能查看的灰着并写原因 */
@Composable
private fun MoneyEntry(action: PosAction, title: String, icon: String, canPay: Boolean, onOpen: () -> Unit) {
    val slot = rememberSlot(action)
    if (slot.shown) PosListItem(title, subtitle = rememberVerdict(action).word.takeIf { slot == Slot.Blocked }, icon = icon, onClick = onOpen, enabled = canPay && slot.enabled)
}

/** 换人前先说清楚下一步要用什么登入；离线又没有 PIN 的不让换，换了就回不来 */
@Composable
private fun SwitchDialog(flow: SessionFlow, onClose: () -> Unit) {
    val way = flow.switchWay(); val stuck = way == SwitchWay.Blocked
    val body = when (way) {
        SwitchWay.SignOut -> R.string.fnb_switch_body_online
        SwitchWay.Pin -> R.string.fnb_switch_body_pin
        SwitchWay.Blocked -> R.string.fnb_switch_body_blocked
    }
    PosDialog(
        stringResource(if (stuck) PosR.string.app_switch_online else R.string.fnb_switch_ask), stringResource(body),
        stringResource(if (stuck) PosR.string.pos_got_it else R.string.fnb_switch_staff), onConfirm = { onClose(); flow.switchStaff() }, onDismiss = onClose, danger = false,
    )
}
