package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.common.MerchantLoginPhone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.auth.account.localizeAuthText
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

/** 控制器给的是繁体，这里换成界面语言；认不出的原样 */
@Composable
internal fun authWord(text: String?): String? = text?.let { localizeAuthText(LocalContext.current.resources, it) }

/** 手机栏下的「已識別 台灣 +886」 */
@Composable
internal fun regionWord(phone: String): String? {
    val region = MerchantLoginPhone.region(phone) ?: return null
    val name = when (region) {
        MerchantLoginPhone.Region.Taiwan -> PosR.string.region_taiwan
        MerchantLoginPhone.Region.MainlandChina -> PosR.string.region_mainland
        MerchantLoginPhone.Region.UnitedArabEmirates -> PosR.string.region_uae
    }
    return stringResource(PosR.string.login_detected_region, stringResource(name))
}
