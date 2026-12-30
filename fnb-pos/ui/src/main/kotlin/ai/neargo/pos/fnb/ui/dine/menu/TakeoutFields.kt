package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** F04 外带最上面：先付款／后付款（原型 dtopay） */
@Composable
internal fun PayModeTop(postpay: Boolean, onChange: (Boolean) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SegmentedControl(listOf(stringResource(DineR.string.dine_postpaid_mode_first), stringResource(DineR.string.dine_postpaid_mode_later)), if (postpay) 1 else 0, { onChange(it == 1) })
    if (postpay) PosNotice(stringResource(DineR.string.dine_postpaid_mode_note), icon = "info")
}

/** 已选下面：称呼，可以不填 */
@Composable
internal fun PartyNameField(name: String, onChange: (String) -> Unit) = PosCard {
    PosTextField(name, { onChange(it.take(PARTY_NAME_MAX)) }, label = stringResource(DineR.string.dine_postpaid_party), hint = stringResource(DineR.string.dine_postpaid_party_hint))
}
