@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.ftl.mppbuilder.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ftl.mppbuilder.BarStyle
import app.ftl.mppbuilder.ColorStyle
import app.ftl.mppbuilder.DEFAULT_SEED
import app.ftl.mppbuilder.GlassLevel
import app.ftl.mppbuilder.SEED_SYSTEM
import app.ftl.mppbuilder.TEXT_SCALE_RANGE
import app.ftl.mppbuilder.TabAnim
import app.ftl.mppbuilder.ThemeMode
import app.ftl.mppbuilder.ThemeSettings
import app.ftl.mppbuilder.ThemeViewModel
import app.ftl.mppbuilder.UI_SCALE_RANGE
import kotlin.math.roundToInt

private val PRESETS: List<Int> = listOf(
    0xFF007AFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF3B30,
    0xFFFF9500, 0xFFFFCC00, 0xFF34C759, 0xFF30B0C7, 0xFF8E8E93
).map { it.toInt() }

private fun styleLabel(s: ColorStyle): String = when (s) {
    ColorStyle.Vivid -> "Vivid"
    ColorStyle.Standard -> "Standard"
    ColorStyle.Soft -> "Soft"
    ColorStyle.Mono -> "Monochrome"
}

private fun parseHex(raw: String): Int? {
    val h = raw.trim().removePrefix("#")
    if (h.length != 6) return null
    val v = h.toLongOrNull(16) ?: return null
    return (0xFF000000L or v).toInt()
}

@Composable
internal fun RoundIconButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun ThemeScreen(t: ThemeSettings, vm: ThemeViewModel, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val sysFont = ctx.resources.configuration.fontScale
    var customDialog by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Text("Theme", style = MaterialTheme.typography.headlineSmall, fontSize = 26.sp)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel("Theme mode")
            OptionCard(
                items = listOf("Auto" to ThemeMode.Auto, "Light" to ThemeMode.Light, "Dark" to ThemeMode.Dark),
                selected = t.mode,
                onSelect = { v -> vm.update { it.copy(mode = v) } },
                leading = { m -> ModePreview(m) }
            )

            SectionLabel("Pure black mode")
            OptionCard(
                items = listOf("Standard" to false, "Pure black" to true),
                selected = t.pureBlack,
                onSelect = { v -> vm.update { it.copy(pureBlack = v) } }
            )
            Text(
                "Pure black applies in dark mode.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Theme color", Modifier.weight(1f))
                RoundIconButton(Icons.Filled.Refresh, "Reset color") {
                    vm.update { it.copy(seed = DEFAULT_SEED, style = ColorStyle.Vivid) }
                }
            }
            AppCard {
                FlowRow(
                    Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Swatch(
                            brush = Brush.sweepGradient(
                                0f to Color(0xFFFF3B30),
                                0.2f to Color(0xFFFFCC00),
                                0.4f to Color(0xFF34C759),
                                0.6f to Color(0xFF007AFF),
                                0.8f to Color(0xFFAF52DE),
                                1f to Color(0xFFFF3B30)
                            ),
                            ring = cs.primary,
                            selected = t.seed == SEED_SYSTEM
                        ) { vm.update { it.copy(seed = SEED_SYSTEM) } }
                    }
                    PRESETS.forEach { c ->
                        Swatch(
                            brush = SolidColor(Color(c)),
                            ring = Color(c),
                            selected = t.seed == c
                        ) { vm.update { it.copy(seed = c) } }
                    }
                    val customActive = t.seed != SEED_SYSTEM && t.seed !in PRESETS
                    if (customActive) {
                        Swatch(
                            brush = SolidColor(Color(t.seed)),
                            ring = Color(t.seed),
                            selected = true
                        ) { customDialog = true }
                    } else {
                        Swatch(
                            brush = SolidColor(cs.surfaceContainer),
                            ring = cs.primary,
                            selected = false,
                            icon = Icons.Filled.Add
                        ) { customDialog = true }
                    }
                }
            }

            AppCard {
                Box {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { styleMenu = true }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Color style", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(styleLabel(t.style), color = cs.onSurfaceVariant)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = cs.onSurfaceVariant)
                    }
                    DropdownMenu(
                        expanded = styleMenu,
                        onDismissRequest = { styleMenu = false },
                        containerColor = cs.surfaceContainerLowest
                    ) {
                        ColorStyle.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(styleLabel(st)) },
                                trailingIcon = {
                                    if (st == t.style) Icon(Icons.Filled.Check, contentDescription = null, tint = cs.primary)
                                },
                                onClick = {
                                    styleMenu = false
                                    vm.update { it.copy(style = st) }
                                }
                            )
                        }
                    }
                }
            }

            SectionLabel("Bottom bar")
            OptionCard(
                items = listOf("Floating" to BarStyle.Floating, "Docked" to BarStyle.Docked),
                selected = t.bar,
                onSelect = { v -> vm.update { it.copy(bar = v) } }
            )

            SectionLabel("Tab animation")
            OptionCard(
                items = listOf("Slide" to TabAnim.Slide, "Fade" to TabAnim.Fade),
                selected = t.tabAnim,
                onSelect = { v -> vm.update { it.copy(tabAnim = v) } }
            )

            SectionLabel("Glass bar")
            OptionCard(
                items = listOf("None" to GlassLevel.None, "Standard" to GlassLevel.Standard, "Ultra" to GlassLevel.Ultra),
                selected = t.glass,
                onSelect = { v -> vm.update { it.copy(glass = v) } }
            )

            SectionLabel("Text scaling")
            SegmentedPills(listOf("Follow system", "Custom"), if (t.customText) 1 else 0) { i ->
                vm.update { it.copy(customText = i == 1) }
            }
            ScaleCard(
                enabled = t.customText,
                value = if (t.customText) t.textScale else sysFont,
                range = TEXT_SCALE_RANGE,
                steps = 11,
                sample = "Text in the app will look like this"
            ) { v -> vm.update { it.copy(textScale = v) } }

            SectionLabel("UI scaling")
            SegmentedPills(listOf("Follow system", "Custom"), if (t.customUi) 1 else 0) { i ->
                vm.update { it.copy(customUi = i == 1) }
            }
            ScaleCard(
                enabled = t.customUi,
                value = if (t.customUi) t.uiScale else 1f,
                range = UI_SCALE_RANGE,
                steps = 9,
                sample = "Buttons, cards and spacing scale together"
            ) { v -> vm.update { it.copy(uiScale = v) } }

            Spacer(Modifier.height(6.dp))
            ExpButton(kind = BtnKind.Outlined, onClick = vm::reset, modifier = Modifier.fillMaxWidth()) {
                Text("Reset theme")
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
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
private fun SectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun <T> OptionCard(
    items: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    leading: (@Composable (T) -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    AppCard {
        items.forEachIndexed { i, item ->
            val label = item.first
            val value = item.second
            if (i > 0) {
                HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(value) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (leading != null) leading(value)
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (value == selected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = cs.primary)
                }
            }
        }
    }
}

@Composable
private fun ModePreview(m: ThemeMode) {
    val light = Color(0xFFF2F2F5)
    val dark = Color(0xFF1C1C21)
    val brush: Brush = when (m) {
        ThemeMode.Light -> SolidColor(light)
        ThemeMode.Dark -> SolidColor(dark)
        ThemeMode.Auto -> Brush.horizontalGradient(0f to light, 0.5f to light, 0.5f to dark, 1f to dark)
    }
    Box(
        Modifier
            .size(width = 40.dp, height = 28.dp)
            .background(brush, RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
    )
}

@Composable
private fun Swatch(
    brush: Brush,
    ring: Color,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(Modifier.fillMaxSize().border(3.dp, ring, CircleShape))
        }
        Box(
            Modifier
                .size(if (selected) 30.dp else 38.dp)
                .background(brush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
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
}

@Composable
private fun SegmentedPills(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.surfaceContainerLowest, RoundedCornerShape(26.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) cs.primary else Color.Transparent, label = "segment")
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bg)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (sel) cs.onPrimary else cs.onSurface,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ScaleCard(
    enabled: Boolean,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    sample: String,
    onCommit: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var tmp by remember(value) { mutableFloatStateOf(value) }
    AppCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aa", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Pill("${(tmp * 100).roundToInt()}%", cs.surfaceContainer, cs.onSurface)
            }
            Text(sample, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("A", fontSize = 12.sp, color = cs.onSurfaceVariant)
                Slider(
                    value = tmp,
                    onValueChange = { tmp = it },
                    onValueChangeFinished = { onCommit(tmp) },
                    valueRange = range,
                    steps = steps,
                    enabled = enabled,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text("A", fontSize = 20.sp, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }
    val parsed = parseHex(hex)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLowest,
        title = { Text("Custom color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(48.dp)
                        .background(if (parsed != null) Color(parsed) else cs.surfaceContainer, CircleShape)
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
