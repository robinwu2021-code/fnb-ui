package ai.neargo.pos.fnb

import ai.neargo.pos.core.auth.DeviceStoreCredentials
import ai.neargo.pos.core.network.ApiClient
import ai.neargo.pos.core.network.ApiConfig
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.glue.SyncDeviceId
import ai.neargo.pos.fnb.device.StoreBinder
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 服务端每绑一次就换一次设备密钥：多绑一次，前一次拿到的就作废 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StoreBinderTest {
    private val server = FakeServer()
    private val credentials = DeviceStoreCredentials(MemorySecure())
    private val device = SyncDeviceId(SettingsRepository(ApplicationProvider.getApplicationContext()))
    private val binder = StoreBinder(ApiClient(ApiConfig(server.web.url("/").toString().trimEnd('/'))), device, credentials)
    private fun times() = server.count("/biz/devices/current/store")

    @After fun down() = server.web.shutdown()

    @Test fun `同时来只绑一次，换店才再绑，设备号不变`() = runBlocking<Unit> {
        assertTrue(List(5) { async { binder.ensureBound("S1") } }.awaitAll().all { it }); assertEquals(1, times())
        assertTrue(binder.ensureBound("S2")); assertEquals(2, times()); assertEquals("S2", credentials.load()?.storeNo)
        assertEquals(1, server.seen.map { it.getHeader("X-Device-Id") }.toSet().size)
    }

    @Test fun `密钥被作废后会重新绑`() = runBlocking<Unit> {
        binder.ensureBound("S1"); credentials.dropToken(); binder.ensureBound("S1"); assertEquals(2, times())
    }
}
