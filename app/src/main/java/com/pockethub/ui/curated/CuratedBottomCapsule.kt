package com.pockethub.ui.curated

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.theme.Motion
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.StyleLook

/**
 * Floating bottom capsule shared by both curated styles.
 *
 * Motion: the active indicator is a single capsule that slides on a tuned
 * spring (Jewel: response 0.30 / ζ 0.72) — the morphing-search-filter-pill
 * reference — while each icon pops on the star-rating micro-pop spring.
 * The selected item widens to show its label, the others stay glyph-only.
 */
@Composable
fun CuratedBottomCapsule(
    items: List<CuratedTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    look: StyleLook,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec is StyleSpec.JewelSerifNight
    val view = LocalView.current
    val capsule = if (jewel) Color(0xFF181818) else pal.inverted
    val inner = Color(0xFF2C2C2C)
    val idle = if (jewel) Color(0xFFA1A1A6) else Color.White.copy(alpha = 0.55f)
    val active = Color.White

    Box(
        modifier
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = 18.dp,
                shape = RoundedCornerShape(29.dp),
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.45f),
            )
            .clip(RoundedCornerShape(29.dp))
            .background(capsule)
            .then(
                if (jewel) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(29.dp))
                } else Modifier
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp).padding(6.dp)) {
            val count = items.size.coerceAtLeast(1)
            val slotWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = Motion.CapsuleDp,
                label = "capsule_indicator",
            )
            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .height(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(inner),
            )
            Row(Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val pop by animateFloatAsState(
                        targetValue = if (selected) 1f else 0.92f,
                        animationSpec = Motion.Pop,
                        label = "capsule_icon_pop",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) active else idle,
                        animationSpec = tween(180),
                        label = "capsule_tint",
                    )
                    Box(
                        Modifier
                            .width(slotWidth)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!selected) Haptics.tick(view)
                                    onSelect(index)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = pop
                                        scaleY = pop
                                    },
                            )
                            AnimatedVisibility(visible = selected, enter = fadeIn(tween(160)), exit = fadeOut(tween(90))) {
                                Text(
                                    text = item.label,
                                    modifier = Modifier.padding(start = 6.dp),
                                    maxLines = 1,
                                    style = TextStyle(
                                        fontFamily = if (jewel) FontFamily.Serif else FontFamily.SansSerif,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tint,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One bottom-bar destination. */
data class CuratedTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)
