package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.ui.LocalStoreContext
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineTableQrRepository
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.fnb.ui.R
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

/** 门店有没有开扫码点餐 */
@Composable
internal fun hasScanOrder(): Boolean = LocalStoreContext.current.has(Feature.SCAN_ORDER)

/** B15 點餐設定、B18 提醒規則、B14 桌碼 */
@Composable
fun DineSetupScreen() {
    val tabs = setupTabs(); var at by rememberSaveable { mutableIntStateOf(0) }
    val tab = tabs.getOrNull(at.coerceAtMost(tabs.lastIndex)) ?: return EmptyState(stringResource(R.string.fnb_dine_not_open), icon = "lock")
    val menu = @Composable {
        PosCard(padding = CardPadding.List) { tabs.forEachIndexed { i, t -> PosListItem(stringResource(t.title), divider = i < tabs.lastIndex, onClick = { at = i }, trailing = { TrailingCheck(t == tab) }) } }
    }
    WideWorkbench(side = menu, summary = menu) {
        when (tab) { SetupTab.Policy -> PolicyPane(); SetupTab.Notices -> NoticeRulesPane(); SetupTab.Qr -> TableQrPane() }
    }
}

/** 设定读不到、断线、方案到期时只能看：写原因 */
@Composable
internal fun SetupLock(lock: String?) { lock?.let { PosNotice(it, tone = Tone.Warn, icon = "lock") } }
