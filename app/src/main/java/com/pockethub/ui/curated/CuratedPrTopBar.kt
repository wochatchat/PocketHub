package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec

/**
 * Curated top bar for the pull-request detail screen. The screen body stays
 * the legacy LazyColumn — this only swaps the chrome (back / title / state
 * badge / open-in-browser) so the PR page matches the look of the other
 * curated screens without re-implementing its diff/review plumbing.
 */
@Composable
fun CuratedPrTopBar(
    look: StyleLook,
    title: String,
    number: Int,
    state: String?,
    merged: Boolean,
    onBack: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier
            .fillMaxWidth()
            .background(pal.canvas)
            .statusBarsPadding()
            .padding(horizontal = look.metrics.margin)
            .padding(top = 6.dp, bottom = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CuratedPrCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(10.dp))
            Eyebrow("pull request · #$number", pal.secondary)
            Spacer(Modifier.weight(1f))
            CuratedPrCircleButton(look, Icons.AutoMirrored.Outlined.OpenInNew, "Open in browser", onOpenBrowser)
        }
        Spacer(Modifier.height(if (jewel) 14.dp else 10.dp))
        if (jewel) {
            JewelHeadline(lead = "Pull request ", payload = "#$number", payloadColor = pal.accent, color = pal.ink)
        } else {
            InkDisplay("Pull request", color = pal.ink)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuratedPrStatePill(look, state = state, merged = merged)
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = pal.ink,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CuratedPrCircleButton(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val size = look.metrics.iconButton
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(pal.plate)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedPrStatePill(look: StyleLook, state: String?, merged: Boolean) {
    val pal = look.palette
    val label = when {
        merged -> "merged"
        state == "closed" -> "closed"
        else -> "open"
    }
    val color = when (label) {
        "merged" -> pal.jewels.firstOrNull() ?: pal.accent
        "closed" -> pal.tertiary
        else -> pal.accent
    }
    val shape = RoundedCornerShape(look.shape.pill)
    Box(
        Modifier
            .clip(shape)
            .background(color.copy(alpha = if (look.spec.isDark) 0.28f else 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            label,
            style = TextStyle(
                fontFamily = com.pockethub.ui.theme.MonoFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
                color = color,
            ),
        )
    }
}
