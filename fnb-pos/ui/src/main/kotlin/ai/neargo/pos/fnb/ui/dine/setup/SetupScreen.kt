package ai.neargo.pos.fnb.ui.dine.setup

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.ui.LocalStoreContext
import ai.neargo.pos.core.ui.allowPage
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineTableQrRepository
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.page.MenuEntry
import ai.neargo.pos.fnb.ui.kit.page.MenuPage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 门店点餐相关的设定，给店长；没有权限的那几页不出现 */
private enum class SetupTab(val title: Int) { Policy(R.string.fnb_dine_policy), Notices(R.string.fnb_dine_rules), Qr(R.string.fnb_dine_qr) }

@Composable
private fun setupTabs(): List<SetupTab> = buildList {
    val access = rememberAccess(); val store = access.allows(DineActions.StoreRules)
    if (store) add(SetupTab.Policy)
    if (access.allows(AdminActions.ManageStore)) add(SetupTab.Notices)
    if (store && hasScanOrder() && koinInject<DineTableQrRepository>().ready) add(SetupTab.Qr)
}

@Composable
fun canDineSetup(): Boolean = setupTabs().isNotEmpty()

/**
 * 进「點餐設定」时查一次，做法和别的页一样（`if (allowXxx(…)) 这一页`）：三页里有一页能看就进；
 * 一页都不能看——没被授权，或停在这一页时权限被收回——照 [allowPage] 的做法说原因并回首页，不留在这一页。
 * 条件和菜单入口是同一个（[canDineSetup]），入口挡不到的只有「人已经在页上」这一种。
 */
@Composable
fun allowDineSetup(): Boolean = canDineSetup() || allowPage(DineActions.StoreRules)

/** 门店有没有开扫码点餐 */
@Composable
internal fun hasScanOrder(): Boolean = LocalStoreContext.current.has(Feature.SCAN_ORDER)

/** B15 點餐設定、B18 提醒規則、B14 桌碼 */
@Composable
fun DineSetupScreen() {
    val tabs = setupTabs(); var at by rememberSaveable { mutableIntStateOf(0) }
    val tab = tabs.getOrNull(at.coerceAtMost(tabs.lastIndex)) ?: return EmptyState(stringResource(R.string.fnb_dine_not_open), icon = "lock")
    val menu = tabs.map { MenuEntry(stringResource(it.title)) }
    MenuPage(menu, tabs.indexOf(tab), { at = it }) {
        when (tab) { SetupTab.Policy -> PolicyPane(); SetupTab.Notices -> NoticeRulesPane(); SetupTab.Qr -> TableQrPane() }
    }
}
