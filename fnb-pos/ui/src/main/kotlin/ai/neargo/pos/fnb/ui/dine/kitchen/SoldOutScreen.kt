package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.MenuAdminController
import ai.neargo.pos.feature.dine.d
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SidePage
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** B3 沽清：左边找菜、按一下就沽清；右边是今天已沽清的，按一下恢复 */
@Composable
internal fun SoldOutScreen(nav: DineNav) {
    val notify = rememberNotify(); val net = koinInject<NetworkStatus>()
    val c = rememberController { MenuAdminController(get(), it, notify) { net.online.value } }
    ReloadOnResume { c.reload() }
    LiveBoard(c::show)
    val load by c.load.collectAsState(); val writing by c.busy.collectAsState(); val b = load.value
    val on = rememberOnline(); val busy = writing || !on
    // 菜单或沽清读不到就不知道哪些已经沽清，整页停用，免得改错
    val broken = b != null && b.missing.any { it == DinePart.Menu || it == DinePart.SoldOut }
    SidePage(stringResource(R.string.fnb_dine_soldout_page), nav::floor, load, { c.reload() }, side = { if (b != null && !broken) SoldOutSide(c, b, busy) }, buttons = { }) {
        if (b == null) return@SidePage
        if (broken) { MissingNotice(b, DinePart.Menu); MissingNotice(b, DinePart.SoldOut); return@SidePage }
        // 本机没有菜品的沽清资料（DishSaleRefSource 两端都没做），离线存不了草稿，不能说先生效
        if (!on) PosNotice(stringResource(R.string.fnb_dine_so_offline), tone = Tone.Warn, icon = "wifix")
        SoldOutPick(c, b, busy)
    }
}

@Composable
private fun SoldOutPick(c: MenuAdminController, b: DineBoard, busy: Boolean) {
    var find by rememberSaveable { mutableStateOf("") }
    PosTextField(find, { find = it }, hint = stringResource(R.string.fnb_dine_find_dish), leadingIcon = "search")
    val list = c.available(b).filter { find.isBlank() || it.name.contains(find.trim(), ignoreCase = true) }
    val none = b.menu.isEmpty()
    val word = if (none) R.string.fnb_dine_menu_empty else R.string.fnb_dine_no_match
    if (list.isEmpty()) return EmptyState(stringResource(word), icon = if (none) "note" else "search")
    PosText(stringResource(R.string.fnb_dine_so_tap), TextRole.Caption)
    ChipFlow { list.forEach { d -> PosChip(d.name, false, { if (!busy) c.markSoldOut(d) }, enabled = !busy) } }
}

@Composable
private fun SoldOutSide(c: MenuAdminController, b: DineBoard, busy: Boolean) {
    val out = c.soldOut(b); val limited = c.limited(b)
    GroupTitle(stringResource(R.string.fnb_dine_so_today, out.size))
    if (out.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_so_none), icon = "tag")
    else ListCard(out) { d, divider ->
        PosListItem(d.name, divider = divider, trailing = { PosButton(stringResource(R.string.fnb_dine_so_back), { c.restore(d) }, size = PosSize.S, kind = ButtonKind.Secondary, enabled = !busy) })
    }
    if (limited.isNotEmpty()) {
        GroupTitle(stringResource(R.string.fnb_dine_so_left))
        ListCard(limited) { d, divider ->
            PosListItem(d.name, subtitle = stringResource(R.string.fnb_dine_so_zero), divider = divider, trailing = { QuantityStepper(d.left ?: 0, { n -> if (!busy) c.left(d, n) }, min = 0) })
        }
    }
    PosNotice(stringResource(R.string.fnb_dine_so_note), icon = "info")
}
