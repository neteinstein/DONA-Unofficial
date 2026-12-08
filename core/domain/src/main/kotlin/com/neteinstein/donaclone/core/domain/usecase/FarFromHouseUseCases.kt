package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.domain.appautomation.AppConditions
import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.FarFromHouseConfirmationRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.model.FarFromHouse
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/**
 * Whether a tap should be double-checked before it's sent, because the phone is far from the
 * house it would control (the signed-in one). Opening the garage from across town is more likely
 * a pocket or a slip than a choice.
 *
 * Only ever says so when both are known: the user saved the house's location, and lets the app
 * see the phone's. Missing either, or failing to read them, it returns null and taps go straight
 * through, as they always did. Once the user has confirmed a far-away tap on this house (see
 * [ConfirmFarFromHouseUseCase]) it also returns null, until the app leaves the foreground.
 */
class CheckFarFromHouseUseCase(
    private val authRepository: AuthRepository,
    private val houseRepository: HouseRepository,
    private val phoneContextRepository: PhoneContextRepository,
    private val confirmations: FarFromHouseConfirmationRepository,
) {
    /** How far the phone is when that's more than [FAR_METERS], else null (near, or unknown). */
    suspend operator fun invoke(): FarFromHouse? =
        try {
            check()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    private suspend fun check(): FarFromHouse? {
        val houseName = authRepository.currentSession?.houseName ?: return null
        if (confirmations.isConfirmed(houseName)) return null
        val houseLocation = houseRepository.getHouse(houseName)?.location ?: return null
        val phoneLocation = phoneContextRepository.recentLocation() ?: return null
        val distance = AppConditions.distanceMeters(houseLocation, phoneLocation)
        return if (distance > FAR_METERS) FarFromHouse(houseName, distance.roundToInt()) else null
    }

    companion object {
        /** Well past a garden or the end of the street, and past a coarse fix's error at home. */
        const val FAR_METERS = 1_000
    }
}

/**
 * The user confirmed a tap made [far] from the house: they know where they are and mean it, so
 * further taps on that house go straight through while the app stays in the foreground (see
 * [ForgetFarFromHouseConfirmationUseCase], which is called when it leaves).
 */
class ConfirmFarFromHouseUseCase(
    private val confirmations: FarFromHouseConfirmationRepository,
) {
    operator fun invoke(far: FarFromHouse) = confirmations.confirm(far.houseName)
}

/** The app left the foreground: forget any far-from-house confirmation, so the next far tap
 * (perhaps from a pocket) asks again. */
class ForgetFarFromHouseConfirmationUseCase(
    private val confirmations: FarFromHouseConfirmationRepository,
) {
    operator fun invoke() = confirmations.clear()
}
