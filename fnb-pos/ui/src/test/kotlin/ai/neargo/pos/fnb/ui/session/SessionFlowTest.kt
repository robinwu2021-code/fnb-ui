package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.ActorRef
import ai.neargo.pos.core.auth.DeviceStoreCredentials
import ai.neargo.pos.core.auth.EndReason
import ai.neargo.pos.core.auth.PermContextApi
import ai.neargo.pos.core.auth.PermContext
import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.auth.SessionContext
import ai.neargo.pos.core.auth.SessionContextSource
import ai.neargo.pos.core.auth.SessionManager
import ai.neargo.pos.core.auth.TokenRefresher
import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.ManualNetworkStatus
import ai.neargo.pos.core.common.SecureStore
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.auth.StaffRosterBinding
import ai.neargo.pos.feature.auth.account.AccountSession
import ai.neargo.pos.feature.auth.account.MerchantSession
import ai.neargo.pos.feature.auth.account.StoreAccess
import ai.neargo.pos.feature.auth.account.StoreMembershipApi
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.glue.AccountSessions
import ai.neargo.pos.glue.BoundStoreSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 启动、登入、换人、失效各走到哪一页 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionFlowTest {
    private val mem = object : SecureStore {
        val m = mutableMapOf<String, String>()
        override suspend fun put(key: String, value: String) { m[key] = value }
        override suspend fun get(key: String) = m[key]
        override suspend fun remove(key: String) { m.remove(key) }
    }
    private val failure = AppResult.Err(AppFailure(FailureKind.Forbidden, "no"))
    private val network = ManualNetworkStatus()
    private val account = AccountSession("tk", "0912000111", "店", "店長", identityNo = "I1", roleCode = "OWNER", roleCodes = listOf("OWNER"))
    private val context = MutableStateFlow(SessionContext())
    private var bindings = 0

    /** 重开应用＝同一份存储，其余全新 */
    private inner class App(scope: TestScope, membership: StoreMembershipApi = StoreMembershipApi { AppResult.Ok(Unit) }, offlineAge: Long? = 1L, pin: Boolean = false) {
        val sessions = SessionManager(mem, TokenRefresher { failure })
        val stores = StoreScope()
        val staff = StaffSession()
        val accounts = AccountSessions(MerchantSession(), sessions, clearSelection = { staff.signOut(); stores.clear() })
        val perms = PermissionSource(PermContextApi { AppResult.Ok(PermContext(it, setOf("*"), pinEnabled = pin)) }, mem)
        val title = StoreTitle(perms, { mem.get("title") }, { mem.put("title", it) })
        private val source = object : SessionContextSource { override val current = context }
        val flow = SessionFlow(
            accounts, BoundStoreSession(accounts, sessions, stores, network, membership, { stores.set("S1", "E1") }, { _, _ -> offlineAge }),
            WhoNow(staff, source, perms, network), StoreEntry(stores, StaffRosterBinding { bindings++; true }, DeviceStoreCredentials(mem), title), scope.backgroundScope,
        )
    }

    private fun TestScope.signedInApp(pin: Boolean = false) = App(this, pin = pin).apply {
        flow.start(); runCurrent(); flow.signedIn(account); runCurrent(); flow.entered(StoreAccess("S1", "店", "店長", "OWNER")); runCurrent()
    }

    @Test fun `第一次打开去登入，登入后选店，进店后绑一次设备`() = runTest {
        val a = App(this); a.flow.start(); runCurrent()
        assertEquals(PadPage.Login(), a.flow.page.value)
        a.flow.signedIn(account); runCurrent(); assertEquals(PadPage.Stores(), a.flow.page.value)
        a.flow.entered(StoreAccess("S1", "店", "店長", "OWNER")); runCurrent()
        assertEquals(PadPage.Home, a.flow.page.value); assertNotNull(a.staff.current.value); assertEquals(1, bindings)
    }

    @Test fun `重开应用直接回到店里`() = runTest {
        signedInApp()
        val again = App(this); again.flow.start(); runCurrent()
        assertEquals(PadPage.Home, again.flow.page.value); assertNotNull(again.staff.current.value)
    }

    @Test fun `重开时已经不属于这家店就重新选店`() = runTest {
        signedInApp()
        val again = App(this, { failure }); again.flow.start(); runCurrent()
        assertEquals(PadPage.Stores(), again.flow.page.value); assertNull(again.staff.current.value)
    }

    @Test fun `断网重开，联网取得过权限的照常进店，没有的不行`() = runTest {
        signedInApp(); network.set(false)
        val again = App(this); again.flow.start(); runCurrent(); assertEquals(PadPage.Home, again.flow.page.value)
        val never = App(this, offlineAge = null); never.flow.start(); runCurrent(); assertEquals(PadPage.Stores(), never.flow.page.value)
    }

    @Test fun `核对途中登入失效，不会又跳回店里`() = runTest {
        signedInApp()
        val answer = CompletableDeferred<AppResult<Unit>>()
        val again = App(this, { answer.await() }); again.flow.start(); runCurrent(); assertEquals(PadPage.Starting, again.flow.page.value)
        again.flow.toLogin(EndReason.Expired); answer.complete(AppResult.Ok(Unit)); runCurrent()
        assertEquals(PadPage.Login(expired = true), again.flow.page.value); assertNull(again.staff.current.value)
    }

    @Test fun `离线又没有 PIN 不让换人`() = runTest {
        val a = signedInApp(); network.set(false); runCurrent()
        assertEquals(SwitchWay.Blocked, a.flow.switchWay()); a.flow.switchStaff(); runCurrent()
        assertEquals(PadPage.Home, a.flow.page.value); assertNotNull(a.staff.current.value)
    }

    @Test fun `离线有 PIN 去选人，恢复连线就登出`() = runTest {
        val a = signedInApp(pin = true); a.perms.select("0912000111", "S1"); a.perms.refresh(); network.set(false); runCurrent()
        a.flow.switchStaff(); runCurrent(); assertEquals(PadPage.Staff, a.flow.page.value); assertNull(a.staff.current.value)
        network.set(true); runCurrent(); assertEquals(PadPage.Login(), a.flow.page.value); assertNull(a.sessions.accessToken)
    }

    @Test fun `离线换进来的人恢复连线后要用自己的帐号`() = runTest {
        val a = signedInApp()
        context.value = SessionContext(actor = ActorRef("M2", "林", tokenOwner = false))
        network.set(false); assertEquals(false, a.flow.ownLoginNeeded.first()); network.set(true); assertEquals(true, a.flow.ownLoginNeeded.first())
        context.value = SessionContext(actor = ActorRef("M1", "王", tokenOwner = true)); assertEquals(false, a.flow.ownLoginNeeded.first())
    }

    @Test fun `员工被停用会登出并说明`() = runTest {
        val a = signedInApp(); a.staff.signOut("員工已停用"); runCurrent()
        assertEquals(PadPage.Login(notice = "員工已停用"), a.flow.page.value); assertNull(a.sessions.accessToken); assertNull(a.staff.notice.value)
    }

    @Test fun `店里换门店可以反悔`() = runTest {
        val a = signedInApp(); a.flow.changeStore(); assertEquals(PadPage.Stores(canBack = true), a.flow.page.value)
        a.flow.backHome(); assertEquals(PadPage.Home, a.flow.page.value)
    }

    /** 后台刚发现失效，手上那一下才到：都要留在登入页，提示也还在 */
    private fun lateAfterExpiry(page: SessionFlow.() -> Unit, late: SessionFlow.() -> Unit) = runTest {
        val a = signedInApp(); a.flow.page(); runCurrent()
        a.accounts.signOut(); a.flow.toLogin(EndReason.Expired); a.flow.late(); runCurrent()
        assertEquals(PadPage.Login(expired = true), a.flow.page.value); assertNull(a.staff.current.value)
    }

    @Test fun `收款途中失效会记着，去忘记密码再回来还在，登进去才拿掉`() = runTest {
        val a = signedInApp(); a.accounts.signOut(); a.flow.toLogin(EndReason.Expired, duringWrite = true)
        val told = PadPage.Login(expired = true, inWrite = true); assertEquals(told, a.flow.page.value)
        a.flow.forgot(); a.flow.login("0912000111"); assertEquals(told.copy(prefill = "0912000111"), a.flow.page.value)
        a.flow.signedIn(account); runCurrent(); a.flow.login(); assertEquals(PadPage.Login(), a.flow.page.value)
    }

    @Test fun `登入失效的同时按了换门店，留在登入页`() = lateAfterExpiry({}) { changeStore() }

    @Test fun `登入失效的同时按了换人，留在登入页`() = lateAfterExpiry({}) { switchStaff() }

    @Test fun `登入失效的同时选好了店，留在登入页`() = lateAfterExpiry({ changeStore() }) { entered(StoreAccess("S1", "店", "店長", "OWNER")) }

    @Test fun `恢复连线已经登出，晚到的 PIN 通过不会进店`() = runTest {
        val a = signedInApp(pin = true); a.perms.select("0912000111", "S1"); a.perms.refresh(); network.set(false); runCurrent()
        a.flow.switchStaff(); runCurrent(); network.set(true); runCurrent(); a.flow.staffPassed()
        assertEquals(PadPage.Login(), a.flow.page.value)
    }

    @Test fun `店名用选店时看到的，重开还在，别家店不沿用`() = runTest {
        val a = signedInApp(); a.perms.run { select("U1", "S1"); refresh() }; assertEquals(StoreNow("S1", "店"), a.title.now.first())
        val again = App(this); again.perms.run { select("U1", "S1"); refresh() }; assertEquals("重开应用", StoreNow("S1", "店"), again.title.now.first { it?.name != null })
        again.perms.run { select("U1", "S2"); refresh() }; assertEquals(StoreNow("S2", null), again.title.now.first { it?.no == "S2" })
    }
}
