package com.neteinstein.donaclone.core.database.appautomation

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One phone-side automation. The trigger, the conditions and the action list are stored as JSON
 * text written and read by `core:data`'s mapper: all small, always read whole, and never queried
 * on, so a column per field (or a table per action) would only add migrations for every new kind.
 */
@Entity(tableName = "app_automations", indices = [Index("houseName")])
data class AppAutomationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val houseName: String,
    val name: String,
    val enabled: Boolean,
    val triggerJson: String,
    /** Added in version 4; rows from before then have no conditions. */
    @ColumnInfo(defaultValue = "[]") val conditionsJson: String = "[]",
    val actionsJson: String,
    /** Added in version 6; rows from before then run without asking. */
    @ColumnInfo(defaultValue = "0") val askFirst: Boolean = false,
)
