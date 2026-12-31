package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.auth.SessionCleanup
import ai.neargo.pos.core.common.appScope
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.shift.Shift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * 正在交班，全应用一份：离开班次页也要做完、有结果；这段时间不能换店、换人（[busy]）。
 * 送出之前先在本机记下是哪一班（按门店和人）。登入失效、应用被关掉，再进来时凭它知道上次那一班到底交了没有。
 */
class ShiftClosing(private val read: suspend (String) -> String?, private val write: suspend (String, String) -> Unit, private val store: () -> String?, val scope: CoroutineScope) {
    private val state = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = state.asStateFlow()
    private var turn: Turn? = null
    /** 还在路上的；登入结束只是不再挡人，送出去的照样会做完 */
    private val running = MutableStateFlow<Set<Turn>>(emptySet())

    /** 一次交班 */
    class Turn(val shiftId: String)

    /** 开始交这一班。回这一次的凭据：结束时交回来，晚到的旧结果不会动到新的 */
    suspend fun begin(shift: Shift, staffId: String): Turn {
        val mine = Turn(shift.id); turn = mine; running.value += mine; state.value = true
        key(staffId)?.let { write(it, Json.encodeToString(Shift.serializer(), shift)) }
        return mine
    }

    fun end(which: Turn) { running.value -= which; if (which === turn) release() }

    /** 等 [shiftId] 那一次有结果；太久就不等了 */
    suspend fun settled(shiftId: String) { withTimeoutOrNull(WAIT_MS) { running.first { all -> all.none { it.shiftId == shiftId } } } }

    /** 登入结束：不挡下一位 */
    fun release() { turn = null; state.value = false }

    /** 上次开始交、还没让这个人看到结果的那一班 */
    suspend fun open(staffId: String): Shift? = key(staffId)?.let { read(it) }?.ifEmpty { null }?.let(::decode)

    /** 记的那一笔读不出来就当没有（解码的错都是 IllegalArgumentException） */
    private fun decode(saved: String): Shift? = try { JSON.decodeFromString(Shift.serializer(), saved) } catch (e: IllegalArgumentException) { null }

    /** 结果看到了 */
    suspend fun seen(staffId: String) { key(staffId)?.let { if (!read(it).isNullOrEmpty()) write(it, "") } }

    private fun key(staffId: String) = store()?.let { "$KEY.$it.$staffId" }

    companion object { const val KEY = "pad_shift_closing"; private const val WAIT_MS = 30_000L; private val JSON = Json { ignoreUnknownKeys = true } }
}

val shiftClosingModule = module {
    single {
        val settings = get<SettingsRepository>(); val stores = get<StoreScope>()
        ShiftClosing({ settings.getString(it) }, { k, v -> settings.putString(k, v) }, { stores.storeNo }, appScope("pad-shift-closing", Dispatchers.Main.immediate))
    }
    single<SessionCleanup>(named("pad.shift")) { val closing = get<ShiftClosing>(); SessionCleanup { closing.release() } }
}
