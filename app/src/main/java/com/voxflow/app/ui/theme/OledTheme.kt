package com.voxflow.app.ui.theme
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voxflow.app.core.HistoryEntry
import com.voxflow.app.core.PendingAudio

// Pure OLED Black Colors
val Black = Color(0xFF000000)
val White = Color(0xFFFFFFFF)
val Gray100 = Color(0xFF181818)
val Gray200 = Color(0xFF1A1A1A)
val Gray300 = Color(0xFF2A2A2A)
val Gray400 = Color(0xFF3A3A3A)
val Gray500 = Color(0xFF4A4A4A)
val Gray600 = Color(0xFF5A5A5A)
val Gray700 = Color(0xFF6A6A6A)
val Gray800 = Color(0xFF7A7A7A)
val Gray900 = Color(0xFFA0A0A0)

// Frosted Obsidian Glass
val GlassObsidian = Color(0xD9080808)
val GlassObsidianDark = Color(0xEE080808)
val GlassBorderTop = Color(0x66FFFFFF)
val GlassBorderMid = Color(0x14FFFFFF)
val GlassBorderBottom = Color(0x33FFFFFF)

// Error
val Error = Color(0xFFFF6B6B)
val ErrorContainer = Color(0xFF3D1A1A)
val OnErrorContainer = Color(0xFFFFDADA)

// Dark Color Scheme (always dark for OLED)
fun oledDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = White,
    onPrimary = Black,
    primaryContainer = Gray100,
    onPrimaryContainer = White,
    inversePrimary = Black,
    secondary = Gray900,
    onSecondary = White,
    secondaryContainer = Gray200,
    onSecondaryContainer = White,
    tertiary = White,
    onTertiary = Black,
    tertiaryContainer = Gray100,
    onTertiaryContainer = White,
    background = Black,
    onBackground = White,
    surface = Black,
    onSurface = White,
    surfaceVariant = Gray100,
    onSurfaceVariant = Gray900,
    surfaceTint = White,
    inverseSurface = White,
    inverseOnSurface = Black,
    error = Error,
    onError = White,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,
    outline = Gray300,
    outlineVariant = Gray200,
    scrim = Black.copy(alpha = 0.8f),
    surfaceBright = Gray100,
    surfaceDim = Black,
    surfaceContainer = Gray200,
    surfaceContainerHigh = Gray300,
    surfaceContainerHighest = Gray400,
    surfaceContainerLow = Black,
    surfaceContainerLowest = Black
)

// Material3 Compose Theme
@Composable
fun OledTheme(
    content: @Composable () -> Unit
) {
    Material3(
        colorScheme = oledDarkColorScheme(),
        content = content
    )
}

// Glass Card Modifier
fun Modifier.glassCard(
    cornerRadius: Dp = 16.dp,
    borderAlpha: Float = 0.14f,
    fillColor: Color = GlassObsidianDark
): Modifier = this
    .background(fillColor, RoundedCornerShape(cornerRadius))
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                GlassBorderTop.copy(alpha = borderAlpha),
                GlassBorderMid.copy(alpha = borderAlpha * 0.4f),
                GlassBorderBottom.copy(alpha = borderAlpha * 0.6f)
            )
        ),
        shape = RoundedCornerShape(cornerRadius)
    )

// Glass Surface Composable
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    fillColor: Color = GlassObsidianDark,
    borderAlpha: Float = 0.14f,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.glassCard(cornerRadius, borderAlpha, fillColor),
        color = fillColor,
        shape = RoundedCornerShape(cornerRadius),
        content = content
    )
}

// Status Chip
@Composable
fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    onClick: () -> Unit = {}
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) GlassObsidian else Gray100,
        onClick = onClick,
        border = BorderStroke(1.dp, if (isActive) White.copy(alpha = 0.14f) else Gray300)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) White else Gray900
        )
    }
}

// Action Button (Primary)
@Composable
fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: ButtonVariant = ButtonVariant.PRIMARY
) {
    val colors = when (variant) {
        ButtonVariant.PRIMARY -> ButtonDefaults.buttonColors(
            containerColor = White,
            contentColor = Black
        )
        ButtonVariant.SECONDARY -> ButtonDefaults.buttonColors(
            containerColor = Gray100,
            contentColor = White
        )
        ButtonVariant.DESTRUCTIVE -> ButtonDefaults.buttonColors(
            containerColor = ErrorContainer,
            contentColor = OnErrorContainer
        )
    }

    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = colors
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

enum class ButtonVariant { PRIMARY, SECONDARY, DESTRUCTIVE }

// Toggle Switch
@Composable
fun OledSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = White,
                modifier = Modifier.weight(1f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = White,
                checkedTrackColor = White.copy(alpha = 0.3f),
                uncheckedThumbColor = Gray600,
                uncheckedTrackColor = Gray200
            )
        )
    }
}

// Text Field
@Composable
fun OledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    isError: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = Gray600
            )
        },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = White),
        singleLine = singleLine,
        isError = isError,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = White.copy(alpha = 0.28f),
            unfocusedBorderColor = Gray300,
            focusedContainerColor = GlassObsidianDark,
            unfocusedContainerColor = GlassObsidianDark,
            cursorColor = White,
            errorBorderColor = Error
        )
    )
}

// Tab Button
@Composable
fun TabButton(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) GlassObsidian else Color.Transparent,
        onClick = onClick,
        border = if (isSelected) BorderStroke(1.dp, White.copy(alpha = 0.14f)) else null
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) White else Gray600
        )
    }
}

// Language Selector
@Composable
fun LanguageSelector(
    selectedLanguage: String,
    onLanguageSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("HINGLISH" to "Hinglish", "ENGLISH" to "English", "HINDI" to "हिन्दी").forEach { (mode, label) ->
            TabButton(
                text = label,
                isSelected = selectedLanguage == mode,
                onClick = { onLanguageSelected(mode) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// Permission Status Pill
@Composable
fun PermissionPill(
    label: String,
    isGranted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isGranted) GlassObsidian else ErrorContainer,
        onClick = onClick,
        border = BorderStroke(1.dp, if (isGranted) White.copy(alpha = 0.14f) else Error)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isGranted) "✓" else "✕",
                style = MaterialTheme.typography.labelSmall,
                color = if (isGranted) White else Error
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isGranted) White else OnErrorContainer
            )
        }
    }
}

// Model Badge
@Composable
fun ModelBadge(
    modelName: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Gray100,
        border = BorderStroke(1.dp, Gray300)
    ) {
        Text(
            text = modelName,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Gray900
        )
    }
}

// History Item Card
@Composable
fun HistoryCard(
    entry: HistoryEntry,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 12.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTimestamp(entry.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Gray600
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = White,
                        modifier = Modifier.clickable(onClick = onCopy)
                    )
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelSmall,
                        color = Error,
                        modifier = Modifier.clickable(onClick = onDelete)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = entry.cleanText,
                style = MaterialTheme.typography.bodyMedium,
                color = White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.packageName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "via ${entry.packageName.substringAfterLast('.')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Gray600
                )
            }
        }
    }
}

private fun formatTimestamp(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    return when {
        diff < 60000 -> "Just now"
        diff < 3600000 -> "${diff / 60000}m ago"
        diff < 86400000 -> "${diff / 3600000}h ago"
        else -> "${diff / 86400000}d ago"
    }
}

// Pending Audio Item
@Composable
fun PendingAudioItem(
    audio: PendingAudio,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clip ${audio.id.takeLast(6)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = White
                )
                Text(
                    text = "${audio.sizeBytes / 1024} KB • ${formatTimestamp(audio.timestamp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Gray600
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Retry",
                    style = MaterialTheme.typography.labelSmall,
                    color = White,
                    modifier = Modifier.clickable(onClick = onRetry)
                )
                Text(
                    text = "Delete",
                    style = MaterialTheme.typography.labelSmall,
                    color = Error,
                    modifier = Modifier.clickable(onClick = onDelete)
                )
            }
        }
    }
}
