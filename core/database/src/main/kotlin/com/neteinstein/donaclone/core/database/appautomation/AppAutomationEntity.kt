package com.neteinstein.donaclone.core.database.appautomation

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One phone-side automation. The trigger and the action list are stored as JSON text written
 * and read by `core:data`'s mapper: both are small, always read whole, and never queried on, so
 * a column per field (or a table per action) would only add migrations for every new trigger kind.
 */
@Entity(tableName = "app_automations", indices = [Index("houseName")])
data class AppAutomationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val houseName: String,
    val name: String,
    val enabled: Boolean,
    val triggerJson: String,
    val actionsJson: String,
)
