package com.app.ralaunch.feature.main.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class GameInfoEditViewModel : ViewModel() {
    private val versions = MutableStateFlow<Map<RuntimeType, List<String>>>(emptyMap())
    val uiState = versions.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            versions.value = RuntimeManager.supportedTypes
                .associateWith(RuntimeManager::getInstalledVersions)
        }
    }
}
