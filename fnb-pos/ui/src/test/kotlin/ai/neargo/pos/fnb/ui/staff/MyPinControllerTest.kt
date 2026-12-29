package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.feature.auth.lock.FakeStaffPosPinApi
import ai.neargo.pos.feature.auth.lock.StaffPosPinApi
import ai.neargo.pos.feature.auth.staff.FakeStaffRosterSource
import ai.neargo.pos.core.auth.PinPolicy
import ai.neargo.pos.core.common.SystemTimeSource
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.auth.staff.StaffSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MyPinControllerTest {
    private var saved = 0
    private fun TestScope.controller(api: StaffPosPinApi) = MyPinController(api, StaffSession(), StaffDirectory(FakeStaffRosterSource(), PinPolicy(SystemTimeSource)), this) { saved++ }.also { it.load(); runCurrent() }
    private fun MyPinController.type(new: String, again: String = new, old: String = "") { editOld(old); editNew(new); editAgain(again) }

    @Test fun `第一次设定不用原 PIN，存好就清空`() = runTest {
        val c = controller(FakeStaffPosPinApi(pin = null)); c.type("5279"); assertTrue(c.ui.value.canSave)
        c.save(); runCurrent()
        assertEquals(1, saved); assertEquals("", c.ui.value.new); assertEquals(true, c.ui.value.status?.configured); assertNull(c.ui.value.error)
    }

    @Test fun `两次不同或太简单先挡下，不送出`() = runTest {
        val c = controller(FakeStaffPosPinApi(pin = null))
        c.type("5279", "5270"); c.save(); runCurrent(); assertNotNull(c.ui.value.error)
        c.type("1111"); c.save(); runCurrent(); assertNotNull(c.ui.value.error); assertEquals(0, saved)
    }

    @Test fun `原 PIN 错了说明原因，并要求重新输入`() = runTest {
        val c = controller(FakeStaffPosPinApi(pin = "8246")); c.type("5279"); assertFalse("还没填原 PIN", c.ui.value.canSave)
        c.type("5279", old = "0001"); c.save(); runCurrent()
        assertNotNull(c.ui.value.error); assertEquals("", c.ui.value.old); assertEquals(0, saved)
    }

    @Test fun `关掉之后不能填`() = runTest {
        val c = controller(FakeStaffPosPinApi(pin = null)); assertTrue(c.ui.value.editable)
        c.setEnabled(false); runCurrent(); assertFalse(c.ui.value.editable)
    }
}
