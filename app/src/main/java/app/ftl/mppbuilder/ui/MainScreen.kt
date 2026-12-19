@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ftl.mppbuilder.BarStyle
import app.ftl.mppbuilder.MainViewModel
import app.ftl.mppbuilder.TabAnim
import app.ftl.mppbuilder.ThemeSettings
import app.ftl.mppbuilder.ThemeViewModel
import app.ftl.mppbuilder.UiState

private val TITLES = listOf("Repository", "Build", "Release", "Setup")
private val ICONS_ON = listOf(Icons.Rounded.Home, Icons.Rounded.Build, Icons.Rounded.RocketLaunch, Icons.Rounded.Settings)
private val ICONS_OFF = listOf(Icons.Outlined.Home, Icons.Outlined.Build, Icons.Outlined.RocketLaunch, Icons.Outlined.Settings)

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
            transitionSpec = {
                if (targetState) {
                    (fadeIn(tween(220)) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { w -> w / 6 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> -w / 10 })
                } else {
                    (fadeIn(tween(220)) + slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { w -> -w / 10 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> w / 6 })
                }
            },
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
        slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { w -> w / 6 * dir }) togetherWith
        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> -w / 6 * dir })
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
    val cs = MaterialTheme.colorScheme
    val floating = th.bar == BarStyle.Floating

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        topBar = { PageHeader(TITLES[tab], sub) },
        bottomBar = { BottomNav(tab, th.bar, onTab) },
        snackbarHost = { SnackbarHost(snack) }
    ) { inner ->
        val top = inner.calculateTopPadding()
        val barSpace = if (floating) inner.calculateBottomPadding() else 0.dp
        AnimatedContent(
            targetState = tab,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (floating) PaddingValues(top = top) else inner)
                .consumeWindowInsets(if (floating) PaddingValues(top = top) else inner),
            transitionSpec = { tabTransition(th.tabAnim) },
            label = "tabs"
        ) { t ->
            val pageScroll = rememberScrollState()
            CompositionLocalProvider(LocalPageScroll provides pageScroll) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(pageScroll)
                        .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp + barSpace),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (t) {
                        0 -> RepoTab(s, vm)
                        1 -> BuildTab(s, vm, { onTab(0) }) { onTab(2) }
                        2 -> ReleaseTab(s, vm, { onTab(0) }) { onTab(3) }
                        else -> SetupTab(s, vm, onTheme)
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun BottomNav(tab: Int, style: BarStyle, onTab: (Int) -> Unit) {
    if (style == BarStyle.Docked) {
        ShortNavigationBar {
            TITLES.forEachIndexed { i, title ->
                ShortNavigationBarItem(
                    selected = tab == i,
                    onClick = { onTab(i) },
                    icon = { Icon(if (tab == i) ICONS_ON[i] else ICONS_OFF[i], contentDescription = null) },
                    label = { Text(title) }
                )
            }
        }
    } else {
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.8f).widthIn(max = 300.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp
            ) {
                Row(
                    Modifier.padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TITLES.forEachIndexed { i, title ->
                        NavPill(if (tab == i) ICONS_ON[i] else ICONS_OFF[i], title, tab == i, Modifier.weight(1f)) { onTab(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavPill(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) cs.secondaryContainer else Color.Transparent,
        label = "navPillBackground"
    )
    val fg = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg)
        Text(
            label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
