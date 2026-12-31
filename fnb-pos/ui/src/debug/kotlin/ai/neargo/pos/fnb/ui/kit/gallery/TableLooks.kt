package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.feature.dine.LineGift
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TableTile
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.biz.PickHead
import ai.neargo.pos.fnb.ui.kit.biz.RoundAct
import ai.neargo.pos.fnb.ui.kit.biz.RoundHead
import ai.neargo.pos.fnb.ui.kit.biz.TableCard
import ai.neargo.pos.fnb.ui.kit.biz.TableLineActions
import ai.neargo.pos.fnb.ui.kit.biz.TableLinePick
import ai.neargo.pos.fnb.ui.kit.biz.TableLineRow
import ai.neargo.pos.fnb.ui.kit.biz.TableLines
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp

internal const val BIZ = "业务件"

internal val tableScreens = listOf(
    // 格子宽度照桌台页：每格至少 136dp
    KitGalleryScreen(BIZ, "桌台格", "table-card") { Looks(136.dp, tableStates + tableMarks + tableTexts) },
    // 桌单在右栏里，右栏宽 340 到 350dp
    KitGalleryScreen(BIZ, "桌单行", "table-line") { Looks(340.dp, lineStates + lineExtras + pickRows + heads) },
    KitGalleryScreen(BIZ, "整张桌单", "table-lines") { Looks(340.dp, wholeLists) },
)

// ---------------------------------------------------------------- 桌台格

private fun card(name: String, t: TableTile, selected: Boolean = false) = Look(name) { TableCard(t, selected) {} }

private val dining = Fake.tile(TableState.Dining, "4 人 · 35 分", Money(1280).format())

/** 七种状态各一格，加上选中 */
private val tableStates = listOf(
    card("空闲", Fake.tile(TableState.Free, "4 人桌")),
    card("用餐中", dining),
    card("待结帐", Fake.tile(TableState.Bill, "2 人 · 58 分", "待結帳")),
    card("结帐中", Fake.tile(TableState.Settling, "2 人 · 61 分", "結帳中")),
    card("已预订", Fake.tile(TableState.Reserved, "6 人", "預訂 18:30")),
    card("待清台", Fake.tile(TableState.Cleaning, "4 人桌", "待清台")),
    card("先付用餐中", Fake.tile(TableState.Prepaid, "4 人桌", "先付用餐中")),
    card("选中", dining, selected = true),
    card("空闲、选中", Fake.tile(TableState.Free, "4 人桌"), selected = true),
)

/** 底下的标签 */
private val tableMarks = listOf(
    card("待同步", dining.copy(line3 = "已收款", pendingSync = true)),
    card("结帐被取消", dining.copy(reopened = true)),
    card("点菜没确定", dining.copy(unsettled = true)),
    card("有菜可上", dining.copy(ready = 3)),
    card("几个标签一起", dining.copy(reopened = true, unsettled = true, ready = 2)),
)

/** 第三行别的写法 */
private val tableTexts = listOf(
    card("拼桌的副桌", dining.copy(line3 = "拼 A01 號桌")),
    card("疑似空开台", Fake.tile(TableState.Dining, "2 人 · 42 分", "疑似空開台").copy(idle = true)),
    card("算不出金额", dining.copy(line3 = "3 道")),
    card("付清了还在吃", dining.copy(line3 = "已付清")),
    card("桌号很长", Fake.tile(TableState.Dining, "10 人 · 120 分", Money(12800).format(), id = "VIP包廂-12")),
)

// ---------------------------------------------------------------- 桌单行

/** 一行菜放在清单卡里看；赠送过的会拆成几行 */
private fun row(name: String, l: OrderLine, o: TableOrder = Fake.order(listOf(l)), tap: Boolean = false) = Look(name) {
    ListCard(l.parts()) { p, divider -> TableLineRow(Fake.menu, o, p, divider, if (tap) ({}) else null) }
}

private val lineStates = listOf(
    row("等叫", Fake.line("s1", state = LineState.Held)),
    row("待制作", Fake.line("s2", state = LineState.Wait)),
    row("制作中", Fake.line("s3", state = LineState.Cooking)),
    row("可上菜", Fake.line("s4", state = LineState.Ready)),
    row("已上", Fake.line("s5", state = LineState.Served)),
    row("已退：划线、金额 0", Fake.line("s6", state = LineState.Void)),
    row("缺货停做：能点", Fake.line("s7").copy(short = true), tap = true),
    row("退菜申请中", Fake.line("s8", state = LineState.Cooking).copy(returning = true)),
    row("催过 2 次", Fake.line("s9").copy(rush = 2)),
)

private val lineExtras = listOf(
    row("整行赠送：能点", Fake.gift(Fake.line("x1", Fake.TEA, 2, LineState.Served)), tap = true),
    row("两份送了一份：拆成两行", Fake.line("x2", Fake.TEA, 2, LineState.Served).copy(gifts = listOf(LineGift("G2", 1)))),
    row("有口味和备注", Fake.line("x3").copy(pick = DishPick(Fake.BEEF, 1, flavour = "小辣", notes = listOf("不要香菜")))),
    row("后来加的：写几点加的", Fake.line("x4").copy(at = "12:40")),
    row("菜单上没有的菜：没有金额", Fake.line("x5", "gone").copy(name = "季節限定鍋")),
)

private fun pick(name: String, l: OrderLine, checked: Boolean) = Look(name) {
    ListCard(listOf(l)) { x, divider -> TableLinePick(Fake.menu, x, checked, divider) {} }
}

private val pickRows = listOf(
    pick("勾选：勾了", Fake.line("p1", state = LineState.Cooking), true),
    pick("勾选：没勾", Fake.line("p2", state = LineState.Ready), false),
    pick("勾选：不能选（已上）", Fake.line("p3", state = LineState.Served), false),
)

private val heads = listOf(
    Look("清单头：平常") { PickHead(null) {} },
    Look("清单头：勾选中") { PickHead(2) {} },
    Look("轮次头：能叫起") { RoundHead(2, RoundAct.Fire) {} },
    Look("轮次头：能改回等叫") { RoundHead(3, RoundAct.Hold) {} },
    Look("轮次头：不能按") { RoundHead(2, null) {} },
)

// ---------------------------------------------------------------- 整张桌单

private val noActions = TableLineActions({}, {}, {}, {}, {}, {}, {})

private fun whole(name: String, o: TableOrder, picking: List<String>? = null, busy: Boolean = false) = Look(name) {
    Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { TableLines(Fake.menu, o, picking, busy, noActions) }
}

private val wholeLists = listOf(
    whole("平常：没排轮次的在前，再照轮次", Fake.order(Fake.lines, Fake.rounds)),
    whole("正在勾选", Fake.order(Fake.lines, Fake.rounds), picking = listOf("b", "d")),
    whole("正在送出：轮次不能按", Fake.order(Fake.lines, Fake.rounds), busy = true),
    whole("还没点菜", Fake.order(emptyList())),
    whole("菜没读到：留白，页面另有提示", Fake.order(emptyList()).copy(linesMissing = true)),
)
