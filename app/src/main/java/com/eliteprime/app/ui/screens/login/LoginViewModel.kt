package com.eliteprime.app.ui.screens.login

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.config.ConfigRepository
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.pairing.ProviderQrPairingManager
import com.eliteprime.app.pairing.ProviderQrPairingState
import com.eliteprime.app.pairing.ProviderQrPairingStatus
import com.eliteprime.app.util.VpnSecurityGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val xtreamRepository: XtreamRepository,
    private val configRepository: ConfigRepository,
    private val controlPlaneRepository: com.eliteprime.app.data.config.ControlPlaneRepository,
    private val preferenceRepository: PreferenceRepository,
    private val pairingManager: ProviderQrPairingManager,
    private val application: Application
) : ViewModel() {

    private val TAG = "LoginViewModel"
    private val _loginState = MutableStateFlow<LoginState>(LoginState.Idle)
    val loginState: StateFlow<LoginState> = _loginState.asStateFlow()

    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress: StateFlow<SyncProgress> = _syncProgress.asStateFlow()

    val isSecureConnectionEnabled = preferenceRepository.isSecureConnectionEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isByeDpiAvailable = combine(
        controlPlaneRepository.config,
        controlPlaneRepository.proxyConfig
    ) { controlCfg, proxyCfg ->
        controlCfg.proxyEnabled &&
            controlCfg.resolvedProxyMode() != com.eliteprime.app.domain.model.ControlPlaneConfig.PROXY_MODE_OFF &&
            proxyCfg.isConfigured()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val pairingState: StateFlow<ProviderQrPairingState> = pairingManager.state

    init {
        viewModelScope.launch {
            configRepository.fetchConfig()
        }

        // Auto-handle successful pairing login
        pairingState.onEach { state ->
            if (state.status == ProviderQrPairingStatus.COMPLETE) {
                _loginState.value = LoginState.Loading
                startSync()
            }
        }.launchIn(viewModelScope)
    }

    fun setSecureConnectionEnabled(enabled: Boolean) {
        preferenceRepository.setSecureConnectionEnabled(enabled)
    }

    fun setPreferredOrientation(orientation: String) {
        preferenceRepository.setPreferredOrientation(orientation)
    }

    fun startQrPairing() {
        if (!controlPlaneRepository.currentConfig().qrPairingEnabled) return
        viewModelScope.launch {
            pairingManager.startPairing()
        }
    }

    fun stopQrPairing() {
        viewModelScope.launch {
            pairingManager.stopPairing()
        }
    }

    fun login(user: String, pass: String) {
        viewModelScope.launch {
            Log.d(TAG, "Starting login for user: $user")
            if (VpnSecurityGuard.isSecurityViolated(application)) {
                _loginState.value = LoginState.Error(application.getString(R.string.login_error_vpn_detected))
                return@launch
            }
            _loginState.value = LoginState.Loading
            try {
                val success = xtreamRepository.login(user, pass)
                Log.d(TAG, "Login result: $success")
                if (success) {
                    startSync()
                } else {
                    val activeHosts = configRepository.getActiveHosts()
                    val errorMsg = when {
                        VpnSecurityGuard.isSecurityViolated(application) ->
                            application.getString(R.string.login_error_vpn_detected)
                        activeHosts.isEmpty() ->
                            application.getString(R.string.login_error_service_init)
                        else ->
                            application.getString(R.string.login_error_invalid)
                    }
                    _loginState.value = LoginState.Error(errorMsg)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Login error: ${e.message}", e)
                FirebaseCrashlytics.getInstance().recordException(e)
                val msg = if (VpnSecurityGuard.isSecurityViolated(application)) {
                    application.getString(R.string.login_error_vpn_detected)
                } else {
                    "Login error: ${e.message}"
                }
                _loginState.value = LoginState.Error(msg)
            }
        }
    }

    private fun startSync() {
        viewModelScope.launch {
            val syncStartTime = System.currentTimeMillis()
            _syncProgress.value = SyncProgress(
                stage = SyncStage.CATEGORIES,
                statusMessage = application.getString(R.string.sync_init_categories),
                progressPercent = 0.08f,
                elapsedSeconds = 0
            )

            // Timer ticker job: tracks actual elapsed seconds dynamically
            val timerJob = viewModelScope.launch {
                while (_loginState.value is LoginState.Loading) {
                    delay(1000)
                    val elapsed = ((System.currentTimeMillis() - syncStartTime) / 1000).toInt()
                    _syncProgress.update { current ->
                        current.copy(elapsedSeconds = elapsed)
                    }
                }
            }

            try {
                // 1. Sync categories
                _syncProgress.update { it.copy(
                    stage = SyncStage.CATEGORIES,
                    statusMessage = application.getString(R.string.sync_loading_categories),
                    progressPercent = 0.15f
                )}
                xtreamRepository.syncCategories()
                _syncProgress.update { it.copy(progressPercent = 0.22f) }

                // 2. Sync Live Streams
                _syncProgress.update { it.copy(
                    stage = SyncStage.LIVE_CHANNELS,
                    statusMessage = application.getString(R.string.sync_live_channels),
                    progressPercent = 0.28f
                )}
                
                // 3. Sync all streams with real progress updates
                xtreamRepository.syncAllStreams(
                    onLiveProgress = { count ->
                        _syncProgress.update { cur ->
                            val dynamicPct = (0.28f + (count.toFloat() / (count + 300).coerceAtLeast(1)) * 0.27f).coerceIn(0.28f, 0.55f)
                            cur.copy(
                                stage = SyncStage.LIVE_CHANNELS,
                                statusMessage = application.getString(R.string.sync_live_channels),
                                liveCount = count,
                                progressPercent = maxOf(cur.progressPercent, dynamicPct)
                            )
                        }
                    },
                    onMovieProgress = { count ->
                        _syncProgress.update { cur ->
                            val dynamicPct = (0.55f + (count.toFloat() / (count + 300).coerceAtLeast(1)) * 0.25f).coerceIn(0.55f, 0.80f)
                            cur.copy(
                                stage = SyncStage.MOVIES,
                                statusMessage = application.getString(R.string.sync_movies_vod),
                                movieCount = count,
                                progressPercent = maxOf(cur.progressPercent, dynamicPct)
                            )
                        }
                    },
                    onSeriesProgress = { count ->
                        _syncProgress.update { cur ->
                            val dynamicPct = (0.80f + (count.toFloat() / (count + 200).coerceAtLeast(1)) * 0.16f).coerceIn(0.80f, 0.96f)
                            cur.copy(
                                stage = SyncStage.SERIES,
                                statusMessage = application.getString(R.string.sync_series_episodes),
                                seriesCount = count,
                                progressPercent = maxOf(cur.progressPercent, dynamicPct)
                            )
                        }
                    }
                )

                // 4. Finalizing
                _syncProgress.update { it.copy(
                    stage = SyncStage.FINALIZING,
                    statusMessage = application.getString(R.string.sync_done_preparing),
                    progressPercent = 1.0f
                )}
                delay(700)

                _syncProgress.update { it.copy(stage = SyncStage.COMPLETED) }
                _loginState.value = LoginState.Success
                preferenceRepository.setLastSyncTimestamp(System.currentTimeMillis())
            } catch (e: Exception) {
                Log.e(TAG, "Sync error: ${e.message}", e)
                FirebaseCrashlytics.getInstance().recordException(e)
                _loginState.value = LoginState.Success
            } finally {
                timerJob.cancel()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopQrPairing()
    }
}

enum class SyncStage {
    IDLE,
    CATEGORIES,
    LIVE_CHANNELS,
    MOVIES,
    SERIES,
    FINALIZING,
    COMPLETED
}

data class SyncProgress(
    val stage: SyncStage = SyncStage.IDLE,
    val liveCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val progressPercent: Float = 0f,
    val elapsedSeconds: Int = 0,
    val statusMessage: String = "",
    val countdown: Int = -1
)

sealed class LoginState {
    object Idle : LoginState()
    object Loading : LoginState()
    object Success : LoginState()
    data class Error(val message: String) : LoginState()
}
