package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.repository.DeviceMotionRepository
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.MotionDirection
import com.neteinstein.donaclone.core.model.shutterMotion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/**
 * Every device currently moving, keyed like [DeviceMotionRepository]. Each motion drops out by
 * itself once it runs out ([DeviceMotion.expiresAtMillis]), timed in the collector's own
 * coroutine, so the store needs no timers of its own.
 */
class ObserveDeviceMotionsUseCase(
    private val repository: DeviceMotionRepository,
    private val clock: Clock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<Map<Int, DeviceMotion>> =
        repository.observeMotions().transformLatest { motions ->
            var active = motions.filterValues { it.isActiveAt(clock.nowMillis()) }
            emit(active)
            while (active.isNotEmpty()) {
                delay(active.values.minOf { it.expiresAtMillis } - clock.nowMillis())
                active = active.filterValues { it.isActiveAt(clock.nowMillis()) }
                emit(active)
            }
        }
}

/** The motion under [key] if it's still going, read straight from the store so a second tap right
 * after the first sees it. */
class GetDeviceMotionUseCase(
    private val repository: DeviceMotionRepository,
    private val clock: Clock,
) {
    operator fun invoke(key: Int): DeviceMotion? = repository.observeMotions().value[key]?.takeIf { it.isActiveAt(clock.nowMillis()) }
}

class StartDeviceMotionUseCase(
    private val repository: DeviceMotionRepository,
) {
    operator fun invoke(
        key: Int,
        motion: DeviceMotion,
    ) = repository.start(key, motion)
}

class EndDeviceMotionUseCase(
    private val repository: DeviceMotionRepository,
) {
    operator fun invoke(key: Int) = repository.end(key)
}

/** Shows [shutter] travelling from where it is to [toPercentage], starting now, timed by how long
 * it took last time if that's been measured (see [SettleShutterMotionUseCase]). A trip to where it
 * already is shows nothing (and ends any earlier motion). */
class StartShutterMotionUseCase(
    private val repository: DeviceMotionRepository,
    private val clock: Clock,
) {
    operator fun invoke(
        shutter: Device.Shutter,
        toPercentage: Int,
    ) {
        val motion = shutterMotion(shutter, toPercentage, clock.nowMillis(), repository.learnedFullTravelMillis(shutter.id))
        if (motion.durationMillis > 0) repository.start(shutter.id, motion) else repository.end(shutter.id)
    }
}

/** Where a shutter was stopped and which way it had been going. */
data class ShutterStop(
    val percentage: Int,
    val direction: MotionDirection,
)

/**
 * Ends [shutter]'s motion and says where it has most likely got to, for the caller to send it there:
 * the hub has no stop action for a shutter (protocol notes §11.2), so stopping one means sending it
 * to its current position. Estimated from the travel time, or from `FALLBACK_TRAVEL_MILLIS` for a
 * shutter without one. Null when it isn't moving.
 */
class StopShutterMotionUseCase(
    private val repository: DeviceMotionRepository,
    private val clock: Clock,
) {
    operator fun invoke(shutter: Device.Shutter): ShutterStop? {
        val now = clock.nowMillis()
        val motion = repository.observeMotions().value[shutter.id]?.takeIf { it.isActiveAt(now) } ?: return null
        val here = motion.estimatedPercentageAt(now) ?: return null
        repository.end(shutter.id)
        return ShutterStop(here, motion.direction)
    }
}

/**
 * Ends a shutter's motion once the hub reports where it stopped ([DeviceMotion.isSettledBy]),
 * whatever the travel-time estimate said. A report that it got where it was sent also times the
 * trip: how long a full travel takes is learned from it ([DeviceMotion.measuredFullTravelMillisAt])
 * and times the shutter's next move. That includes a motion whose estimate ran out first, since
 * the store keeps entries until replaced.
 */
class SettleShutterMotionUseCase(
    private val repository: DeviceMotionRepository,
    private val clock: Clock,
) {
    operator fun invoke(update: DeviceUpdate) {
        if (update !is DeviceUpdate.Percentage) return
        val motion = repository.observeMotions().value[update.deviceId] ?: return
        val now = clock.nowMillis()
        if (!motion.isSettledBy(update.percentage, now)) return
        repository.end(update.deviceId)
        if (update.percentage == motion.toPercentage) {
            motion.measuredFullTravelMillisAt(now)?.let { repository.learnFullTravel(update.deviceId, it) }
        }
    }
}
