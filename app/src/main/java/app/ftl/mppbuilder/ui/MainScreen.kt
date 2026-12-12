@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ftl.mppbuilder.BarStyle
import app.ftl.mppbuilder.GlassLevel
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.TabAnim
import app.ftl.mppbuilder.ThemeSettings
import app.ftl.mppbuilder.ThemeViewModel
import app.ftl.mppbuilder.UiState

private val TITLES = listOf("Repository", "Build", "Release", "Setup")
private val ICONS = listOf(Icons.Filled.Home, Icons.Filled.Build, Icons.Filled.Share, Icons.Filled.Settings)

@Composable
fun MainScreen(vm: MainViewModel, themeVm: ThemeViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val th by themeVm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshEnv()
        vm.setForeground(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setForeground(false) }
    LaunchedEffect(Unit) { vm.events.collect { snack.showSnackbar(it) } }
    BackHandler(enabled = themeOpen) { themeOpen = false }

    val sub = when (tab) {
        0 -> s.active?.let { r ->
            val b = s.git?.branch.orEmpty()
            if (b.isEmpty()) r.name else "${r.name}  ·  $b"
        } ?: "Add or pick a repository"
        1 -> "Build a .mpp on this phone"
        2 -> "Publish a build to Codeberg"
        else -> "Connect Termux and Codeberg"
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(
            targetState = themeOpen,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "page"
        ) { open ->
            if (open) {
                ThemeScreen(th, themeVm) { themeOpen = false }
            } else {
                MainBody(s, vm, th, tab, sub, { tab = it }, { themeOpen = true }, snack)
            }
        }
    }
}

private fun AnimatedContentTransitionScope<Int>.tabTransition(anim: TabAnim): ContentTransform {
    if (anim == TabAnim.Fade) {
        return fadeIn(tween(220)) togetherWith fadeOut(tween(160))
    }
    val dir = if (targetState > initialState) 1 else -1
    return (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
        slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { w -> w / 8 * dir }) togetherWith
        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> -w / 8 * dir })
}

@Composable
private fun MainBody(
    s: UiState,
    vm: MainViewModel,
    th: ThemeSettings,
    tab: Int,
    sub: String,
    onTab: (Int) -> Unit,
    onTheme: () -> Unit,
    snack: SnackbarHostState
) {
    var barPx by remember { mutableIntStateOf(0) }
    val barDp = with(LocalDensity.current) { barPx.toDp() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(TITLES[tab], sub)
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { tabTransition(th.tabAnim) },
                label = "tabs"
            ) { t ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (t) {
                        0 -> RepoTab(s, vm)
                        1 -> BuildTab(s, vm, { onTab(0) }) { onTab(2) }
                        2 -> ReleaseTab(s, vm, { onTab(0) }) { onTab(3) }
                        else -> SetupTab(s, vm, onTheme)
                    }
                    Spacer(Modifier.height(barDp + 24.dp))
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = barDp))
        BottomBar(
            tab = tab,
            th = th,
            onTab = onTab,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { barPx = it.height }
        )
    }
}

@Composable
private fun Header(title: String, sub: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            sub,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomBar(tab: Int, th: ThemeSettings, onTab: (Int) -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val alpha = when (th.glass) {
        GlassLevel.None -> 1f
        GlassLevel.Standard -> 0.78f
        GlassLevel.Ultra -> 0.58f
    }
    val color = cs.surfaceContainerLowest.copy(alpha = alpha)
    val shadow = if (th.glass == GlassLevel.None) 8.dp else 2.dp
    val border: BorderStroke? = if (th.glass == GlassLevel.None) {
        null
    } else {
        BorderStroke(
            1.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f)))
        )
    }
    if (th.bar == BarStyle.Floating) {
        Surface(
            modifier = modifier
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 12.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = color,
            shadowElevation = shadow,
            border = border
        ) {
            NavRow(tab, onTab, Modifier.padding(6.dp))
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = color,
            shadowElevation = shadow,
            border = border
        ) {
            NavRow(tab, onTab, Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun NavRow(tab: Int, onTab: (Int) -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TITLES.forEachIndexed { i, title ->
            NavItem(ICONS[i], title, tab == i, Modifier.weight(1f)) { onTab(i) }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) cs.primaryContainer else Color.Transparent,
        label = "navBackground"
    )
    val fg = if (selected) cs.primary else cs.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Text(
            label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
