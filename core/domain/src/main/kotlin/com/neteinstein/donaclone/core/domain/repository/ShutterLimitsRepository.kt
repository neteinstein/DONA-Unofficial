package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.ShutterLimits

/**
 * Where each shutter on the active house really stops at either end ([ShutterLimits]), learned
 * from use and kept across app restarts. Scoped to the active house because device ids are only
 * unique within one hub.
 */
interface ShutterLimitsRepository {
    /** Learned limits by device id for whatever house is active; a shutter without any (it goes
     * all the way both ways), or no active house, leaves it out. */
    suspend fun limits(): Map<Int, ShutterLimits>

    suspend fun setLimits(
        deviceId: Int,
        limits: ShutterLimits,
    )
}
