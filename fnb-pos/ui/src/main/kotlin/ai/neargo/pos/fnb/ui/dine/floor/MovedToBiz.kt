package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.TableOrder
import androidx.compose.runtime.Composable
import ai.neargo.pos.fnb.ui.kit.biz.lineSub as bizLineSub
import ai.neargo.pos.fnb.ui.kit.biz.tableTitle as bizTableTitle
import ai.neargo.pos.fnb.ui.kit.biz.tag as bizTag

/*
 * 临时：桌单的这三个小函数挪到 kit/biz 了。点菜右栏（dine/menu/PickSide.kt）还照旧名字引用，那个包这一轮归点餐会话、这边不能改，
 * 所以原来的名字先留一份转过去。PickSide 的 import 换成 ai.neargo.pos.fnb.ui.kit.biz 之后，删掉这个文件。
 */

@Composable
internal fun tableTitle(id: String, o: TableOrder?): String = bizTableTitle(id, o)

@Composable
internal fun OrderLine.tag(): TagSpec = bizTag()

@Composable
internal fun lineSub(b: DineBoard, o: TableOrder, l: OrderLine): String? = bizLineSub(b.menu, o, l)
