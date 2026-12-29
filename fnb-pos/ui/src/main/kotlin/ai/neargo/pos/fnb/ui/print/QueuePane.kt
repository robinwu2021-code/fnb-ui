package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.ui.LabelPaper
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.Stat
import ai.neargo.pos.core.designsystem.components.StatStrip
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextAction
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingActions
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.printing.JobStatus
import ai.neargo.pos.core.printing.LabelDoc
import ai.neargo.pos.core.printing.QueueJob
import ai.neargo.pos.core.printing.SlipDoc
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.ReceiptPaper
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.core.ui.previewLines
import ai.neargo.pos.core.ui.printTitle
import ai.neargo.pos.core.ui.printWord
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch

/** 一行上能做的事 */
private class JobActs(val open: (QueueJob) -> Unit, val retry: (QueueJob) -> Unit, val delete: (QueueJob) -> Unit)

/** K05：没印成的能重印；结果不明的只能核对，回答之前不会自己再印 */
@Composable
internal fun QueuePane(c: PrinterController) {
    val ui by c.ui.collectAsState()
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var openId by remember { mutableStateOf<String?>(null) }
    var retrying by remember { mutableStateOf(false) }
    val acts = JobActs({ openId = it.id }, { j -> scope.launch { c.retry(j.id)?.let(notify) } }, { j -> c.delete(j.id)?.let(notify) })
    PaneColumn(Modifier.fillMaxSize()) {
        StatStrip(listOf(
            Stat(JobStatus.Waiting.word, "${ui.waiting}"), Stat(stringResource(PosR.string.prw_j_fail), "${ui.failed}", if (ui.failed > 0) Tone.Bad else Tone.Neutral),
            Stat(stringResource(PosR.string.prw_j_unknown), "${ui.unsure}", if (ui.unsure > 0) Tone.Warn else Tone.Neutral),
        ))
        if (ui.failed + ui.waiting > 0) PosButton(stringResource(PosR.string.prt_retry_all), {
            retrying = true; scope.launch { try { notify(c.retryAll()) } finally { retrying = false } }
        }, Modifier.fillMaxWidth(), icon = "refresh", loading = retrying)
        if (ui.jobs.isEmpty()) EmptyState(stringResource(PosR.string.prt_q_empty), icon = "print")
        else PosCard(padding = CardPadding.List) { ui.jobs.forEachIndexed { i, j -> JobRow(j, i < ui.jobs.lastIndex, acts) } }
        // 脚手架那句「保留 7 天」要等队列落库（05 的 D1）才成立
        PosText(stringResource(R.string.fnb_queue_memory), TextRole.Caption, Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
    val job = ui.jobs.firstOrNull { it.id == openId } ?: return
    val close = { openId = null }
    when (job.status) {
        is JobStatus.Unknown -> CheckSheet(job, c, close)
        is JobStatus.Done -> SlipSheet(job, c, close)
        else -> Unit
    }
}

private fun JobStatus.tone() = when (this) {
    is JobStatus.Done -> Tone.Ok
    is JobStatus.Failed -> Tone.Bad
    JobStatus.Printing -> Tone.Neutral
    JobStatus.Waiting, is JobStatus.Unknown -> Tone.Warn
}

private fun QueueJob.line() = listOf(time, printWord(printerName)).filter { it.isNotBlank() }.joinToString(" · ")

@Composable
private fun JobRow(j: QueueJob, divider: Boolean, acts: JobActs) {
    val s = j.status
    val check = TextAction(stringResource(PosR.string.prt_check)) { acts.open(j) }
    val redo = listOf(TextAction(stringResource(PosR.string.prt_reprint)) { acts.retry(j) }, TextAction(stringResource(PosR.string.sale_delete), icon = "x") { acts.delete(j) })
    PosListItem(
        printTitle(j.title), subtitle = j.line(), icon = j.doc.kind.icon, divider = divider, hint = (s as? JobStatus.Failed)?.let { printWord(it.reason) }, hintTone = Tone.Bad,
        onClick = if (s is JobStatus.Done || s is JobStatus.Unknown) ({ acts.open(j) }) else null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrailingTags(listOf(TagSpec(s.word, s.tone())))
                if (s is JobStatus.Unknown) TrailingActions(listOf(check)) else if (s is JobStatus.Failed || s == JobStatus.Waiting) TrailingActions(redo)
            }
        },
    )
}

/** 送到一半断了：先去看出纸口再回答 */
@Composable
private fun CheckSheet(j: QueueJob, c: PrinterController, onClose: () -> Unit) {
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var busy by remember { mutableStateOf(false) }
    PosSheet(onClose, title = stringResource(PosR.string.pa_x_did_print)) {
        PosText("${printTitle(j.title)} · ${j.line()}", TextRole.Body)
        PosText(stringResource(PosR.string.prt_check_body), TextRole.Caption)
        PosButton(stringResource(PosR.string.pa_x_yes), { c.confirmPrinted(j.id)?.let(notify); onClose() }, Modifier.fillMaxWidth(), enabled = !busy)
        PosButton(stringResource(PosR.string.pa_x_no), {
            busy = true; scope.launch { c.printAgain(j.id)?.let(notify); onClose() }
        }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, loading = busy)
    }
}

/** 印过的看纸样，可以再印一张 */
@Composable
private fun SlipSheet(j: QueueJob, c: PrinterController, onClose: () -> Unit) {
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var busy by remember { mutableStateOf(false) }
    PosSheet(onClose, title = printTitle(j.title)) {
        when (val d = j.doc) {
            is SlipDoc -> ReceiptPaper(remember(d) { d.previewLines() })
            is LabelDoc -> d.labels.firstOrNull()?.let { LabelPaper(it.label.name, it.label.price, it.label.barcode, memberPrice = it.label.memberPrice) }
        }
        PosButton(stringResource(PosR.string.prt_again), { busy = true; scope.launch { c.reprint(j.id)?.let(notify); onClose() } }, Modifier.fillMaxWidth(), loading = busy)
    }
}
