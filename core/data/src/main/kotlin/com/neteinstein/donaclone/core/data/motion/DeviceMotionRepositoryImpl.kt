package com.neteinstein.donaclone.core.data.motion

import com.neteinstein.donaclone.core.domain.repository.DeviceMotionRepository
import com.neteinstein.donaclone.core.model.DeviceMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class DeviceMotionRepositoryImpl : DeviceMotionRepository {
    private val motions = MutableStateFlow<Map<Int, DeviceMotion>>(emptyMap())

    override fun observeMotions(): StateFlow<Map<Int, DeviceMotion>> = motions.asStateFlow()

    override fun start(
        key: Int,
        motion: DeviceMotion,
    ) = motions.update { it + (key to motion) }

    override fun end(key: Int) = motions.update { it - key }
}
