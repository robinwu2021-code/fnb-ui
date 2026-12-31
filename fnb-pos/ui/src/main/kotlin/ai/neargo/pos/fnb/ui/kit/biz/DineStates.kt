package ai.neargo.pos.fnb.ui.kit.biz

import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/* 桌子和菜的状态怎么写、用什么颜色，和「看板缺一块」的提示条。桌台格、桌单、厨房票和各餐饮页都用这一份。 */

@Composable
internal fun TableState.word(): String = stringResource(when (this) {
    TableState.Free -> R.string.fnb_dine_st_free
    TableState.Dining -> R.string.fnb_dine_st_dining
    TableState.Bill -> R.string.fnb_dine_st_bill
    TableState.Settling -> R.string.fnb_dine_st_settling
    TableState.Reserved -> R.string.fnb_dine_st_reserved
    TableState.Cleaning -> R.string.fnb_dine_st_cleaning
    TableState.Prepaid -> R.string.fnb_dine_st_prepaid
})

internal val TableState.tone: Tone get() = when (this) {
    TableState.Free, TableState.Cleaning -> Tone.Neutral
    TableState.Dining, TableState.Reserved, TableState.Prepaid -> Tone.Ok
    TableState.Bill, TableState.Settling -> Tone.Warn
}

@Composable
internal fun LineState.word(): String = stringResource(when (this) {
    LineState.Held -> R.string.fnb_dine_ln_held
    LineState.Wait -> R.string.fnb_dine_ln_wait
    LineState.Cooking -> R.string.fnb_dine_ln_cooking
    LineState.Ready -> R.string.fnb_dine_ln_ready
    LineState.Served -> R.string.fnb_dine_ln_served
    LineState.Void -> R.string.fnb_dine_ln_void
})

/** 看板有一部分没读到：说清楚是哪一部分，别当成没有 */
@Composable
internal fun MissingNotice(b: DineBoard, part: DinePart) {
    if (part in b.missing) PosNotice(stringResource(R.string.fnb_dine_missing, part.label), tone = Tone.Warn, icon = "wifix")
}
