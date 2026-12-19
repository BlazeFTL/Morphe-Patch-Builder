@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.ftl.mppbuilder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import app.ftl.mppbuilder.GitChange
import app.ftl.mppbuilder.GitInfo
import app.ftl.mppbuilder.MirrorPlan
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.PathUtil
import app.ftl.mppbuilder.RepoEntry
import app.ftl.mppbuilder.RemoteUrl
import app.ftl.mppbuilder.RepoNames
import app.ftl.mppbuilder.UiState
import app.ftl.mppbuilder.CB_HOST
import app.ftl.mppbuilder.CbRepo

private sealed interface Dlg {
    data object CloneUrl : Dlg
    data object Link : Dlg
    data object LinkPicker : Dlg
    data object Push : Dlg
    data object Discard : Dlg
    data object Remove : Dlg
    data object Picker : Dlg
}

@Composable
internal fun RepoTab(s: UiState, vm: MainViewModel) {
    val ctx = LocalContext.current
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var showLog by remember { mutableStateOf(false) }
    val pageScroll = LocalPageScroll.current
    LaunchedEffect(s.gitError) {
        if (s.gitError.isNotEmpty()) {
            showLog = true
            pageScroll?.animateScrollTo(0)
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { PathUtil.treeToPath(it) }?.let(vm::addFolder)
    }
    val repo = s.active
    val g = s.git
    val idle = s.ready && !s.busy

    if (s.gitRunning && s.gitLabel.isNotEmpty()) BusyCard(s.gitLabel, -1, null)

    if (repo == null) {
        if (s.gitError.isNotEmpty()) ErrorCard(s.gitError)
        SectionCard("Add a repository") {
            Text(
                "Download a repository from Codeberg, paste a link to one, or use a folder you already have on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExpButton(kind = BtnKind.Filled,
                onClick = { dlg = Dlg.Picker },
                enabled = idle,
                modifier = Modifier.fillMaxWidth().height(WideH)
            ) { BtnContent(Icons.Rounded.CloudDownload, "Download from Codeberg") }
            ExpButton(
                onClick = { dlg = Dlg.CloneUrl },
                enabled = idle,
                modifier = Modifier.fillMaxWidth().height(WideH)
            ) { BtnContent(Icons.Rounded.Link, "Download from a link") }
            ExpButton(kind = BtnKind.Outlined,
                onClick = { folderPicker.launch(null) },
                modifier = Modifier.fillMaxWidth().height(WideH)
            ) { BtnContent(Icons.Rounded.FolderOpen, "Use a folder on this phone") }
            if (!s.ready) {
                Text(
                    "Finish Engine setup in the Setup tab to enable cloning.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    } else {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            s.repos.forEach { r ->
                FilterChip(
                    selected = r.path == s.activePath,
                    onClick = { vm.selectRepo(r.path) },
                    label = { Text(r.name) }
                )
            }
            AddMenu(
                onCodeberg = { dlg = Dlg.Picker },
                onUrl = { dlg = Dlg.CloneUrl },
                onFolder = { folderPicker.launch(null) }
            )
        }

        if (s.gitError.isNotEmpty()) ErrorCard(s.gitError)

        AppCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            repo.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            repo.path,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    RepoMenu(
                        enabled = idle && g != null && g.isRepo && !repo.localOnly,
                        linkEnabled = idle && g != null,
                        linked = g?.isRepo == true,
                        remote = g?.remoteName ?: "remote",
                        onFetch = vm::gitFetch,
                        onLink = { dlg = Dlg.Link },
                        onRemove = { dlg = Dlg.Remove }
                    )
                }
                SyncPill(repo, g)
                when {
                    g == null -> {
                        if (s.gitRunning) {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            Text(
                                if (s.ready) "Reading status" else "Waiting for Termux. Finish Engine setup.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    !g.isRepo -> {
                        Text(
                            if (g.broken) {
                                "The link between this folder and its repository is broken. Its git data is missing, for example after Termux was cleared. Link it again. Your files stay as they are."
                            } else {
                                "This folder is not linked to a Codeberg or GitHub repository yet. Link it to upload changes or make releases."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExpButton(kind = BtnKind.Filled,
                            onClick = { dlg = Dlg.Link },
                            enabled = idle,
                            modifier = Modifier.fillMaxWidth().height(WideH)
                        ) { BtnContent(Icons.Rounded.Link, "Link to a repository") }
                    }
                    else -> {
                        LinkRow(g, idle) { dlg = Dlg.Link }
                        LocalOnlyRow(repo.localOnly, idle) { vm.setLocalOnly(it) }
                        if (repo.localOnly) {
                            Text(
                                "Not synced with ${g.remoteName}. Builds and releases use the files in this folder as they are.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            GitBlock(
                                g, vm, idle,
                                onUpload = {
                                    if (g.dirty) {
                                        dlg = Dlg.Push
                                    } else {
                                        vm.gitPush("")
                                    }
                                },
                                onReplace = { dlg = Dlg.Discard },
                                onMirror = vm::gitMirrorPlan
                            )
                        }
                    }
                }
            }
        }

        if (g != null && g.isRepo && !repo.localOnly) AutoSyncCard(s, repo, g, vm)

        ZipCard(s, vm)

        if (s.gitLog.isNotBlank()) {
            CollapsibleLogCard("Git log", s.gitLog, ctx, showLog) { showLog = !showLog }
        }
    }

    when (dlg) {
        Dlg.Picker -> CodebergSheet(s, vm, { dlg = null }, null)
        Dlg.CloneUrl -> UrlDialog(
            title = "Download from a link",
            confirm = "Download",
            initial = "",
            onDismiss = { dlg = null }
        ) { url, branch ->
            dlg = null
            vm.cloneRepo(url, "", branch)
        }
        Dlg.Link -> {
            val cur = g?.remote.orEmpty().ifEmpty { repo?.url.orEmpty() }
            val onCb = cur.isNotEmpty() && RemoteUrl.parse(cur)?.host.equals(CB_HOST, true)
            UrlDialog(
                title = if (g?.isRepo == true) "Change linked repository" else "Link to a repository",
                confirm = "Link",
                initial = when {
                    onCb -> cur
                    s.cbUser.isNotEmpty() && repo != null -> "https://$CB_HOST/${s.cbUser}/${repo.name}"
                    else -> cur
                },
                hint = "Your files stay as they are. The folder is pointed at the repository's copy of the branch, so any difference shows up as edits you can upload.",
                onDismiss = { dlg = null },
                onPick = { dlg = Dlg.LinkPicker }
            ) { url, branch ->
                dlg = null
                vm.linkActive(url, branch)
            }
        }
        Dlg.LinkPicker -> CodebergSheet(s, vm, { dlg = null }) { r ->
            dlg = null
            vm.linkActive(r.cloneUrl, "")
        }
        Dlg.Push -> if (g != null) {
            UploadDialog(g, { dlg = null }) { msg ->
                dlg = null
                vm.gitPush(msg)
            }
        }
        Dlg.Discard -> ConfirmDialog(
            title = "Replace my files with ${g?.remoteName ?: "remote"}'s?",
            body = "This folder becomes identical to branch ${g?.branch.orEmpty()} on ${g?.remoteName ?: "the remote"}. Your edits, new files and not-yet-uploaded commits are deleted. This cannot be undone.",
            confirm = "Replace",
            onDismiss = { dlg = null }
        ) {
            dlg = null
            vm.gitDiscard()
        }
        Dlg.Remove -> ConfirmDialog(
            title = "Remove from list?",
            body = "Files stay on the device. Only the entry is removed.",
            confirm = "Remove",
            onDismiss = { dlg = null }
        ) {
            dlg = null
            vm.removeActive()
        }
        null -> Unit
    }

    val plan = s.mirror
    if (plan != null && g != null) {
        MirrorDialog(plan, g, vm::dismissMirror) { msg -> vm.gitMirror(msg) }
    }
}

@Composable
private fun LinkRow(g: GitInfo, enabled: Boolean, onChange: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val where = g.remoteShort.ifEmpty { "No remote set" }
    val br = g.branch.ifEmpty { if (g.head.isNotEmpty()) "detached ${g.head}" else "" }
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.surfaceContainerHighest, RoundedCornerShape(20.dp))
            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(Icons.Rounded.Link, container = cs.secondaryContainer, tint = cs.onSecondaryContainer, size = 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Linked to ${g.remoteName}", style = MaterialTheme.typography.labelLarge)
            Text(
                if (br.isEmpty()) where else "$where  ·  $br",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onChange, enabled = enabled) { Text("Change") }
    }
}

@Composable
private fun LocalOnlyRow(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Local only", style = MaterialTheme.typography.titleSmall)
            Text(
                "Don't sync. Just build and release from this folder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun plural(n: Int, one: String, many: String): String = if (n == 1) one else many

private fun summary(g: GitInfo): String {
    val r = g.remoteName
    val parts = ArrayList<String>()
    if (g.dirty) {
        parts.add("${g.changeTotal} ${plural(g.changeTotal, "file", "files")} in this folder differ from $r's copy.")
    }
    if (g.behind > 0) parts.add("$r has ${g.behind} newer ${plural(g.behind, "commit", "commits")}.")
    if (g.ahead > 0) parts.add("${g.ahead} of your ${plural(g.ahead, "commit is", "commits are")} not uploaded yet.")
    if (g.upstream.isEmpty()) parts.add("This branch is not on $r yet.")
    if (parts.isEmpty()) parts.add("This folder matches $r.")
    return parts.joinToString(" ")
}

private fun changeLabel(code: String): String = when (code) {
    "D" -> "Missing"
    "M" -> "Changed"
    "R" -> "Renamed"
    else -> "New"
}

@Composable
private fun GitBlock(
    g: GitInfo,
    vm: MainViewModel,
    idle: Boolean,
    onUpload: () -> Unit,
    onReplace: () -> Unit,
    onMirror: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val host = g.remoteName
    val branchName = g.branch.ifEmpty { "detached ${g.head}" }

    Box {
        ExpButton(kind = BtnKind.Outlined, onClick = { menu = true }, enabled = idle && g.branches.isNotEmpty()) {
            Text(
                "Branch: $branchName",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 240.dp)
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            g.branches.forEach { b ->
                val current = b == g.branch
                DropdownMenuItem(
                    text = { Text(b) },
                    leadingIcon = {
                        if (current) Icon(Icons.Rounded.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
                    },
                    trailingIcon = if (b in g.local) null else ({ Text("not downloaded", style = MaterialTheme.typography.labelSmall) }),
                    onClick = {
                        menu = false
                        if (!current) vm.gitCheckout(b)
                    }
                )
            }
        }
    }

    if (g.branch.isEmpty()) {
        Text(
            "Not on a branch. Upload and Make $host match switch to the default branch for you. Your files stay as they are.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
    }

    Text(summary(g), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)

    if (g.last.isNotEmpty()) {
        Text(
            "Last commit: ${g.last}",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (g.dirty) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(cs.surfaceContainerHighest, RoundedCornerShape(20.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Files that differ from $host's copy", style = MaterialTheme.typography.labelLarge)
            g.changes.take(8).forEach { ChangeRow(it) }
            if (g.changeTotal > 8) {
                Text("+${g.changeTotal - 8} more", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            val codes = g.changes.map { it.code }.toSet()
            if ("D" in codes) Legend("Missing", "on $host but not in your folder")
            if ("M" in codes) Legend("Changed", "different from $host's version")
            if ("?" in codes || "A" in codes) Legend("New", "only in your folder")
        }
    }

    val canUpload = idle && (g.dirty || g.ahead > 0)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpButton(
            onClick = vm::gitSync,
            enabled = idle,
            kind = BtnKind.Tonal,
            modifier = Modifier.weight(1f).height(WideH)
        ) { BtnContent(Icons.Rounded.CloudDownload, "Get latest") }
        ExpButton(
            onClick = onUpload,
            enabled = canUpload,
            kind = BtnKind.Filled,
            modifier = Modifier.weight(1f).height(WideH)
        ) { BtnContent(Icons.Rounded.CloudUpload, "Upload") }
    }

    ExpButton(
        onClick = onMirror,
        enabled = idle,
        kind = BtnKind.Outlined,
        modifier = Modifier.fillMaxWidth().height(WideH)
    ) { BtnContent(Icons.Rounded.Sync, "Make $host match this folder") }

    Column(
        Modifier
            .fillMaxWidth()
            .background(cs.surfaceContainerLowest, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        InfoRow(
            icon = Icons.Rounded.CloudDownload,
            title = "Get latest",
            body = "Downloads newer commits from $host. Stops without changing anything if you have edited files here."
        )
        InfoRow(
            icon = Icons.Rounded.CloudUpload,
            title = "Upload",
            body = if (g.dirty) {
                "Saves ${g.changeTotal} ${plural(g.changeTotal, "file", "files")} as a new commit on ${g.branch} and sends it to $host."
            } else {
                "Sends ${g.ahead} saved ${plural(g.ahead, "commit", "commits")} to $host."
            }
        )
        InfoRow(
            icon = Icons.Rounded.Sync,
            title = "Make $host match this folder",
            body = "This folder is the master copy. You see the list first, then $host gets one commit that makes it identical. Files that exist only on $host are deleted, even from newer commits."
        )
    }

    if (g.dirty || g.ahead > 0 || g.behind > 0) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(cs.errorContainer.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoRow(
                icon = Icons.Rounded.Warning,
                title = "Start over from $host",
                body = "Makes this folder identical to ${g.branch} on $host. Your edits here are lost.",
                container = cs.errorContainer,
                tint = cs.onErrorContainer
            )
            ExpButton(
                onClick = onReplace,
                enabled = idle && g.upstream.isNotEmpty(),
                kind = BtnKind.Danger,
                modifier = Modifier.fillMaxWidth().height(WideH)
            ) { BtnContent(Icons.Rounded.RestartAlt, "Replace my files with $host's") }
        }
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    body: String,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        IconBadge(icon, container = container, tint = tint, size = 34.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Legend(word: String, meaning: String) {
    Text(
        "$word: $meaning",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SyncPill(repo: RepoEntry, g: GitInfo?) {
    val cs = MaterialTheme.colorScheme
    val (text, bg, fg) = when {
        repo.localOnly -> Triple("Local only", cs.secondaryContainer, cs.onSecondaryContainer)
        g == null -> return
        !g.isRepo -> Triple("Not linked", cs.surfaceContainerHighest, cs.onSurfaceVariant)
        g.behind > 0 && (g.dirty || g.ahead > 0) -> Triple("Needs attention", cs.errorContainer, cs.onErrorContainer)
        g.dirty -> Triple("${g.changeTotal} edited", cs.primaryContainer, cs.onPrimaryContainer)
        g.ahead > 0 -> Triple("${g.ahead} to upload", cs.primaryContainer, cs.onPrimaryContainer)
        g.behind > 0 -> Triple("${g.behind} new on ${g.remoteName}", cs.tertiaryContainer, cs.onTertiaryContainer)
        else -> Triple("Up to date", cs.tertiaryContainer, cs.onTertiaryContainer)
    }
    Pill(text, bg, fg)
}

private fun ago(now: Long, then: Long): String {
    val sec = ((now - then) / 1000).coerceAtLeast(0)
    return when {
        sec < 45 -> "just now"
        sec < 3600 -> "${(sec + 30) / 60} min ago"
        else -> "${sec / 3600} h ago"
    }
}

@Composable
private fun AutoSyncCard(s: UiState, repo: RepoEntry, g: GitInfo, vm: MainViewModel) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(20_000)
            value = System.currentTimeMillis()
        }
    }
    val host = g.remoteName
    val canAuto = g.upstream.isNotEmpty()
    SectionCard("Auto-sync") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Keep this folder up to date", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (canAuto) {
                        "While this app is open, checks $host and downloads new commits. It only updates when this folder has no edits. It never uploads anything for you."
                    } else {
                        "Upload this branch to $host first. Auto-sync needs a branch that exists there."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = repo.autoSync && canAuto, onCheckedChange = vm::setAutoSync, enabled = canAuto)
        }
        if (repo.autoSync && canAuto) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 15, 30, 60).forEach { m ->
                    FilterChip(
                        selected = repo.autoMinutes == m,
                        onClick = { vm.setAutoMinutes(m) },
                        label = { Text("Every $m min") }
                    )
                }
            }
            val line = if (s.lastCheck == 0L) {
                "First check runs in a few seconds."
            } else {
                "Last checked ${ago(now, s.lastCheck)}. ${s.autoNote}".trim()
            }
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (s.gitRunning && s.gitLabel.isEmpty()) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ChangeRow(c: GitChange) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (c.code) {
        "D" -> cs.errorContainer to cs.onErrorContainer
        "M" -> cs.primaryContainer to cs.onPrimaryContainer
        "R" -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.tertiaryContainer to cs.onTertiaryContainer
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.width(72.dp).background(bg, RoundedCornerShape(8.dp)).padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(changeLabel(c.code), color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            c.path,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AddMenu(onCodeberg: () -> Unit, onUrl: () -> Unit, onFolder: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text("Add") },
            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DropdownMenuItem(
                text = { Text("Download from Codeberg") },
                leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null) },
                onClick = { open = false; onCodeberg() }
            )
            DropdownMenuItem(
                text = { Text("Download from a link") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                onClick = { open = false; onUrl() }
            )
            DropdownMenuItem(
                text = { Text("Use a folder on this phone") },
                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                onClick = { open = false; onFolder() }
            )
        }
    }
}

@Composable
private fun RepoMenu(
    enabled: Boolean,
    linkEnabled: Boolean,
    linked: Boolean,
    remote: String,
    onFetch: () -> Unit,
    onLink: () -> Unit,
    onRemove: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            DropdownMenuItem(
                text = { Text("Check $remote for new commits") },
                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                enabled = enabled,
                onClick = { open = false; onFetch() }
            )
            DropdownMenuItem(
                text = { Text(if (linked) "Change linked repository" else "Link to a repository") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                enabled = linkEnabled,
                onClick = { open = false; onLink() }
            )
            DropdownMenuItem(
                text = { Text("Remove from this list") },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                onClick = { open = false; onRemove() }
            )
        }
    }
}

@Composable
private fun UrlDialog(
    title: String,
    confirm: String,
    initial: String,
    hint: String = "",
    onDismiss: () -> Unit,
    onPick: (() -> Unit)? = null,
    onConfirm: (String, String) -> Unit
) {
    var url by remember { mutableStateOf(initial) }
    var branch by remember { mutableStateOf("") }
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hint.isNotEmpty()) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PathField("Repository URL", url, { url = it }, null, KeyboardType.Uri)
                PathField("Branch (optional)", branch, { branch = it }, null)
                if (onPick != null) {
                    TextButton(onClick = onPick) { Text("Choose from my Codeberg repositories") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(url.trim(), branch.trim()) }, enabled = url.isNotBlank()) {
                Text(confirm)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun UploadDialog(g: GitInfo, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var msg by remember { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    val deletes = g.changes.filter { it.code == "D" }
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = onDismiss,
        title = { Text("Upload my changes?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${g.changeTotal} ${plural(g.changeTotal, "file", "files")} will be saved as a new commit on ${g.branch} and uploaded to ${g.remoteName}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (deletes.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().background(cs.errorContainer, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${deletes.size} ${plural(deletes.size, "file", "files")} will be DELETED from ${g.remoteName}",
                            fontWeight = FontWeight.Bold,
                            color = cs.onErrorContainer
                        )
                        Text(
                            "They exist on ${g.remoteName} but are missing in your folder. If your folder is just an older copy, cancel and use \"Replace my files with ${g.remoteName}'s\" instead.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer
                        )
                        deletes.take(5).forEach {
                            Text(it.path, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = cs.onErrorContainer)
                        }
                        if (deletes.size > 5) Text("+${deletes.size - 5} more", color = cs.onErrorContainer, fontSize = 11.sp)
                    }
                }
                TextField(
                    value = msg,
                    onValueChange = { msg = it },
                    label = { Text("Commit message") },
                    placeholder = { Text("Update from MPP Builder") },
                    shape = RoundedCornerShape(20.dp),
                    colors = softColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(msg) }) {
                Text(
                    if (deletes.isEmpty()) "Upload" else "Upload and delete ${deletes.size}",
                    color = if (deletes.isEmpty()) Color.Unspecified else cs.error
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


@Composable
private fun MirrorDialog(p: MirrorPlan, g: GitInfo, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var msg by remember { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    val host = g.remoteName
    val dels = p.files.filter { it.code == "D" }
    val rest = p.files.filter { it.code != "D" }
    val noop = p.same && g.ahead == 0 && g.behind == 0
    AlertDialog(
        containerColor = cs.surfaceContainerHigh,
        onDismissRequest = onDismiss,
        title = { Text("Make $host match this folder?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when {
                        p.isNew -> "Branch ${p.branch} is not on $host yet. It will be created from this folder."
                        p.same -> "$host already has exactly these files."
                        else -> "${p.branch} on $host gets one new commit: ${p.added} added, ${p.changed} changed, ${p.deleted} deleted. History is kept."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (g.behind > 0 && !p.isNew) {
                    Text(
                        "$host has ${g.behind} newer ${plural(g.behind, "commit", "commits")}. Their changes to these files are overwritten by this folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (g.ahead > 0) {
                    Text(
                        "Your ${g.ahead} ${plural(g.ahead, "commit", "commits")} not uploaded yet become part of this one commit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                if (dels.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().background(cs.errorContainer, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${p.deleted} ${plural(p.deleted, "file", "files")} will be DELETED from $host",
                            fontWeight = FontWeight.Bold,
                            color = cs.onErrorContainer
                        )
                        dels.take(8).forEach {
                            Text(it.path, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = cs.onErrorContainer)
                        }
                        if (p.deleted > 8) Text("+${p.deleted - 8} more", color = cs.onErrorContainer, fontSize = 11.sp)
                    }
                }
                if (rest.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().background(cs.surfaceContainerHighest, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rest.take(8).forEach {
                            Text(
                                (if (it.code == "A") "New  " else "Edit  ") + it.path,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        }
                        val more = p.added + p.changed - 8
                        if (more > 0) Text("+$more more", fontSize = 11.sp, color = cs.onSurfaceVariant)
                    }
                }
                if (!noop) {
                    TextField(
                        value = msg,
                        onValueChange = { msg = it },
                        label = { Text("Commit message") },
                        placeholder = { Text("fix: what changed") },
                        shape = RoundedCornerShape(20.dp),
                        colors = softColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Release notes are built from commit messages. Start with fix:, feat:, bump: or perf: to list it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (noop) onDismiss() else onConfirm(msg) }) {
                Text(
                    when {
                        noop -> "Close"
                        p.same -> "Align history"
                        p.deleted > 0 -> "Mirror and delete ${p.deleted}"
                        else -> "Mirror"
                    },
                    color = if (!noop && p.deleted > 0) cs.error else Color.Unspecified
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CodebergSheet(s: UiState, vm: MainViewModel, onDismiss: () -> Unit, onPick: ((CbRepo) -> Unit)?) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var q by remember { mutableStateOf("") }
    LaunchedEffect(s.cbToken) {
        if (s.cbToken.isNotBlank() && !s.cbLoaded) vm.loadCbRepos()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Codeberg repositories",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (s.cbToken.isBlank()) {
                Text(
                    "Add your Codeberg token in the Setup tab first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                PathField("Search", q, { q = it }, null)
                if (s.cbBusy) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (s.cbError.isNotEmpty()) {
                    Text(s.cbError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = vm::loadCbRepos) { Text("Retry") }
                }
                val list = remember(s.cbRepos, q) {
                    s.cbRepos.filter {
                        q.isBlank() || it.fullName.contains(q, true) || it.description.contains(q, true)
                    }
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    items(list, key = { it.fullName }) { r ->
                        val dest = s.reposDir.trimEnd('/') + "/" + RepoNames.folder(r.name)
                        val added = onPick == null && s.repos.any { it.path == dest }
                        ListItem(
                            modifier = Modifier.clickable {
                                if (onPick != null) {
                                    onPick(r)
                                } else {
                                    onDismiss()
                                    vm.cloneRepo(r.cloneUrl, r.name, "")
                                }
                            },
                            headlineContent = { Text(r.name, fontWeight = FontWeight.SemiBold) },
                            supportingContent = {
                                Text(
                                    if (added) "Added" else r.description.ifBlank { r.fullName },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                if (r.isPrivate) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Private", modifier = Modifier.size(18.dp))
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                if (s.cbLoaded && !s.cbBusy && s.cbError.isEmpty() && list.isEmpty()) {
                    Text(
                        "No repositories found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
