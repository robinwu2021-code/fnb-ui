package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.feature.dine.DineChime
import ai.neargo.pos.feature.dine.KitchenAlertRules
import ai.neargo.pos.feature.dine.KitchenAlerts
import ai.neargo.pos.feature.dine.KitchenMark
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineMark
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.SilentDineChime
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import android.media.AudioManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.koin.compose.getKoin

@Composable
private fun rememberMute(alerts: KitchenAlerts): (Boolean) -> Unit {
    val scope = rememberCoroutineScope(); val notify = rememberNotify(); val res = LocalContext.current.resources
    return { on -> alerts.mute(on); scope.launch { alerts.save() }; notify(res.getString(if (on) DineR.string.dine_kds_sound_off else DineR.string.dine_kds_sound_on)) }
}

/** 提示音开关；在这一页按音量键调的就是提示音 */
@Composable
internal fun SoundButton(alerts: KitchenAlerts) {
    val alert by alerts.state.collectAsState(); val muted = alert?.local?.muted == true; val mute = rememberMute(alerts)
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val was = activity?.volumeControlStream
        activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        onDispose { if (was != null) activity.volumeControlStream = was }
    }
    PosButton(stringResource(DineR.string.dine_kds_sound), { mute(!muted) }, kind = ButtonKind.Secondary, icon = if (muted) "volumex" else "volume")
}

/** 静音、音量是 0：厨房会漏单，要写出来 */
@Composable
internal fun SoundNotice(alerts: KitchenAlerts) {
    val alert by alerts.state.collectAsState(); val mute = rememberMute(alerts)
    val koin = getKoin(); val chime = remember { koin.getOrNull<DineChime>() ?: SilentDineChime }; val audible by chime.audible.collectAsState(true)
    if (alert?.local?.muted == true) PosNotice(stringResource(DineR.string.dine_kds_muted_note), tone = Tone.Warn, icon = "volumex", actionText = stringResource(DineR.string.dine_kds_turn_on), onAction = { mute(false) })
    else if (!audible) PosNotice(stringResource(R.string.fnb_dine_kds_volume), tone = Tone.Warn, icon = "volumex")
}

/** 画面外有新单：下面一条写有几张，按一下捲过去 */
@Composable
internal fun NewStrip(list: List<KitchenTicket>, marks: Map<String, LineMark>, grid: LazyStaggeredGridState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val shown by remember(grid) { derivedStateOf { grid.layoutInfo.visibleItemsInfo.map { it.key } } }
    if (shown.isEmpty()) return
    val away = list.filter { KitchenAlertRules.unseen(it, marks) && it.key !in shown }
    if (away.isEmpty()) return
    val kinds = away.mapNotNull { KitchenAlertRules.mark(it, marks) }
    val words = listOf(KitchenMark.New to DineR.string.dine_kds_strip_new, KitchenMark.Add to DineR.string.dine_kds_strip_add, KitchenMark.Void to DineR.string.dine_kds_strip_void)
        .mapNotNull { (k, w) -> kinds.count { it == k }.takeIf { it > 0 }?.let { stringResource(w, it) } }
    PosButton(words.joinToString(stringResource(DineR.string.dine_kds_sep)) + "  " + stringResource(DineR.string.dine_kds_go), { scope.launch { grid.animateScrollToItem(list.indexOf(away.first())) } }, modifier.padding(bottom = 12.dp), icon = "bell")
}
