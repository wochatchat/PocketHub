package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.data.model.FeedEvent
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.explore.describeFeedEvent
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues

/**
 * Following-feed card for the curated Explore screens.
 *
 * Ink: a white plate with a mono timestamp row, the actor line and the repo
 * line, mirroring the rest of the Ink plates. Jewel: a jewel-coloured tile
 * (hue cycled by actor login) with serif framing and a hairline footer.
 */
@Composable
internal fun CuratedFeedEventCard(
    ev: FeedEvent,
    index: Int,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val repoName = ev.repo?.name
    val ownerLogin = repoName?.substringBefore('/', "")?.ifEmpty { null }
    val repoShort = repoName?.substringAfter('/', "")?.ifEmpty { null } ?: repoName
    val actorLogin = ev.actor?.displayLogin ?: ev.actor?.login
    val actorAvatar = ev.actor?.avatarUrl

    val (verb, secondary) = describeFeedEvent(ev)

    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val tileColor = if (jewel) pal.jewelAt(index).copy(alpha = 0.24f) else pal.plate
    val border = if (jewel) Modifier else Modifier.border(1.dp, pal.rule, shape)

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin, vertical = 5.dp)
            .clip(shape)
            .background(tileColor)
            .then(border)
            .let { m ->
                if (ownerLogin != null && repoShort != null) {
                    m.clickable { onNavigateToRepo(ownerLogin, repoShort) }
                } else m
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Actor row: avatar + login + verb + timestamp.
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!actorAvatar.isNullOrBlank()) {
                PhAsyncImage(
                    model = actorAvatar,
                    contentDescription = actorLogin,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { ev.actor?.login?.let(onNavigateToUser) },
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = actorLogin ?: "Someone",
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = pal.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { ev.actor?.login?.let(onNavigateToUser) },
            )
            Text(
                text = " $verb",
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontSize = 12.5.sp,
                    color = pal.secondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ev.createdAt?.let { ts ->
                MonoLabel(
                    text = curatedAgo(ts),
                    color = pal.tertiary,
                    size = 10,
                )
            }
        }

        if (repoName != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (jewel) pal.jewelAt(index) else pal.ink),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = repoName,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = pal.ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.sharedElementFor(
                        CuratedSharedKeys.repo(repoName ?: ""), 4.dp,
                    ),
                )
            }
        }

        if (secondary.isNotEmpty()) {
            Text(
                text = secondary,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = pal.secondary,
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (jewel) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(pal.rule))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoLabel("activity", color = pal.tertiary, size = 10, tracking = 0.8f)
                Spacer(Modifier.weight(1f))
                if (repoShort != null) {
                    Text(
                        text = repoShort,
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = pal.secondary,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Pinned-repos strip shown above the feed on both curated Explore looks.
 * Mirrors the legacy section: only rendered while the user has at least one
 * pin, horizontally scrolling compact cards.
 */
@Composable
internal fun CuratedPinnedStrip(
    pinned: List<String>,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
) {
    if (pinned.isEmpty()) return
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Eyebrow("Pinned", if (jewel) pal.accent else pal.secondary, tracking = 1.4f)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(pinned, key = { it }) { slug ->
                val parts = slug.split("/", limit = 2)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(if (jewel) look.shape.tile else 14.dp))
                        .background(if (jewel) pal.jewelAt(slug.hashCode()) else pal.plate)
                        .clickable {
                            if (parts.size == 2) onNavigateToRepo(parts[0], parts[1])
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        slug,
                        color = if (jewel) pal.onInverted else pal.ink,
                        style = TextStyle(
                            fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
