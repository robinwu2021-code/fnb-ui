package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.ActionKind
import ai.neargo.pos.core.access.ActionSet
import ai.neargo.pos.core.access.Need
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.common.PermCodes

/** 平板自己的页面：一页里有好几种权限，有一种就能进。单独一件事的都用脚手架登记好的（PrintActions 等） */
object PadActions : ActionSet {
    val Print = PosAction("pad.print", "打印", Need.any(PermCodes.PRINT_DEVICE, PermCodes.PRINT_CONFIG, PermCodes.PRINT_REPRINT, PermCodes.PRINT_READ), ActionKind.Read)
    /** 能补印的人就能核对、重印，不然提示叫人去队列、却进不去 */
    val PrintQueue = PosAction("pad.print.queue", "補印小票", Need.any(PermCodes.PRINT_REPRINT, PermCodes.PRINT_DEVICE, PermCodes.PRINT_CONFIG), ActionKind.Read)

    override val all = listOf(Print, PrintQueue)
}
