@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.JobKind
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.PathUtil
import app.ftl.mppbuilder.Phase
import app.ftl.mppbuilder.TermuxBridge
import app.ftl.mppbuilder.UiState

private const val TERMUX_ONCE =
    "mkdir -p ~/.termux; sed -i '/allow-external-apps/d' ~/.termux/termux.properties 2>/dev/null; echo 'allow-external-apps=true' >> ~/.termux/termux.properties; termux-reload-settings; ls /sdcard >/dev/null 2>&1 || termux-setup-storage"

@Composable
internal fun SetupTab(s: UiState, vm: MainViewModel, onTheme: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshEnv()
    }
    val reposPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { PathUtil.treeToPath(it) }?.let(vm::setReposDir)
    }
    val setupNow = s.kind == JobKind.SETUP

    SectionCard("Folders") {
        PathField("Repositories folder", s.reposDir, vm::setReposDir, onBrowse = { reposPicker.launch(null) })
    }

    SectionCard("Engine") {
        CheckRow("Termux installed", s.termuxInstalled, "Get") {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/")))
        }
        CheckRow("Run-command permission", s.termuxPermission, "Grant") {
            permLauncher.launch(TermuxBridge.PERMISSION)
        }
        CheckRow("All files access", s.allFiles, "Grant") {
            ctx.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${ctx.packageName}")
                )
            )
        }
        Text(
            "One-time, paste in Termux:",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        Text(
            TERMUX_ONCE,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(cs.surfaceContainerHighest, RoundedCornerShape(14.dp))
                .padding(12.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExpButton(
                kind = BtnKind.Outlined,
                onClick = { copyText(ctx, TERMUX_ONCE) },
                modifier = Modifier.weight(0.85f).height(WideH),
                contentPadding = BtnPaddingTight
            ) { BtnContent(Icons.Rounded.ContentCopy, "Copy command") }
            ExpButton(
                onClick = vm::startSetup,
                enabled = s.ready && !s.busy,
                modifier = Modifier.weight(1.15f).height(WideH),
                contentPadding = BtnPaddingTight
            ) { BtnContent(Icons.Rounded.Download, "Install toolchain") }
        }
    }

    if (setupNow && s.buildBusy) BusyCard("Installing toolchain", s.elapsed, null)
    if (setupNow && s.phase == Phase.SUCCESS) NoteCard("Toolchain ready.")
    if (setupNow && s.phase == Phase.FAILED) ErrorCard(s.error)
    if (setupNow && s.log.isNotEmpty()) LogCard("Setup log", s.log, ctx)

    SectionCard("Codeberg") {
        Text(
            "Token needs repository (read and write) and user (read). Used for cloning, syncing and pushing.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        SecretField("Access token", s.cbToken, vm::setCbToken)
        if (s.cbUser.isNotEmpty()) {
            Text(
                "Connected as ${s.cbUser}",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.tertiary
            )
        }
        if (s.cbError.isNotEmpty()) {
            Text(s.cbError, style = MaterialTheme.typography.bodyMedium, color = cs.error)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExpButton(
                onClick = vm::connectCodeberg,
                enabled = s.cbToken.isNotBlank() && !s.cbBusy,
                modifier = Modifier.weight(1f).height(WideH),
                contentPadding = BtnPaddingTight
            ) {
                if (s.cbBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    BtnContent(Icons.Rounded.Verified, if (s.cbUser.isEmpty()) "Connect" else "Verify")
                }
            }
            if (s.cbToken.isNotEmpty()) {
                ExpButton(
                    kind = BtnKind.Outlined,
                    onClick = vm::disconnectCodeberg,
                    modifier = Modifier.weight(1f).height(WideH),
                    contentPadding = BtnPaddingTight
                ) { BtnContent(Icons.Rounded.LinkOff, "Disconnect") }
            }
        }
        ExpButton(
            kind = BtnKind.Outlined,
            onClick = {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://codeberg.org/user/settings/applications"))
                )
            },
            modifier = Modifier.fillMaxWidth().height(WideH)
        ) { BtnContent(Icons.Rounded.VpnKey, "Create token") }
    }

    SectionCard("GitHub Packages") {
        Text(
            "Morphe plugin and patcher download from GitHub Packages. Token needs read:packages.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant
        )
        PathField("GitHub username", s.user, vm::setUser, null)
        SecretField("Personal access token", s.token, vm::setToken)
    }

    AppCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onTheme)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IconBadge(Icons.Rounded.Palette, container = cs.primary, tint = cs.onPrimary, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text("Theme", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Mode, color, bottom bar, text and UI scaling",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
        }
    }
}
