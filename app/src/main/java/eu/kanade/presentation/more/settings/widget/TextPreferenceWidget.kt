package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.PreviewLightDark
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import tachiyomi.presentation.core.util.secondaryItemAlpha

@Composable
fun TextPreferenceWidget(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = if (tachiyomi.presentation.core.components.LocalMugiLook.current) eu.kanade.presentation.components.MugiScreenColors.Ivory else MaterialTheme.colorScheme.primary,
    widget: @Composable (() -> Unit)? = null,
    onPreferenceClick: (() -> Unit)? = null,
) {
    val look = eu.kanade.presentation.more.settings.LocalMugiRow.current
    if (look != null) {
        // what you picked stands on the right; a long answer goes under the name
        val short = look.choice && widget == null && subtitle != null && subtitle.length <= 18 && '\n' !in subtitle
        BasePreferenceWidget(
            modifier = modifier, title = title,
            subcomponent = if (!short && !subtitle.isNullOrBlank()) {
                {
                    Text(
                        subtitle,
                        // a long line explains; a short one is what you picked
                        color = if (look.choice && subtitle.length <= 34) eu.kanade.presentation.components.MugiScreenColors.Accent else eu.kanade.presentation.components.MugiScreenColors.Secondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 10,
                    )
                }
            } else {
                null
            },
            onClick = onPreferenceClick,
            widget = widget ?: if (onPreferenceClick != null) {
                {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (short) {
                            Text(
                                subtitle.orEmpty(), color = eu.kanade.presentation.components.MugiScreenColors.Accent, maxLines = 1,
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = PrefsVerticalPadding / 8),
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = eu.kanade.presentation.components.MugiScreenColors.Arrow)
                    }
                }
            } else {
                null
            },
        )
        return
    }
    BasePreferenceWidget(
        modifier = modifier,
        title = title,
        subcomponent = if (!subtitle.isNullOrBlank()) {
            {
                Text(
                    text = subtitle,
                    modifier = Modifier
                        .padding(horizontal = PrefsHorizontalPadding)
                        .secondaryItemAlpha(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 10,
                )
            }
        } else {
            null
        },
        icon = if (icon != null) {
            {
                Icon(
                    imageVector = icon,
                    tint = iconTint,
                    contentDescription = null,
                )
            }
        } else {
            null
        },
        onClick = onPreferenceClick,
        widget = widget,
    )
}

@PreviewLightDark
@Composable
private fun TextPreferenceWidgetPreview() {
    TachiyomiPreviewTheme {
        Surface {
            Column {
                TextPreferenceWidget(
                    title = "Text preference with icon",
                    subtitle = "Text preference summary",
                    icon = Icons.Filled.Preview,
                    onPreferenceClick = {},
                )
                TextPreferenceWidget(
                    title = "Text preference",
                    subtitle = "Text preference summary",
                    onPreferenceClick = {},
                )
            }
        }
    }
}
