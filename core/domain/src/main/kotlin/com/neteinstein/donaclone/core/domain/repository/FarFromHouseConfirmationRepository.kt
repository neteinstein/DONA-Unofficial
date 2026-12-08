package com.neteinstein.donaclone.core.domain.repository

/**
 * Which house the user has already said "yes, I mean it" to controlling from far away, so the
 * app stops asking. Held in memory only, and forgotten whenever the app leaves the foreground:
 * the next time it's opened (or a tap comes from a pocket) it asks again.
 */
interface FarFromHouseConfirmationRepository {
    fun isConfirmed(houseName: String): Boolean

    fun confirm(houseName: String)

    fun clear()
}
