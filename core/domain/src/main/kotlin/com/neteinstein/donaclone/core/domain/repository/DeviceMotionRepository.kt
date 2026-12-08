package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.DeviceMotion
import kotlinx.coroutines.flow.StateFlow

/**
 * Devices this app has set moving (a blind travelling, a garage door opening), keyed by the id of
 * the device the UI shows them under. One store for the whole app, so a blind started from the
 * Home tab still shows as moving on its detail screen, and the other way round. In memory only:
 * every entry is over within minutes. Entries are not removed when they run out; readers filter
 * on [DeviceMotion.isActiveAt] (see `ObserveDeviceMotionsUseCase`).
 */
interface DeviceMotionRepository {
    fun observeMotions(): StateFlow<Map<Int, DeviceMotion>>

    fun start(
        key: Int,
        motion: DeviceMotion,
    )

    fun end(key: Int)
}
