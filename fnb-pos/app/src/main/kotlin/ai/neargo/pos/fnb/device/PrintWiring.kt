package ai.neargo.pos.fnb.device

import ai.neargo.pos.core.hardware.BatteryInfo
import ai.neargo.pos.core.hardware.DeviceStats
import ai.neargo.pos.feature.printer.agent.PrintServiceLook
import ai.neargo.pos.fnb.MainActivity
import ai.neargo.pos.fnb.R
import ai.neargo.pos.fnb.ui.print.ReceiptHeader
import android.content.Context
import android.os.BatteryManager
import android.os.StatFs
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.dsl.module

/** 打印能力包要应用接的：常驻列印通知的图示、点了开哪一页 */
val printWiring = module {
    single { PrintServiceLook(R.drawable.ic_print_notice, MainActivity::class.java) }
    single<DeviceStats> { TabletStats(get()) }
    single { ReceiptHeader(get(), get(), get()) }
}

/** 小票抬头跟着现在这间店 */
internal fun followStoreName(koin: Koin) {
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try { koin.get<ReceiptHeader>().follow() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("print", "receipt header not set: ${e.javaClass.simpleName}") }
    }
}

/** 电量、剩余空间，设备自检用 */
private class TabletStats(private val context: Context) : DeviceStats {
    override fun battery(): BatteryInfo {
        val m = context.getSystemService(BatteryManager::class.java)
        return BatteryInfo(m.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100), m.isCharging)
    }
    override fun freeBytes() = StatFs(context.filesDir.path).availableBytes
}
