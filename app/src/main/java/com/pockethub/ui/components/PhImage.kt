package com.pockethub.ui.components

// Themed async image with skeleton-shimmer placeholder, error state and
// fade-in. Replaces raw coil AsyncImage across the app so every image shows a
// themed loading placeholder instead of popping in (or blank space).

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.pockethub.ui.LocalAppImageLoader

/** True when a proxy retry is worth attempting for this model. */
private fun isProxyRetryable(model: Any?): Boolean = model is String && model.startsWith("http")

/** Route a failed image through the public weserv image mirror. */
private fun proxied(url: String): String =
    "https://images.weserv.nl/?url=" + java.net.URLEncoder.encode(url, "UTF-8")

/** Static placeholder for dense image lists; it avoids one shimmer animation per avatar. */
@Composable
private fun ImagePlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

/**
 * App-standard async image:
 * - While loading: a lightweight themed placeholder.
 * - On failure: one automatic retry through a public image mirror (hosts like
 *   img.shields.io are unreachable from some regions), then a quiet
 *   broken-image glyph.
 *
 * Signature mirrors coil's AsyncImage so call sites migrate by name only.
 * Default [contentScale] matches AsyncImage (Fit) to keep behavior unchanged.
 */
@Composable
fun PhAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    imageLoader: ImageLoader? = null,
) {
    var useProxy by remember(model) { mutableStateOf(false) }
    var imageState by remember(model) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }
    val resolvedModel = if (useProxy && model is String) proxied(model) else model
    val appImageLoader = LocalAppImageLoader.current

    LaunchedEffect(imageState, model, useProxy) {
        if (imageState is AsyncImagePainter.State.Error && !useProxy && isProxyRetryable(model)) {
            // Clear the failed painter before swapping models so the proxy retry
            // shows the lightweight placeholder without an error-icon flash.
            imageState = AsyncImagePainter.State.Empty
            useProxy = true
        }
    }

    Box(modifier) {
        AsyncImage(
            model = resolvedModel,
            contentDescription = contentDescription,
            imageLoader = imageLoader ?: appImageLoader,
            contentScale = contentScale,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (imageState is AsyncImagePainter.State.Success) 1f else 0f),
            onState = { imageState = it },
        )

        when (imageState) {
            is AsyncImagePainter.State.Success -> Unit
            is AsyncImagePainter.State.Error -> {
                if (useProxy || !isProxyRetryable(model)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                        ) {
                            Icon(
                                Icons.Outlined.BrokenImage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                            if (!contentDescription.isNullOrBlank()) {
                                Text(
                                    contentDescription,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else {
                    ImagePlaceholder(Modifier.fillMaxSize())
                }
            }
            else -> ImagePlaceholder(Modifier.fillMaxSize())
        }
    }
}
