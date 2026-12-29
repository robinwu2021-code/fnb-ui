package ai.neargo.pos.fnb.ui.shift

import androidx.compose.runtime.saveable.Saver

/**
 * 点到一半的张数与差异原因，还没按「確認點鈔」。放在班次页外面并跟着画面存：先回首页再回来、画面重建都还在。
 * 交班成功就清掉。
 */
class CountDraft(val pieces: MutableMap<Int, Int> = mutableMapOf(), var reason: String? = null) {
    fun clear() { pieces.clear(); reason = null }

    companion object {
        val Saver = Saver<CountDraft, ArrayList<Any>>(
            save = { d -> ArrayList<Any>().apply { add(d.reason.orEmpty()); d.pieces.forEach { (denom, n) -> add(denom); add(n) } } },
            restore = { l -> CountDraft(l.drop(1).chunked(2).associateTo(mutableMapOf()) { (denom, n) -> denom as Int to n as Int }, (l[0] as String).ifEmpty { null }) },
        )
    }
}
