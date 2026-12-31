package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.feature.dine.PrepaidTaps
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TablesController
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineLinks
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.biz.word
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 桌台页右边：有桌单就是桌单，空桌、待清台只有一颗主要的按钮 */
@Composable
internal fun FloorSide(nav: DineNav, floor: TablesController, b: DineBoard, links: DineLinks, taps: PrepaidTaps) {
    val t = b.tables.firstOrNull { it.id == nav.table } ?: return SideHint(R.string.fnb_dine_pick_table, "grid")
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
