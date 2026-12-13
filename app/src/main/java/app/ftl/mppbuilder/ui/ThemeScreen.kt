@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package app.ftl.mppbuilder.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.BarStyle
import app.ftl.mppbuilder.ColorStyle
import app.ftl.mppbuilder.DEFAULT_SEED
import app.ftl.mppbuilder.SEED_SYSTEM
import app.ftl.mppbuilder.TEXT_SCALE_RANGE
import app.ftl.mppbuilder.TabAnim
import app.ftl.mppbuilder.ThemeMode
import app.ftl.mppbuilder.ThemeSettings
import app.ftl.mppbuilder.ThemeViewModel
import app.ftl.mppbuilder.UI_SCALE_RANGE
import kotlin.math.roundToInt

private val PRESETS: List<Int> = listOf(
    0xFF1A73E8, 0xFF5B5BD6, 0xFF8E44AD, 0xFFD81B60, 0xFFD93025,
    0xFFF57C00, 0xFFF9AB00, 0xFF1E8E3E, 0xFF00897B, 0xFF607D8B
).map { it.toInt() }

private fun parseHex(raw: String): Int? {
    val h = raw.trim().removePrefix("#")
    if (h.length != 6) return null
    val v = h.toLongOrNull(16) ?: return null
    return (0xFF000000L or v).toInt()
}

@Composable
internal fun ThemeScreen(t: ThemeSettings, vm: ThemeViewModel, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val sysFont = LocalContext.current.resources.configuration.fontScale
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var customDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = cs.background,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Theme", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text("Colors, layout and size", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cs.background,
                    scrolledContainerColor = cs.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SettingGroup("Appearance") {
                SettingBlock("Mode") {
                    SegmentedChoice(
                        options = listOf("Auto" to ThemeMode.Auto, "Light" to ThemeMode.Light, "Dark" to ThemeMode.Dark),
                        selected = t.mode
                    ) { v -> vm.update { it.copy(mode = v) } }
                }
                SettingDivider()
                SettingSwitch(
                    title = "Pure black",
                    subtitle = "Pitch-black surfaces in dark mode",
                    checked = t.pureBlack,
                    enabled = t.mode != ThemeMode.Light
                ) { v -> vm.update { it.copy(pureBlack = v) } }
            }

            SettingGroup(
                title = "Colors",
                action = {
                    TextButton(onClick = { vm.update { it.copy(seed = DEFAULT_SEED, style = ColorStyle.Vivid) } }) {
                        Text("Reset")
                    }
                }
            ) {
                SettingBlock("Accent color") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Swatch(
                                brush = Brush.sweepGradient(
                                    0f to Color(0xFFD93025),
                                    0.2f to Color(0xFFF9AB00),
                                    0.4f to Color(0xFF1E8E3E),
                                    0.6f to Color(0xFF1A73E8),
                                    0.8f to Color(0xFF8E44AD),
                                    1f to Color(0xFFD93025)
                                ),
                                selected = t.seed == SEED_SYSTEM
                            ) { vm.update { it.copy(seed = SEED_SYSTEM) } }
                        }
                        PRESETS.forEach { c ->
                            Swatch(brush = SolidColor(Color(c)), selected = t.seed == c) {
                                vm.update { it.copy(seed = c) }
                            }
                        }
                        val customActive = t.seed != SEED_SYSTEM && t.seed !in PRESETS
                        if (customActive) {
                            Swatch(brush = SolidColor(Color(t.seed)), selected = true) { customDialog = true }
                        } else {
                            Swatch(
                                brush = SolidColor(cs.surfaceContainerHighest),
                                selected = false,
                                icon = Icons.Filled.Add
                            ) { customDialog = true }
                        }
                    }
                }
                SettingDivider()
                SettingBlock("Palette style") {
                    SegmentedChoice(
                        options = listOf(
                            "Vivid" to ColorStyle.Vivid,
                            "Standard" to ColorStyle.Standard,
                            "Soft" to ColorStyle.Soft,
                            "Mono" to ColorStyle.Mono
                        ),
                        selected = t.style
                    ) { v -> vm.update { it.copy(style = v) } }
                }
            }

            SettingGroup("Navigation") {
                SettingBlock("Bottom bar") {
                    SegmentedChoice(
                        options = listOf("Docked" to BarStyle.Docked, "Floating" to BarStyle.Floating),
                        selected = t.bar
                    ) { v -> vm.update { it.copy(bar = v) } }
                }
                SettingDivider()
                SettingBlock("Tab animation") {
                    SegmentedChoice(
                        options = listOf("Slide" to TabAnim.Slide, "Fade" to TabAnim.Fade),
                        selected = t.tabAnim
                    ) { v -> vm.update { it.copy(tabAnim = v) } }
                }
            }

            SettingGroup("Size") {
                ScaleBlock(
                    title = "Text size",
                    sample = "Text in the app will look like this",
                    custom = t.customText,
                    value = if (t.customText) t.textScale else sysFont,
                    range = TEXT_SCALE_RANGE,
                    steps = 11,
                    onCustom = { c -> vm.update { it.copy(customText = c) } },
                    onCommit = { v -> vm.update { it.copy(textScale = v) } }
                )
                SettingDivider()
                ScaleBlock(
                    title = "Interface size",
                    sample = "Buttons, cards and spacing scale together",
                    custom = t.customUi,
                    value = if (t.customUi) t.uiScale else 1f,
                    range = UI_SCALE_RANGE,
                    steps = 9,
                    onCustom = { c -> vm.update { it.copy(customUi = c) } },
                    onCommit = { v -> vm.update { it.copy(uiScale = v) } }
                )
            }

            ExpButton(kind = BtnKind.Outlined, onClick = vm::reset) { Text("Reset theme") }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    if (customDialog) {
        CustomColorDialog(
            initial = if (t.seed == SEED_SYSTEM) DEFAULT_SEED else t.seed,
            onDismiss = { customDialog = false }
        ) { c ->
            customDialog = false
            vm.update { it.copy(seed = c) }
        }
    }
}

@Composable
private fun SettingGroup(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (action != null) action()
        }
        AppCard(content = content)
    }
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun SettingBlock(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (trailing != null) trailing()
        }
        content()
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun <T> SegmentedChoice(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val last = options.size - 1
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, option ->
            val label = option.first
            val value = option.second
            val sel = value == selected
            val startTarget = if (sel || i == 0) 20.dp else 6.dp
            val endTarget = if (sel || i == last) 20.dp else 6.dp
            val startR by animateDpAsState(startTarget, spring(dampingRatio = 0.65f, stiffness = 500f), label = "segStart")
            val endR by animateDpAsState(endTarget, spring(dampingRatio = 0.65f, stiffness = 500f), label = "segEnd")
            val bg by animateColorAsState(if (sel) cs.primary else cs.secondaryContainer, label = "segBg")
            val fg by animateColorAsState(if (sel) cs.onPrimary else cs.onSecondaryContainer, label = "segFg")
            val shape = RoundedCornerShape(
                topStart = startR.coerceAtLeast(0.dp),
                topEnd = endR.coerceAtLeast(0.dp),
                bottomEnd = endR.coerceAtLeast(0.dp),
                bottomStart = startR.coerceAtLeast(0.dp)
            )
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(shape)
                    .background(bg)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = fg,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun Swatch(
    brush: Brush,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val radius by animateDpAsState(
        if (selected) 14.dp else 22.dp,
        spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "swatchRadius"
    )
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(radius.coerceAtLeast(0.dp)))
            .background(brush)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ScaleBlock(
    title: String,
    sample: String,
    custom: Boolean,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onCustom: (Boolean) -> Unit,
    onCommit: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var tmp by remember(value) { mutableFloatStateOf(value) }
    SettingBlock(
        title = title,
        subtitle = sample,
        trailing = { Pill("${(tmp * 100).roundToInt()}%", cs.secondaryContainer, cs.onSecondaryContainer) }
    ) {
        SegmentedChoice(
            options = listOf("System" to false, "Custom" to true),
            selected = custom
        ) { c -> onCustom(c) }
        Slider(
            value = tmp,
            onValueChange = { tmp = it },
            onValueChangeFinished = { onCommit(tmp) },
            valueRange = range,
            steps = steps,
            enabled = custom,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }
    val parsed = parseHex(hex)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerHigh,
        title = { Text("Custom color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(if (parsed != null) Color(parsed) else cs.surfaceContainerHighest, CircleShape)
                )
                PathField("Hex (RRGGBB)", hex, { hex = it.take(7) }, null)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (parsed != null) onConfirm(parsed) }, enabled = parsed != null) {
                Text("Apply")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
