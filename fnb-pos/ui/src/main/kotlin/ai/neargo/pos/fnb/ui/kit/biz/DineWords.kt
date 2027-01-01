package ai.neargo.pos.fnb.ui.kit.biz

import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

private class DineWord(pattern: String, @StringRes val res: Int) { val re = Regex(pattern) }

/** 桌卡第二、三行，餐饮订单的标题和标签：脚手架写死繁体（05 清单）。整句对上才换 */
private val WORDS = listOf(
    DineWord("(\\d+) 人桌", R.string.fnb_dine_tile_seats), DineWord("(\\d+) 人 · (\\d+) 分", R.string.fnb_dine_tile_people_min), DineWord("(\\d+) 人", R.string.fnb_dine_tile_people),
    DineWord("已收款", R.string.fnb_dine_tile_paid), DineWord("待結帳", R.string.fnb_dine_tile_bill), DineWord("結帳中", R.string.fnb_dine_tile_settling),
    DineWord("預訂 (.*)", R.string.fnb_dine_tile_reserved), DineWord("用餐中", R.string.fnb_dine_tile_dining), DineWord("已付清", R.string.fnb_dine_tile_settled),
    DineWord("(\\d+) 道", R.string.fnb_dine_tile_dishes), DineWord("拼 (.+) 號桌", R.string.fnb_dine_tile_joined), DineWord("疑似空開台", R.string.fnb_dine_tile_idle),
    DineWord("可取餐", R.string.fnb_dine_tile_ready), DineWord("待打包", R.string.fnb_dine_tile_pack), DineWord("製作中", R.string.fnb_dine_tile_making), DineWord("已結帳", R.string.fnb_dine_tile_closed),
    DineWord("確認中", R.string.fnb_dine_tile_checking), DineWord("待付款", R.string.fnb_dine_tile_unpaid), DineWord("送廚中", R.string.fnb_dine_tile_sending), DineWord("已撤單", R.string.fnb_dine_tile_cancelled),
    DineWord("外帶 (.+)", R.string.fnb_dine_tile_takeout), DineWord("顧客掃碼 (.+)", R.string.fnb_dine_tile_guest), DineWord("(.+) 號桌", R.string.fnb_dine_ord_table_name), DineWord("已結帳的桌", R.string.fnb_dine_tile_settled_table),
)

/** 哪一句、填什么；认不得（例如金额）回 null */
internal fun dineMatch(text: String): Pair<Int, List<String>>? = WORDS.firstNotNullOfOrNull { w -> w.re.matchEntire(text)?.let { w.res to it.groupValues.drop(1) } }

/** 送厨被拒的那几句里没分出品站的：回菜名，其他回 null。脚手架一句，服务端中英文各一句 */
internal fun noStation(text: String): String? = NO_STATION.firstNotNullOfOrNull { it.matchEntire(text)?.groupValues?.get(1)?.trim() }
private val NO_STATION = listOf(Regex("(.+?) ?還沒分配出品站，.*"), Regex("(.+?) ?还没分配出品站，.*"), Regex("(.+?) has no kitchen station\\..*"))

/** 餐饮的提示：平板没有出品站设定页，要说清楚去手持上设 */
@Composable
internal fun rememberDineNotify(): (String) -> Unit {
    val notify = rememberNotify(); val res = LocalContext.current.resources
    return { said -> notify(noStation(said)?.let { res.getString(R.string.fnb_dine_no_station, it) } ?: said) }
}

/** 照手机语言写；认不得就原样 */
@Composable
internal fun dineWord(text: String): String = dineMatch(text)?.let { (res, args) -> stringResource(res, *args.toTypedArray()) } ?: text

@Composable
internal fun TagSpec.words(): TagSpec = copy(text = dineWord(text))
