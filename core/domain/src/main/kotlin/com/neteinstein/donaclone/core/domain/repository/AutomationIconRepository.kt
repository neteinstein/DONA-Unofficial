package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import kotlinx.coroutines.flow.Flow

/** The icon the user picked for each automation on the active house (none picked: absent). */
interface AutomationIconRepository {
    fun observeIcons(): Flow<Map<AutomationRef, AutomationIcon>>

    /** Sets the icon for [ref], or clears it back to the default with a null [icon]. */
    suspend fun setIcon(
        ref: AutomationRef,
        icon: AutomationIcon?,
    )
}
