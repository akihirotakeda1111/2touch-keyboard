package com.example.twotouchkeyboard

import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.twotouchkeyboard.candidate.CandidateUsageHistoryManager
import com.example.twotouchkeyboard.update.InstalledAppVersion
import com.example.twotouchkeyboard.update.InstalledAppVersionProvider
import com.example.twotouchkeyboard.update.UpdateCheckResult
import com.example.twotouchkeyboard.update.UpdateDownloadFailure
import com.example.twotouchkeyboard.update.UpdateDownloadResult
import com.example.twotouchkeyboard.update.UpdateDownloader
import com.example.twotouchkeyboard.update.UpdateInstallFailure
import com.example.twotouchkeyboard.update.UpdateInstallResult
import com.example.twotouchkeyboard.update.UpdateInstaller
import com.example.twotouchkeyboard.update.UpdateMetadata
import com.example.twotouchkeyboard.update.UpdateRepository
import java.io.File
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {

    private val settingsRepository by lazy { SettingsRepository(applicationContext) }
    private val updateRepository by lazy { UpdateRepository() }
    private val updateDownloader by lazy { UpdateDownloader(applicationContext) }
    private val updateInstaller by lazy { UpdateInstaller(this) }
    private val installedAppVersionProvider by lazy {
        InstalledAppVersionProvider(applicationContext)
    }

    private var updateUiState by mutableStateOf<UpdateUiState>(UpdateUiState.Hidden)
    private var updateCheckStarted = false
    private var updatePromptDismissed = false
    private var pendingPermissionUpdate: PendingUpdate? = null

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val pendingUpdate = pendingPermissionUpdate ?: return@registerForActivityResult
        if (updateInstaller.canRequestPackageInstalls()) {
            continueInstallation(pendingUpdate, verifyAgain = true)
        } else {
            updateUiState = UpdateUiState.PermissionRequired(pendingUpdate)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updatePromptDismissed = savedInstanceState?.getBoolean(KEY_UPDATE_PROMPT_DISMISSED)
            ?: false
        enableSettingsEdgeToEdge()
        setContent {
            KeyboardSettingsTheme {
                SettingsScreen(
                    repository = settingsRepository,
                    onOpenInputTry = {
                        startActivity(Intent(this, InputTryActivity::class.java))
                    },
                    onOpenImeSettings = {
                        ImeSetupNavigation.openInputMethodSettings(this)
                    },
                    onOpenImePicker = {
                        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                    onClearCandidateUsageHistory = {
                        CandidateUsageHistoryManager.clearAll(applicationContext)
                    },
                )
                UpdateDialogs(
                    state = updateUiState,
                    onLater = ::dismissUpdatePrompt,
                    onUpdate = ::downloadUpdate,
                    onOpenInstallPermission = ::openInstallPermissionSettings,
                )
            }
        }

        checkForUpdates()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_UPDATE_PROMPT_DISMISSED, updatePromptDismissed)
        super.onSaveInstanceState(outState)
    }

    private fun checkForUpdates() {
        if (updateCheckStarted || updatePromptDismissed) return
        updateCheckStarted = true
        lifecycleScope.launch {
            updateDownloader.cleanup()
            val installedVersion = runCatching { installedAppVersionProvider.get() }
                .getOrNull() ?: return@launch
            when (val result = updateRepository.checkForUpdate(installedVersion.versionCode)) {
                is UpdateCheckResult.Available -> {
                    updateUiState = UpdateUiState.Available(
                        metadata = result.metadata,
                        installedVersion = installedVersion,
                    )
                }

                UpdateCheckResult.UpToDate,
                is UpdateCheckResult.Failed,
                -> Unit
            }
        }
    }

    private fun downloadUpdate(metadata: UpdateMetadata, installedVersion: InstalledAppVersion) {
        updateUiState = UpdateUiState.Progress("APKをダウンロードしています…")
        lifecycleScope.launch {
            when (val result = updateDownloader.download(metadata)) {
                is UpdateDownloadResult.Downloaded -> {
                    val pendingUpdate = PendingUpdate(
                        metadata = metadata,
                        installedVersion = installedVersion,
                        apkFile = result.apkFile,
                    )
                    if (updateInstaller.canRequestPackageInstalls()) {
                        continueInstallation(pendingUpdate, verifyAgain = false)
                    } else {
                        pendingPermissionUpdate = pendingUpdate
                        updateUiState = UpdateUiState.PermissionRequired(pendingUpdate)
                    }
                }

                is UpdateDownloadResult.Failed -> {
                    updateUiState = UpdateUiState.Error(
                        metadata = metadata,
                        installedVersion = installedVersion,
                        message = result.reason.userMessage(),
                    )
                }
            }
        }
    }

    private fun openInstallPermissionSettings(pendingUpdate: PendingUpdate) {
        pendingPermissionUpdate = pendingUpdate
        if (updateInstaller.canRequestPackageInstalls()) {
            continueInstallation(pendingUpdate, verifyAgain = true)
            return
        }
        installPermissionLauncher.launch(updateInstaller.createInstallPermissionIntent())
    }

    private fun continueInstallation(pendingUpdate: PendingUpdate, verifyAgain: Boolean) {
        pendingPermissionUpdate = pendingUpdate
        updateUiState = UpdateUiState.Progress(
            if (verifyAgain) "APKを再検証しています…" else "インストーラーを準備しています…",
        )
        lifecycleScope.launch {
            if (verifyAgain &&
                !updateDownloader.verify(pendingUpdate.apkFile, pendingUpdate.metadata.sha256)
            ) {
                updateDownloader.delete(pendingUpdate.apkFile)
                pendingPermissionUpdate = null
                updateUiState = UpdateUiState.Error(
                    metadata = pendingUpdate.metadata,
                    installedVersion = pendingUpdate.installedVersion,
                    message = "APKのSHA-256が一致しません。ファイルを破棄しました。",
                )
                return@launch
            }

            when (val result = updateInstaller.install(
                pendingUpdate.apkFile,
                pendingUpdate.metadata,
            )) {
                UpdateInstallResult.Started -> {
                    pendingPermissionUpdate = null
                    updatePromptDismissed = true
                    updateUiState = UpdateUiState.Hidden
                }

                is UpdateInstallResult.Failed -> {
                    updateDownloader.delete(pendingUpdate.apkFile)
                    pendingPermissionUpdate = null
                    updateUiState = UpdateUiState.Error(
                        metadata = pendingUpdate.metadata,
                        installedVersion = pendingUpdate.installedVersion,
                        message = result.reason.userMessage(),
                    )
                }
            }
        }
    }

    private fun dismissUpdatePrompt() {
        val pendingApk = (updateUiState as? UpdateUiState.PermissionRequired)
            ?.pendingUpdate
            ?.apkFile
        pendingPermissionUpdate = null
        updatePromptDismissed = true
        updateUiState = UpdateUiState.Hidden
        if (pendingApk != null) {
            lifecycleScope.launch { updateDownloader.delete(pendingApk) }
        }
    }

    private companion object {
        const val KEY_UPDATE_PROMPT_DISMISSED = "update_prompt_dismissed"
    }
}

private data class PendingUpdate(
    val metadata: UpdateMetadata,
    val installedVersion: InstalledAppVersion,
    val apkFile: File,
)

private sealed interface UpdateUiState {
    data object Hidden : UpdateUiState
    data class Available(
        val metadata: UpdateMetadata,
        val installedVersion: InstalledAppVersion,
    ) : UpdateUiState

    data class Progress(val message: String) : UpdateUiState
    data class PermissionRequired(val pendingUpdate: PendingUpdate) : UpdateUiState
    data class Error(
        val metadata: UpdateMetadata,
        val installedVersion: InstalledAppVersion,
        val message: String,
    ) : UpdateUiState
}

@Composable
private fun UpdateDialogs(
    state: UpdateUiState,
    onLater: () -> Unit,
    onUpdate: (UpdateMetadata, InstalledAppVersion) -> Unit,
    onOpenInstallPermission: (PendingUpdate) -> Unit,
) {
    when (state) {
        UpdateUiState.Hidden -> Unit
        is UpdateUiState.Available -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text("新しいバージョンがあります") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("現在: ${state.installedVersion.versionName}")
                    Text("最新: ${state.metadata.versionName}")
                }
            },
            dismissButton = {
                TextButton(onClick = onLater) { Text("あとで") }
            },
            confirmButton = {
                TextButton(
                    onClick = { onUpdate(state.metadata, state.installedVersion) },
                ) {
                    Text("更新する")
                }
            },
        )

        is UpdateUiState.Progress -> AlertDialog(
            onDismissRequest = {},
            title = { Text("アプリを更新") },
            text = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    Text(state.message)
                }
            },
            confirmButton = {},
        )

        is UpdateUiState.PermissionRequired -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text("インストールの許可が必要です") },
            text = {
                Text(
                    "Androidの設定で「この提供元のアプリを許可」を有効にしてください。" +
                        "設定から戻るとインストールを続行します。",
                )
            },
            dismissButton = {
                TextButton(onClick = onLater) { Text("あとで") }
            },
            confirmButton = {
                TextButton(
                    onClick = { onOpenInstallPermission(state.pendingUpdate) },
                ) {
                    Text("設定を開く")
                }
            },
        )

        is UpdateUiState.Error -> AlertDialog(
            onDismissRequest = onLater,
            title = { Text("更新できませんでした") },
            text = { Text(state.message) },
            dismissButton = {
                TextButton(onClick = onLater) { Text("あとで") }
            },
            confirmButton = {
                TextButton(
                    onClick = { onUpdate(state.metadata, state.installedVersion) },
                ) {
                    Text("再試行")
                }
            },
        )
    }
}

private fun UpdateDownloadFailure.userMessage(): String = when (this) {
    UpdateDownloadFailure.NETWORK ->
        "APKのダウンロードに失敗しました。通信状態を確認して再試行してください。"

    UpdateDownloadFailure.HTTP ->
        "APKを取得できませんでした。しばらく待ってから再試行してください。"

    UpdateDownloadFailure.INTEGRITY ->
        "APKのSHA-256が一致しません。ファイルを破棄しました。"

    UpdateDownloadFailure.STORAGE ->
        "APKを端末内へ保存できませんでした。空き容量を確認してください。"
}

private fun UpdateInstallFailure.userMessage(): String = when (this) {
    UpdateInstallFailure.INVALID_APK ->
        "APKのアプリIDまたはversionCodeを確認できないため、インストールを中止しました。"

    UpdateInstallFailure.INSTALLER_UNAVAILABLE ->
        "AndroidのPackage Installerを起動できませんでした。"
}
