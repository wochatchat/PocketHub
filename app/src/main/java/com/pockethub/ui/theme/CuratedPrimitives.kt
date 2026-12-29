package com.pockethub.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Typography + layout primitives shared by both curated styles.
 *
 * Editorial moments (hero headings, metric numerals, eyebrow labels) bypass the
 * Material type scale on purpose: Ink & Stone speaks with a heavy grotesk and
 * tabular numerals, Jewel Serif Night with italic serif lead-ins and a coloured
 * payload word. Readability-critical body text stays on MaterialTheme.
 */

/** Ink & Stone display — Lexend 800, tight tracking. */
@Composable
fun InkDisplay(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Int = 34,
    maxLines: Int = 3,
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = LexendFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = size.sp,
            lineHeight = (size * 1.08f).sp,
            letterSpacing = (-0.9).sp,
            color = color,
        ),
        maxLines = maxLines,
    )
}

/**
 * Jewel headline — italic serif lead-in followed by one upright, coloured
 * payload word (reference: "Find your next *gem*"). [payload] is rendered
 * upright at [payloadColor]; [tail] is plain upright continuation.
 */
@Composable
fun JewelHeadline(
    lead: String,
    payload: String,
    payloadColor: Color,
    color: Color,
    modifier: Modifier = Modifier,
    tail: String = "",
    size: Int = 30,
    maxLines: Int = 4,
) {
    val text: AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = color)) {
            append(lead)
        }
        withStyle(SpanStyle(fontStyle = FontStyle.Normal, fontWeight = FontWeight.SemiBold, color = payloadColor)) {
            append(payload)
        }
        if (tail.isNotEmpty()) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = color)) {
                append(tail)
            }
        }
    }
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = PlayfairFamily,
            fontSize = size.sp,
            lineHeight = (size * 1.18f).sp,
            letterSpacing = (-0.4).sp,
        ),
        maxLines = maxLines,
    )
}

/** Small uppercase eyebrow label. */
@Composable
fun Eyebrow(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    family: FontFamily = LexendFamily,
    tracking: Float = 1.2f,
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = tracking.sp,
            color = color,
        ),
        maxLines = 1,
    )
}

/** Tabular grotesk numeral pair: big number + small unit ("212" + "of 348"). */
@Composable
fun Metric(
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    valueSize: Int = 22,
    unitSize: Int = 12,
    unitColor: Color = color,
) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = value,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = valueSize.sp,
                lineHeight = (valueSize * 1.1f).sp,
                letterSpacing = (-0.3).sp,
                color = color,
                fontFeatureSettings = "tnum",
            ),
        )
        Text(
            text = unit,
            modifier = Modifier.padding(bottom = 2.dp),
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = FontWeight.Medium,
                fontSize = unitSize.sp,
                lineHeight = (unitSize * 1.2f).sp,
                color = unitColor,
            ),
        )
    }
}

/** A filled disc with a single icon (Ink glyph language). */
@Composable
fun DiscIcon(
    disc: Color,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(disc),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Section header. Ink: bold grotesk title. Jewel: uppercase eyebrow. */
@Composable
fun SectionTitle(
    text: String,
    specs: StyleSpecs,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val jewel = specs.palette.canvas == Color(0xFF000000)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (jewel) {
            Eyebrow(text, specs.palette.ink, tracking = 1.4f)
        } else {
            Text(
                text = text,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    letterSpacing = (-0.2).sp,
                    color = specs.palette.ink,
                ),
            )
        }
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Italic serif quote (Jewel) / plain secondary body (Ink). */
@Composable
fun StyleQuoteText(
    text: String,
    specs: StyleSpecs,
    modifier: Modifier = Modifier,
    color: Color = specs.palette.secondary,
    maxLines: Int = 2,
) {
    val jewel = specs.palette.canvas == Color(0xFF000000)
    Text(
        text = text,
        modifier = modifier,
        style = if (jewel) {
            TextStyle(
                fontFamily = PlayfairFamily,
                fontStyle = FontStyle.Italic,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                color = color,
            )
        } else {
            TextStyle(
                fontFamily = LexendFamily,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = color,
            )
        },
        maxLines = maxLines,
    )
}

/** Legend mark row: 8pt mark + caption + count. */
@Composable
fun LegendRow(markColor: Color, label: String, count: String, onColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(markColor))
        Text(
            label,
            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = onColor, fontWeight = FontWeight.Medium),
        )
        Text(
            count,
            style = TextStyle(
                fontFamily = LexendFamily, fontSize = 12.sp,
                color = onColor.copy(alpha = 0.6f), fontFeatureSettings = "tnum",
            ),
        )
    }
}

/** Inline hairline separator sized to the available width. */
@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color) {
    Box(modifier.fillMaxWidth().height(0.5.dp).background(color))
}

/** Muted colour for disabled Ink glyph discs. */
fun disabledInk(specs: StyleSpecs): Color =
    if (specs.palette.canvas == Color(0xFF000000)) specs.palette.tertiary else Color(0xFFA7ABB0)
