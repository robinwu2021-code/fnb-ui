package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.DishPick

/**
 * 点菜页用的看板：已选的菜打烊后菜单上没有了，下架的还在但没有价钱；脚手架会算成 0 元、写成编号，前一种还拿不掉。
 * 这里照最后一次看到的名字和价钱补回去，标成点不了；左边菜单不列（[gone]）。能不能送仍由服务端说。
 * 实时看板在后台线程送来，所以都用 @Volatile。
 */
internal class HeldMenu(
    private val repo: DineRepository, private val picks: () -> List<DishPick>, private val fresh: (DineBoard) -> Unit,
) : DineRepository by repo {
    @Volatile private var seen: Map<String, Dish> = emptyMap()
    /** 补回去的菜，菜单上其实没有或已下架 */
    @Volatile var gone: Set<String> = emptySet(); private set

    override suspend fun board(): AppResult<DineBoard> = repo.board().kept()
    override suspend fun addRound(tableId: String, used: Set<String>, key: String): AppResult<DineBoard> =
        repo.addRound(tableId, used, key).kept()

    private fun AppResult<DineBoard>.kept() = when (this) { is AppResult.Ok -> AppResult.Ok(keep(value)); is AppResult.Err -> this }

    fun keep(b: DineBoard): DineBoard {
        val here = b.menu.filterNot { it.off }.associateBy { it.id }
        val lost = picks().flatMap { listOf(it.dishId) + it.combo }.distinct().filter { it !in here }.mapNotNull(seen::get)
        seen = seen + here
        // 菜单只是没读到，不算下架
        val unread = DinePart.Menu in b.missing
        gone = if (unread) emptySet() else lost.map { it.id }.toSet()
        fresh(b)
        if (lost.isEmpty()) return b
        val shown = if (unread) lost else lost.map { it.copy(soldOut = true, left = 0) }
        return b.copy(menu = b.menu.filterNot { d -> lost.any { it.id == d.id } } + shown)
    }
}

/** 已选了、现在点不了的 */
internal fun DineBoard.barred(p: DishPick): Boolean = dish(p.dishId).let { it == null || it.soldOut || it.off || it.counterOnly }
