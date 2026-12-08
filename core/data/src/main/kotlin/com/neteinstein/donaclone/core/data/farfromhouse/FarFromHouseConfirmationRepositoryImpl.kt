package com.neteinstein.donaclone.core.data.farfromhouse

import com.neteinstein.donaclone.core.domain.repository.FarFromHouseConfirmationRepository

/** In memory on purpose: a confirmation is only meant to last while the app stays open, and a
 * restarted app should ask again. One app-wide instance, shared by every screen. */
class FarFromHouseConfirmationRepositoryImpl : FarFromHouseConfirmationRepository {
    @Volatile
    private var confirmedHouseName: String? = null

    override fun isConfirmed(houseName: String): Boolean = confirmedHouseName == houseName

    override fun confirm(houseName: String) {
        confirmedHouseName = houseName
    }

    override fun clear() {
        confirmedHouseName = null
    }
}
