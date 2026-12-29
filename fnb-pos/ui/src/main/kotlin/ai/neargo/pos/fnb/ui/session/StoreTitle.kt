package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.storage.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart

/** [name] 还没读到时为 null */
data class StoreNow(val no: String, val name: String?)

/**
 * 现在这家店叫什么，给首页抬头和小票抬头用。
 * 权限资料（`/biz/context`）的回应没有店名，所以记下选店时看到的那个；重开应用不再选店，要存在本机。
 */
class StoreTitle(perms: PermissionSource, private val read: suspend () -> String?, private val write: suspend (String) -> Unit) {
    constructor(perms: PermissionSource, settings: SettingsRepository) : this(perms, { settings.getString(KEY) }, { settings.putString(KEY, it) })

    private val chosen = MutableStateFlow<StoreNow?>(null)

    val now: Flow<StoreNow?> = combine(perms.current, chosen.onStart { load() }) { c, kept ->
        c?.let { StoreNow(it.storeNo, it.storeName?.ifBlank { null } ?: kept?.name?.takeIf { _ -> kept.no == it.storeNo }) }
    }.distinctUntilChanged()

    suspend fun chose(no: String, name: String) { chosen.value = StoreNow(no, name); write("$no|$name") }

    private suspend fun load() {
        val line = read()?.takeIf { '|' in it } ?: return
        chosen.compareAndSet(null, StoreNow(line.substringBefore('|'), line.substringAfter('|').ifBlank { null }))
    }

    private companion object { const val KEY = "pad_store_name" }
}
