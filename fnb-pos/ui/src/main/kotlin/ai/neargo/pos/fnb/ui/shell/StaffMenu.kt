package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.fnb.ui.books.BooksAt
import ai.neargo.pos.fnb.ui.books.BooksMenu
import ai.neargo.pos.fnb.ui.dine.setup.canDineSetup
import ai.neargo.pos.fnb.ui.kit.page.MenuCard
import ai.neargo.pos.fnb.ui.kit.page.MenuPage
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.print.PadActions
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.access.Slot
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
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
import ai.neargo.pos.fnb.ui.session.SwitchWay
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.shift.ShiftClosing
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/**
 * 管理首页：右栏是管理菜单，左边是 [content]（我的权限、我的 PIN）；窄屏只剩菜单。
 * 各项各有去处、不是在几页之间选，所以菜单自己画，没有「现在这一页」的标记。
 */
@Composable
internal fun StaffMenuPage(
    flow: SessionFlow, canPay: Boolean, toBooks: (BooksAt) -> Unit, go: (HomePage) -> Unit,
    content: @Composable () -> Unit,
) = MenuPage(menu = { StaffMenuBody(flow, canPay, toBooks, go) { rows -> MenuCard(scroll = true, rows) } }, content = content)

/** HomeScreen 现在还自己拼右栏和捲动，只要里面那张卡；它换成 [StaffMenuPage] 之后这个就删掉 */
@Composable
internal fun StaffMenu(flow: SessionFlow, canPay: Boolean, toBooks: (BooksAt) -> Unit, go: (HomePage) -> Unit) =
    StaffMenuBody(flow, canPay, toBooks, go) { rows -> PosCard(padding = CardPadding.List, content = rows) }

/** 菜单的各行和换人的对话框；[card] 把各行装进卡里 */
@Composable
private fun StaffMenuBody(
    flow: SessionFlow, canPay: Boolean, toBooks: (BooksAt) -> Unit, go: (HomePage) -> Unit,
    card: @Composable (@Composable ColumnScope.() -> Unit) -> Unit,
) {
    val me by koinInject<StaffSession>().current.collectAsState()
    val online by koinInject<NetworkStatus>().online.collectAsState()
    var asking by rememberSaveable { mutableStateOf(false) }
    val unlessPaying = rememberUnlessPaying(go)
    card {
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
internal fun rememberUnlessPaying(go: (HomePage) -> Unit): (() -> Unit) -> Unit {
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
