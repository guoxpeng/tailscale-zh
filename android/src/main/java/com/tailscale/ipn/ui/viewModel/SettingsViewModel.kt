// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tailscale.ipn.ui.dataSource.SettingsDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class SettingsNav(
    val onNavigateToBugReport: () -> Unit,
    val onNavigateToAbout: () -> Unit,
    val onNavigateToDNSSettings: () -> Unit,
    val onNavigateToSplitTunneling: () -> Unit,
    val onNavigateToTailnetLock: () -> Unit,
    val onNavigateToSubnetRouting: () -> Unit,
    val onNavigateToMDMSettings: () -> Unit,
    val onNavigateToManagedBy: () -> Unit,
    val onNavigateToUserSwitcher: () -> Unit,
    val onNavigateToPermissions: () -> Unit,
    val onNavigateBackHome: () -> Unit,
    val onBackToSettings: () -> Unit,
)

class SettingsViewModelFactory(
    private val dataSource: SettingsDataSource,
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
      return SettingsViewModel(dataSource) as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}

class SettingsViewModel(
    private val dataSource: SettingsDataSource,
) : ViewModel() {
  // Display name for the logged-in user
  val isAdmin: StateFlow<Boolean> =
      dataSource.netmap
          .map { it?.SelfNode?.isAdmin ?: false }
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(5_000),
              false,
          )

  // True if tailnet lock is enabled.  nil if not yet known.
  private val _tailNetLockEnabled = MutableStateFlow<Boolean?>(null)
  val tailNetLockEnabled: StateFlow<Boolean?> = _tailNetLockEnabled.asStateFlow()

  // True if tailscaleDNS is enabled. nil if not yet known.
  val corpDNSEnabled: StateFlow<Boolean?> =
      dataSource.prefs
          .map { it?.CorpDNS }
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(5_000),
              null,
          )

  private val _isClientRemoteLoggingEnabled = MutableStateFlow(true)
  val isClientRemoteLoggingEnabled: StateFlow<Boolean> = _isClientRemoteLoggingEnabled.asStateFlow()

  // 汉化版定制：分流模式 / 代理模式 / 外部广播控制（默认全关）
  private val _isSplitTunnelEnabled = MutableStateFlow(false)
  val isSplitTunnelEnabled: StateFlow<Boolean> = _isSplitTunnelEnabled.asStateFlow()

  private val _isProxyModeEnabled = MutableStateFlow(false)
  val isProxyModeEnabled: StateFlow<Boolean> = _isProxyModeEnabled.asStateFlow()

  private val _isExternalVpnControlEnabled = MutableStateFlow(false)
  val isExternalVpnControlEnabled: StateFlow<Boolean> = _isExternalVpnControlEnabled.asStateFlow()

  init {
    _isClientRemoteLoggingEnabled.value = dataSource.isClientLoggingEnabled()

    val app = com.tailscale.ipn.App.get()
    val prefs = app.getSharedPreferences("proxy_settings", android.content.Context.MODE_PRIVATE)
    _isProxyModeEnabled.value = prefs.getBoolean("proxy_mode_enabled", false)
    _isExternalVpnControlEnabled.value = app.isExternalVpnControlAllowed()

    dataSource.tailnetLockStatus(viewModelScope) { result ->
      result.onSuccess { status -> _tailNetLockEnabled.value = status.Enabled }
    }
  }

  fun toggleIsClientRemoteLoggingEnabled() {
    val enabled = !isClientRemoteLoggingEnabled.value
    _isClientRemoteLoggingEnabled.value = enabled
    dataSource.setClientLoggingEnabled(enabled)
  }

  fun toggleSplitTunnel() {
    _isSplitTunnelEnabled.value = !_isSplitTunnelEnabled.value
  }

  fun toggleProxyMode() {
    val enabled = !_isProxyModeEnabled.value
    _isProxyModeEnabled.value = enabled
    val prefs =
        com.tailscale.ipn.App.get()
            .getSharedPreferences("proxy_settings", android.content.Context.MODE_PRIVATE)
    prefs.edit().putBoolean("proxy_mode_enabled", enabled).apply()
    if (enabled) {
      com.tailscale.ipn.App.get().startProxy()
    } else {
      com.tailscale.ipn.App.get().stopProxy()
    }
  }

  fun toggleExternalVpnControl() {
    val enabled = !_isExternalVpnControlEnabled.value
    _isExternalVpnControlEnabled.value = enabled
    com.tailscale.ipn.App.get().setExternalVpnControlAllowed(enabled)
  }
}
