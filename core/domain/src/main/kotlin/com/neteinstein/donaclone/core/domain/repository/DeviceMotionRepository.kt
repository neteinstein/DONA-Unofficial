package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.DeviceMotion
import kotlinx.coroutines.flow.StateFlow

/**
 * Devices this app has set moving (a blind travelling, a garage door opening), keyed by the id of
 * the device the UI shows them under. One store for the whole app, so a blind started from the
 * Home tab still shows as moving on its detail screen, and the other way round. In memory only:
 * every entry is over within minutes. Entries are not removed when they run out; readers filter
 * on [DeviceMotion.isActiveAt] (see `ObserveDeviceMotionsUseCase`).
 *
 * It also keeps how long each shutter has been seen to take for a full travel (see
 * `SettleShutterMotionUseCase`), so its next move is timed by what it really does rather than
 * by the hub's `processDuration`, whose unit is unconfirmed. Also in memory only: relearned on the
 * first move after the app starts.
 */
interface DeviceMotionRepository {
    fun observeMotions(): StateFlow<Map<Int, DeviceMotion>>

    fun start(
        key: Int,
        motion: DeviceMotion,
    )

    fun end(key: Int)

    /** The full 0-100% travel time measured for the shutter under [key], or null if none yet. */
    fun learnedFullTravelMillis(key: Int): Long?

    fun learnFullTravel(
        key: Int,
        millis: Long,
    )
}
