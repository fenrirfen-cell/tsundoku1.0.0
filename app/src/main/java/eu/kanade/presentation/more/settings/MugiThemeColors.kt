package eu.kanade.presentation.more.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.components.MugiAccent
import eu.kanade.presentation.components.MugiIslandLook
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** The themes, each in its own color; the whole Read side changes the moment you tap one. */
@Composable
internal fun MugiThemeColors(ui: UiPreferences) {
    val theme by ui.appTheme.collectAsState()
    val context = LocalContext.current
    // Yin & Yang and Monochrome would both be white: one is enough, unless you already have the other
    val themes = remember {
        AppTheme.entries.filter { it.titleRes != null && (it != AppTheme.MONET || android.os.Build.VERSION.SDK_INT >= 31) && (it != AppTheme.MONOCHROME || theme == AppTheme.MONOCHROME) }
    }
    val state = rememberLazyListState((themes.indexOf(theme) - 1).coerceAtLeast(0))
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(themes, key = { it.name }) { t ->
            val on = t == theme
            val color = MugiAccent.of(t, context)
            val shape = RoundedCornerShape(17.dp)
            Column(
                Modifier.width(92.dp).clip(shape).clickable(role = Role.RadioButton) { ui.appTheme.set(t); MugiAccent.use(t, context) }.semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.fillMaxWidth().height(116.dp).clip(shape).background(Color(0xFF0C0C0E)).border(if (on) 2.5.dp else 1.dp, if (on) color else MugiIslandLook.Rim, shape).padding(11.dp)) {
                    Box(Modifier.fillMaxWidth(0.55f).height(11.dp).clip(CircleShape).background(color))
                    repeat(2) { Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(Color(0xFF3A3B40))) }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(17.dp).clip(CircleShape).background(color))
                }
                Text(
                    stringResource(t.titleRes!!), color = if (on) color else Color(0xFFF5F6F8), fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center, minLines = 2, maxLines = 2, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
