package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.dine.DineText
import ai.neargo.pos.feature.dine.of
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

@Composable
internal fun rememberNotify(): (String) -> Unit { val toast = LocalToastState.current; return { toast?.show(it) } }

/** 控制器给的多语言提示 */
@Composable
internal fun rememberSay(): (DineText) -> Unit { val notify = rememberNotify(); val res = LocalContext.current.resources; return { notify(it.of(res)) } }

/** 现在登入的人的名字；开桌记在他名下 */
@Composable
internal fun rememberStaffName(): () -> String { val s = koinInject<StaffSession>(); return { s.current.value?.name.orEmpty() } }

/**
 * 后端只给人员编号的地方（班次、日结的收银员，退款单的退款人）：照本机名册换成姓名，名册里没有的照原样。
 * 只看已经载入的名册和现在登入的人，不发请求；换了人重读。
 */
@Composable
internal fun rememberStaffNames(): (String) -> String {
    val staff = koinInject<StaffDirectory>(); val who by koinInject<StaffSession>().current.collectAsState()
    val names by produceState(emptyMap<String, String>(), staff, who) { value = staff.namesByNo() }
    return { names[it] ?: it }
}

/** 页面看得到的时候每 [everyMs] 做一次 */
@Composable
internal fun Every(everyMs: Long, key: Any? = Unit, block: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, key) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { block(); delay(everyMs) } } }
}
