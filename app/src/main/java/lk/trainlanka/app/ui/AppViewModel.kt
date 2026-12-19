package lk.trainlanka.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lk.trainlanka.app.TrainLankaApp
import lk.trainlanka.app.data.CheckResult
import lk.trainlanka.app.data.CheckStatus
import lk.trainlanka.app.data.Place
import lk.trainlanka.app.data.RemovedRoute
import lk.trainlanka.app.data.Route
import lk.trainlanka.app.data.Settings
import lk.trainlanka.app.data.ThemeMode
import lk.trainlanka.app.data.Timetable
import lk.trainlanka.app.domain.hasDirectTrains
import lk.trainlanka.app.domain.nowInColombo
import lk.trainlanka.app.widget.RouteWidget
import java.time.LocalDateTime

enum class LocationProblem { DENIED, OFF, NO_FIX }

/** Routes whose stations both exist in [tt]; none while it loads. */
fun List<Route>.validIn(tt: Timetable?): List<Route> =
    if (tt == null) emptyList() else filter { it.fromId in tt.stationsById && it.toId in tt.stationsById }

/** Saved places whose station exists in [tt]; none while it loads. */
fun Map<Place, Int>.validIn(tt: Timetable?): Map<Place, Int> = if (tt == null) emptyMap() else filterValues { it in tt.stationsById }

class AppViewModel(
    app: Application,
) : AndroidViewModel(app) {
    private val graph = TrainLankaApp.from(app)
    private val prefs = graph.prefs
    private val timetables = graph.timetables

    val timetable: StateFlow<Timetable?> = timetables.timetable

    /** Wall clock in Colombo, ticking on each minute. */
    val now: StateFlow<LocalDateTime> =
        flow {
            while (true) {
                val t = nowInColombo()
                emit(t)
                delay(60_000L - LocalDateTime.now().second * 1000L)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), nowInColombo())

    val settings: StateFlow<Settings> =
        prefs.settings
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                Settings(ThemeMode.SYSTEM, clock24 = false, hideFiltered = false, unselectedTypes = emptySet()),
            )

    /** Saved routes whose stations still exist in the current timetable. */
    val starred: StateFlow<List<Route>> =
        combine(prefs.starred, timetable) { list, tt -> list.validIn(tt) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recent: StateFlow<List<Route>> =
        combine(prefs.recent, timetable) { list, tt -> list.validIn(tt) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Saved places whose station still exists in the current timetable. */
    val places: StateFlow<Map<Place, Int>> =
        combine(prefs.places, timetable) { map, tt -> map.validIn(tt) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val checkStatus: StateFlow<CheckStatus> =
        prefs.checkStatus
            .stateIn(viewModelScope, SharingStarted.Eagerly, CheckStatus(null, false))

    val pendingVersion: StateFlow<String?> = timetables.pendingVersion

    private val _updatedVersion = MutableStateFlow<String?>(null)

    /** Version just auto-applied on Home resume, cleared once its snackbar hides. */
    val updatedVersion: StateFlow<String?> = _updatedVersion.asStateFlow()

    private val _from = MutableStateFlow<Int?>(null)
    val from: StateFlow<Int?> = _from.asStateFlow()
    private val _to = MutableStateFlow<Int?>(null)
    val to: StateFlow<Int?> = _to.asStateFlow()

    private val _locationProblem = MutableStateFlow<LocationProblem?>(null)
    val locationProblem: StateFlow<LocationProblem?> = _locationProblem.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** Clears To when it is the same station. */
    fun setFrom(id: Int) {
        if (_to.value == id) _to.value = null
        _from.value = id
        _locationProblem.value = null
    }

    /** Clears From when it is the same station. */
    fun setTo(id: Int) {
        if (_from.value == id) _from.value = null
        _to.value = id
    }

    /** Route of the picked stations, once both are set. */
    fun pickedRoute(): Route? {
        val f = _from.value ?: return null
        val t = _to.value ?: return null
        return Route(f, t)
    }

    /** [pickedRoute], if it has direct trains. */
    fun openableRoute(): Route? {
        val tt = timetable.value ?: return null
        return pickedRoute()?.takeIf { hasDirectTrains(tt, it) }
    }

    fun swapStations() {
        val f = _from.value
        _from.value = _to.value
        _to.value = f
    }

    fun setLocationProblem(problem: LocationProblem?) {
        _locationProblem.value = problem
    }

    fun openRoute(route: Route) =
        viewModelScope.launch {
            _from.value = route.fromId
            _to.value = route.toId
            prefs.addRecent(route)
        }

    fun toggleStar(route: Route) =
        viewModelScope.launch {
            prefs.toggleStar(route)
            refreshWidget()
        }

    fun setStarred(list: List<Route>) =
        viewModelScope.launch {
            prefs.setStarred(list)
            refreshWidget()
        }

    /** Removes a starred or recent route; pass the result to [restoreRoute] to undo. */
    suspend fun removeRoute(route: Route): RemovedRoute = prefs.remove(route).also { refreshWidget() }

    fun restoreRoute(removed: RemovedRoute) =
        viewModelScope.launch {
            prefs.restore(removed)
            refreshWidget()
        }

    fun setPlace(
        place: Place,
        stationId: Int,
    ) = viewModelScope.launch { prefs.setPlace(place, stationId) }

    fun clearPlace(place: Place) = viewModelScope.launch { prefs.clearPlace(place) }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { prefs.setTheme(mode) }

    fun setClock24(on: Boolean) =
        viewModelScope.launch {
            prefs.setClock24(on)
            refreshWidget()
        }

    fun setHideFiltered(on: Boolean) = viewModelScope.launch { prefs.setHideFiltered(on) }

    fun toggleTrainType(type: String) = viewModelScope.launch { prefs.toggleTrainType(type) }

    private var applyJob: Job? = null

    /** True while an apply started by [applyPendingUpdate] may still swap the timetable. */
    val isApplyingUpdate: Boolean get() = applyJob?.isActive == true

    /**
     * Applies a pending timetable on Home resume. Results never opens on a timetable about to be replaced:
     * Home and Picker check [isApplyingUpdate], widget launches [awaitPendingUpdate].
     */
    fun applyPendingUpdate() {
        applyJob =
            viewModelScope.launch {
                timetables.await()
                if (timetables.pendingVersion.value == null) return@launch
                val version = applyPending() ?: return@launch
                _updatedVersion.value = version
            }
    }

    /** Waits for an apply started by Home, so a widget launch never opens a screen on the timetable about to be replaced. */
    suspend fun awaitPendingUpdate() {
        applyJob?.join()
    }

    fun clearUpdatedNotice() {
        _updatedVersion.value = null
    }

    /** User-started check: a newer timetable is applied right away. Returns false on failure. */
    suspend fun checkNow(): Boolean {
        _checking.value = true
        try {
            return when (timetables.check()) {
                is CheckResult.Available -> {
                    applyPending()
                    true
                }

                CheckResult.UpToDate -> {
                    true
                }

                CheckResult.Failed -> {
                    false
                }
            }
        } finally {
            _checking.value = false
        }
    }

    /** Applies the pending timetable and clears picked stations it no longer has. */
    private suspend fun applyPending(): String? {
        val version = timetables.applyPending() ?: return null
        val tt = timetables.await()
        if (_from.value !in tt.stationsById) _from.value = null
        if (_to.value !in tt.stationsById) _to.value = null
        refreshWidget()
        return version
    }

    private suspend fun refreshWidget() = RouteWidget.refresh(getApplication())
}
