package com.pockethub.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.ui.theme.LocalDarkTheme
import com.pockethub.ui.theme.LocalReduceMotion
import com.pockethub.ui.theme.LocalStyleTokens
import com.pockethub.ui.theme.PhEasing
import kotlin.math.roundToInt

/** The three accent stops of the active style. */
@Composable
fun spectrumStops(): List<Color> {
    val t = LocalStyleTokens.current
    return listOf(t.accentA, t.accentB, t.accentC)
}

@Composable
fun spectrumGradient(): Brush = Brush.linearGradient(spectrumStops())

/**
 * Living aurora backdrop. Three slow radial light pools drift behind every
 * screen; the palette comes from the active style, so switching styles also
 * re-lights the whole app.
 */
@Composable
fun SpectrumBackdrop(modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val stops = spectrumStops()
    val reduced = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "aurora")
    val t = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aurora_t",
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val drift = if (reduced) 0.5f else t.value
        val baseAlpha = if (dark) 0.34f else 0.24f
        // Top-left violet pool.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(stops[0].copy(alpha = baseAlpha), Color.Transparent),
                center = Offset(w * (0.12f + 0.10f * drift), h * 0.08f),
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = Offset(w * (0.12f + 0.10f * drift), h * 0.08f),
        )
        // Right-side cyan pool.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(stops[1].copy(alpha = baseAlpha * 0.9f), Color.Transparent),
                center = Offset(w * (1.02f - 0.12f * drift), h * 0.42f),
                radius = w * 0.72f,
            ),
            radius = w * 0.72f,
            center = Offset(w * (1.02f - 0.12f * drift), h * 0.42f),
        )
        // Bottom pink pool.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(stops[2].copy(alpha = baseAlpha * 0.7f), Color.Transparent),
                center = Offset(w * (0.35f + 0.2f * drift), h * 1.02f),
                radius = w * 0.78f,
            ),
            radius = w * 0.78f,
            center = Offset(w * (0.35f + 0.2f * drift), h * 1.02f),
        )
    }
}

/**
 * Compact gradient button used for primary actions. Pill shape, soft coloured
 * glow and a springy press.
 */
@Composable
fun SpectrumButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 480f),
        label = "spectrum_btn_scale",
    )
    val alpha = if (enabled) 1f else 0.45f
    val stops = spectrumStops()
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .shadow(
                elevation = if (pressed) 4.dp else 14.dp,
                shape = RoundedCornerShape(50),
                clip = false,
                ambientColor = stops[0].copy(alpha = 0.45f),
                spotColor = stops[1].copy(alpha = 0.35f),
            )
            .clip(RoundedCornerShape(50))
            .background(spectrumGradient())
            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leading?.invoke()
            Text(
                text,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
            )
        }
    }
}

/**
 * Rounded segmented control with a sliding gradient pill. The indicator
 * animates with a spring so switching sections feels physical.
 */
@Composable
fun <T> SpectrumSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    icons: (@Composable (T) -> ImageVector?)? = null,
    itemHeight: Dp = 44.dp,
    compact: Boolean = false,
) {
    if (options.isEmpty()) return
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val view = LocalView.current
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val indicatorFraction = remember { androidx.compose.animation.core.Animatable(selectedIndex.toFloat()) }
        LaunchedEffect(selectedIndex) {
            indicatorFraction.animateTo(
                selectedIndex.toFloat(),
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
            )
        }
        Box(
            Modifier
                .width(segmentWidth)
                .height(itemHeight)
                .graphicsLayer {
                    translationX = segmentWidth.toPx() * indicatorFraction.value
                }
                .clip(RoundedCornerShape(50))
                .background(spectrumGradient()),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            options.forEach { option ->
                val isSelected = option == selected
                val tint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "segmented_tint",
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(itemHeight)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!isSelected) {
                                Haptics.tick(view)
                                onSelect(option)
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = icons?.invoke(option)
                    if (icon != null && !compact) {
                        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        label(option),
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                        color = tint,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Custom top app bar: transparent, no divider, large breathing room. Existing
 * screens import this as `TopAppBar` so every screen updates at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpectrumTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors? = null,
) {
    val contentColor = colors?.titleContentColor ?: LocalContentColor.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides contentColor,
    ) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 62.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (navigationIcon != null) {
            Box(Modifier.padding(start = 4.dp), contentAlignment = Alignment.Center) {
                navigationIcon()
            }
        }
        Box(
            Modifier
                .weight(1f)
                .padding(start = if (navigationIcon == null) 0.dp else 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            title()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions,
        )
    }
    }
}

/** Small gradient dot that pulses — used for live / unread states. */
@Composable
fun PulseDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    val reduced = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "pulse_dot")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_dot_a",
    )
    val a = if (reduced) 1f else pulse
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = 0.85f + 0.15f * a
                scaleY = 0.85f + 0.15f * a
                alpha = 0.6f + 0.4f * a
            }
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * Number that animates to its new value and slides in when it first appears.
 * Keeps stats feeling alive without any layout thrash.
 */
@Composable
fun AnimatedCount(
    value: Int,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val reduced = LocalReduceMotion.current
    val anim = androidx.compose.animation.core.Animatable(if (reduced) value.toFloat() else 0f)
    LaunchedEffect(value) {
        if (reduced) {
            anim.snapTo(value.toFloat())
        } else {
            anim.animateTo(
                value.toFloat(),
                animationSpec = tween(900, easing = PhEasing.Emphasized),
            )
        }
    }
    Text(
        text = anim.value.roundToInt().let { if (it >= 10000) "${it / 1000}k" else it.toString() },
        style = style,
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = modifier,
    )
}

/**
 * Glass surface used by the floating bottom navigation and small overlays.
 */
@Composable
fun spectrumGlassModifier(shape: androidx.compose.ui.graphics.Shape, dark: Boolean = LocalDarkTheme.current): Modifier {
    val tint = if (dark) Color(0xFF151833) else Color.White
    return Modifier
        .clip(shape)
        .background(tint.copy(alpha = if (dark) 0.86f else 0.86f))
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.22f else 0.9f),
                    Color.White.copy(alpha = if (dark) 0.04f else 0.35f),
                ),
            ),
            shape = shape,
        )
}

/** Branded splash/header mark: a rounded gradient tile with the PocketHub glyph. */
@Composable
fun SpectrumMark(size: Dp = 56.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val stops = spectrumStops()
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier
            .size(size)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = stops[0].copy(alpha = 0.55f),
                spotColor = stops[1].copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(spectrumGradient())
            .border(1.dp, Color.White.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Drop-in replacement for M3 Scaffold: paints the living aurora backdrop behind
 * every screen and keeps the scaffold itself transparent, so pages feel layered
 * instead of boxed in grey. Existing call sites only need the import swapped.
 */
@Composable
fun SpectrumScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    containerColor: Color = Color.Transparent,
    paintBackdrop: Boolean = true,
    contentWindowInsets: androidx.compose.foundation.layout.WindowInsets = androidx.compose.foundation.layout.WindowInsets.navigationBars,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    // When embedded in a parent shell that already paints the aurora
    // (paintBackdrop=false) the scaffold must stay transparent, otherwise its
    // opaque background would cover the parent's backdrop.
    Box(
        modifier.fillMaxSize().background(
            when {
                paintBackdrop -> MaterialTheme.colorScheme.background
                containerColor == Color.Transparent -> Color.Transparent
                else -> containerColor
            }
        )
    ) {
        if (paintBackdrop && containerColor == Color.Transparent) {
            SpectrumBackdrop()
        } else if (containerColor != Color.Transparent) {
            Box(Modifier.fillMaxSize().background(containerColor))
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalContentColor provides if (containerColor == Color.Transparent) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ) {
            androidx.compose.material3.Scaffold(
                containerColor = Color.Transparent,
                topBar = topBar,
                bottomBar = bottomBar,
                snackbarHost = snackbarHost,
                floatingActionButton = floatingActionButton,
                contentWindowInsets = contentWindowInsets,
                content = content,
            )
        }
    }
}

/** Pill chip with a gradient fill when selected and a spring press. */
@Composable
fun SpectrumChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f),
        label = "chip_scale",
    )
    val view = LocalView.current
    val dark = LocalDarkTheme.current
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) spectrumGradient()
                else Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (dark) 0.75f else 0.9f),
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (dark) 0.55f else 0.8f),
                    )
                )
            )
            .border(
                1.dp,
                if (selected) Color.White.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(50),
            )
            .clickable(interactionSource = interaction, indication = null) {
                Haptics.tick(view)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Gradient circular FAB with a soft coloured glow and springy press. */
@Composable
fun SpectrumFab(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 480f),
        label = "fab_scale",
    )
    val stops = spectrumStops()
    Box(
        modifier
            .size(60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 6.dp else 16.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = stops[0],
                spotColor = stops[1],
            )
            .clip(CircleShape)
            .background(spectrumGradient())
            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** Bento-style quick action tile with a coloured icon plate and spring press. */
@Composable
fun QuickTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 520f),
        label = "tile_scale",
    )
    val view = LocalView.current
    val dark = LocalDarkTheme.current
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (dark) 0.22f else 0.14f),
                        accent.copy(alpha = if (dark) 0.08f else 0.04f),
                    )
                )
            )
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaction, indication = null) {
                Haptics.tick(view)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.65f)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** Rounded gradient progress bar; pass `progress = null` for indeterminate. */
@Composable
fun SpectrumProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val stops = spectrumStops()
    val reduced = LocalReduceMotion.current
    val transition = rememberInfiniteTransition(label = "progress")
    val shimmer = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "progress_shimmer",
    )
    BoxWithConstraints(
        modifier
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)),
    ) {
        val trackWidth = maxWidth
        if (progress != null) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(stops)),
            )
        } else if (!reduced) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(trackWidth * 0.42f)
                    .graphicsLayer {
                        translationX = trackWidth.toPx() * (shimmer.value * 1.42f - 0.42f)
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(stops)),
            )
        } else {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.42f)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(stops)),
            )
        }
    }
}
