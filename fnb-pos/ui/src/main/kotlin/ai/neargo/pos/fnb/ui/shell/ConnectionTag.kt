package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.network.MerchantGatewayState
import ai.neargo.pos.core.designsystem.theme.Pos
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/** 有网路不等于连得上服务：[MerchantGatewayState.Unavailable] 是有网、但服务没有回应。用词和手持一致 */
@Composable
fun ConnectionTag(state: MerchantGatewayState, modifier: Modifier = Modifier) {
    val look = state.look()
    PosTag(stringResource(look.text), modifier.semantics { liveRegion = LiveRegionMode.Polite }, tone = look.tone, onDark = Pos.onDark)
}

internal class ConnectionLook(@param:StringRes val text: Int, val tone: Tone)

internal fun MerchantGatewayState.look() = when (this) {
    MerchantGatewayState.Offline -> ConnectionLook(PosR.string.app_net_offline, Tone.Bad)
    MerchantGatewayState.Checking -> ConnectionLook(PosR.string.app_net_checking, Tone.Neutral)
    MerchantGatewayState.Online -> ConnectionLook(PosR.string.app_net_online, Tone.Ok)
    MerchantGatewayState.Unavailable -> ConnectionLook(PosR.string.app_net_unavailable, Tone.Warn)
}
