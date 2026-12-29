package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.PosStrings
import ai.neargo.pos.core.hardware.CheckKind
import ai.neargo.pos.core.hardware.CheckLevel
import ai.neargo.pos.core.hardware.CheckResult
import ai.neargo.pos.core.hardware.DeviceProbe
import ai.neargo.pos.core.hardware.DeviceStats
import ai.neargo.pos.core.hardware.PrinterStatus
import ai.neargo.pos.core.hardware.SelfCheckRunner
import ai.neargo.pos.core.hardware.formatBytes
import ai.neargo.pos.core.printing.PrinterConfig
import ai.neargo.pos.core.printing.PrinterRegistry
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.ok
import ai.neargo.pos.feature.printer.troubleHint
import ai.neargo.pos.fnb.ui.R

/** 一项检测；名称分开放，同一种（印表机）可以有好几台 */
class CheckItem(val name: String, val icon: String, val probe: DeviceProbe)

/**
 * 这台平板现在能测的：每台印表机、网路、电量、空间。逐项执行、逾时、汇总用脚手架的 [SelfCheckRunner]；
 * 它自带的探针只有中文，这里换成四种语言。对时、扫描头、副屏、秤还没有可以问的对象，不列出来假装测过（05 清单 D5）。
 */
class DeviceCheck(private val registry: PrinterRegistry, private val net: NetworkStatus, private val stats: DeviceStats) {
    fun items(): List<CheckItem> = printers() + listOf(
        CheckItem(word(R.string.fnb_check_network), "wifi", probe(CheckKind.Network, ::network)),
        CheckItem(word(R.string.fnb_check_battery), "clock", probe(CheckKind.Battery, ::battery)),
        CheckItem(word(R.string.fnb_check_space), "download", probe(CheckKind.Storage, ::space)),
    )

    fun runner(items: List<CheckItem>) = SelfCheckRunner(items.map { it.probe }, stepMs = 150)

    private fun printers() = registry.printers.value.map { p -> CheckItem(printWord(p.name), "print", probe(CheckKind.Printer) { printer(p) }) }
        .ifEmpty { listOf(CheckItem(word(PosR.string.prt_printers), "print", probe(CheckKind.Printer) { CheckResult(CheckLevel.Bad, word(PosR.string.prw_e_none), word(PosR.string.prt_setup)) })) }

    private suspend fun printer(p: PrinterConfig): CheckResult {
        val st = registry.port(p).status()
        return when {
            st == PrinterStatus.Offline -> CheckResult(CheckLevel.Bad, st.word, troubleHint(st))
            !st.ok -> CheckResult(CheckLevel.Warn, st.word, troubleHint(st))
            !p.verified -> CheckResult(CheckLevel.Warn, word(PosR.string.prt_untested), word(PosR.string.prt_test_confirm))
            st == PrinterStatus.Unknown -> CheckResult(CheckLevel.Warn, st.word, word(R.string.fnb_check_try_print))
            else -> CheckResult.ok(st.word)
        }
    }

    private fun network() = if (net.online.value) CheckResult.ok(net.kind.value.word) else CheckResult(CheckLevel.Bad, word(R.string.fnb_check_offline), word(R.string.fnb_check_offline_do))

    private fun battery(): CheckResult {
        val b = stats.battery()
        val text = "${b.percent}%" + word(if (b.charging) PosR.string.dev_pre_charging else PosR.string.dev_pre_not_charging)
        return if (b.percent < LOW_BATTERY && !b.charging) CheckResult(CheckLevel.Warn, text, word(R.string.fnb_check_battery_do)) else CheckResult.ok(text)
    }

    private fun space(): CheckResult {
        val free = stats.freeBytes(); val text = PosStrings.get(R.string.fnb_check_free, "剩餘 %1\$s", formatBytes(free))
        return if (free < LOW_SPACE) CheckResult(CheckLevel.Warn, text, word(PosR.string.dev_pre_space_do)) else CheckResult.ok(text)
    }

    private fun probe(kind: CheckKind, block: suspend () -> CheckResult) = object : DeviceProbe {
        override val kind = kind
        override suspend fun check() = block()
    }

    private fun word(id: Int) = PosStrings.get(id, "")

    private companion object { const val LOW_BATTERY = 20; const val LOW_SPACE = 500L * 1024 * 1024 }
}
