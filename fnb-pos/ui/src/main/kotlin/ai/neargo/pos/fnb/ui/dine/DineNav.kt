package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.RecordOf
import ai.neargo.pos.fnb.ui.dine.menu.PrepaidMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** 餐饮这几页：桌台（右边看桌单）、点菜、帐单 */
enum class DineStep { Floor, Menu, PrepaidMenu, Check, Merge, Divide, Gift, Prepaid, Postpaid, Returns, Queue, Notices, SoldOut, Records, Usage }

/** 桌台页上面的分页 */
object FloorTab { const val TABLES = 0; const val TAKEOUT = 1; const val PREPAID = 2 }

/** 现在看哪一步、哪张桌；去收款、转屏再回来都还在。[table] 点菜时为 null 就是外带；[batch] 先付单、后付外带的批次号 */
@Stable
class DineNav(step: DineStep = DineStep.Floor, table: String? = null, tab: Int = FloorTab.TABLES, batch: String? = null) {
    /** 点菜时按的就是收款：先付单建好了先收一次 */
    var collect by mutableStateOf(false); private set
    var step by mutableStateOf(step); private set
    var table by mutableStateOf(table); private set
    var tab by mutableIntStateOf(tab)
    var batch by mutableStateOf(batch); private set
    /** 看谁的操作纪录；[RecordOf.name]、单号、标题里的桌号 */
    var record by mutableStateOf<List<String>?>(null); private set
    private var recordFrom = DineStep.Floor

    /** 桌台页上选中一张桌，右边换成它 */
    fun select(id: String?) { table = id; batch = null; step = DineStep.Floor; tab = FloorTab.TABLES }
    fun go(to: DineStep, id: String? = table) { table = id; batch = null; step = to }
    fun open(to: DineStep, batchNo: String, collect: Boolean = false) { batch = batchNo; this.collect = collect; step = to }
    fun log(of: RecordOf, no: String, label: String) { recordFrom = if (step == DineStep.Usage) step else DineStep.Floor; record = listOf(of.name, no, label); step = DineStep.Records }
    /** 看完纪录回到点进来的那一页 */
    fun closeLog() { record = null; step = recordFrom }
    /** [id] 只看这张桌，null＝全店 */
    fun usage(id: String?) { usageOf = id; step = DineStep.Usage }
    var usageOf by mutableStateOf<String?>(null); private set
    fun collected() { collect = false }
    /** 去外带清单打包、交餐 */
    fun takeouts() { floor(); tab = FloorTab.TAKEOUT }
    /** 回桌台；外带点到一半退出来，还是看外带 */
    fun floor() {
        if (step == DineStep.Prepaid) tab = FloorTab.PREPAID
        else if (step == DineStep.Postpaid || (step == DineStep.Menu || step == DineStep.PrepaidMenu) && table == null) tab = FloorTab.TAKEOUT
        batch = null; step = DineStep.Floor
    }

    companion object {
        val Saver = listSaver<DineNav, Any?>({ listOf(it.step.name, it.table, it.tab, it.batch, it.usageOf, it.recordFrom.name) + it.record.orEmpty() }) { l ->
            DineNav(DineStep.valueOf(l[0] as String), l[1] as String?, l[2] as Int, l[3] as String?).also { n ->
                n.usageOf = l[4] as String?; n.recordFrom = DineStep.valueOf(l[5] as String); n.record = l.drop(6).map { it as String }.takeIf { it.isNotEmpty() }
            }
        }
    }
}

@Composable
fun rememberDineNav(): DineNav = rememberSaveable(saver = DineNav.Saver) { DineNav() }
