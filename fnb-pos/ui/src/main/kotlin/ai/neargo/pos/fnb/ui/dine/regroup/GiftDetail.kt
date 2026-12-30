package ai.neargo.pos.fnb.ui.dine.regroup

import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.feature.dine.GiftRecord
import ai.neargo.pos.feature.dine.GiftRules
import ai.neargo.pos.feature.dine.R as DineR
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.ZoneId

/** 一笔赠送的明细：送几份、免了多少、谁送的、谁授权的、撤销了没有。桌单和贈菜紀錄共用 */
@Composable
internal fun GiftDetail(g: GiftRecord, zone: ZoneId, money: (Long, String) -> String) {
    val noName = stringResource(DineR.string.dine_record_no_name)
    fun who(name: String?, at: Instant?) = listOfNotNull(name?.ifEmpty { noName }, at?.let { GiftRules.time(it, zone) }).joinToString(" · ")
    KeyValue(stringResource(DineR.string.dine_gift_qty), stringResource(DineR.string.dine_gift_portions, GiftRules.plain(g.qty)))
    KeyValue(stringResource(DineR.string.dine_gift_waived), money(g.minor, g.currency), num = true)
    if (g.reason.isNotBlank()) KeyValue(stringResource(DineR.string.dine_gift_why), g.reason)
    KeyValue(stringResource(if (g.by != null) DineR.string.dine_gift_by else DineR.string.dine_gift_at), who(g.by, g.at))
    if (g.approved) KeyValue(stringResource(DineR.string.dine_gift_approver), g.approver?.ifEmpty { noName } ?: stringResource(DineR.string.dine_gift_approved))
    g.costMinor?.let { KeyValue(stringResource(DineR.string.dine_gift_cost), money(it, g.costCurrency ?: g.currency), num = true) }
    val r = g.revoked ?: return
    KeyValue(stringResource(DineR.string.dine_gift_revoked_by), who(r.by, r.at), topBorder = true)
    r.approver?.let { KeyValue(stringResource(DineR.string.dine_gift_approver), it.ifEmpty { noName }) }
    r.reason?.let { KeyValue(stringResource(DineR.string.dine_gift_revoke_why), it) }
}
