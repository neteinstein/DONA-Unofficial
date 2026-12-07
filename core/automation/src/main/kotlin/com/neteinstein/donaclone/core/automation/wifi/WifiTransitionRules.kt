package com.neteinstein.donaclone.core.automation.wifi

/** What [WifiStateTracker] remembers between checks. */
internal data class WifiState(
    /** False until the first check: there's nothing to compare that one against. */
    val observed: Boolean = false,
    /** The network the phone was last known, for sure, to be on (null: none). */
    val confirmedSsid: String? = null,
    /** When the phone was first seen off [confirmedSsid] without being on another network. */
    val disconnectedSinceMillis: Long? = null,
)

internal sealed interface WifiDecision {
    data object NoChange : WifiDecision

    /** Check again once [WifiTransitionRules.DISCONNECT_GRACE_MILLIS] are up. */
    data object ConfirmLater : WifiDecision

    /** The phone really did move from [previousSsid] to [currentSsid]: fire automations. */
    data class Changed(
        val previousSsid: String?,
        val currentSsid: String?,
    ) : WifiDecision
}

/**
 * Turns successive Wi-Fi readings into connect/disconnect events. Joining a network counts at
 * once, but dropping off one only counts once the phone has stayed off it for a couple of
 * minutes: Wi-Fi blips (a router restart, roaming between access points, the edge of the
 * garden) shouldn't close the blinds.
 */
internal object WifiTransitionRules {
    const val DISCONNECT_GRACE_MILLIS = 2 * 60_000L

    fun decide(
        state: WifiState,
        currentSsid: String?,
        nowMillis: Long,
    ): Pair<WifiState, WifiDecision> {
        val settled = WifiState(observed = true, confirmedSsid = currentSsid)
        return when {
            !state.observed -> settled to WifiDecision.NoChange
            currentSsid == state.confirmedSsid -> settled to WifiDecision.NoChange
            currentSsid != null -> settled to WifiDecision.Changed(state.confirmedSsid, currentSsid)
            state.disconnectedSinceMillis == null ->
                state.copy(disconnectedSinceMillis = nowMillis) to WifiDecision.ConfirmLater
            nowMillis - state.disconnectedSinceMillis >= DISCONNECT_GRACE_MILLIS ->
                settled to WifiDecision.Changed(state.confirmedSsid, null)
            else -> state to WifiDecision.NoChange
        }
    }
}
