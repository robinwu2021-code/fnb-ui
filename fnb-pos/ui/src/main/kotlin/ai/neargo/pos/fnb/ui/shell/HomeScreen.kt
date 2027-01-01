package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.fnb.ui.books.BooksNav
import ai.neargo.pos.fnb.ui.books.BooksScreen
import ai.neargo.pos.fnb.ui.books.DayGoing
import ai.neargo.pos.fnb.ui.books.rememberBooksNav
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineScreen
import ai.neargo.pos.fnb.ui.dine.DineTillMessages
import ai.neargo.pos.fnb.ui.dine.kitchen.KitchenScreen
import ai.neargo.pos.fnb.ui.dine.rememberDineNav
import ai.neargo.pos.fnb.ui.dine.setup.DineSetupScreen
import ai.neargo.pos.fnb.ui.dine.setup.allowDineSetup
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.order.OrderNav
import ai.neargo.pos.fnb.ui.order.OrderPage
import ai.neargo.pos.fnb.ui.order.OrdersScreen
import ai.neargo.pos.fnb.ui.order.ToDine
import ai.neargo.pos.fnb.ui.order.rememberOrderNav
import ai.neargo.pos.fnb.ui.print.PadActions
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTopBar
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TopBarAction
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.LocalPageDenied
import ai.neargo.pos.core.ui.allowPage
import ai.neargo.pos.core.ui.allowWork
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.ShiftActions
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.fnb.ui.session.StoreTitle
import ai.neargo.pos.fnb.ui.print.PrintScreen
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.CheckoutScreen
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
import org.koin.compose.koinInject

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
    // 进收款页时记下从哪一页来，返回回到那里；半路去开班再回来，来处不变
    var payFrom by rememberSaveable { mutableStateOf(HomePage.Main) }
    val go = { to: HomePage ->
        if (to == HomePage.Sale && page != HomePage.Sale && !(page.shift && paying)) payFrom = page
        paying = to.shift && (paying || page == HomePage.Sale); page = to
    }
    val back = { go(page.backTo(tabs, payFrom, paying)) }
    // 「回帳單」：没结的帐单是从订单来的，回订单；其余回餐饮
    val toBill = { go(if (payFrom == HomePage.Orders && payFrom in tabs) payFrom else HomePage.Dine) }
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
        Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalPageDenied provides { home() }) { PageBody(page, flow, !relogin, nav, orders, books, go, toBill) } }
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

@Composable
private fun PageBody(page: HomePage, flow: SessionFlow, canPay: Boolean, nav: DineNav, orders: OrderNav, books: BooksNav, go: (HomePage) -> Unit, toBill: () -> Unit) {
    val menu: @Composable (@Composable () -> Unit) -> Unit =
        { body -> StaffMenuPage(page, flow, canPay, { books.open(it); go(HomePage.Books) }, go, body) }
    val draft = rememberSaveable(koinInject<StaffSession>().current.value?.id, saver = CountDraft.Saver) { CountDraft() }
    val toDine = ToDine { move -> nav.move(); go(HomePage.Dine) }
    val toErrors = if (rememberAccess().allows(CommonActions.ViewOrders)) ({ orders.go(OrderPage.Exceptions); go(HomePage.Orders) }) else null
    when (page) {
        HomePage.Dine -> if (allowWork(WorkActions.DineDesk)) DineScreen(nav, { go(HomePage.Sale) }, toErrors)
        HomePage.Kitchen -> if (allowWork(WorkActions.DineDesk)) KitchenScreen()
        HomePage.Orders -> if (allowPage(CommonActions.ViewOrders)) OrdersScreen(orders, toDine) { go(HomePage.Sale) }
        HomePage.DineSetup -> if (allowDineSetup()) DineSetupScreen()
        HomePage.Books -> BooksScreen(books, DayGoing(orders, toDine) { go(HomePage.Orders) }) { go(HomePage.Main) }
        HomePage.Main -> menu { PermissionList() }
        HomePage.Pin -> menu { MyPinPane { go(HomePage.Main) } }
        // 收到一半被收回权限，也要能看到结果
        HomePage.Sale -> if (canPay && (koinInject<CheckoutDesk>().holding || allowWork(WorkActions.Collect))) CheckoutScreen({ go(HomePage.Shift) }, toBill) { go(HomePage.Dine) }
        HomePage.Shift -> if (canPay && allowWork(ShiftActions.OwnShift)) ShiftScreen(draft, ShiftExits({ go(HomePage.DayEnd) }, flow::signOut))
        HomePage.DayEnd -> if (canPay && allowWork(ShiftActions.DayEnd)) DayEndScreen { go(HomePage.Shift) }
        HomePage.Print -> if (allowPage(PadActions.Print)) PrintScreen()
    }
}
