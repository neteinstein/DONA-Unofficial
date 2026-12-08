package com.neteinstein.donaclone.core.testing

import com.neteinstein.donaclone.core.domain.repository.DeviceMotionRepository
import com.neteinstein.donaclone.core.model.DeviceMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** An in-memory [DeviceMotionRepository], so tests can drive the real motion use cases. */
class FakeDeviceMotionRepository : DeviceMotionRepository {
    private val motions = MutableStateFlow<Map<Int, DeviceMotion>>(emptyMap())

    override fun observeMotions(): StateFlow<Map<Int, DeviceMotion>> = motions

    override fun start(
        key: Int,
        motion: DeviceMotion,
    ) {
        motions.value += (key to motion)
    }

    override fun end(key: Int) {
        motions.value -= key
    }

    private val fullTravelMillis = mutableMapOf<Int, Long>()

    override fun learnedFullTravelMillis(key: Int): Long? = fullTravelMillis[key]

    override fun learnFullTravel(
        key: Int,
        millis: Long,
    ) {
        fullTravelMillis[key] = millis
    }
}
