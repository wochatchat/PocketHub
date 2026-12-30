package com.pockethub.ui.curated

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import com.pockethub.R
import com.pockethub.ui.auth.LoginViewModel
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.blobAt

/**
 * Curated sign-in — the Ink & Stone / Jewel Serif Night chrome for
 * [LoginScreen]. Auth state (token, OAuth, self-hosted client) stays in the
 * activity-scoped legacy [LoginViewModel] so the OAuth redirect exchange keeps
 * observing the same instance (see the comment in LoginScreen.kt).
 */
@Composable
fun CuratedLoginScreen(
    look: StyleLook,
    onLoginSuccess: () -> Unit,
    onBack: (() -> Unit)? = null,
    onContinueAsGuest: (() -> Unit)? = null,
) {
    val activity = LocalContext.current as ComponentActivity
    val vm: LoginViewModel = hiltViewModel(activity)
    val ui by vm.ui.collectAsState()
    val customClientId by vm.customClientId.collectAsState()
    val customClientSecret by vm.customClientSecret.collectAsState()
    val oauthBackendUrl by vm.oauthBackendUrl.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current

    var token by rememberSaveable { mutableStateOf("") }
    var showToken by rememberSaveable { mutableStateOf(false) }
    var showSelfHost by rememberSaveable { mutableStateOf(false) }

    // OAuth: open the authorize page in a Custom Tab branded with the look.
    LaunchedEffect(ui.oauthUrl) {
        ui.oauthUrl?.let {
            val intent = CustomTabsIntent.Builder()
                .setToolbarColor(0xFF161B22.toInt())
                .setCloseButtonIcon(oauthCloseIcon(context))
                .build()
            intent.launchUrl(context, Uri.parse(it))
            vm.clearOAuthUrl()
        }
    }

    LaunchedEffect(ui.success) {
        if (ui.success) {
            onLoginSuccess()
            vm.consumeLoginSuccess()
        }
    }

    Box(Modifier.fillMaxSize().background(look.palette.canvas)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = look.metrics.margin)
                .padding(top = 8.dp, bottom = 32.dp),
        ) {
            // ── Top row: back (when there is somewhere to go) ────────────────
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    CuratedLoginCircleButton(look) { Haptics.tick(view); onBack() }
                    Spacer(Modifier.width(10.dp))
                }
                Eyebrow(
                    if (look.spec == StyleSpec.JewelSerifNight) "pockethub · sign in" else "pockethub · notebook",
                    if (look.spec == StyleSpec.JewelSerifNight) look.palette.tertiary else look.palette.secondary,
                )
            }
            Spacer(Modifier.height(28.dp))

            CuratedLoginHeadline(look)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.login_subtitle),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = look.palette.secondary),
            )
            Spacer(Modifier.height(28.dp))

            // ── Token field + primary action ────────────────────────────────
            CuratedLoginField(
                look = look,
                value = token,
                onValueChange = { token = it },
                label = stringResource(R.string.login_token_hint),
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    CuratedLoginGhost(
                        look = look,
                        label = stringResource(if (showToken) R.string.action_hide else R.string.action_show),
                        onClick = { showToken = !showToken },
                    )
                },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.login_description_scopes),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, lineHeight = 15.sp, color = look.palette.tertiary),
            )
            Spacer(Modifier.height(14.dp))
            CuratedLoginButton(
                look = look,
                label = stringResource(R.string.login_with_token),
                primary = true,
                enabled = token.isNotBlank() && !ui.isLoading,
                onClick = { Haptics.confirm(view); vm.signInWithToken(token.trim()) },
            )

            Spacer(Modifier.height(22.dp))
            CuratedLoginDivider(look, stringResource(R.string.curated_login_or))
            Spacer(Modifier.height(22.dp))

            CuratedLoginButton(
                look = look,
                label = stringResource(R.string.login_with_oauth),
                primary = false,
                enabled = !ui.isLoading,
                onClick = { Haptics.tick(view); vm.startOAuth() },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.login_oauth_description),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, lineHeight = 15.sp, color = look.palette.tertiary),
            )

            // ── Self-hosted client ───────────────────────────────────────────
            Spacer(Modifier.height(22.dp))
            Text(
                stringResource(R.string.login_selfhost_description),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, lineHeight = 15.sp, color = look.palette.tertiary),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.login_selfhost_link_text),
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = look.palette.accent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { Haptics.tick(view); showSelfHost = true }
                    .padding(vertical = 4.dp),
            )

            // ── Guest mode ───────────────────────────────────────────────────
            if (onContinueAsGuest != null) {
                Spacer(Modifier.height(30.dp))
                CuratedLoginButton(
                    look = look,
                    label = stringResource(R.string.login_continue_as_guest),
                    primary = false,
                    enabled = true,
                    onClick = { Haptics.tick(view); onContinueAsGuest() },
                )
            }

            // ── Error banner ─────────────────────────────────────────────────
            if (ui.error != null) {
                Spacer(Modifier.height(18.dp))
                CuratedLoginError(look, ui.error!!) { vm.clearError() }
            }
        }
    }

    if (showSelfHost) {
        CuratedLoginSelfHostSheet(
            look = look,
            initialId = customClientId,
            initialSecret = customClientSecret,
            initialBackendUrl = oauthBackendUrl,
            onDismiss = { showSelfHost = false },
            onSave = { id, secret, backendUrl ->
                vm.setCustomOAuthClient(id, secret)
                vm.setOAuthBackendUrl(backendUrl)
                showSelfHost = false
            },
            onStartLogin = { id, secret, backendUrl ->
                showSelfHost = false
                vm.saveAndStartSelfHostedOAuth(id, secret, backendUrl)
            },
        )
    }
}

// ── Masthead ──────────────────────────────────────────────────────────────────

@Composable
private fun CuratedLoginHeadline(look: StyleLook) {
    val pal = look.palette
    if (look.spec == StyleSpec.JewelSerifNight) {
        Column {
            JewelHeadline(
                lead = stringResource(R.string.curated_login_lead),
                payload = stringResource(R.string.app_name),
                payloadColor = pal.accent,
                color = pal.ink,
                size = 38,
                maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (look.blobs.isNotEmpty()) {
                    CornerBlob(style = look.blobAt(0), size = 30.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Eyebrow(stringResource(R.string.curated_login_eyebrow), pal.tertiary)
            }
        }
    } else {
        Column {
            InkDisplay(stringResource(R.string.app_name), pal.ink, size = 40, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(56.dp).height(3.dp).background(pal.accent, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun CuratedLoginCircleButton(look: StyleLook, onClick: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

// ── Inputs ────────────────────────────────────────────────────────────────────

@Composable
private fun CuratedLoginField(
    look: StyleLook,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visualTransformation: VisualTransformation,
    trailing: (@Composable () -> Unit)? = null,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, color = pal.ink),
        cursorBrush = SolidColor(if (jewel) pal.accent else pal.ink),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(if (jewel) pal.plate else Color.White)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary))
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { inner() }
                    if (trailing != null) trailing()
                }
            }
        },
    )
}

@Composable
private fun CuratedLoginButton(
    look: StyleLook,
    label: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) 999.dp else 12.dp)
    val bg = when {
        !enabled -> pal.well
        primary -> if (jewel) pal.inverted else pal.ink
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> pal.tertiary
        primary -> if (jewel) pal.onInverted else Color.White
        else -> pal.ink
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .then(if (!primary && enabled) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = fg))
    }
}

@Composable
private fun CuratedLoginGhost(look: StyleLook, label: String, onClick: () -> Unit) {
    val pal = look.palette
    Text(
        label,
        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.accent),
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

@Composable
private fun CuratedLoginDivider(look: StyleLook, label: String) {
    val pal = look.palette
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(pal.rule))
        Spacer(Modifier.width(10.dp))
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 10.sp, letterSpacing = 1.sp, color = pal.tertiary))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(pal.rule))
    }
}

@Composable
private fun CuratedLoginError(look: StyleLook, message: String, onDismiss: () -> Unit) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.tile)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFB91C1C).copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(message, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = Color(0xFFFCA5A5)))
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.action_dismiss),
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.ink),
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onDismiss).padding(vertical = 4.dp),
        )
    }
}

// ── Self-hosted OAuth client sheet ────────────────────────────────────────────

@Composable
private fun CuratedLoginSelfHostSheet(
    look: StyleLook,
    initialId: String,
    initialSecret: String,
    initialBackendUrl: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onStartLogin: (String, String, String) -> Unit,
) {
    val pal = look.palette
    var id by rememberSaveable { mutableStateOf(initialId) }
    var secret by rememberSaveable { mutableStateOf(initialSecret) }
    var backendUrl by rememberSaveable { mutableStateOf(initialBackendUrl) }
    var showSecret by rememberSaveable { mutableStateOf(false) }

    CuratedSheet(look = look, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            CuratedSheetTitle(look, stringResource(R.string.custom_oauth_client_title), stringResource(R.string.custom_oauth_client_summary))
            CuratedTextField(look, id, { id = it }, stringResource(R.string.client_id))
            Spacer(Modifier.height(10.dp))
            CuratedTextField(
                look = look,
                value = secret,
                onValueChange = { secret = it },
                label = stringResource(R.string.client_secret),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    stringResource(if (showSecret) R.string.action_hide else R.string.action_show),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = pal.accent),
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { showSecret = !showSecret }.padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            CuratedTextField(look, backendUrl, { backendUrl = it }, stringResource(R.string.oauth_backend_url))
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_login),
                    primary = true,
                    enabled = id.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = { onStartLogin(id.trim(), secret.trim(), backendUrl.trim()) },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_clear),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { onSave("", "", "") },
                )
            }
            Spacer(Modifier.height(8.dp))
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.action_cancel),
                primary = false,
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
        }
    }
}

// ── Custom Tab branding (same as legacy login) ────────────────────────────────

private fun oauthCloseIcon(context: Context): Bitmap {
    val size = 48
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(android.graphics.Color.parseColor("#161B22"))
    val d = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)
    d?.setBounds(-size / 4, -size / 4, size + size / 4, size + size / 4)
    d?.draw(canvas)
    return bmp
}
