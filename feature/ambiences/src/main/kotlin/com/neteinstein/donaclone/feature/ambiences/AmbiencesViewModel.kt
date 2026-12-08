package com.neteinstein.donaclone.feature.ambiences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EstimateAmbienceRunTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAmbienceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.TriggerAmbienceUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.FarFromHouse
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AmbiencesUiState(
    val isLoading: Boolean = true,
    val ambiences: List<Ambience> = emptyList(),
    val errorMessage: String? = null,
    /** Runs started from this screen that are still shown as running, keyed by ambience id. A
     * run stays here until the hub confirms it's over, even when the hub's first report back
     * says it already is (an instant scenario), so the user always sees their tap land. */
    val runs: Map<Int, AmbienceRun> = emptyMap(),
    /** A scenario the user tapped, waiting for them to confirm running or stopping it. */
    val pendingToggle: PendingToggle? = null,
) {
    /** Running as far as the user can tell: the hub says so, or this screen just started it and
     * hasn't yet seen the hub confirm it's done. */
    fun isRunning(ambience: Ambience): Boolean = ambience.isPlaying || ambience.id in runs
}

/** A tap on [ambience] to be confirmed, with [far] set when the phone is far from the house: the
 * confirmation then warns about it too, so a tap from across town isn't sent without a second look. */
data class PendingToggle(
    val ambience: Ambience,
    val far: FarFromHouse? = null,
)

/** A run started from this screen. [estimatedMillis] is null until the scenario's action chain
 * has been read (see [EstimateAmbienceRunTimeUseCase]), and stays null if that read fails. */
data class AmbienceRun(
    val startedAtMillis: Long,
    val estimatedMillis: Long? = null,
)

class AmbiencesViewModel(
    private val getAmbiences: GetAmbiencesUseCase,
    private val triggerAmbience: TriggerAmbienceUseCase,
    private val estimateRunTime: EstimateAmbienceRunTimeUseCase,
    observeAmbienceUpdates: ObserveAmbienceUpdatesUseCase,
    private val clock: Clock,
    private val checkFarFromHouse: CheckFarFromHouseUseCase,
    private val confirmFarFromHouse: ConfirmFarFromHouseUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AmbiencesUiState())
    val uiState: StateFlow<AmbiencesUiState> = _uiState.asStateFlow()

    /** Per run in [AmbiencesUiState.runs]: the coroutine that sends it and then waits for it to end. */
    private val runWatchers = mutableMapOf<Int, Job>()

    init {
        refresh()
        viewModelScope.launch {
            observeAmbienceUpdates().collect { onHubReported(it) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = getAmbiences()) {
                is DonaResult.Success -> _uiState.update { it.copy(isLoading = false, ambiences = result.data) }
                is DonaResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.failure.message) }
            }
        }
    }

    /** Asks before [toggle]-ing [ambience], warning in the same question when the phone is far
     * from the house (see [CheckFarFromHouseUseCase]). */
    fun requestToggle(ambience: Ambience) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val far = checkFarFromHouse()
            _uiState.update { it.copy(pendingToggle = PendingToggle(ambience, far)) }
        }
    }

    /** Runs or stops the pending scenario. Saying yes despite a far-from-house warning counts as
     * confirming it, so it isn't warned about again while the app stays open. */
    fun confirmToggle() {
        val pending = _uiState.value.pendingToggle ?: return
        _uiState.update { it.copy(pendingToggle = null) }
        pending.far?.let { confirmFarFromHouse(it) }
        toggle(pending.ambience)
    }

    fun dismissToggle() = _uiState.update { it.copy(pendingToggle = null) }

    /** Runs [ambience] if it isn't running, stops it if it is (see [AmbiencesUiState.isRunning]). */
    fun toggle(ambience: Ambience) {
        val current = _uiState.value.ambiences.firstOrNull { it.id == ambience.id } ?: ambience
        if (_uiState.value.isRunning(current)) stop(current) else run(current)
    }

    private fun run(ambience: Ambience) {
        val run = AmbienceRun(startedAtMillis = clock.nowMillis())
        // Optimistic, mirroring the original app's UI toggling isPlaying immediately.
        _uiState.update { state ->
            state.copy(
                ambiences = state.ambiences.withPlaying(ambience.id, true),
                runs = state.runs + (ambience.id to run),
            )
        }
        runWatchers.remove(ambience.id)?.cancel()
        runWatchers[ambience.id] =
            viewModelScope.launch {
                val result = triggerAmbience(ambience, isRunning = false)
                if (result is DonaResult.Error) {
                    _uiState.update { state ->
                        state.copy(
                            errorMessage = result.failure.message,
                            ambiences = state.ambiences.map { if (it.id == ambience.id) ambience else it },
                            runs = state.runs - ambience.id,
                        )
                    }
                    return@launch
                }
                val estimate = (estimateRunTime(ambience.id) as? DonaResult.Success)?.data
                if (estimate != null) {
                    _uiState.update { state ->
                        val current = state.runs[ambience.id] ?: return@update state
                        state.copy(runs = state.runs + (ambience.id to current.copy(estimatedMillis = estimate)))
                    }
                }
                watchUntilFinished(ambience.id, run.startedAtMillis, estimate ?: 0)
            }
    }

    /** Stops [ambience]. On failure the run comes back on screen, with its watcher, so a dropped
     * stop doesn't leave a still-running scenario looking idle. */
    private fun stop(ambience: Ambience) {
        runWatchers.remove(ambience.id)?.cancel()
        val interruptedRun = _uiState.value.runs[ambience.id]
        _uiState.update { state ->
            state.copy(
                ambiences = state.ambiences.withPlaying(ambience.id, false),
                runs = state.runs - ambience.id,
            )
        }
        viewModelScope.launch {
            val result = triggerAmbience(ambience, isRunning = true)
            if (result is DonaResult.Error) {
                _uiState.update { state ->
                    state.copy(
                        errorMessage = result.failure.message,
                        ambiences = state.ambiences.map { if (it.id == ambience.id) ambience else it },
                        runs = if (interruptedRun != null) state.runs + (ambience.id to interruptedRun) else state.runs,
                    )
                }
                if (interruptedRun != null) {
                    runWatchers[ambience.id] =
                        viewModelScope.launch {
                            watchUntilFinished(ambience.id, interruptedRun.startedAtMillis, interruptedRun.estimatedMillis ?: 0)
                        }
                }
            }
        }
    }

    /**
     * Keeps a run on screen for at least [MIN_RUN_DISPLAY_MILLIS] and until its estimate is up,
     * then asks the hub until it says the run is over. The hub's own push for that
     * ([onHubReported]) usually gets there first; this is the fallback in case it never arrives.
     * Polling backs off to [MAX_POLL_MILLIS] and gives up [POLL_GIVE_UP_MILLIS] past the
     * estimate (a scenario with a stop trigger can legitimately run for hours), leaving whatever
     * the hub last said on screen.
     */
    private suspend fun watchUntilFinished(
        id: Int,
        startedAtMillis: Long,
        estimateMillis: Long,
    ) {
        val firstCheckAt = startedAtMillis + maxOf(MIN_RUN_DISPLAY_MILLIS, estimateMillis)
        delay((firstCheckAt - clock.nowMillis()).coerceAtLeast(0))
        var pollMillis = FIRST_POLL_MILLIS
        while (id in _uiState.value.runs) {
            val result = getAmbiences()
            if (result is DonaResult.Success) {
                val hubSaysPlaying = result.data.firstOrNull { it.id == id }?.isPlaying == true
                _uiState.update { state ->
                    state.copy(
                        ambiences = result.data,
                        runs = if (hubSaysPlaying) state.runs else state.runs - id,
                    )
                }
                if (!hubSaysPlaying) break
            }
            if (clock.nowMillis() - firstCheckAt >= POLL_GIVE_UP_MILLIS) {
                _uiState.update { it.copy(runs = it.runs - id) }
                break
            }
            delay(pollMillis)
            pollMillis = (pollMillis * 2).coerceAtMost(MAX_POLL_MILLIS)
        }
        runWatchers.remove(id)
    }

    /** A push for [pushed] is the hub's own word on whether it's playing. One saying a run is over
     * ends it, once the run has been on screen for [MIN_RUN_DISPLAY_MILLIS]. Before that its
     * watcher's first check settles it instead, so an instant scenario doesn't just flicker. */
    private fun onHubReported(pushed: Ambience) {
        val run = _uiState.value.runs[pushed.id]
        val runOver = run != null && !pushed.isPlaying && clock.nowMillis() - run.startedAtMillis >= MIN_RUN_DISPLAY_MILLIS
        if (runOver) runWatchers.remove(pushed.id)?.cancel()
        _uiState.update { state ->
            state.copy(
                ambiences = state.ambiences.map { if (it.id == pushed.id) pushed else it },
                runs = if (runOver) state.runs - pushed.id else state.runs,
            )
        }
    }

    private fun List<Ambience>.withPlaying(
        id: Int,
        isPlaying: Boolean,
    ): List<Ambience> = map { if (it.id == id) it.copy(isPlaying = isPlaying) else it }

    private companion object {
        /** Long enough to register as "it did something" for a scenario that finishes instantly. */
        const val MIN_RUN_DISPLAY_MILLIS = 1_500L
        const val FIRST_POLL_MILLIS = 2_000L
        const val MAX_POLL_MILLIS = 30_000L
        const val POLL_GIVE_UP_MILLIS = 15 * 60_000L
    }
}
