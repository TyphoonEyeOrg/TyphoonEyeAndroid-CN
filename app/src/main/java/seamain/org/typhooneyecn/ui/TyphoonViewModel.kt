package seamain.org.typhooneyecn.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import seamain.org.typhooneyecn.AppContainer
import seamain.org.typhooneyecn.TyphoonEyeApp
import seamain.org.typhooneyecn.data.preferences.ThemeMode
import seamain.org.typhooneyecn.data.preferences.UserSettings
import seamain.org.typhooneyecn.domain.model.EmergencyAlert
import seamain.org.typhooneyecn.domain.model.RelayLimitKind
import seamain.org.typhooneyecn.domain.model.RelayLimitedException
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.model.TyphoonFeed
import seamain.org.typhooneyecn.domain.model.UserLocation
import seamain.org.typhooneyecn.domain.util.typhoonIdsMatch
import seamain.org.typhooneyecn.live.AppWork
import seamain.org.typhooneyecn.live.TyphoonLiveUpdateWorker
import seamain.org.typhooneyecn.ui.util.isActive

sealed interface TyphoonUiState {
    data object Loading : TyphoonUiState
    data class Success(
        val typhoons: List<Typhoon>,
        val fromCache: Boolean = false,
        val notice: String? = null
    ) : TyphoonUiState
    data class Error(val message: String) : TyphoonUiState
}

enum class DataMode { Live, Demo }

data class AlertsUiState(
    val alerts: List<EmergencyAlert> = emptyList(),
    val loading: Boolean = false,
    val loadedOnce: Boolean = false,
    val error: String? = null
)

class TyphoonViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val repository = container.typhoonRepository
    private val warningRepository = container.warningRepository
    private val preferences = container.preferences
    private val locationProvider = container.locationProvider
    private val liveNotifier = container.liveNotifier
    private val alertNotifier = container.alertNotifier

    private val _uiState = MutableStateFlow<TyphoonUiState>(TyphoonUiState.Loading)
    val uiState: StateFlow<TyphoonUiState> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _selectedTyphoon = MutableStateFlow<Typhoon?>(null)
    val selectedTyphoon: StateFlow<Typhoon?> = _selectedTyphoon.asStateFlow()

    private val _detailLoading = MutableStateFlow(false)
    val detailLoading: StateFlow<Boolean> = _detailLoading.asStateFlow()

    private val _dataMode = MutableStateFlow(DataMode.Live)
    val dataMode: StateFlow<DataMode> = _dataMode.asStateFlow()

    /** Real network fetch time of the data on screen (not when it was read from cache). */
    private val _lastUpdatedAtMs = MutableStateFlow<Long?>(null)
    val lastUpdatedAtMs: StateFlow<Long?> = _lastUpdatedAtMs.asStateFlow()

    private val _alerts = MutableStateFlow(AlertsUiState())
    val alerts: StateFlow<AlertsUiState> = _alerts.asStateFlow()

    private val _allTyphoons = MutableStateFlow<List<Typhoon>>(emptyList())

    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    private val _liveUserLocation = MutableStateFlow<UserLocation?>(null)

    /** Device position for distance / map, only while「所在地预警」is on. */
    val userLocation: StateFlow<UserLocation?> = combine(settings, _liveUserLocation) { prefs, live ->
        if (!prefs.locationAlertsEnabled) null else live?.takeIf { it.isValid } ?: prefs.cachedUserLocation
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hasLiveDataSource: Boolean get() = container.hasLiveDataSource
    val hasOfficialWarnings: Boolean get() = container.hasOfficialWarnings

    private var refreshJob: Job? = null
    private var detailJob: Job? = null
    private var refreshGeneration = 0

    private data class NotificationInputs(
        val active: List<Typhoon>,
        val live: Boolean,
        val alerts: Boolean,
        val location: Boolean
    )

    init {
        loadTyphoons(forceRefresh = false)
        // Keep notifications in sync with data and toggles (skip the placeholder default).
        viewModelScope.launch {
            // Only data and the notification / location toggles matter here, so a theme
            // change does not trigger another warning request.
            combine(_allTyphoons, preferences.settings) { typhoons, prefs ->
                NotificationInputs(
                    active = typhoons.filter { it.isActive },
                    live = prefs.liveActivityEnabled,
                    alerts = prefs.emergencyAlertsEnabled,
                    location = prefs.locationAlertsEnabled
                )
            }.distinctUntilChanged().collect { input ->
                if (_dataMode.value == DataMode.Live) {
                    refreshAlerts(input.active, notify = input.alerts)
                }
                liveNotifier.update(input.active, input.live && canPostNotifications())
            }
        }
        viewModelScope.launch {
            preferences.settings
                .map { it.liveActivityEnabled || it.emergencyAlertsEnabled }
                .distinctUntilChanged()
                .collect { enabled -> syncBackgroundWorker(enabled) }
        }
        viewModelScope.launch {
            preferences.settings.map { it.locationAlertsEnabled }.distinctUntilChanged().collect { on ->
                if (on) refreshUserLocation() else _liveUserLocation.value = null
            }
        }
    }

    // region settings

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setLiveActivityEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setLiveActivityEnabled(enabled)
            if (!enabled) liveNotifier.cancel()
        }
    }

    fun setEmergencyAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setEmergencyAlertsEnabled(enabled)
            if (!enabled) alertNotifier.publish(emptyList(), enabled = false)
        }
    }

    /** Home card: turn on both notification kinds in one go (after the permission is granted). */
    fun enableTyphoonNotifications() {
        viewModelScope.launch {
            preferences.setLiveActivityEnabled(true)
            preferences.setEmergencyAlertsEnabled(true)
            preferences.setNotificationCardDismissed(true)
        }
    }

    fun dismissNotificationCard() {
        viewModelScope.launch { preferences.setNotificationCardDismissed(true) }
    }

    fun setLocationAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setLocationAlertsEnabled(enabled)
            if (enabled) refreshUserLocation()
        }
    }

    fun markLocationDenied() {
        viewModelScope.launch { preferences.markLocationDenied() }
    }

    fun markNotificationDenied() {
        viewModelScope.launch { preferences.markNotificationDenied() }
    }

    fun canPostNotifications(): Boolean = liveNotifier.canPostNotifications()

    fun hasLocationPermission(): Boolean = locationProvider.hasLocationPermission()

    /**
     * 撤回隐私政策同意：停止后台任务、撤下通知、删除缓存与设置。
     * The caller then closes the app; the next launch shows the consent dialog again.
     */
    suspend fun withdrawConsent() {
        AppWork.get(getApplication()).onConsentWithdrawn()
        liveNotifier.cancel()
        alertNotifier.cancelAllTracked()
        container.localDataSource.clear()
        container.syncStore.lastListFetchAtMs = null
        container.syncStore.relayRetryAfterUntilMs = null
        container.syncStore.relayLimit = null
        preferences.clearAll()
    }

    // endregion

    fun refreshUserLocation() {
        viewModelScope.launch {
            if (!preferences.current().locationAlertsEnabled) return@launch
            if (!locationProvider.hasLocationPermission()) return@launch
            val fix = locationProvider.getLocation() ?: return@launch
            preferences.cacheUserLocation(fix)
            _liveUserLocation.value = fix
        }
    }

    /** Pull-to-refresh / retry: forces a fetch unless the last one was under 60 s ago. */
    fun refresh() {
        if (_dataMode.value == DataMode.Demo) {
            _dataMode.value = DataMode.Live
        }
        loadTyphoons(forceRefresh = true)
    }

    fun refreshAlertsNow() {
        if (_dataMode.value == DataMode.Demo) {
            _alerts.value = AlertsUiState(warningRepository.demoAlerts(), loadedOnce = true)
            return
        }
        viewModelScope.launch {
            refreshAlerts(_allTyphoons.value.filter { it.isActive }, notify = settings.value.emergencyAlertsEnabled)
        }
    }

    private fun loadTyphoons(forceRefresh: Boolean) {
        val generation = ++refreshGeneration
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            try {
                if (_uiState.value !is TyphoonUiState.Success) {
                    val cached = repository.getCachedFeed()?.takeIf { it.typhoons.isNotEmpty() }
                    if (generation != refreshGeneration) return@launch
                    cached?.let(::applyFeed)
                }
                val hadData = _uiState.value is TyphoonUiState.Success
                _isRefreshing.value = true
                if (!hadData) _uiState.value = TyphoonUiState.Loading

                val result = repository.getActiveTyphoons(forceRefresh = forceRefresh)
                if (generation != refreshGeneration) return@launch
                result
                    .onSuccess(::applyFeed)
                    .onFailure { error ->
                        if (!hadData) _uiState.value = TyphoonUiState.Error(error.userMessage())
                    }
            } finally {
                if (generation == refreshGeneration) _isRefreshing.value = false
            }
        }
    }

    private fun applyFeed(feed: TyphoonFeed) {
        _allTyphoons.value = feed.typhoons
        val showingCache = feed.fromCache || feed.relayLimit != null
        val notice = when {
            feed.relayLimit != null -> feed.relayLimit.message(showingCache = true)
            feed.staleMessage != null -> "网络不可用，正在显示离线缓存"
            else -> null
        }
        _uiState.value = TyphoonUiState.Success(feed.typhoons, fromCache = showingCache, notice = notice)
        _dataMode.value = DataMode.Live
        _lastUpdatedAtMs.value = feed.fetchedAtEpochMs
        _selectedTyphoon.value?.let { selected ->
            val fromFeed = feed.typhoons.find { typhoonIdsMatch(it.id, selected.id) }
            _selectedTyphoon.value = when {
                fromFeed == null -> selected
                selected.points.size > fromFeed.points.size -> selected
                else -> fromFeed.copy(id = selected.id)
            }
        }
    }

    private suspend fun refreshAlerts(active: List<Typhoon>, notify: Boolean) {
        _alerts.value = _alerts.value.copy(loading = true, error = null)
        val location = if (settings.value.locationAlertsEnabled) userLocation.value ?: preferences.current().cachedUserLocation else null
        warningRepository.fetchTyphoonAlerts(active, location)
            .onSuccess { list ->
                _alerts.value = AlertsUiState(list, loading = false, loadedOnce = true)
                if (notify) alertNotifier.publish(list, enabled = true)
            }
            .onFailure { err ->
                Log.w(TAG, "Alert refresh failed: ${err.message}")
                _alerts.value = _alerts.value.copy(loading = false, loadedOnce = true, error = "预警获取失败，请稍后重试")
            }
    }

    private fun syncBackgroundWorker(enabled: Boolean) {
        if (enabled) {
            TyphoonLiveUpdateWorker.schedule(getApplication())
        } else {
            TyphoonLiveUpdateWorker.cancel(getApplication())
        }
    }

    // region selection / detail

    fun selectTyphoon(typhoon: Typhoon?) {
        _selectedTyphoon.value = typhoon
        if (typhoon != null && _dataMode.value == DataMode.Live && needsDetailFetch(typhoon)) {
            loadDetail(typhoon.id)
        }
    }

    fun selectTyphoonById(id: String) {
        val found = _allTyphoons.value.find { typhoonIdsMatch(it.id, id) }
        if (found != null) {
            selectTyphoon(if (found.id == id) found else found.copy(id = id))
        } else if (_dataMode.value == DataMode.Live) {
            _detailLoading.value = true
            loadDetail(id)
        }
    }

    private fun needsDetailFetch(typhoon: Typhoon): Boolean =
        typhoon.points.size <= 1 || (typhoon.forecastPoints.isEmpty() && typhoon.points.size < 4)

    private fun loadDetail(id: String) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailLoading.value = true
            try {
                repository.getTyphoonDetail(id).onSuccess { detail ->
                    val stable = if (detail.id == id) detail else detail.copy(id = id)
                    _selectedTyphoon.value = stable
                    fun List<Typhoon>.patched() = map {
                        if (typhoonIdsMatch(it.id, id) || typhoonIdsMatch(it.id, detail.id)) stable else it
                    }
                    _allTyphoons.value = _allTyphoons.value.patched()
                    (_uiState.value as? TyphoonUiState.Success)?.let { state ->
                        _uiState.value = state.copy(typhoons = state.typhoons.patched())
                    }
                }
            } finally {
                _detailLoading.value = false
            }
        }
    }

    // endregion

    // region demo

    fun loadDemoData() {
        refreshGeneration++
        refreshJob?.cancel()
        _isRefreshing.value = false
        val demo = DemoData.typhoons()
        _dataMode.value = DataMode.Demo
        _allTyphoons.value = demo
        _uiState.value = TyphoonUiState.Success(demo)
        _lastUpdatedAtMs.value = System.currentTimeMillis()
        _selectedTyphoon.value = null
        _alerts.value = AlertsUiState(warningRepository.demoAlerts(), loadedOnce = true)
    }

    fun sendDemoAlerts() {
        alertNotifier.publishDemo(warningRepository.demoAlerts())
    }

    // endregion

    private fun Throwable.userMessage(): String = when (this) {
        is RelayLimitedException -> kind.message(showingCache = false)
        else -> if (!container.hasLiveDataSource) {
            "未配置台风数据源。可在「设置 → 加载演示数据」预览界面。"
        } else {
            "数据获取失败，请检查网络后重试"
        }
    }

    private fun RelayLimitKind.message(showingCache: Boolean): String = when (this) {
        RelayLimitKind.Busy -> if (showingCache) "数据服务繁忙，正在显示缓存数据" else "数据服务繁忙，请稍后再试"
        RelayLimitKind.DailyQuotaExhausted ->
            if (showingCache) "今日数据额度已用完，正在显示缓存数据" else "今日数据额度已用完，请明天再试"
    }

    companion object {
        private const val TAG = "TyphoonViewModel"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as TyphoonEyeApp
                TyphoonViewModel(app, app.container)
            }
        }
    }
}
