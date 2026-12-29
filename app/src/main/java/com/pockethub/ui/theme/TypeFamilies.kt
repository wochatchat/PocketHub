package com.pockethub.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.pockethub.R

/**
 * Bundle typefaces for the two curated styles.
 *
 *  - [LexendFamily]  — Ink & Stone's grotesk (variable wght 100..900). Latin only;
 *                      CJK headings fall back to the system sans automatically.
 *  - [PlayfairFamily] — Jewel Serif Night's editorial serif (regular + italic).
 *  - [MonoFamily]     — JetBrains Mono, used for code/diff and ledger numerals.
 *
 * All three are OFL. Android's VariableFontApi (API 26, our minSdk) resolves the
 * declared weights against the variable `wght` axis.
 */
val LexendFamily: FontFamily = FontFamily(
    Font(R.font.lexend, FontWeight.Thin),
    Font(R.font.lexend, FontWeight.Light),
    Font(R.font.lexend, FontWeight.Normal),
    Font(R.font.lexend, FontWeight.Medium),
    Font(R.font.lexend, FontWeight.SemiBold),
    Font(R.font.lexend, FontWeight.Bold),
    Font(R.font.lexend, FontWeight.ExtraBold),
    Font(R.font.lexend, FontWeight.Black),
)

val PlayfairFamily: FontFamily = FontFamily(
    Font(R.font.playfair, FontWeight.Normal),
    Font(R.font.playfair, FontWeight.Medium),
    Font(R.font.playfair, FontWeight.SemiBold),
    Font(R.font.playfair, FontWeight.Bold),
    Font(R.font.playfair, FontWeight.ExtraBold),
    Font(R.font.playfair, FontWeight.Black),
    Font(R.font.playfair_italic, FontWeight.Normal, style = FontStyle.Italic),
    Font(R.font.playfair_italic, FontWeight.Medium, style = FontStyle.Italic),
    Font(R.font.playfair_italic, FontWeight.SemiBold, style = FontStyle.Italic),
    Font(R.font.playfair_italic, FontWeight.Bold, style = FontStyle.Italic),
)

val MonoFamily: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)
