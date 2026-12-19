@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.ftl.mppbuilder.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("mpp-builder", text))
}

internal val CardShape = RoundedCornerShape(28.dp)
internal val WideH = 40.dp
internal val BtnPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
internal val BtnPaddingTight = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
internal fun AppCard(
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    outlined: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = container),
        border = if (outlined) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)) else null,
        content = content
    )
}

@Composable
internal fun softColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    return TextFieldDefaults.colors(
        focusedContainerColor = cs.surfaceContainerHighest,
        unfocusedContainerColor = cs.surfaceContainerHighest,
        disabledContainerColor = cs.surfaceContainerHighest,
        errorContainerColor = cs.errorContainer,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent
    )
}

internal fun iconFor(title: String): ImageVector = when {
    title.endsWith("log") -> Icons.Rounded.Description
    title == "Engine" -> Icons.Rounded.Terminal
    title == "Codeberg" -> Icons.Rounded.Cloud
    title == "Folders" -> Icons.Rounded.Folder
    title == "GitHub Packages" -> Icons.Rounded.Inventory2
    title == "Where it goes" -> Icons.Rounded.CloudUpload
    title == "File to upload" -> Icons.Rounded.UploadFile
    title == "Release details" -> Icons.Rounded.EditNote
    title == "Auto-sync" -> Icons.Rounded.Sync
    title == "Add a repository" -> Icons.Rounded.CreateNewFolder
    else -> Icons.Rounded.Build
}

internal val LocalPageScroll = androidx.compose.runtime.compositionLocalOf<androidx.compose.foundation.ScrollState?> { null }

@Composable
internal fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    size: Dp = 40.dp
) {
    Box(
        modifier.size(size).background(container, RoundedCornerShape(35)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
internal fun PageHeader(title: String, subtitle: String, onBack: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.background)
            .statusBarsPadding()
            .padding(start = if (onBack == null) 20.dp else 8.dp, end = 20.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun BtnContent(icon: ImageVector?, text: String) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun SectionCard(
    title: String,
    icon: ImageVector = iconFor(title),
    content: @Composable ColumnScope.() -> Unit
) {
    AppCard {
        Column(
            Modifier.animateContentSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconBadge(
                    icon,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    size = 34.dp
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            content()
        }
    }
}

internal enum class BtnKind { Filled, Tonal, Outlined, Danger }

@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource, to: Float = 0.97f): Modifier {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (down) to else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 800f),
        label = "press"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun ExpButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: BtnKind = BtnKind.Tonal,
    contentPadding: PaddingValues = BtnPadding,
    content: @Composable RowScope.() -> Unit
) {
    val shapes = ButtonDefaults.shapes()
    when (kind) {
        BtnKind.Filled -> Button(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            contentPadding = contentPadding,
            content = content
        )
        BtnKind.Tonal -> FilledTonalButton(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            contentPadding = contentPadding,
            content = content
        )
        BtnKind.Outlined -> OutlinedButton(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            contentPadding = contentPadding,
            content = content
        )
        BtnKind.Danger -> OutlinedButton(
            onClick = onClick,
            shapes = shapes,
            modifier = modifier,
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.error.copy(alpha = if (enabled) 1f else 0.38f)
            ),
            contentPadding = contentPadding,
            content = content
        )
    }
}

@Composable
internal fun CheckRow(label: String, ok: Boolean, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
            contentDescription = null,
            tint = if (ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (!ok) {
            ExpButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 18.dp)) {
                Text(action)
            }
        }
    }
}

@Composable
internal fun PathField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    onBrowse: (() -> Unit)?,
    keyboard: KeyboardType = KeyboardType.Text
) {
    TextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = softColors(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        trailingIcon = if (onBrowse == null) null else ({
            IconButton(onClick = onBrowse) { Icon(Icons.Rounded.FolderOpen, contentDescription = "Browse") }
        })
    )
}

@Composable
internal fun SecretField(label: String, value: String, onValue: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    TextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = softColors(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(
                    if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (show) "Hide" else "Show"
                )
            }
        }
    )
}

@Composable
internal fun Pill(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(50)) {
        Text(
            text,
            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
internal fun BusyCard(title: String, elapsed: Long, onCancel: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    AppCard(container = cs.primaryContainer, outlined = false) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LoadingIndicator(color = cs.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onPrimaryContainer
                    )
                    if (elapsed >= 0) {
                        Text(
                            "%d:%02d".format(elapsed / 60, elapsed % 60),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onPrimaryContainer
                        )
                    }
                }
                if (onCancel != null) {
                    ExpButton(onClick = onCancel, kind = BtnKind.Outlined) { Text("Cancel") }
                }
            }
            LinearWavyProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = cs.primary,
                trackColor = cs.primary.copy(alpha = 0.22f)
            )
        }
    }
}

@Composable
internal fun ErrorCard(text: String) {
    val cs = MaterialTheme.colorScheme
    AppCard(container = cs.errorContainer, outlined = false) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.Error, contentDescription = null, tint = cs.onErrorContainer)
            Text(
                text.ifBlank { "Failed." },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onErrorContainer
            )
        }
    }
}

@Composable
internal fun NoteCard(text: String) {
    val cs = MaterialTheme.colorScheme
    AppCard(container = cs.tertiaryContainer, outlined = false) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = cs.onTertiaryContainer)
            Text(
                text,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = cs.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun LogBody(log: String, ctx: Context) {
    val logScroll = rememberScrollState()
    LaunchedEffect(log) { logScroll.scrollTo(logScroll.maxValue) }
    Text(
        log,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(18.dp))
            .verticalScroll(logScroll)
            .padding(12.dp)
    )
    ExpButton(
        onClick = { copyText(ctx, log) },
        kind = BtnKind.Outlined,
        modifier = Modifier.fillMaxWidth().height(WideH)
    ) { BtnContent(Icons.Rounded.ContentCopy, "Copy log") }
}

@Composable
internal fun LogCard(title: String, log: String, ctx: Context) {
    SectionCard(title) { LogBody(log, ctx) }
}

@Composable
internal fun CollapsibleLogCard(title: String, log: String, ctx: Context, open: Boolean, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "logChevron"
    )
    val lines = remember(log) { log.count { it == '\n' } + 1 }
    AppCard {
        Column(Modifier.animateContentSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconBadge(
                    iconFor(title),
                    container = cs.secondaryContainer,
                    tint = cs.onSecondaryContainer,
                    size = 34.dp
                )
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (open) "Tap to hide" else "$lines ${if (lines == 1) "line" else "lines"} · tap to show",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (open) "Hide log" else "Show log",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation }
                )
            }
            if (open) {
                Column(
                    Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) { LogBody(log, ctx) }
            }
        }
    }
}

@Composable
internal fun ExpressiveLoader(modifier: Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "loader")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "rotation"
    )
    val morph by transition.animateFloat(
        initialValue = 18f,
        targetValue = 50f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "morph"
    )
    Box(
        modifier
            .graphicsLayer {
                rotationZ = rotation
                shape = RoundedCornerShape(morph.toInt())
                clip = true
            }
            .background(color)
    )
}
