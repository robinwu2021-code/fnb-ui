package ai.neargo.pos.fnb.ui.session

/** 进店前后现在该在哪一页。进店之后的页面从第 2 批起挂在 [Home] 下面 */
sealed interface PadPage {
    /** 正在读本机的登入与门店 */
    data object Starting : PadPage
    /** [expired] 登入失效被带回来；[inWrite] 失效时正在收款、退款这类操作，结果不确定；[notice] 系统登出的原因；[prefill] 设完密码带回的帐号 */
    data class Login(val prefill: String? = null, val expired: Boolean = false, val inWrite: Boolean = false, val notice: String? = null) : PadPage
    data class Locked(val minutes: Int) : PadPage
    data object Forgot : PadPage
    /** [canBack]：已经在店里，来换门店的 */
    data class Stores(val canBack: Boolean = false) : PadPage
    /** 离线用 PIN 换人 */
    data object Staff : PadPage
    data object Home : PadPage
}

/** 按「換人／登出」会怎样 */
enum class SwitchWay {
    /** 在线：登出，下一位用自己的帐号登入 */
    SignOut,
    /** 离线：选人输 PIN */
    Pin,
    /** 离线又没开 PIN：登出后就登不回来，所以不让换 */
    Blocked;

    companion object {
        fun of(online: Boolean, pinEnabled: Boolean) = when { online -> SignOut; pinEnabled -> Pin; else -> Blocked }
    }
}
