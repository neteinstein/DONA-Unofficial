package com.neteinstein.donaclone.feature.devices

import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.model.FarFromHouse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A tap on [target] (the name the user saw) held back because the phone is [far] from the house. */
data class FarFromHouseTap(
    val target: String,
    val far: FarFromHouse,
)

/**
 * Holds back a tap made far from the house until the user confirms it, in case it was a pocket
 * or a slip (see [CheckFarFromHouseUseCase]). Near the house, or when that can't be told, the tap
 * goes straight through as it always did. Once the user confirms one, the rest go straight
 * through too until the app leaves the foreground (see [ConfirmFarFromHouseUseCase]).
 *
 * One per ViewModel, on its scope. The check runs on the caller's thread until it has to wait,
 * so a tap whose answer is already at hand acts within the call, like an unguarded one would.
 */
internal class FarFromHouseGate(
    private val checkFarFromHouse: CheckFarFromHouseUseCase,
    private val confirmFarFromHouse: ConfirmFarFromHouseUseCase,
    private val scope: CoroutineScope,
) {
    private val _pending = MutableStateFlow<FarFromHouseTap?>(null)

    /** The tap waiting on the user's say-so, for the screen to ask about. */
    val pending: StateFlow<FarFromHouseTap?> = _pending.asStateFlow()

    private var heldBack: (() -> Unit)? = null

    /** Runs [action], a tap on [target], now unless the phone is far from the house: then once
     * the user confirms it. While one tap is waiting, others are dropped: that one comes first. */
    fun run(
        target: String,
        action: () -> Unit,
    ) {
        if (heldBack != null) return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val far = checkFarFromHouse()
            if (far == null) {
                action()
            } else if (heldBack == null) {
                heldBack = action
                _pending.value = FarFromHouseTap(target, far)
            }
        }
    }

    fun confirm() {
        val action = heldBack
        val tap = _pending.value
        clear()
        tap?.let { confirmFarFromHouse(it.far) }
        action?.invoke()
    }

    fun dismiss() = clear()

    private fun clear() {
        heldBack = null
        _pending.value = null
    }
}
