package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.DineRound
import ai.neargo.pos.feature.dine.DineTable
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineGift
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.RoundState
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TableTile
import ai.neargo.pos.feature.dine.TicketRef

/** 组件页用的假资料。写死的，不看时钟、不取随机数，截图才每次一样。菜名照后端给的样子写繁体 */
internal object Fake {
    const val BEEF = "d1"; const val RICE = "d2"; const val GREENS = "d3"; const val TEA = "d4"; const val COMBO = "d5"

    val menu = listOf(
        Dish(BEEF, "紅燒牛肉麵", "麵", Money(180), "熱炒"), Dish(RICE, "滷肉飯", "飯", Money(60), "熱炒"),
        Dish(GREENS, "燙青菜", "小菜", Money(50), "冷台"), Dish(TEA, "珍珠奶茶", "飲料", Money(65), "吧台"),
        Dish(COMBO, "雙人套餐", "套餐", Money(520), "熱炒"),
    )

    /** 桌台格的资料：第二、三行照 TablesController.tile 写出来的样子 */
    fun tile(state: TableState, line2: String, line3: String? = null, id: String = "A03") =
        TableTile(DineTable(id, "內用", 4), state, line2, line3)

    fun line(id: String, dish: String = BEEF, qty: Int = 1, state: LineState = LineState.Wait) =
        OrderLine(id, DishPick(dish, qty), state, at = OPENED)

    /** 整行都送了 */
    fun gift(l: OrderLine) = l.copy(gifts = listOf(LineGift("G-${l.id}", l.pick.qty)))

    const val OPENED = "12:05"

    fun order(lines: List<OrderLine>, rounds: List<DineRound> = emptyList()) = TableOrder(4, OPENED, "小陳", lines, rounds = rounds)

    fun round(seq: Int, state: RoundState) = DineRound("R$seq", "第 $seq 輪", seq, state)

    /** 一桌平常的单：没排轮次的三道，第 2 轮等叫，第 3 轮叫起了还没人动手 */
    val rounds = listOf(round(2, RoundState.Held), round(3, RoundState.Fired))
    val lines = listOf(
        line("a", BEEF, 2, LineState.Served), line("b", RICE, 1, LineState.Cooking), line("c", GREENS, 1, LineState.Ready),
        line("d", TEA, 2, LineState.Held).copy(round = "R2"), line("e", RICE, 1, LineState.Wait).copy(round = "R3"),
    )

    fun ticket(lines: List<OrderLine>, ref: TicketRef = TicketRef.Table("A03"), source: String = "A03") =
        KitchenTicket(ref, source, "12:20", lines)

    /** 看板上平常的一张：两道还没做 */
    val two = listOf(line("k1", BEEF, 2).copy(pick = DishPick(BEEF, 2, flavour = "小辣", notes = listOf("不要香菜"))), line("k2", GREENS))
}
