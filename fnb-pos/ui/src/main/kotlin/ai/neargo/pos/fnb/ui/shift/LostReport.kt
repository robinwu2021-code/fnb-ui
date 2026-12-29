package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.feature.shift.Shift
import ai.neargo.pos.feature.shift.ShiftCloser
import ai.neargo.pos.feature.shift.ShiftLedger
import ai.neargo.pos.feature.shift.buildShiftReport

/**
 * 服务端交成了、本机没收到回应（断线，或途中登入失效，旧会话的回应会被丢掉）：再送一次同一班，
 * 已交的班服务端只回原来的结果，不会改数字；用它把报表补回来。只在对过账、确定这一班已经不在当班中才叫。
 * 栏位照脚手架 [ShiftCloser] 交成时的写法。回有没有补到。
 */
internal suspend fun ShiftLedger.recoverReport(s: Shift, closer: ShiftCloser): Boolean {
    // 还没有服务端班次号的旧班，再送会当成要上传
    if (s.shiftNo == null) return false
    val count = count(s.id)
    val c = (closeShift(s, count) as? AppResult.Ok)?.value ?: return false
    val report = buildShiftReport(s, null, emptyList(), count, batch(s.id), c.closedAtMs).copy(
        floatYuan = c.floatYuan, cashIncomeYuan = c.cash.income.yuan, cashInOutYuan = c.cash.inOut.yuan, countedYuan = c.countedYuan, countReason = c.reason,
        documentNo = c.shiftNo, shiftNo = c.shiftNo, legacyRejected = s.legacyRejected, reviewNote = closer.notes.of(s.id),
    ).withMoney(c.money)
    recordClosed(report)
    return true
}
