package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.dine.DineText
import ai.neargo.pos.feature.dine.of
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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

/** 页面看得到的时候每 [everyMs] 做一次 */
@Composable
internal fun Every(everyMs: Long, key: Any? = Unit, block: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, key) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { block(); delay(everyMs) } } }
}
