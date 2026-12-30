package com.pockethub.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pockethub.R
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex

/** The site's language dropdown: 16 fixed options, most common first. */
internal val TRENDSHIFT_LANGUAGES = listOf(
    "JavaScript", "TypeScript", "Go", "PHP", "Java", "C#", "Python", "Ruby",
    "Rust", "C", "C++", "Dart", "Swift", "Kotlin", "Zig", // + "All languages" = 16 options as on the site
)

/**
 * Language picker as the site's combobox: "All languages" on top, then the
 * 15 fixed languages with colour swatches in a plain list. No search —
 * the list is short enough to scan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrendshiftLanguageSheet(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = com.pockethub.ui.theme.currentStyleLook()?.let { com.pockethub.ui.curated.curatedSheetColor(it) } ?: ModalBottomSheetDefaults.ContainerColor,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text(stringResource(R.string.ts_language_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            LanguageRow(
                label = stringResource(R.string.ts_language_all),
                selected = current.isBlank(),
                swatch = null,
                onClick = { onPick("") },
            )
            TRENDSHIFT_LANGUAGES.forEach { lang ->
                LanguageRow(
                    label = lang,
                    selected = current == lang,
                    swatch = parseColorHex(languageColorHex(lang)),
                    onClick = { onPick(lang) },
                )
            }
        }
    }
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    swatch: Color?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp)) {
            if (swatch != null) Box(Modifier.fillMaxWidth().height(10.dp).background(swatch, RoundedCornerShape(50)))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

