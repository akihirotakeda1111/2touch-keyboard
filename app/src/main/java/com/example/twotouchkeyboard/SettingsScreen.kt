package com.example.twotouchkeyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.twotouchkeyboard.dictionary.UserDictionarySection
import kotlinx.coroutines.launch

@Composable
internal fun SettingsScreen(
    repository: SettingsRepository,
    onOpenInputTry: () -> Unit,
    onOpenImeSettings: () -> Unit,
    onOpenImePicker: () -> Unit,
    onClearCandidateUsageHistory: () -> Unit,
) {
    val hiraganaMode by repository.hiraganaInputMode.collectAsStateWithLifecycle(
        initialValue = CharacterInputMethod.TWOTOUCH,
    )
    val alphanumericWidth by repository.hiraganaAlphanumericWidth.collectAsStateWithLifecycle(
        initialValue = HiraganaAlphanumericWidth.FULL_WIDTH,
    )
    val alphabetMode by repository.alphabetInputMode.collectAsStateWithLifecycle(
        initialValue = CharacterInputMethod.TOGGLE,
    )
    val toggleAutoCommitTimeoutMs by repository.toggleAutoCommitTimeoutMs.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_TOGGLE_AUTO_COMMIT_TIMEOUT_MS,
    )
    val candidateUsageLearningEnabled by repository.candidateUsageLearningEnabled.collectAsStateWithLifecycle(
        initialValue = SettingsRepository.DEFAULT_CANDIDATE_USAGE_LEARNING_ENABLED,
    )
    val longPress by repository.longPressSettings.collectAsStateWithLifecycle(LongPressSettings())
    val scope = rememberCoroutineScope()

    SettingsPage(
        title = "キーボード設定",
        action = {
            FilledTonalButton(
                onClick = onOpenInputTry,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                if (LocalDensity.current.fontScale <= 1.2f) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("お試し入力")
            }
        },
    ) {
        SettingsGroup("入力方式") {
            InputMethodRow("ひらがな", hiraganaMode) { method ->
                scope.launch { repository.setHiraganaInputMode(method) }
            }
            if (hiraganaMode == CharacterInputMethod.TWOTOUCH) {
                SettingsDivider()
                SettingsDropdown(
                    title = "拡張キーの英数字",
                    selected = alphanumericWidth,
                    options = HiraganaAlphanumericWidth.entries,
                    optionLabel = { "${it.label()}（${it.example()}）" },
                    description = alphanumericWidth.example(),
                    value = alphanumericWidth.label(),
                ) { width ->
                    scope.launch { repository.setHiraganaAlphanumericWidth(width) }
                }
            }
            SettingsDivider()
            InputMethodRow("英字", alphabetMode) { method ->
                scope.launch { repository.setAlphabetInputMode(method) }
            }
            SettingsDivider()
            ToggleAutoCommitTimeoutRow(toggleAutoCommitTimeoutMs) { timeoutMs ->
                scope.launch { repository.setToggleAutoCommitTimeoutMs(timeoutMs) }
            }
        }
        SettingsGroup("長押し") {
            LongPressRow("文字種変換", "変換・空白キーで表記を選択", longPress.characterType) {
                scope.launch { repository.setCharacterTypeDelay(it) }
            }
            SettingsDivider()
            LongPressRow("連続操作の開始", "削除・左右キーの繰り返し", longPress.repeatStart) {
                scope.launch { repository.setRepeatStartDelay(it) }
            }
        }
        SettingsGroup("辞書と学習") {
            UserDictionarySection()
            SettingsDivider()
            SettingsRow(
                title = "変換候補の学習",
                description = "よく選ぶ候補を優先して表示",
                modifier = Modifier.toggleable(candidateUsageLearningEnabled, role = Role.Switch) { enabled ->
                    scope.launch { repository.setCandidateUsageLearningEnabled(enabled) }
                },
            ) {
                Switch(checked = candidateUsageLearningEnabled, onCheckedChange = null)
            }
            SettingsDivider()
            SettingsRow(
                title = "学習履歴を消去",
                description = "ユーザー辞書の登録は残ります",
                modifier = Modifier.clickable(role = Role.Button, onClick = onClearCandidateUsageHistory),
                titleColor = MaterialTheme.colorScheme.error,
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        }
        SettingsGroup("Android の設定") {
            SettingsNavigationRow("キーボードを有効にする", onClick = onOpenImeSettings)
            SettingsDivider()
            SettingsNavigationRow("キーボードを切り替える", onClick = onOpenImePicker)
        }
    }
}

private fun HiraganaAlphanumericWidth.label() = when (this) {
    HiraganaAlphanumericWidth.FULL_WIDTH -> "全角"
    HiraganaAlphanumericWidth.HALF_WIDTH -> "半角"
    HiraganaAlphanumericWidth.HALF_WIDTH_DIGITS_ONLY -> "数字のみ半角"
}

private fun HiraganaAlphanumericWidth.example() = when (this) {
    HiraganaAlphanumericWidth.FULL_WIDTH -> "ＡＢＣ１２３"
    HiraganaAlphanumericWidth.HALF_WIDTH -> "ABC123"
    HiraganaAlphanumericWidth.HALF_WIDTH_DIGITS_ONLY -> "ＡＢＣ123"
}

@Composable
private fun InputMethodRow(
    title: String,
    selected: CharacterInputMethod,
    onSelected: (CharacterInputMethod) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)) {
        val fontScale = LocalDensity.current.fontScale
        val stacked = maxWidth < 258.dp * fontScale
        val controls = @Composable {
            Row(
                modifier = Modifier.width(if (stacked) maxWidth else 190.dp * fontScale)
                    .selectableGroup().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                CharacterInputMethod.entries.forEach { method ->
                    val active = selected == method
                    val label = if (method == CharacterInputMethod.TWOTOUCH) "2タッチ" else "ケータイ打ち"
                    Box(
                        modifier = Modifier.weight(if (method == CharacterInputMethod.TWOTOUCH) 0.85f else 1.15f)
                            .selectable(active, role = Role.RadioButton) { onSelected(method) }
                            .semantics { contentDescription = "$title、$label" }
                            .heightIn(min = 48.dp).padding(4.dp)
                            .background(
                                if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(9.dp),
                            )
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, style = MaterialTheme.typography.labelLarge,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (stacked) {
            Column(Modifier.padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                controls()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                controls()
            }
        }
    }
}

@Composable
private fun ToggleAutoCommitTimeoutRow(timeoutMs: Int, onTimeoutChange: (Int) -> Unit) {
    var text by remember(timeoutMs) { mutableStateOf(timeoutMs.toString()) }
    SettingsRow(title = "ケータイ打ちの自動確定", description = "最後の入力から（0で無効）") {
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                text = input.filter { it.isDigit() }
                text.toIntOrNull()?.let(onTimeoutChange)
            },
            modifier = Modifier.width(92.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f))
                .semantics { contentDescription = "自動確定までの時間（ミリ秒）" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.primary),
            suffix = { Text("ms", style = MaterialTheme.typography.bodySmall) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
        )
    }
}

@Composable
private fun LongPressRow(
    title: String,
    description: String,
    selected: LongPressDelay,
    onSelected: (LongPressDelay) -> Unit,
) {
    SettingsDropdown(
        title = title,
        description = description,
        value = selected.label(),
        selected = selected,
        options = LongPressDelay.entries,
        optionLabel = { if (it == LongPressDelay.DEFAULT) "${it.label()}（標準）" else it.label() },
        onSelected = onSelected,
    )
}
