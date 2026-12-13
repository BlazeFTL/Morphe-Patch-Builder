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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
    title.endsWith("log") -> Icons.Filled.Info
    title == "Engine" -> Icons.Filled.Settings
    title == "Codeberg" -> Icons.Filled.Person
    title == "Folders" -> Icons.Filled.Home
    title == "GitHub Packages" -> Icons.Filled.Lock
    title == "Where it goes" -> Icons.Filled.Share
    title == "File to upload" -> Icons.Filled.Add
    title == "Release details" -> Icons.Filled.Edit
    title == "Auto-sync" -> Icons.Filled.Refresh
    else -> Icons.Filled.Build
}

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
        Box(
            Modifier
                .size(12.dp)
                .background(if (ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error, CircleShape)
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
        trailingIcon = if (onBrowse == null) null else ({ TextButton(onClick = onBrowse) { Text("Browse") } })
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
        trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } }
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
    AppCard(container = MaterialTheme.colorScheme.errorContainer, outlined = false) {
        Text(
            text.ifBlank { "Failed." },
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}

@Composable
internal fun NoteCard(text: String) {
    AppCard(container = MaterialTheme.colorScheme.tertiaryContainer, outlined = false) {
        Text(
            text,
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
internal fun LogCard(title: String, log: String, ctx: Context) {
    val logScroll = rememberScrollState()
    LaunchedEffect(log) { logScroll.scrollTo(logScroll.maxValue) }
    SectionCard(title) {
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
        ExpButton(onClick = { copyText(ctx, log) }, kind = BtnKind.Outlined) { Text("Copy log") }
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
