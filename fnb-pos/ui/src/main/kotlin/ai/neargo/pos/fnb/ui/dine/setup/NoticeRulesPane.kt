package ai.neargo.pos.fnb.ui.dine.setup

import ai.neargo.pos.core.ui.CatalogSwitch
import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.feature.dine.DineCaps
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DineVoiceDevice
import ai.neargo.pos.feature.dine.NoticeEvent
import ai.neargo.pos.feature.dine.NoticeRuleBook
import ai.neargo.pos.feature.dine.NoticeRulesController
import ai.neargo.pos.feature.dine.NoticeSetting
import ai.neargo.pos.feature.dine.NoticeTarget
import ai.neargo.pos.feature.dine.VoiceRole
import ai.neargo.pos.feature.dine.VoiceSettingController
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** B18 提醒規則：哪些事要提醒、提醒谁、要不要念出来；上面选这台平板念给谁听 */
@Composable
internal fun NoticeRulesPane() {
    val notify = rememberNotify(); val caps = koinInject<DineRepository>().caps
    val c = rememberController { NoticeRulesController(get(), it, caps.noticeDefaults, notify) }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState()
    val lock = if (!rememberOnline()) stringResource(R.string.fnb_dine_rl_offline) else planWriteLock(Feature.FNB_ORDERING)
    LoadPane(load, { c.reload() }) {
        val b = load.value ?: return@LoadPane
        PaneColumn(Modifier.fillMaxSize()) {
            LockNotice(lock)
            VoicePick(lock)
            EventList(c, b, caps, lock)
        }
        val e = ui.edit; val d = ui.draft
        if (e != null && d != null) RuleSheet(c, b, e, d, ui.busy)
    }
}

@Composable
private fun VoicePick(lock: String?) {
    val notify = rememberNotify(); val voice = koinInject<DineVoiceDevice>(); val v = rememberController { VoiceSettingController(voice, it, notify) }
    val now by voice.current.collectAsState(null); val busy by v.busy.collectAsState()
    GroupTitle(stringResource(R.string.fnb_dine_rl_voice))
    val words = listOf(stringResource(R.string.fnb_dine_rl_voice_off), stringResource(R.string.fnb_dine_rl_waiter), stringResource(R.string.fnb_dine_rl_cashier))
    SegmentedControl(words, now?.role?.let { it.ordinal + 1 } ?: 0, { i -> if (lock != null && i > 0) notify(lock) else if (!busy) v.choose(VoiceRole.entries.getOrNull(i - 1)) })
}

@Composable
private fun EventList(c: NoticeRulesController, b: NoticeRuleBook, caps: DineCaps, lock: String?) {
    val notify = rememberNotify(); val scan = hasScanOrder()
    val events = NoticeEvent.entries.filter { (scan || !it.scan) && (caps.customerCall || !it.call) && (caps.orderException || it != NoticeEvent.Exception) && (caps.takeoutCall || it != NoticeEvent.Pickup) }
    GroupTitle(stringResource(R.string.fnb_dine_rl_events))
    ListCard(events) { e, divider ->
        val s = b.setting(e); val to = s.to.map { b.word(it) }.joinToString("、"); val voice = if (s.voice) " · " + stringResource(R.string.fnb_dine_rl_aloud) else ""
        PosListItem(e.word(), subtitle = if (s.on) to + voice else null, divider = divider, onClick = { if (lock != null) notify(lock) else c.open(e) }, trailing = { TrailingValue(stringResource(if (s.on) R.string.fnb_dine_on else R.string.fnb_dine_off), chevron = true) })
    }
}

@Composable
private fun RuleSheet(c: NoticeRulesController, b: NoticeRuleBook, e: NoticeEvent, d: NoticeSetting, busy: Boolean) = PosSheet(c::close, title = e.word()) {
    CatalogSwitch(stringResource(R.string.fnb_dine_rl_on), d.on, { c.on(!d.on) }, divider = false)
    if (d.on) {
        GroupTitle(stringResource(R.string.fnb_dine_rl_who))
        // 已停用的出品站、指定机器的规则也列出来，才关得掉
        val stations = if (e == NoticeEvent.Pickup) emptyList() else b.stations.keys.map(NoticeTarget::station)
        ChipFlow { (listOf(NoticeTarget.WAITER, NoticeTarget.CASHIER) + stations + b.setting(e).to).distinct().forEach { t -> SmallChip(b.word(t), t in d.to) { c.target(t) } } }
        CatalogSwitch(stringResource(R.string.fnb_dine_rl_aloud), d.voice, { c.voice(!d.voice) }, divider = false)
        PosTextField(d.say, c::say, label = stringResource(R.string.fnb_dine_rl_say), hint = e.say)
    }
    PosButton(stringResource(R.string.fnb_dine_save), c::save, Modifier.fillMaxWidth(), loading = busy)
}

@Composable
private fun NoticeRuleBook.word(t: NoticeTarget): String = when (t) {
    NoticeTarget.WAITER -> stringResource(R.string.fnb_dine_rl_waiter)
    NoticeTarget.CASHIER -> stringResource(R.string.fnb_dine_rl_cashier)
    else -> name(t)
}

@Composable
private fun NoticeEvent.word(): String = stringResource(when (this) {
    NoticeEvent.Ready -> R.string.fnb_dine_nt_ready
    NoticeEvent.Order -> R.string.fnb_dine_ev_order
    NoticeEvent.Short -> R.string.fnb_dine_ev_short
    NoticeEvent.Return -> R.string.fnb_dine_nt_return
    NoticeEvent.Checkout -> R.string.fnb_dine_ev_checkout
    NoticeEvent.Settled -> R.string.fnb_dine_nt_settled
    NoticeEvent.Join -> R.string.fnb_dine_ev_join
    NoticeEvent.CallService -> R.string.fnb_dine_ev_call
    NoticeEvent.CallUrge -> R.string.fnb_dine_ev_urge
    NoticeEvent.CallBill -> R.string.fnb_dine_ev_bill
    NoticeEvent.Exception -> R.string.fnb_dine_nt_exception
    NoticeEvent.Pickup -> R.string.fnb_dine_ev_pickup
    NoticeEvent.Moved -> R.string.fnb_dine_ev_moved
    NoticeEvent.AddTable -> R.string.fnb_dine_ev_add_table
    NoticeEvent.Merge -> R.string.fnb_dine_ev_merge
    NoticeEvent.Rush -> R.string.fnb_dine_ev_rush
    NoticeEvent.Remake -> R.string.fnb_dine_ev_remake
    NoticeEvent.Loss -> R.string.fnb_dine_ev_loss
})
