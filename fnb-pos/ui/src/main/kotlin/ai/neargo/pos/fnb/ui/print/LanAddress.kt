package ai.neargo.pos.fnb.ui.print

/** 中文键盘会把冒号、句点、数字打成全角，位址里换回半角。送出时才换：边打边换会让输入法丢字 */
internal fun lanAddress(typed: String): String = typed.map { c -> when (c) { '。' -> '.'; in '！'..'～' -> c - 0xFEE0; else -> c } }.joinToString("")
