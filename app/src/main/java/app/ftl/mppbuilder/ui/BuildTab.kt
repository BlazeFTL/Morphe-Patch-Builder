@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.JobKind
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.PathUtil
import app.ftl.mppbuilder.Phase
import app.ftl.mppbuilder.UiState

@Composable
internal fun BuildTab(s: UiState, vm: MainViewModel, goRepo: () -> Unit, goRelease: () -> Unit) {
    val ctx = LocalContext.current
    val outPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { PathUtil.treeToPath(it) }?.let(vm::setOut)
    }
    val repo = s.active
    if (repo == null) {
        SectionCard("Project") {
            Text(
                "No repository yet. Add one in the Repository tab.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ExpButton(onClick = goRepo) { Text("Open Repository") }
        }
        return
    }

    val g = s.git
    SectionCard(repo.name) {
        val info = buildString {
            if (g != null && g.isRepo) {
                append(g.branch.ifEmpty { "detached" })
                if (g.dirty) append("  ·  ${g.changeTotal} uncommitted")
            } else {
                append("Local folder")
            }
        }
        Text(
            "$info\nBuilds the working tree, including uncommitted edits.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (s.tasks.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                s.tasks.forEach { t ->
                    FilterChip(selected = s.task == t, onClick = { vm.setTask(t) }, label = { Text(t) })
                }
            }
        }
        PathField("Gradle task", s.task, vm::setTask, null)
        PathField("Version override (optional)", s.version, vm::setVersion, null)
        PathField("Output folder", s.out, vm::setOut, onBrowse = { outPicker.launch(null) })
    }

    val buildNow = s.kind == JobKind.BUILD
    if (s.buildBusy && buildNow) {
        BusyCard("Building", s.elapsed, vm::cancel)
    } else {
        ExpButton(kind = BtnKind.Filled, 
            onClick = vm::startBuild,
            enabled = s.ready && !s.busy,
            modifier = Modifier.fillMaxWidth().height(WideH)
        ) {
            BtnContent(Icons.Rounded.Build, "Build .mpp")
        }
    }

    if (buildNow && s.phase == Phase.SUCCESS) {
        AppCard(container = MaterialTheme.colorScheme.tertiaryContainer, outlined = false) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Saved in %d:%02d".format(s.elapsed / 60, s.elapsed % 60),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                SelectionContainer {
                    Text(
                        s.result,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpButton(kind = BtnKind.Outlined, onClick = { copyText(ctx, s.result) }) {
                        BtnContent(Icons.Rounded.ContentCopy, "Copy path")
                    }
                    ExpButton(onClick = goRelease) { BtnContent(Icons.Rounded.RocketLaunch, "Release this build") }
                }
            }
        }
    }
    if (buildNow && s.phase == Phase.FAILED) ErrorCard(s.error)
    if (buildNow && s.log.isNotEmpty()) LogCard("Build log", s.log, ctx)
}
