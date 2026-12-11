package com.erhu.erhu.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.erhu.erhu.core.network.remote.smb.SmbAudioCache
import com.erhu.erhu.core.network.remote.smb.SmbCacheSettings
import com.erhu.erhu.feature.settings.component.SettingsChoiceRow
import com.erhu.erhu.feature.settings.component.SettingsGroup
import com.erhu.erhu.feature.settings.component.SettingsNavigationRow
import com.erhu.erhu.feature.settings.component.SettingsSection
import com.erhu.erhu.feature.settings.component.SettingsSwitchRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SmbCacheSettingsViewModel @Inject constructor(private val cache: SmbAudioCache) : ViewModel() {
    val settings = cache.settings

    fun size(mb: Int) = update { it.copy(sizeMb = mb) }
    fun preload(enabled: Boolean) = update { it.copy(preload = enabled) }
    fun mobile(enabled: Boolean) = update { it.copy(mobileData = enabled) }
    fun clear() { viewModelScope.launch(Dispatchers.IO) { cache.clear() } }

    private fun update(transform: (SmbCacheSettings) -> SmbCacheSettings) {
        viewModelScope.launch(Dispatchers.IO) { cache.updateSettings(transform) }
    }
}

@Composable
internal fun SmbCacheSettingsSection(viewModel: SmbCacheSettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsSection(title = "Network audio cache", footer = "Upcoming SMB songs are partially cached for faster skipping. Older cached audio is removed automatically.") {
        SettingsGroup(selectable = true) {
            SmbAudioCache.sizes.forEach { mb ->
                row {
                    SettingsChoiceRow(
                        title = if (mb == 1024) "1 GB" else "$mb MB",
                        summary = "Preload next ${mb / 256 * 10} tracks",
                        selected = settings.sizeMb == mb,
                        onClick = { viewModel.size(mb) },
                    )
                }
            }
        }
        SettingsGroup {
            row {
                SettingsSwitchRow("Preload upcoming songs", settings.preload, viewModel::preload)
            }
            row {
                SettingsSwitchRow("Preload on mobile data", settings.mobileData, viewModel::mobile,
                    summary = "Uses extra network data to prepare upcoming tracks")
            }
            row {
                SettingsNavigationRow("Clear audio cache", onClick = viewModel::clear,
                    summary = "Remove temporary streamed audio")
            }
        }
    }
}
