package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.PrepaidTaps
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TablesController
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.shift.SidePane
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 从桌单去别的页：贈送、併台、拆單、操作紀錄…… 没有权限或门店没开的为 null，入口就不出现 */
internal class DineLinks(val pay: DinePay, val returns: (() -> Unit)? = null, val records: ((String) -> Unit)? = null, val usage: ((String) -> Unit)? = null)

@Composable
internal fun FloorHint(text: Int = R.string.fnb_dine_pick_table, icon: String = "grid") = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyState(stringResource(text), icon = icon) }

/** 桌台页右边：有桌单就是桌单，空桌、待清台只有一颗主要的按钮 */
@Composable
internal fun FloorSide(nav: DineNav, floor: TablesController, b: DineBoard, links: DineLinks, taps: PrepaidTaps) {
    val t = b.tables.firstOrNull { it.id == nav.table } ?: return FloorHint()
    if (b.seated(t.id) != null) return TableSide(nav, t.id, links, onBoard = floor::show)
    val state = b.state(t); val notify = rememberNotify()
    val go = when (state) {
        TableState.Free -> R.string.fnb_dine_open_go
        TableState.Cleaning -> R.string.fnb_dine_cleaned
        TableState.Reserved -> R.string.fnb_dine_see_reservation
        else -> null
    }
    SidePane({ go?.let { PosButton(stringResource(it), { floor.tap(t, b, taps) { notify(it) } }, Modifier.fillMaxWidth()) } }) {
        PosCard {
            PosText(t.id, TextRole.AmountM)
            KeyValue(stringResource(R.string.fnb_dine_state), state.word())
            KeyValue(stringResource(R.string.fnb_dine_area), t.area)
            KeyValue(stringResource(R.string.fnb_dine_seats), "${t.seats}", num = true)
            b.reservationOf(t.id)?.let { KeyValue(stringResource(R.string.fnb_dine_reserved_time), "${it.time}  ${it.name}".trim(), num = true) }
        }
    }
}
