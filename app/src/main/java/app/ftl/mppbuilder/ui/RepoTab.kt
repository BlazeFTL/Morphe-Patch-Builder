@file:OptIn(ExperimentalMaterial3Api::class)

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.GitChange
import app.ftl.mppbuilder.GitInfo
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.PathUtil
import app.ftl.mppbuilder.RepoNames
import app.ftl.mppbuilder.UiState
import app.ftl.mppbuilder.CB_HOST

private sealed interface Dlg {
    data object CloneUrl : Dlg
    data object Link : Dlg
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
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { PathUtil.treeToPath(it) }?.let(vm::addFolder)
    }
    val repo = s.active
    val g = s.git
    val idle = s.ready && !s.busy

    if (s.gitRunning && s.gitLabel.isNotEmpty()) BusyCard(s.gitLabel, -1, null)

    if (repo == null) {
        SectionCard("Add a repository") {
            Text(
                "Clone from Codeberg, paste a repository URL, or open a folder you already have.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { dlg = Dlg.Picker },
                enabled = idle,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Clone from Codeberg") }
            FilledTonalButton(
                onClick = { dlg = Dlg.CloneUrl },
                enabled = idle,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Clone from URL") }
            OutlinedButton(
                onClick = { folderPicker.launch(null) },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Open local folder") }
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

        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        enabled = idle && g != null && g.isRepo,
                        onFetch = vm::gitFetch,
                        onReset = { dlg = Dlg.Discard },
                        onRemove = { dlg = Dlg.Remove }
                    )
                }
                when {
                    g == null -> {
                        if (s.gitRunning) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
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
                            "Plain folder. Connect it to a remote to sync and push.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { dlg = Dlg.Link },
                            enabled = idle,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) { Text("Connect to remote") }
                    }
                    else -> GitBlock(g, vm, idle) {
                        if (g.dirty) {
                            dlg = Dlg.Push
                        } else {
                            vm.gitPush("")
                        }
                    }
                }
            }
        }

        if (s.gitError.isNotEmpty()) ErrorCard(s.gitError)

        if (s.gitLog.isNotBlank()) {
            TextButton(onClick = { showLog = !showLog }) {
                Text(if (showLog || s.gitError.isNotEmpty()) "Hide log" else "Show log")
            }
            if (showLog || s.gitError.isNotEmpty()) LogCard("Git log", s.gitLog, ctx)
        }
    }

    when (dlg) {
        Dlg.Picker -> CodebergSheet(s, vm) { dlg = null }
        Dlg.CloneUrl -> UrlDialog(
            title = "Clone from URL",
            confirm = "Clone",
            initial = "",
            onDismiss = { dlg = null }
        ) { url, branch ->
            dlg = null
            vm.cloneRepo(url, "", branch)
        }
        Dlg.Link -> UrlDialog(
            title = "Connect to remote",
            confirm = "Connect",
            initial = if (s.cbUser.isNotEmpty() && repo != null) "https://$CB_HOST/${s.cbUser}/${repo.name}" else "",
            onDismiss = { dlg = null }
        ) { url, branch ->
            dlg = null
            vm.linkActive(url, branch)
        }
        Dlg.Push -> PushDialog(g?.changeTotal ?: 0, { dlg = null }) { msg ->
            dlg = null
            vm.gitPush(msg)
        }
        Dlg.Discard -> ConfirmDialog(
            title = "Reset to remote?",
            body = "Local edits, new files and unpushed commits on this branch are deleted. This cannot be undone.",
            confirm = "Reset",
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
}

@Composable
private fun GitBlock(g: GitInfo, vm: MainViewModel, idle: Boolean, onPush: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    Box {
        OutlinedButton(onClick = { menu = true }, enabled = idle && g.branches.isNotEmpty()) {
            Text(
                g.branch.ifEmpty { "detached ${g.head}" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            g.branches.forEach { b ->
                val current = b == g.branch
                DropdownMenuItem(
                    text = { Text(b) },
                    leadingIcon = {
                        if (current) Icon(Icons.Filled.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
                    },
                    trailingIcon = if (b in g.local) null else ({ Text("remote", style = MaterialTheme.typography.labelSmall) }),
                    onClick = {
                        menu = false
                        if (!current) vm.gitCheckout(b)
                    }
                )
            }
        }
    }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (g.upstream.isEmpty()) Pill("Not published", cs.surfaceContainerHighest, cs.onSurfaceVariant)
        if (g.behind > 0) Pill("${g.behind} behind", cs.secondaryContainer, cs.onSecondaryContainer)
        if (g.ahead > 0) Pill("${g.ahead} ahead", cs.primaryContainer, cs.onPrimaryContainer)
        if (g.dirty) Pill("${g.changeTotal} changed", cs.tertiaryContainer, cs.onTertiaryContainer)
        if (g.upstream.isNotEmpty() && g.behind == 0 && g.ahead == 0 && !g.dirty) {
            Pill("Up to date", cs.surfaceContainerHighest, cs.onSurfaceVariant)
        }
    }

    if (g.last.isNotEmpty()) {
        Text(
            g.last,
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
                .background(cs.surfaceContainerHighest, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            g.changes.take(8).forEach { ChangeRow(it) }
            if (g.changeTotal > 8) {
                Text(
                    "+${g.changeTotal - 8} more",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(
            onClick = vm::gitSync,
            enabled = idle,
            modifier = Modifier.weight(1f).height(52.dp)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Sync")
        }
        Button(
            onClick = onPush,
            enabled = idle && (g.dirty || g.ahead > 0),
            modifier = Modifier.weight(1f).height(52.dp)
        ) {
            Text(if (g.dirty) "Commit & push" else "Push")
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
            Modifier.size(24.dp).background(bg, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(c.code, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Clone from Codeberg") }, onClick = { open = false; onCodeberg() })
            DropdownMenuItem(text = { Text("Clone from URL") }, onClick = { open = false; onUrl() })
            DropdownMenuItem(text = { Text("Open local folder") }, onClick = { open = false; onFolder() })
        }
    }
}

@Composable
private fun RepoMenu(enabled: Boolean, onFetch: () -> Unit, onReset: () -> Unit, onRemove: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Fetch") },
                enabled = enabled,
                onClick = { open = false; onFetch() }
            )
            DropdownMenuItem(
                text = { Text("Reset to remote") },
                enabled = enabled,
                onClick = { open = false; onReset() }
            )
            DropdownMenuItem(text = { Text("Remove from list") }, onClick = { open = false; onRemove() })
        }
    }
}

@Composable
private fun UrlDialog(
    title: String,
    confirm: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var url by remember { mutableStateOf(initial) }
    var branch by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PathField("Repository URL", url, { url = it }, null, KeyboardType.Uri)
                PathField("Branch (optional)", branch, { branch = it }, null)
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
private fun PushDialog(count: Int, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var msg by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Commit & push") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$count changed file(s) will be committed and pushed.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = msg,
                    onValueChange = { msg = it },
                    label = { Text("Commit message") },
                    placeholder = { Text("Update from MPP Builder") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(msg) }) { Text("Push") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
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
private fun CodebergSheet(s: UiState, vm: MainViewModel, onDismiss: () -> Unit) {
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
                if (s.cbBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
                        val added = s.repos.any { it.path == dest }
                        ListItem(
                            modifier = Modifier.clickable {
                                onDismiss()
                                vm.cloneRepo(r.cloneUrl, r.name, "")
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
                                    Icon(Icons.Filled.Lock, contentDescription = "Private", modifier = Modifier.size(18.dp))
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
