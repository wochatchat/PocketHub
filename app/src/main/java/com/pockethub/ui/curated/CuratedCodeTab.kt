package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.repo.CodeBrowserViewModel
import com.pockethub.util.relativeTime
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt

/**
 * Curated skin for the repo Code tab chrome: branch chip, breadcrumb bar and
 * file/dir rows. Logic stays in the legacy CodeTab; only the drawing changes.
 */
@Composable
internal fun CuratedBranchChip(
    look: StyleLook,
    currentRef: String,
    branches: List<GitHubApi.Branch>,
    isLoading: Boolean,
    onOpen: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var expanded by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(look.shape.pill)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(pill)
                .background(if (jewel) Color.Transparent else pal.well, pill)
                .then(if (jewel) Modifier.border(1.dp, pal.rule, pill) else Modifier)
                .clickable {
                    onOpen()
                    expanded = true
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Folder,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (jewel) pal.accent else pal.secondary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                currentRef,
                style = TextStyle(
                    fontFamily = if (jewel) LexendFamily else MonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = pal.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isLoading) {
                Spacer(Modifier.width(6.dp))
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = pal.accent)
            } else {
                Icon(
                    Icons.Outlined.ArrowDropDown,
                    contentDescription = stringResource(R.string.cd_switch_branch),
                    tint = pal.secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = curatedSheetColor(look),
        ) {
            if (branches.isEmpty() && !isLoading) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.branch_load_failed),
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                        )
                    },
                    onClick = { expanded = false },
                )
            }
            branches.forEach { branch ->
                DropdownMenuItem(
                    text = {
                        Text(
                            branch.name,
                            style = TextStyle(
                                fontFamily = if (jewel) LexendFamily else MonoFamily,
                                fontWeight = if (branch.name == currentRef) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                color = if (branch.name == currentRef) pal.accent else pal.ink,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(branch.name)
                    },
                )
            }
        }
    }
}

@Composable
internal fun CuratedBreadcrumbBar(
    look: StyleLook,
    pathStack: List<String>,
    currentPath: String,
    canGoUp: Boolean,
    onUp: () -> Unit,
    onJump: (String) -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownloadZip: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canGoUp) {
            IconButton(onClick = onUp, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_up),
                    tint = pal.ink,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        pathStack.forEachIndexed { idx, path ->
            val label = if (idx == 0) stringResource(R.string.breadcrumb_root) else path.substringAfterLast('/')
            if (idx > 0) {
                Text(
                    "/",
                    style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, color = pal.tertiary),
                    modifier = Modifier.padding(horizontal = 3.dp),
                )
            }
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = if (jewel) LexendFamily else MonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (path == currentPath) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (path == currentPath) pal.accent else pal.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(look.shape.pill))
                    .clickable { onJump(path) }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDownloadZip, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Outlined.FolderZip,
                contentDescription = stringResource(R.string.cd_download_zip),
                tint = pal.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onOpenInBrowser, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = stringResource(R.string.cd_open_in_browser),
                tint = pal.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun CuratedContentRow(
    look: StyleLook,
    entry: GitHubApi.ContentEntry,
    lastCommit: CodeBrowserViewModel.LastCommit? = null,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val isDir = entry.type == "dir"
    val hueIndex = (entry.path.hashCode() and 0x7fffffff)
    val tile = if (jewel) pal.jewelAt(hueIndex) else pal.well
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (jewel) {
                    Modifier
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(look.shape.tile))
                        .background(tile.copy(alpha = 0.20f))
                } else {
                    Modifier
                        .clip(RoundedCornerShape(look.shape.plate))
                        .background(pal.plate)
                        .padding(horizontal = 2.dp)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (jewel) 12.dp else 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(if (jewel) 9.dp else 7.dp))
                .background(if (jewel) Color.White.copy(alpha = 0.10f) else pal.well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isDir) Icons.Outlined.Folder else Icons.Outlined.Description,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (isDir) (if (jewel) pal.accent else pal.ink) else pal.secondary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            entry.name,
            style = TextStyle(
                fontFamily = if (isDir) LexendFamily else MonoFamily,
                fontWeight = if (isDir) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 13.sp,
                color = pal.ink,
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (lastCommit != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                relativeTime(lastCommit.dateIso),
                style = TextStyle(
                    fontFamily = if (jewel) LexendFamily else MonoFamily,
                    fontSize = 10.5.sp,
                    color = pal.tertiary,
                ),
                maxLines = 1,
            )
        }
    }
}

/** Curated empty/error placeholder for the code directory list. */
@Composable
internal fun CuratedCodeMessage(
    look: StyleLook,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (jewel) pal.jewels.first().copy(alpha = 0.28f) else pal.well),
        )
        Text(
            text,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontSize = 13.sp,
                color = pal.secondary,
            ),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = if (jewel) pal.accent else pal.ink,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(look.shape.pill))
                    .background(if (jewel) Color.Transparent else pal.plate)
                    .then(if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill)) else Modifier)
                    .clickable { onAction() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Skeleton rows for the curated code browser while the first directory listing loads. */
@Composable
internal fun CuratedCodeSkeleton(look: StyleLook, rows: Int = 8) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = look.metrics.margin, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(rows) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (jewel) 54.dp else 48.dp)
                    .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                    .background(if (jewel) pal.plate else pal.well),
            )
        }
    }
}
