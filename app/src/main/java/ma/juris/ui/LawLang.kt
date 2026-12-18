package ma.juris.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * لغة عرض كل قانون (عربية أو فرنسية). تُحفظ لكل قانون على حدة وتُشارَك بين قائمة المواد وشاشة القراءة،
 * فإذا اختار المستخدم الفرنسية في القائمة فُتحت المادة بالفرنسية أيضاً.
 */
object LawLang {
    private val map = mutableStateMapOf<String, Boolean>()
    private var loaded = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("law_lang", Context.MODE_PRIVATE)

    fun ensure(ctx: Context) {
        if (loaded) return
        prefs(ctx).all.forEach { (k, v) -> if (v is Boolean) map[k] = v }
        loaded = true
    }

    fun isFrench(lawId: String): Boolean = map[lawId] == true

    fun set(ctx: Context, lawId: String, fr: Boolean) {
        map[lawId] = fr
        prefs(ctx).edit().putBoolean(lawId, fr).apply()
    }
}

/** عنوان المادة بالفرنسية: «Article 12»؛ والأقسام غير الرقمية تُعرض باسمها. */
fun articleTitleFr(number: String): String =
    if (number.firstOrNull()?.isDigit() == true) "Article $number" else number

/** مبدّل اللغة «العربية | Français»؛ يبقى ترتيبه ثابتاً (العربية يميناً) مهما كان اتجاه الشاشة. */
@Composable
fun LangToggle(french: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val cs = MaterialTheme.colorScheme
        Row(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(cs.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(false to "العربية", true to "Français").forEach { (isFr, label) ->
                val sel = french == isFr
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) cs.primary else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { if (!sel) onChange(isFr) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) cs.onPrimary else cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
