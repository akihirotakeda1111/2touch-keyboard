package com.example.twotouchkeyboard

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class InputTryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableSettingsEdgeToEdge()
        val repository = SettingsRepository(applicationContext)
        setContent {
            KeyboardSettingsTheme {
                val longPress by repository.longPressSettings.collectAsStateWithLifecycle(LongPressSettings())
                InputTryScreen(longPress, onBack = { finish() })
            }
        }
    }
}

@Composable
private fun InputTryScreen(longPress: LongPressSettings, onBack: () -> Unit) {
    val (scenario, selectScenario) = remember { mutableStateOf(InputTryScenarios.all.first()) }
    // 入力内容は種類ごとに画面内だけで保持し、パスワードも含めて保存状態には書き出さない。
    val inputs = remember { mutableStateMapOf<Int, String>() }
    val profile = remember(scenario) {
        InputFieldProfileResolver.resolve(EditorInfo().apply { inputType = scenario.inputType })
    }
    val focus = remember { FocusRequester() }
    var focusAfterSwitch by remember { mutableStateOf(false) }

    SettingsPage(title = "お試し入力", onBack = onBack) {
        SettingsGroup("入力欄の種類") {
            SettingsDropdown(
                title = scenario.title,
                selected = scenario,
                options = InputTryScenarios.all,
                optionLabel = { it.title },
            ) {
                focusAfterSwitch = true
                selectScenario(it)
            }
        }
        Text(
            text = "${profile.preferredMode.label()}で開始  ·  " +
                "変換${if (profile.conversionEnabled) "あり" else "なし"}  ·  " +
                "モード切替${if (profile.modeSwitchEnabled) "可" else "不可"}",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 種類を変えたときに直前の入力欄の選択範囲や変換中の状態を引き継がない。
        key(scenario.inputType) {
            val text = inputs[scenario.inputType].orEmpty()
            OutlinedTextField(
                value = text,
                onValueChange = { inputs[scenario.inputType] = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("入力欄") },
                placeholder = { Text(scenario.hint) },
                trailingIcon = {
                    if (text.isNotEmpty()) {
                        IconButton(onClick = { inputs.remove(scenario.inputType) }) {
                            Icon(Icons.Filled.Clear, contentDescription = "この欄をクリア")
                        }
                    }
                },
                keyboardOptions = scenario.keyboardOptions,
                visualTransformation = scenario.visualTransformation,
                textStyle = MaterialTheme.typography.titleLarge,
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
            )
            LaunchedEffect(Unit) {
                if (focusAfterSwitch) {
                    focus.requestFocus()
                    focusAfterSwitch = false
                }
            }
        }
        LongPressGuide(longPress, profile)
    }
}

@Composable
private fun LongPressGuide(longPress: LongPressSettings, profile: InputFieldProfile) {
    val conversionHint = when {
        !profile.conversionEnabled -> "この入力欄では変換できません"
        longPress.characterType == LongPressDelay.DISABLED -> "変換・空白キーの長押しは無効です"
        profile.preferredMode == InputMode.NUMBER -> "ひらがなか英字に切り替え、未確定のまま変換・空白を長押し"
        profile.preferredMode == InputMode.ALPHABET -> "「abc」を確定せずに変換・空白を長押しして「ABC」を選択"
        else -> "「がっこう」を確定せずに変換・空白を長押しして「ｶﾞｯｺｳ」を選択"
    }
    SettingsGroup("長押しを試す") {
        SettingsRow("文字種変換", description = conversionHint) {
            Text(
                if (profile.conversionEnabled) longPress.characterType.label() else "対象外",
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            )
        }
        SettingsDivider()
        SettingsRow(
            title = "連続操作",
            description = if (longPress.repeatStart == LongPressDelay.DISABLED) {
                "左右移動・削除は1回ずつ動作します"
            } else {
                "「←」「→」または「削除」を長押し"
            },
        ) {
            Text(
                longPress.repeatStart.label(),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun InputMode.label(): String = when (this) {
    InputMode.HIRAGANA -> "ひらがな"
    InputMode.ALPHABET -> "英字"
    InputMode.NUMBER -> "数字"
}
