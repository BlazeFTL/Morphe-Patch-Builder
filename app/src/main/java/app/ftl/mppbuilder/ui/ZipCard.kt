@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.PathUtil
import app.ftl.mppbuilder.RepoZip
import app.ftl.mppbuilder.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
internal fun ZipCard(s: UiState, vm: MainViewModel) {
    val repo = s.active ?: return
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable(repo.path) { mutableStateOf(false) }
    var rel by rememberSaveable(repo.path) { mutableStateOf("") }
    var q by remember(repo.path, rel) { mutableStateOf("") }
    val outPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { PathUtil.treeToPath(it) }?.let(vm::setZipOut)
    }
    LaunchedEffect(repo.path, open, s.git?.head) { vm.loadLayout(true) }

    val layout = if (s.layoutFor == repo.path) s.layout else null
    val atPatch = layout != null && layout.patchRoot.isNotEmpty() && rel == layout.patchRoot
    val atExt = layout != null && layout.extRoot.isNotEmpty() && rel == layout.extRoot
    val busy = s.zip.busy

    val dirs by produceState(emptyList<String>(), repo.path, rel, open, s.git?.head) {
        value = if (open) {
            withContext(Dispatchers.IO) { RepoZip.listDirs(File(repo.path), rel) }
        } else {
            emptyList()
        }
    }

    SectionCard("Zip & folders", Icons.Rounded.FolderZip) {
        Text(
            "Zip patches with their extensions, any folder, or the whole repo. Paths inside the zip match the repo.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { rel = ""; open = true },
                label = { Text("Repo root") },
                leadingIcon = { Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            if (layout != null && layout.patchRoot.isNotEmpty()) {
                AssistChip(onClick = { rel = layout.patchRoot; open = true }, label = { Text("Patches") })
            }
            if (layout != null && layout.extRoot.isNotEmpty()) {
                AssistChip(onClick = { rel = layout.extRoot; open = true }, label = { Text("Extensions") })
            }
            repo.pins.forEach { p ->
                FilterChip(
                    selected = open && rel == p,
                    onClick = { rel = p; open = true },
                    label = { Text(p.substringAfterLast('/')) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        ExpButton(onClick = { open = !open }, kind = BtnKind.Outlined) {
            BtnContent(Icons.Rounded.Folder, if (open) "Hide folders" else "Browse folders")
        }

        if (open) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { rel = rel.substringBeforeLast('/', "") }, enabled = rel.isNotEmpty()) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up")
                }
                Text(
                    if (rel.isEmpty()) "/" else "/$rel",
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { vm.togglePin(rel) }, enabled = rel.isNotEmpty()) {
                    val pinned = rel in repo.pins
                    Icon(
                        if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = "Pin this folder",
                        tint = if (pinned) cs.primary else cs.onSurfaceVariant
                    )
                }
            }

            if (atPatch) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = s.zipPatch, onClick = { vm.setZipPatch(!s.zipPatch) }, label = { Text("Patch") })
                    FilterChip(selected = s.zipExt, onClick = { vm.setZipExt(!s.zipExt) }, label = { Text("Ext") })
                    Text(
                        "Each folder zips as patch + its extensions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            if (dirs.size > 8) PathField("Search folders", q, { q = it }, null)

            val shown = dirs.filter { q.isBlank() || it.contains(q, ignoreCase = true) }
            if (shown.isEmpty()) {
                Text(
                    if (dirs.isEmpty()) "No subfolders here." else "No match.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            shown.forEach { name ->
                val child = if (rel.isEmpty()) name else "$rel/$name"
                val pinned = child in repo.pins
                val extList = if (atPatch && layout != null) layout.extsFor(name) else emptyList()
                Row(
                    Modifier.fillMaxWidth().clickable { rel = child },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (atPatch) {
                            Text(
                                if (extList.isEmpty()) "patch" else "patch + ext: ${extList.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { vm.togglePin(child) }) {
                        Icon(
                            if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = "Pin",
                            tint = if (pinned) cs.primary else cs.onSurfaceVariant
                        )
                    }
                    ExpButton(
                        onClick = {
                            when {
                                atPatch -> vm.zipApp(name)
                                atExt -> vm.zipExtension(name)
                                else -> vm.zipFolder(child)
                            }
                        },
                        enabled = !busy,
                        contentPadding = BtnPaddingTight
                    ) { BtnContent(Icons.Rounded.FolderZip, "Zip") }
                }
            }
        }

        PathField("Zip output folder", s.zipOut, vm::setZipOut, onBrowse = { outPicker.launch(null) })
        if (!s.allFiles) {
            Text(
                "Grant All files access in Setup so zips can be saved.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.error
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpButton(
                onClick = { vm.zipFolder(rel) },
                enabled = !busy && open && rel.isNotEmpty(),
                kind = BtnKind.Tonal,
                modifier = Modifier.weight(1f).height(WideH)
            ) { BtnContent(Icons.Rounded.FolderZip, "This folder") }
            ExpButton(
                onClick = vm::zipRepo,
                enabled = !busy,
                kind = BtnKind.Filled,
                modifier = Modifier.weight(1f).height(WideH)
            ) { BtnContent(Icons.Rounded.FolderZip, "Entire repo") }
        }
    }

    if (busy) {
        val z = s.zip
        BusyCard(
            if (z.total > 0) "Zipping ${z.label}  ${z.done}/${z.total}" else "Zipping ${z.label}",
            -1,
            null
        )
    }
    if (s.zip.path.isNotEmpty()) {
        val z = s.zip
        AppCard(container = cs.tertiaryContainer, outlined = false) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Saved ${File(z.path).name}  (${sizeText(z.size)})",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onTertiaryContainer
                )
                Text(z.path, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = cs.onTertiaryContainer)
                if (z.note.isNotEmpty()) {
                    Text(z.note, style = MaterialTheme.typography.bodySmall, color = cs.onTertiaryContainer)
                }
                ExpButton(kind = BtnKind.Outlined, onClick = { copyText(ctx, z.path) }) {
                    BtnContent(Icons.Rounded.ContentCopy, "Copy path")
                }
            }
        }
    }
    if (s.zip.error.isNotEmpty()) ErrorCard(s.zip.error)
}
