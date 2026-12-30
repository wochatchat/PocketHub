package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.AppStyle
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec

/**
 * Shared vocabulary for the curated settings sheets (DoH, mirror, language,
 * translate, look picker). The legacy sheets stay in SettingsScreen.kt; these
 * re-host the same option lists on a Material ModalBottomSheet whose container
 * is repainted to the look, so a curated flow never drops back to Material
 * surfaces mid-way.
 */

/** Sheet background: Ink keeps its paper plate, Jewel drops to near-black. */
fun curatedSheetColor(look: StyleLook): Color =
    if (look.spec == StyleSpec.JewelSerifNight) Color(0xFF0B0B0B) else look.palette.plate

/** Curated sheet frame: Material sheet (drag/dismiss intact) + look-coloured plate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuratedSheet(
    look: StyleLook,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = curatedSheetColor(look),
        contentColor = look.palette.ink,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            content()
        }
    }
}

/** Sheet heading: Ink display + blue underline, Jewel serif headline. */
@Composable
fun CuratedSheetTitle(look: StyleLook, title: String, subtitle: String? = null) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
        if (look.spec == StyleSpec.JewelSerifNight) {
            Eyebrow("pockethub · settings", pal.tertiary)
            Spacer(Modifier.height(6.dp))
            JewelHeadline("", title, pal.accent, pal.ink, size = 26, maxLines = 2)
        } else {
            InkDisplay(title, pal.ink, size = 24, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(44.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(pal.accent))
        }
        if (subtitle != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                subtitle,
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = pal.secondary),
            )
        }
    }
}

/**
 * One selectable row. Ink: a ring that fills black when chosen, selected row
 * on the well tone. Jewel: the one white pill behind the selected row, every
 * other row sits bare on black.
 */
@Composable
fun CuratedPickRow(
    look: StyleLook,
    selected: Boolean,
    title: String,
    hint: String?,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val rowShape = RoundedCornerShape(if (jewel) 999.dp else 14.dp)
    val bg = when {
        jewel && selected -> pal.inverted
        !jewel && selected -> pal.well
        else -> Color.Transparent
    }
    val titleColor = if (jewel && selected) pal.onInverted else pal.ink
    val hintColor = if (jewel && selected) pal.onInvertedSecondary else pal.secondary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(rowShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (selected) titleColor else pal.tertiary, CircleShape)
                .then(if (selected) Modifier.background(titleColor) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = if (jewel) pal.onInverted else pal.onInverted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = titleColor),
                maxLines = 2,
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    hint,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 16.sp, color = hintColor),
                    maxLines = 2,
                )
            }
        }
    }
}

/** Pill action button: filled inverted for primary, hairline outline otherwise. */
@Composable
fun CuratedSheetButton(
    look: StyleLook,
    label: String,
    primary: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val bg = when {
        !enabled -> pal.well
        primary -> pal.inverted
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> pal.tertiary
        primary -> pal.onInverted
        else -> pal.ink
    }
    val shape = RoundedCornerShape(if (jewel) 999.dp else 12.dp)
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .then(if (!primary && enabled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = fg),
            maxLines = 1,
        )
    }
}

/** Minimal text field in the curated vocabulary (custom DoH endpoint). */
@Composable
fun CuratedTextField(
    look: StyleLook,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(if (look.spec == StyleSpec.JewelSerifNight) 18.dp else 12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, color = pal.ink),
        cursorBrush = SolidColor(pal.ink),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (look.spec == StyleSpec.JewelSerifNight) pal.plate else pal.well)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary))
                Spacer(Modifier.height(4.dp))
                inner()
            }
        },
    )
}

// ── Look picker sheet (shared by both looks) ───────────────────────────────────

@Composable
fun CuratedStyleSheet(
    look: StyleLook,
    current: StyleSpec?,
    onPick: (StyleSpec?) -> Unit,
    onDismiss: () -> Unit,
) {
    CuratedSheet(look, onDismiss) {
        CuratedSheetTitle(look, "Pick your look")
        CuratedPickRow(look, current == null, stringResource(R.string.curated_style_off), stringResource(R.string.curated_style_off_hint)) { onPick(null) }
        StyleSpec.entries.forEach { spec ->
            CuratedPickRow(look, current == spec, curatedStyleLabel(spec), curatedStyleHint(spec)) { onPick(spec) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
            CuratedSheetButton(look, stringResource(R.string.action_save), primary = true) { onDismiss() }
        }
    }
}

@Composable
fun curatedStyleLabel(spec: StyleSpec): String = when (spec) {
    StyleSpec.InkStone -> stringResource(R.string.curated_style_ink_stone)
    StyleSpec.JewelSerifNight -> stringResource(R.string.curated_style_jewel_serif_night)
}

@Composable
fun curatedStyleHint(spec: StyleSpec): String = when (spec) {
    StyleSpec.InkStone -> stringResource(R.string.curated_style_ink_stone_hint)
    StyleSpec.JewelSerifNight -> stringResource(R.string.curated_style_jewel_serif_night_hint)
}

/** Generic single-choice sheet (language, translate target). */
@Composable
fun CuratedPickSheet(
    look: StyleLook,
    title: String,
    options: List<Pair<String, Boolean>>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    CuratedSheet(look, onDismiss) {
        CuratedSheetTitle(look, title)
        options.forEachIndexed { i, (label, selected) ->
            CuratedPickRow(look, selected, label, hint = null) { onPick(i) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Legacy AppStyle picker, re-worded for the curated shell. Picking a legacy
 * style clears the curated look (the screen behind then renders the legacy UI
 * again), so this is the "go back to classic" exit.
 */
@Composable
fun CuratedLegacyStyleSheet(
    look: StyleLook,
    appStyle: AppStyle?,
    curatedStyle: StyleSpec?,
    followSystemTheme: Boolean,
    onPick: (AppStyle) -> Unit,
    onFollowSystem: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    CuratedSheet(look, onDismiss) {
        CuratedSheetTitle(look, stringResource(R.string.app_style))
        if (curatedStyle != null) {
            Text(
                "Picking a classic style also turns the curated look off.",
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = look.palette.secondary),
            )
            Spacer(Modifier.height(8.dp))
        }
        AppStyle.entries.forEach { style ->
            CuratedPickRow(
                look = look,
                selected = curatedStyle == null && appStyle == style,
                title = styleDisplayName(style),
                hint = null,
            ) { onPick(style) }
        }
        Spacer(Modifier.height(8.dp))
        CuratedPickRow(look, followSystemTheme, stringResource(R.string.follow_system_theme), stringResource(R.string.follow_system_theme_desc)) {
            onFollowSystem(!followSystemTheme)
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun styleDisplayName(style: AppStyle): String = when (style) {
    AppStyle.LinearDark -> stringResource(R.string.style_linear_dark)
    AppStyle.PrimerLight -> stringResource(R.string.style_primer_light)
    AppStyle.Paper -> stringResource(R.string.style_paper)
    AppStyle.Neon -> stringResource(R.string.style_neon)
    AppStyle.Lavender -> stringResource(R.string.style_lavender)
    AppStyle.Forest -> stringResource(R.string.style_forest)
}

// ── DoH / download mirror wrappers ─────────────────────────────────────────────
// Both sheets already exist as legacy Material sheets (radio list + speed test).
// We keep their bodies verbatim and only repaint the sheet container so the
// curated shell does not flash a Material surface mid-flow.

@Composable
fun CuratedDohSheet(
    look: StyleLook,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    com.pockethub.ui.settings.DohSettingsSheet(
        initial = initial,
        onDismiss = onDismiss,
        onSave = onSave,
        look = look,
    )
}

@Composable
fun CuratedMirrorSheet(
    look: StyleLook,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    com.pockethub.ui.settings.MirrorPrefixSheet(
        initial = initial,
        onDismiss = onDismiss,
        onSave = onSave,
        look = look,
    )
}

/** Curated guest-gate: Ink notebook card / Jewel serif plate instead of the legacy Material column. */
@Composable
fun CuratedGuestGate(
    look: StyleLook,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        modifier
            .fillMaxSize()
            .background(pal.canvas)
            .padding(horizontal = look.metrics.margin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                .background(pal.plate)
                .padding(look.metrics.platePadding),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (jewel) {
                    JewelHeadline("Sign in ", "to unlock", pal.accent, pal.ink, size = 24, maxLines = 2)
                } else {
                    InkDisplay(stringResource(R.string.guest_gate_title), pal.ink, size = 22, maxLines = 2)
                }
                Text(
                    stringResource(R.string.guest_gate_subtitle),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
                )
                Spacer(Modifier.height(4.dp))
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.guest_gate_action),
                    primary = true,
                    onClick = onLogin,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
