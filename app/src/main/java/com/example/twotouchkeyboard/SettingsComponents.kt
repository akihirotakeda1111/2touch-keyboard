package com.example.twotouchkeyboard

import android.graphics.Color.TRANSPARENT
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun ComponentActivity.enableSettingsEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(TRANSPARENT),
    )
}

@Composable
internal fun KeyboardSettingsTheme(content: @Composable () -> Unit) {
    val background = colorResource(R.color.keyboard_background)
    val panel = colorResource(R.color.key_function_background)
    val control = colorResource(R.color.key_background)
    val text = colorResource(R.color.key_text)
    val accent = colorResource(R.color.key_space_text)
    val tint = colorResource(R.color.key_space_background)
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = background,
            onBackground = text,
            surface = panel,
            onSurface = text,
            surfaceVariant = control,
            onSurfaceVariant = colorResource(R.color.key_number_text),
            surfaceContainer = control,
            surfaceContainerHigh = control,
            surfaceContainerHighest = control,
            surfaceTint = Color.Transparent,
            primary = accent,
            onPrimary = tint,
            primaryContainer = colorResource(R.color.key_enter_background),
            onPrimaryContainer = colorResource(R.color.key_enter_text),
            secondaryContainer = tint,
            onSecondaryContainer = accent,
            outline = Color(0xFF747B88),
            outlineVariant = colorResource(R.color.candidate_divider),
            error = Color(0xFFFFAAA4),
        ),
        content = content,
    )
}

@Composable
internal fun SettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                    .heightIn(min = 56.dp).padding(start = if (onBack == null) 18.dp else 4.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "設定に戻る")
                    }
                }
                Text(
                    title, modifier = Modifier.weight(1f).semantics { heading() },
                    style = if (LocalDensity.current.fontScale > 1.2f) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp)
                    },
                    fontWeight = FontWeight.Medium,
                )
                action()
            }
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)
                    .padding(bottom = 20.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 7.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface),
        content = content,
    )
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
}

@Composable
internal fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = titleColor)
            if (description != null) {
                Text(
                    description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
internal fun SettingsNavigationRow(
    title: String,
    description: String? = null,
    value: String? = null,
    onClick: () -> Unit,
) {
    SettingsRow(title, Modifier.clickable(role = Role.Button, onClick = onClick), description) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val color = MaterialTheme.colorScheme.onSurfaceVariant
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = color)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = color)
        }
    }
}

@Composable
internal fun <T> SettingsDropdown(
    title: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    description: String? = null,
    value: String? = null,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        title = title,
        modifier = Modifier.clickable(role = Role.DropdownList) { expanded = true },
        description = description,
    ) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val color = MaterialTheme.colorScheme.primary
                if (value != null) Text(value, style = MaterialTheme.typography.titleSmall, color = color)
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = color)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    val current = option == selected
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        trailingIcon = {
                            if (current) {
                                Icon(Icons.Filled.Check, contentDescription = "選択中", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        onClick = {
                            expanded = false
                            if (!current) onSelected(option)
                        },
                    )
                }
            }
        }
    }
}

internal fun LongPressDelay.label(): String = if (this == LongPressDelay.DISABLED) "無効" else "$ms ms"
