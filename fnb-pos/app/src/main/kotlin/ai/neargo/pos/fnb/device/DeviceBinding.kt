package ai.neargo.pos.fnb.device

import ai.neargo.pos.core.auth.DeviceStoreCredentials
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.network.ApiClient
import ai.neargo.pos.core.network.ApiRequest
import ai.neargo.pos.core.network.RequestContext
import ai.neargo.pos.core.network.RequestScope
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.core.sync.OrderTrade
import ai.neargo.pos.feature.dine.DineKitchenStore
import ai.neargo.pos.feature.dine.DineNoticeStore
import ai.neargo.pos.glue.BoundStore
import ai.neargo.pos.glue.StoreTradeSource
import ai.neargo.pos.glue.SyncDeviceId
import kotlinx.coroutines.flow.map
import ai.neargo.pos.feature.auth.StaffRosterBinding
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.koin.dsl.module

/*
 * 设备号、员工编号登录的设备资料由 offline 能力包接；绑门店的接口还在 Pocket（05 清单 A8），这里先写一份。
 */

/**
 * 把本机绑到门店，领门店代码与设备密钥；员工编号登录、离线 PIN 都要它。
 * 服务端每绑一次就换一次密钥，所以已经绑好的不再绑，同时来的只绑一次。
 */
class StoreBinder(private val client: ApiClient, private val device: SyncDeviceId, private val credentials: DeviceStoreCredentials) : StaffRosterBinding {
    private val lock = Mutex()

    override suspend fun ensureBound(storeNo: String): Boolean = lock.withLock {
        credentials.load()?.let { it.storeNo == storeNo && !it.deviceToken.isNullOrBlank() } == true || bind(storeNo)
    }

    private suspend fun bind(storeNo: String): Boolean {
        val request = ApiRequest(
            "/biz/devices/current/store", { decode(it, storeNo) }, method = "POST", body = buildJsonObject { put("storeNo", storeNo) },
            headers = mapOf("X-Device-Id" to device.get()), idempotencyKey = Ids.idempotencyKey("device-store"), inheritStoreScope = false,
        )
        val bound = client.request(request, RequestContext(RequestScope(), Ids.traceId())) as? AppResult.Ok ?: return false
        with(bound.value) { credentials.recordBinding(storeNo, name, loginCode, token) }
        return true
    }

    private class Bound(val name: String?, val loginCode: String?, val token: String?)

    private fun decode(data: JsonElement?, storeNo: String): Bound {
        val o = data as JsonObject
        fun field(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        require(field("storeNo") == storeNo)
        return Bound(field("storeName") ?: field("name"), field("loginCode"), field("deviceToken"))
    }
}

/** 本机现在在哪家店做事：就是选定的那家。登出时由登入那边一起清 */
private class SelectedStore(private val stores: StoreScope) : BoundStore {
    override suspend fun storeNo() = stores.storeNo
    override fun observe() = stores.selected.map { it.storeNo }
    override suspend fun clear() = Unit
}

/** 按门店分开存的一小段文字 */
private class StoreText(private val settings: SettingsRepository, private val prefix: String) : DineNoticeStore, DineKitchenStore {
    override suspend fun read(storeNo: String): String? = settings.getString("$prefix$storeNo")
    override suspend fun write(storeNo: String, json: String) = settings.putString("$prefix$storeNo", json)
}

val deviceWiring = module {
    single<StaffRosterBinding> { StoreBinder(get(), get(), get()) }
    single<BoundStore> { SelectedStore(get()) }
    // 这个应用只给餐饮店用
    single<StoreTradeSource> { StoreTradeSource { OrderTrade.Dine } }
    // 看过的提醒、收起的厨房单，重开应用还记得
    single<DineNoticeStore> { StoreText(get(), "dine_notices_") }
    single<DineKitchenStore> { StoreText(get(), "dine_kitchen_") }
}
