package com.pockethub.ui.curated

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.PlayfairFamily

/**
 * Typography primitives for both curated styles. Editorial moments bypass the
 * Material type scale on purpose; readability-critical body text stays on it.
 */

/** Ink & Stone display — Lexend extra-bold, tight tracking. */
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
 * Jewel headline — italic serif lead-in, one upright coloured payload word,
 * optional italic tail. Reference: "Find your next *gem*".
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
        withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = color)) { append(lead) }
        withStyle(SpanStyle(fontStyle = FontStyle.Normal, fontWeight = FontWeight.SemiBold, color = payloadColor)) { append(payload) }
        if (tail.isNotEmpty()) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium, color = color)) { append(tail) }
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
    Row(modifier, verticalAlignment = Alignment.Bottom) {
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
        Spacer(Modifier.width(4.dp))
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

/** Monospace micro-label used for counts, ranks and meta rows. */
@Composable
fun MonoLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Int = 11,
    weight: FontWeight = FontWeight.Medium,
    tracking: Float = 0.4f,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            fontFamily = MonoFamily,
            fontSize = size.sp,
            lineHeight = (size * 1.35f).sp,
            letterSpacing = tracking.sp,
            fontWeight = weight,
            color = color,
            fontFeatureSettings = "tnum",
        ),
    )
}
