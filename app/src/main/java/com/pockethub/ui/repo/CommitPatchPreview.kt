package com.pockethub.ui.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.ui.theme.semanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class ParsedCommitPatch(val lines: List<DiffLine>, val widestLine: Int)

/** Parse off the UI thread and compose only the lines inside a bounded viewport. */
@Composable
internal fun CommitPatchPreview(patch: String, onLineClick: (Int) -> Unit) {
    val parsed by produceState<ParsedCommitPatch?>(null, patch) {
        value = null
        value = withContext(Dispatchers.Default) {
            val context = currentCoroutineContext()
            val lines = parsePatch(patch) { context.ensureActive() }
            ParsedCommitPatch(lines, lines.maxOfOrNull { it.content.length } ?: 0)
        }
    }
    val preview = parsed
    if (preview == null) {
        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        return
    }
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .heightIn(max = 360.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        // Wrap exceptional lines within the cap instead of measuring unbounded text.
        val contentWidth = maxWidth.coerceAtLeast((preview.widestLine.coerceAtMost(320).dp * 8f) + 64.dp)
        Row(Modifier.horizontalScroll(hScroll)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.width(contentWidth).heightIn(max = 360.dp).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(preview.lines, key = { index, _ -> index }, contentType = { _, line -> line.type }) { _, line ->
                    val color = when (line.type) {
                        '+' -> semanticColors().success
                        '-' -> semanticColors().danger
                        '@' -> semanticColors().running
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val lineTint = when (line.type) {
                        '+' -> color.copy(alpha = 0.07f)
                        '-' -> color.copy(alpha = 0.07f)
                        else -> Color.Transparent
                    }
                    val commentable = (line.type == '+' || line.type == ' ') && line.newNumber != null
                    val displayText = if (line.type == '+' || line.type == '-' || line.type == ' ') "${line.type}${line.content}" else line.content
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(lineTint)
                            .drawBehind {
                                // 3dp physical-edge strip on additions/deletions —
                                // the diff reads like marked-up paper, not raw text.
                                if (line.type == '+' || line.type == '-') {
                                    drawRect(
                                        color = color.copy(alpha = 0.55f),
                                        topLeft = Offset.Zero,
                                        size = Size(3.dp.toPx(), size.height),
                                    )
                                }
                            }
                            .clickable(enabled = commentable) { line.newNumber?.let(onLineClick) }
                            .padding(vertical = 1.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            (line.newNumber ?: line.oldNumber)?.toString().orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.width(36.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            displayText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 16.sp),
                            color = color,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
