package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec

/**
 * Curated header for the repo file viewer: back circle / owner·repo eyebrow /
 * file name / path mono label / copy circle. Legacy body (markdown, code
 * highlight, image preview) is untouched in FileViewerScreen.
 */
@Composable
fun CuratedFileViewerTopBar(
    look: StyleLook,
    owner: String,
    repo: String,
    path: String,
    hasContent: Boolean,
    onBack: () -> Unit,
    onCopy: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth().background(pal.canvas).statusBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = look.metrics.margin)
                .padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CuratedFileViewerCircle(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Eyebrow("$owner/$repo", pal.tertiary)
                Spacer(Modifier.height(2.dp))
                Text(
                    path.substringAfterLast('/'),
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = pal.ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                MonoLabel(path, pal.tertiary, size = 10, maxLines = 1)
            }
            if (hasContent) {
                Spacer(Modifier.size(8.dp))
                CuratedFileViewerCircle(look, Icons.Outlined.ContentCopy, stringResource(R.string.action_copy), onCopy)
            }
        }
        Hairline(color = pal.rule)
    }
}

@Composable
private fun CuratedFileViewerCircle(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val size = look.shape.iconButton
    androidx.compose.foundation.layout.Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}
