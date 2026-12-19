@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.Releaser
import app.ftl.mppbuilder.UiState

@Composable
internal fun ReleaseTab(s: UiState, vm: MainViewModel, goRepo: () -> Unit, goSetup: () -> Unit) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::pickMpp)
    }
    var confirm by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    val repo = s.active
    if (repo == null) {
        SectionCard("Release") {
            Text(
                "Add a repository first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExpButton(onClick = goRepo) { Text("Open Repository") }
        }
        return
    }

    val r = s.rel
    val f = Releaser.form(s)
    val key = "${f.owner}/${f.repo}"
    LaunchedEffect(key, s.cbToken, f.remoteOk) { vm.loadReleases() }
    LaunchedEffect(key, r.loadedFor, r.latestTag, f.branch, s.cbToken, r.commitsFor) { vm.loadCommits() }
    val canPublish = f.remoteOk && s.cbToken.isNotBlank() && f.fileName.isNotEmpty() && !r.busy && !s.busy

    SectionCard("Where it goes") {
        if (!f.remoteOk) {
            Text(
                "This folder is not linked to a Codeberg repository. Link it in the Repository tab first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            ExpButton(onClick = goRepo) { Text("Open Repository") }
        } else {
            Text(key, style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    r.loading -> "Checking latest release"
                    r.latestTag.isEmpty() -> "No release found yet."
                    else -> "Latest release: ${r.latestTag}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (r.loadError.isNotEmpty()) {
                Text(r.loadError, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (s.cbToken.isBlank()) {
                Text(
                    "Connect Codeberg in Setup to publish.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                ExpButton(onClick = goSetup) { Text("Open Setup") }
            } else {
                ExpButton(onClick = { vm.loadReleases(true) }, enabled = !r.loading, kind = BtnKind.Outlined) {
                    BtnContent(Icons.Rounded.Sync, "Refresh")
                }
            }
        }
    }

    SectionCard("File to upload") {
        if (f.fileName.isEmpty()) {
            Text(
                "No .mpp yet. Build one in the Build tab, or choose a file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(f.fileName, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            Text(
                if (r.fileUri.isNotEmpty()) "A file you chose" else "Your last build",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExpButton(onClick = { picker.launch(arrayOf("*/*")) }) { BtnContent(Icons.Rounded.FolderOpen, "Choose a file") }
            if (r.fileUri.isNotEmpty() && s.lastMpp.isNotEmpty()) {
                ExpButton(kind = BtnKind.Outlined, onClick = { vm.editRelease { it.copy(fileUri = "", fileName = "") } }) {
                    BtnContent(Icons.Rounded.History, "Use last build")
                }
            }
        }
    }

    SectionCard("Release details") {
        PathField("Version", f.version, { v -> vm.editRelease { it.copy(version = v) } }, null)
        if (f.fileVersion != null && f.fileVersion != f.version) {
            Text(
                "This file was built as ${f.fileVersion}, but you are releasing ${f.version}. Rebuild with Version override ${f.version} so the file and the bundle match.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            ExpButton(onClick = { vm.setVersion(f.version) }, kind = BtnKind.Outlined) { Text("Set build version to ${f.version}") }
        }
        TextField(
            value = f.notes,
            onValueChange = { v -> vm.editRelease { it.copy(notes = v) } },
            label = { Text("Release notes (changelog)") },
            minLines = 4,
            maxLines = 12,
            shape = RoundedCornerShape(20.dp),
            colors = softColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            if (r.commitsLoading) {
                "Reading commits from Codeberg"
            } else {
                "Built from ${f.commitCount} commits since ${r.latestTag.ifEmpty { "the start" }}. ${f.listedCount} listed: only commits starting with fix:, feat:, bump: or perf: are included."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if ((s.git?.dirty == true) || ((s.git?.ahead ?: 0) > 0)) {
            Text(
                "Edits you have not uploaded are not in this list. Change the notes if needed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (r.notes.isNotEmpty()) {
            ExpButton(onClick = { vm.editRelease { it.copy(notes = "") } }, kind = BtnKind.Outlined) { Text("Regenerate from commits") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Update repo files on ${f.branch}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Writes the new version and changelog into ${r.bundlePath}, CHANGELOG.md, gradle.properties and patches-list.json in one commit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = r.updateBundle, onCheckedChange = { v -> vm.editRelease { it.copy(updateBundle = v) } })
        }
        ExpButton(onClick = { advanced = !advanced }, kind = BtnKind.Outlined) {
            BtnContent(if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (advanced) "Hide advanced" else "Advanced")
        }
        if (advanced) {
            AutoField("Tag", r.tag, f.tag) { v -> vm.editRelease { it.copy(tag = v) } }
            AutoField("File name on the release", r.assetName, f.assetName) { v -> vm.editRelease { it.copy(assetName = v) } }
            AutoField("Branch the tag points at", r.branch, f.branch) { v -> vm.editRelease { it.copy(branch = v) } }
            PathField("Bundle file", r.bundlePath, { v -> vm.editRelease { it.copy(bundlePath = v) } }, null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Mark as pre-release", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = r.prerelease, onCheckedChange = { v -> vm.editRelease { it.copy(prerelease = v) } })
            }
        }
    }

    Text(
        "Will create ${f.tag}, upload ${f.assetName}" +
            (if (r.updateBundle) " and update repo files on ${f.branch}." else "."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (r.busy) {
        BusyCard(r.step, -1, null)
    } else {
        ExpButton(kind = BtnKind.Filled, 
            onClick = { confirm = true },
            enabled = canPublish,
            modifier = Modifier.fillMaxWidth().height(WideH)
        ) { BtnContent(Icons.Rounded.RocketLaunch, "Publish ${f.tag}") }
    }

    if (r.doneMsg.isNotEmpty()) {
        NoteCard(
            if (r.bundleError.isEmpty()) "${r.doneMsg}${if (r.updateBundle) " and updated repo files." else "."}" else r.doneMsg
        )
        if (r.doneUrl.isNotEmpty()) {
            ExpButton(kind = BtnKind.Outlined, onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.doneUrl))) }) {
                BtnContent(Icons.AutoMirrored.Rounded.OpenInNew, "Open release page")
            }
        }
        if (r.bundleError.isEmpty() && r.updateBundle && (s.git?.behind ?: 0) > 0) {
            Text(
                "Codeberg now has one newer commit than your folder. Use \"Get latest\" in the Repository tab if you want it here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (r.bundleError.isNotEmpty()) {
        ErrorCard("The release is published, but the repo files were not updated: ${r.bundleError}")
        ExpButton(onClick = vm::retryBundle, enabled = !r.busy) { Text("Retry repo files update") }
    }
    if (r.error.isNotEmpty()) ErrorCard(r.error)

    if (confirm) {
        AlertDialog(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            onDismissRequest = { confirm = false },
            title = { Text("Publish ${f.tag}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This creates a public release on ${f.owner}/${f.repo} and uploads ${f.assetName}.")
                    if (r.updateBundle) {
                        Text(
                            "It also commits CHANGELOG.md, gradle.properties, patches-list.json and ${r.bundlePath} on ${f.branch} so the bundle points to version ${f.version}.",
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.publishRelease()
                }) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AutoField(label: String, raw: String, auto: String, onChange: (String) -> Unit) {
    TextField(
        value = raw,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(auto) },
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
            colors = softColors(),
        modifier = Modifier.fillMaxWidth()
    )
}
