package eu.kanade.presentation.category

import android.content.Context
import androidx.compose.runtime.Composable
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

val Category.visualName: String
    @Composable
    get() = when {
        isSystemCategory -> stringResource(MR.strings.label_default)
        else -> mugiDisplayName(name)
    }

fun Category.visualName(context: Context): String =
    when {
        isSystemCategory -> context.stringResource(MR.strings.label_default)
        else -> mugiDisplayName(name)
    }

/**
 * MugiVerse: category names shown with consistent capitalisation ("light novel" -> "Light Novel",
 * "comic" -> "Comic"). Only the first letter of each word is raised; ALL-CAPS names and the rest of
 * each word are kept, and the stored name never changes.
 */
fun mugiDisplayName(name: String): String {
    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) return name
    return name.split(' ').joinToString(" ") { w -> w.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase() else c.toString() } }
}
