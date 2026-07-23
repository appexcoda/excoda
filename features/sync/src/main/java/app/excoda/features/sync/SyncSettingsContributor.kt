package app.excoda.features.sync

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.excoda.core.settings.SettingsContributor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SyncSettingsViewModel @Inject constructor(
    private val repository: SyncSettingsRepository,
) : ViewModel() {
    val settings: StateFlow<SyncSettings?> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null,
    )

    fun saveSettings(settings: SyncSettings) {
        viewModelScope.launch {
            repository.updateSettings(settings)
        }
    }
}

object SyncSettingsContributor : SettingsContributor {
    override val moduleName: String = "Sync"

    @Composable
    override fun SettingsEntry(
        fileUri: String,
        onClose: () -> Unit
    ) {
        val context = LocalContext.current
        val viewModel: SyncSettingsViewModel = hiltViewModel()
        val savedSettings by viewModel.settings.collectAsState()
        
        val currentSettings = savedSettings ?: return

        var name by remember(currentSettings) { mutableStateOf(currentSettings.name) }
        var password by remember(currentSettings) { mutableStateOf(currentSettings.password) }
        var serverName by remember(currentSettings) { mutableStateOf(currentSettings.serverName) }
        var remoteFolder by remember(currentSettings) { mutableStateOf(currentSettings.remoteFolder) }
        var localFolder by remember(currentSettings) { mutableStateOf(currentSettings.localFolder) }

        val latestName by rememberUpdatedState(name)
        val latestPassword by rememberUpdatedState(password)
        val latestServerName by rememberUpdatedState(serverName)
        val latestRemoteFolder by rememberUpdatedState(remoteFolder)
        val latestLocalFolder by rememberUpdatedState(localFolder)

        DisposableEffect(Unit) {
            onDispose {
                viewModel.saveSettings(
                    SyncSettings(
                        name = latestName,
                        password = latestPassword,
                        serverName = latestServerName,
                        remoteFolder = latestRemoteFolder,
                        localFolder = latestLocalFolder
                    )
                )
            }
        }

        val launcher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree()
        ) { uri ->
            uri?.let {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                localFolder = it.toString()
            }
        }

        val displayLocalPath = remember(localFolder) {
            if (localFolder.isEmpty()) ""
            else {
                try {
                    val uri = localFolder.toUri()
                    val path = uri.path ?: ""
                    if (path.contains(":")) {
                        path.substringAfterLast(":")
                    } else {
                        path
                    }
                } catch (_: Exception) {
                    localFolder
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )
            OutlinedTextField(
                value = serverName,
                onValueChange = { serverName = it },
                label = { Text("Server address or hostname") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = remoteFolder,
                onValueChange = { remoteFolder = it },
                label = { Text("Remote folder") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = displayLocalPath,
                onValueChange = { },
                label = { Text("Local folder (Tap to choose)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { launcher.launch(null) },
                enabled = false,
                readOnly = true
            )
        }
    }
}