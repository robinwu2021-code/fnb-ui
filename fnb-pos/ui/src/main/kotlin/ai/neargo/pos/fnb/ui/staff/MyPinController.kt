package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.PosStrings
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.auth.lock.StaffPosPinApi
import ai.neargo.pos.feature.auth.lock.StaffPosPinOutcome
import ai.neargo.pos.feature.auth.lock.StaffPosPinResult
import ai.neargo.pos.feature.auth.lock.StaffPosPinStatus
import ai.neargo.pos.feature.auth.lock.pinInputError
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.auth.staff.StaffSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MyPinUi(
    val status: StaffPosPinStatus? = null, val busy: Boolean = false, val error: String? = null,
    val old: String = "", val new: String = "", val again: String = "",
) {
    /** 能填表：门店开放、管理员也开了 */
    val editable get() = status?.available == true && status.enabled
    val canSave get() = !busy && new.length == 4 && again.length == 4 && (status?.configured != true || old.length == 4)
}

/** 我的 PIN：要连线。设好之后本机的离线校验资料跟着更新，PIN 本身不传给别的地方 */
class MyPinController(
    private val api: StaffPosPinApi, private val session: StaffSession, private val directory: StaffDirectory,
    private val scope: CoroutineScope, private val onSaved: () -> Unit,
) {
    private val state = MutableStateFlow(MyPinUi())
    val ui: StateFlow<MyPinUi> = state.asStateFlow()

    fun load() = run { read(null) }

    private suspend fun read(note: String?) = when (val r = api.status()) {
        is AppResult.Ok -> state.value = MyPinUi(r.value, error = note ?: PosStrings.get(PosR.string.pin_cannot_enable, "目前無法啟用員工 PIN").takeUnless { r.value.available })
        is AppResult.Err -> state.value = MyPinUi(error = PosStrings.get(PosR.string.pin_cannot_read, "目前無法讀取員工 PIN 設定，請稍後再試"))
    }

    fun setEnabled(on: Boolean) = run {
        when (val r = api.setPolicy(on)) {
            is AppResult.Ok -> state.value = MyPinUi(r.value)
            is AppResult.Err -> fail(PosStrings.get(PosR.string.pin_not_saved, "設定未儲存，請稍後再試"))
        }
    }

    fun editOld(v: String) = state.update { it.copy(old = digits(v), error = null) }
    fun editNew(v: String) = state.update { it.copy(new = digits(v), error = null) }
    fun editAgain(v: String) = state.update { it.copy(again = digits(v), error = null) }
    private fun digits(v: String) = v.filter { it in '0'..'9' }.take(4)

    fun save() {
        val s = state.value
        if (!s.canSave) return
        pinInputError(s.new, s.again)?.let { return fail(it) }
        run {
            when (val r = api.save(s.new, s.old.takeIf { s.status?.configured == true })) {
                is AppResult.Err -> cleared(PosStrings.get(PosR.string.pin_pin_not_saved, "PIN 未儲存，請稍後再試"))
                is AppResult.Ok -> saved(r.value, s.new)
            }
        }
    }

    private suspend fun saved(r: StaffPosPinResult, pin: String) = when (r.outcome) {
        StaffPosPinOutcome.SAVED -> { session.current.value?.let { directory.onlinePinConfirmed(it.id, pin) }; cleared(null); onSaved() }
        StaffPosPinOutcome.CURRENT_REQUIRED, StaffPosPinOutcome.NOT_SET -> read(PosStrings.get(PosR.string.pin_changed, "PIN 設定已變更，請重新輸入"))
        StaffPosPinOutcome.DISABLED -> read(r.why())
        else -> cleared(r.why())
    }

    private fun cleared(error: String?) { state.value = MyPinUi(state.value.status?.let { if (error == null) it.copy(configured = true) else it }, error = error) }
    private fun fail(text: String) = state.update { it.copy(error = text) }

    private fun run(block: suspend () -> Unit) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        scope.launch { block(); state.update { it.copy(busy = false) } }
    }
}

private fun StaffPosPinResult.why(): String = when (outcome) {
    StaffPosPinOutcome.WRONG -> PosStrings.get(PosR.string.pin_old_wrong, "原 PIN 錯誤，還可再試 %1\$s 次", remaining ?: 0)
    StaffPosPinOutcome.LOCKED -> lockedUntilMs?.let { PosStrings.get(PosR.string.pin_paused_until, "PIN 已暫停驗證，請在 %1\$s 後再試", TaiwanTime.hhmm(it)) }
        ?: PosStrings.get(PosR.string.pin_paused, "PIN 已暫停驗證，請稍後再試")
    StaffPosPinOutcome.WEAK -> PosStrings.get(PosR.string.pin_weak, "請避免使用 1234、4321 或四位相同的數字")
    StaffPosPinOutcome.UNAVAILABLE -> PosStrings.get(PosR.string.pin_store_closed, "此門店暫未開放員工 PIN")
    StaffPosPinOutcome.DISABLED -> PosStrings.get(PosR.string.pin_turned_off, "帳號管理員已關閉員工 PIN")
    else -> PosStrings.get(PosR.string.pin_pin_not_saved, "PIN 未儲存，請稍後再試")
}
