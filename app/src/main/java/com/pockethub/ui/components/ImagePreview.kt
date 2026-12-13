package com.pockethub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.pockethub.R
import com.pockethub.data.download.DownloadManager
import com.pockethub.ui.LocalAppImageLoader
import com.pockethub.ui.download.DownloadViewModel

/**
 * Composition-local providing a function that opens a full-screen zoomable
 * preview over [urls], starting at [startIndex]. Screens rendering user-facing
 * markdown copy should route `LinkKind.IMAGE_URL` / `IMAGE` taps through this
 * instead of the browser.
 *
 * Default is a no-op so leaf composables don't crash if a screen forgets to provide
 * it (root AppNavigation wires the real implementation).
 */
val LocalImagePreviewer = staticCompositionLocalOf<((urls: List<String>, startIndex: Int) -> Unit)?> { null }

/**
 * Full-screen image preview over [imageUrls] with left/right swiping between
 * images (ViewPager-style), pinch + double-tap zoom per page, and a download
 * button that enqueues the current image into the app's download manager.
 *
 * - At 1x: single tap exits, horizontal swipe changes image, double tap zooms to 2x.
 * - At >1x: single tap resets to 1x, pan/zoom gestures are captured by the
 *   image so the pager doesn't swipe mid-zoom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagePreviewScreen(
    imageUrls: List<String>,
    initialIndex: Int = 0,
    onBack: () -> Unit,
    downloadVm: DownloadViewModel = hiltViewModel(),
) {
    val urls = imageUrls.ifEmpty { listOf("") }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, urls.lastIndex),
        pageCount = { urls.size },
    )
    val context = LocalContext.current

    fun enqueueCurrent() {
        val url = urls.getOrNull(pagerState.currentPage) ?: return
        val name = url.substringAfterLast('/').substringBefore('?').ifBlank { "image" }
        downloadVm.enqueue(
            DownloadManager.EnqueueRequest(
                url = url,
                fileName = name,
                contentType = com.pockethub.ui.repo.guessAssetMime(name),
                sizeBytes = 0L,
                repoKey = "common",
                releaseTag = "",
            )
        )
        android.widget.Toast.makeText(context, context.getString(R.string.queued_download), android.widget.Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val name = urls.getOrNull(pagerState.currentPage)
                        ?.substringAfterLast('/')?.substringBefore('?').orEmpty().ifBlank { urls.firstOrNull() ?: "" }
                    Text(
                        if (urls.size > 1) "$name  (${pagerState.currentPage + 1}/${urls.size})" else name,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = ::enqueueCurrent) {
                        Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.action_download), tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.85f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        containerColor = Color.Black,
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Color.Black),
            key = { it },
        ) { page ->
            ZoomableImage(
                url = urls[page],
                onExit = onBack,
            )
        }
    }
}

/**
 * One pager page: a fit-to-screen zoomable image.
 *
 * Gestures:
 * - Pinch works from 1x — zooms around the pinch midpoint (no need to double-tap first).
 * - At 1x a single-finger horizontal drag belongs to the pager.
 * - A pinch or zoomed drag keeps ownership until all fingers are lifted, even
 *   after returning to 1x. Pan is limited to the fitted image's scaled bounds.
 * - Double tap toggles 1x/2x; single tap exits when fitted, resets zoom otherwise.
 */
@Composable
private fun ZoomableImage(
    url: String,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = remember(url) { ImagePreviewState() }
    val gesture = remember(url) { ImagePreviewGesture() }
    val currentOnExit by rememberUpdatedState(onExit)
    val dark = com.pockethub.ui.theme.LocalDarkTheme.current
    var attempt by remember(url) { mutableIntStateOf(0) }
    val request = remember(context, url, dark, attempt) {
        ImageRequest.Builder(context).data(url).crossfade(true)
            .diskCachePolicy(if (attempt > 0) coil.request.CachePolicy.WRITE_ONLY else coil.request.CachePolicy.ENABLED)
            .setParameter("pockethub#image-retry", attempt, memoryCacheKey = null)
            .setParameter("pockethub#svg-theme-v1", dark)
            .decoderFactory(com.pockethub.ui.markdown.MarkdownSvgDecoderFactory(dark))
            .build()
    }
    DisposableEffect(state) {
        onDispose { state.stopAnimation() }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color.Black)
            .onGloballyPositioned { state.updateContainer(it.size) }
            .pointerInput(state, gesture) {
                detectTapGestures(
                    onTap = {
                        if (gesture.isTap) {
                            if (state.isZoomed) state.animateTo(scope, 1f) else currentOnExit()
                        }
                    },
                    onDoubleTap = {
                        if (gesture.isTap) state.animateTo(scope, if (state.isZoomed) 1f else 2f)
                    },
                )
            }
            .pointerInput(state, gesture) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    state.stopAnimation()
                    gesture.start(state.isZoomed, viewConfiguration.touchSlop)
                    do {
                        val event = awaitPointerEvent()
                        // Ignore consumed down/up changes from the tap detector. A
                        // consumed movement belongs to the pager for this gesture.
                        if (!gesture.ownsGesture && event.changes.any {
                                it.pressed && it.previousPressed && it.isConsumed && it.positionChangedIgnoreConsumed()
                            }
                        ) {
                            gesture.pagerConsumedMovement()
                        }
                        if (!gesture.pagerOwnsGesture) {
                            val pointerCount = event.changes.count { it.pressed }
                            val pan = gesture.panToApply(pointerCount, event.calculatePan())
                            if (gesture.ownsGesture) {
                                if (pointerCount >= 2) {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (centroid != Offset.Unspecified) {
                                        state.applyTransform(event.calculateZoom(), centroid, pan)
                                    }
                                } else {
                                    state.pan(pan)
                                }
                                // Includes the remaining finger and final up: a
                                // pinch cannot turn into a swipe or an exit tap.
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (!gesture.ownsGesture) {
                            val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                            if (finalEvent.changes.any {
                                    it.pressed && it.previousPressed && it.isConsumed && it.positionChangedIgnoreConsumed()
                                }
                            ) {
                                gesture.pagerConsumedMovement()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (gesture.ownsGesture) state.finishGesture()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        SubcomposeAsyncImage(
            model = request,
            onSuccess = {
                state.updateImage(IntSize(it.result.drawable.intrinsicWidth, it.result.drawable.intrinsicHeight))
            },
            onError = { state.clearImage() },
            imageLoader = LocalAppImageLoader.current,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val transform = state.transform
                    scaleX = transform.scale
                    scaleY = transform.scale
                    translationX = transform.offset.x
                    translationY = transform.offset.y
                },
            loading = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                }
            },
            error = {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.BrokenImage, null, tint = Color.White, modifier = Modifier.size(40.dp))
                        Text(
                            url,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                        )
                        Text(
                            imageLoadError(context, (painter.state as? coil.compose.AsyncImagePainter.State.Error)?.result?.throwable),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        TextButton(onClick = { attempt++ }) {
                            Text(stringResource(R.string.action_retry), color = Color.White)
                        }
                    }
                }
            },
        )
    }
}
