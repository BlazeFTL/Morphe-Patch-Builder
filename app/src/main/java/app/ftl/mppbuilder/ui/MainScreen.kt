@file:OptIn(ExperimentalMaterial3Api::class)

package app.ftl.mppbuilder.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ftl.mppbuilder.MainViewModel

private val TITLES = listOf("Repository", "Build", "Release", "Setup")
private val ICONS = listOf(Icons.Filled.Home, Icons.Filled.Build, Icons.Filled.Share, Icons.Filled.Settings)

@Composable
fun MainScreen(vm: MainViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val snack = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshEnv()
        vm.setForeground(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setForeground(false) }
    LaunchedEffect(Unit) { vm.events.collect { snack.showSnackbar(it) } }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = cs.background,
        topBar = {
            LargeTopAppBar(
                title = { Text(TITLES[tab]) },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = cs.background,
                    scrolledContainerColor = cs.surfaceContainer
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = cs.surfaceContainer) {
                TITLES.forEachIndexed { i, title ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(ICONS[i], contentDescription = null) },
                        label = { Text(title) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = cs.primaryContainer)
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        AnimatedContent(
            targetState = tab,
            modifier = Modifier.padding(pad),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { w -> w / 8 * dir }) togetherWith
                    (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                        slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> -w / 8 * dir })
            },
            label = "tabs"
        ) { t ->
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (t) {
                    0 -> RepoTab(s, vm)
                    1 -> BuildTab(s, vm, { tab = 0 }) { tab = 2 }
                    2 -> ReleaseTab(s, vm, { tab = 0 }) { tab = 3 }
                    else -> SetupTab(s, vm)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
