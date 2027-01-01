package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.feature.dine.FakeDineRepository
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CompletableDeferred
import org.koin.core.module.Module
import org.koin.dsl.module

/** 示范资料，另外可以改看板、拒绝送厨、让送厨卡住：空店、下架、打烊、换客人这些示范里没有 */
class StagedDineApp : DemoTestApp() {
    override val extra: Module get() {
        val base = super.extra
        return module { includes(base); single<DineRepository> { StagedDine(FakeDineRepository(delayMs = 0)) } }
    }
}

class StagedDine(private val repo: DineRepository) : DineRepository by repo {
    override suspend fun board(): AppResult<DineBoard> =
        when (val r = repo.board()) { is AppResult.Ok -> AppResult.Ok(edit(r.value)); is AppResult.Err -> r }
    override suspend fun send(tableId: String, picks: List<DishPick>, note: String, shown: Money?): AppResult<DineBoard> {
        sent += tableId to picks
        gate?.await()
        return refuse ?: repo.send(tableId, picks, note, shown)
    }

    companion object {
        @Volatile var edit: (DineBoard) -> DineBoard = { it }
        @Volatile var refuse: AppResult.Err? = null
        @Volatile var gate: CompletableDeferred<Unit>? = null
        val sent = java.util.concurrent.CopyOnWriteArrayList<Pair<String, List<DishPick>>>()
        fun reset() { edit = { it }; refuse = null; gate = null; sent.clear() }
    }
}

fun PadRule.tapTable(what: String) {
    val m = hasContentDescription(what, substring = true)
    waitUntil("等「$what」的桌", 6_000) { onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
    onAllNodes(m).onFirst().performClick()
}
fun PadRule.sysBack() { runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }; waitForIdle() }
/** 点菜页上加一碗炸酱面 */
fun PadRule.pickNoodle() { waitFor("炸醬麵"); tap("炸醬麵"); waitFor("加入 NT$150"); tap("加入 NT$150") }
fun PadRule.countOf(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size
fun PadRule.minus() { onAllNodesWithContentDescription("減少").onFirst().performClick(); waitForIdle() }
/** 留着的菜要先核对桌上是不是同一组客人，核对完才能送 */
fun PadRule.tapWhenOn(text: String) {
    waitUntil("等「$text」能按", 6_000) { onAllNodes(hasText(text) and hasClickAction() and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    tap(text)
}
