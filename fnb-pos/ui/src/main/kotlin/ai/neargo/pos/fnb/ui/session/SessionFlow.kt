package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.DeviceStoreCredentials
import ai.neargo.pos.core.auth.EndReason
import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.auth.SessionContextSource
import ai.neargo.pos.core.auth.SessionNavigator
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.appCatching
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.auth.StaffRosterBinding
import ai.neargo.pos.feature.auth.account.AccountSession
import ai.neargo.pos.feature.auth.account.StoreAccess
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.glue.AccountSessions
import ai.neargo.pos.glue.BoundStoreSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 进店时给门店和本机用的东西 */
class StoreEntry(val scope: StoreScope, val binding: StaffRosterBinding, val credentials: DeviceStoreCredentials, val title: StoreTitle)

/** 现在是谁在用、网路和权限怎么样 */
class WhoNow(val staff: StaffSession, val context: SessionContextSource, val perms: PermissionSource, val network: NetworkStatus)

/**
 * 启动、登入、选店、换人、登出时走到哪一页。会话怎么清、权限怎么取都在脚手架，这里只决定页面。
 * 全应用一份：转屏、回前台都还在原来那一步。
 *
 * 后台随时可能因为登入失效切到登入页，而按下去的那一下晚到。所以每一步都先看还在不在原来那一页，不在就不动。
 */
class SessionFlow(
    private val accounts: AccountSessions, private val bound: BoundStoreSession, private val who: WhoNow, private val store: StoreEntry,
    private val scope: CoroutineScope,
) : SessionNavigator {
    private val state = MutableStateFlow<PadPage>(PadPage.Starting)
    val page: StateFlow<PadPage> = state.asStateFlow()
    private val staff get() = who.staff
    private var started = false
    /** 登入失效的说明，去忘记密码再回来、被锁一阵子都还在，登进去才拿掉 */
    private var ended = PadPage.Login()

    /** 离线用 PIN 换进来的人，恢复连线后要用自己的帐号登入：令牌还是上一位的，写进后台会记成别人 */
    val ownLoginNeeded: Flow<Boolean> = combine(who.network.online, who.context.current) { on, now -> on && now.actor?.tokenOwner == false }

    /** 冷启动：上次的帐号和门店还有效就直接进店，否则选店或登入。只做一次 */
    fun start() {
        if (started) return
        started = true
        scope.launch { restore() }
        scope.launch { who.network.online.collect { if (it && state.value == PadPage.Staff) signOut() } }
        scope.launch { staff.notice.collect { it?.let { why -> removed(why) } } }
        // 刚建的店晚一点才有门店代码：权限资料带回来时补上
        scope.launch { who.perms.current.collect { c -> if (c != null) store.credentials.refresh(c.storeNo, c.storeName, c.loginCode) } }
    }

    private suspend fun restore() {
        bound.loadLocalState()
        val signedIn = accounts.resumeStoreSelection()
        val member = store.scope.storeNo?.takeIf { signedIn }?.let { bound.restore(it).getOrNull() }
        member?.let(staff::signIn)
        val next = when { member != null -> PadPage.Home; signedIn -> PadPage.Stores(); else -> PadPage.Login() }
        // 核对途中登入失效，已经被带去登入页了
        if (!state.compareAndSet(PadPage.Starting, next) && next == PadPage.Home) staff.signOut()
    }

    fun signedIn(s: AccountSession) = go { ended = PadPage.Login(); accounts.signedIn(s); state.value = PadPage.Stores() }

    /** 门店已经选定、权限头已经换好（StoreAccessSource.enter），这里补上「谁在操作」 */
    fun entered(chosen: StoreAccess) = go {
        val from = state.value as? PadPage.Stores ?: return@go
        val member = accounts.merchantStaff() ?: return@go signOut()
        staff.signIn(member)
        if (!state.compareAndSet(from, PadPage.Home)) return@go staff.signOut()
        store.title.chose(chosen.storeNo, chosen.shortName)
        // 绑定不挡进店：没绑成只是员工编号登入和离线 PIN 用不了，下次进店再绑
        scope.launch { appCatching { store.binding.ensureBound(chosen.storeNo) } }
    }

    fun switchWay(): SwitchWay = SwitchWay.of(who.network.online.value, who.perms.current.value?.pinEnabled == true)

    fun switchStaff() {
        if (state.value != PadPage.Home) return
        when (switchWay()) {
            SwitchWay.SignOut -> signOut()
            SwitchWay.Pin -> { staff.signOut(); state.value = PadPage.Staff }
            SwitchWay.Blocked -> Unit
        }
    }

    /** PIN 对了，当前员工已经换好 */
    fun staffPassed() { state.compareAndSet(PadPage.Staff, PadPage.Home) }

    fun changeStore() { state.compareAndSet(PadPage.Home, PadPage.Stores(canBack = true)) }
    fun backHome() { state.update { if (it == PadPage.Stores(canBack = true)) PadPage.Home else it } }
    fun forgot() { state.value = PadPage.Forgot }
    fun locked(minutes: Int) { state.value = PadPage.Locked(minutes) }
    fun login(prefill: String? = null) { state.value = ended.copy(prefill = prefill) }
    /** 已经在登入页就不用再登出，免得盖掉「登入已過期」 */
    fun signOut() { go { if (state.value !is PadPage.Login) signOutNow(PadPage.Login()) } }

    private suspend fun signOutNow(next: PadPage) { accounts.signOut(); ended = PadPage.Login(); state.value = next }
    private suspend fun removed(why: String) { staff.consumeNotice(); signOutNow(PadPage.Login(notice = why)) }

    /** 令牌失效，脚手架已经清好会话 */
    override fun toLogin(reason: EndReason, duringWrite: Boolean) {
        val gone = reason == EndReason.Expired
        ended = PadPage.Login(expired = gone, inWrite = gone && duringWrite); state.value = ended
    }

    private fun go(block: suspend () -> Unit) = scope.launch { block() }
}
