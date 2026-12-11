package com.neteinstein.donaclone.core.database.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.neteinstein.donaclone.core.model.ShutterLimits
import kotlinx.coroutines.flow.Flow

/**
 * Where each limited shutter really stops at either end ([ShutterLimits]), learned from use.
 * Stored as one `id:closedAt:openAt` entry per shutter, comma-joined; a shutter that goes all the
 * way both ways has no entry.
 *
 * Keyed **per house**, like [ShutterInversionPreferences]: device ids are only unique within one
 * hub, so one global map would apply a limit to an unrelated device on a second house.
 */
class ShutterLimitsPreferences(
    private val dataStore: DataStore<Preferences>,
) {
    fun limits(houseName: String): Flow<Map<Int, ShutterLimits>> = dataStore.mapDistinct { prefs -> decodeShutterLimits(prefs[keyFor(houseName)]) }

    suspend fun setLimits(
        houseName: String,
        deviceId: Int,
        limits: ShutterLimits,
    ) {
        dataStore.edit { prefs ->
            val key = keyFor(houseName)
            val current = decodeShutterLimits(prefs[key])
            val updated = if (limits == ShutterLimits()) current - deviceId else current + (deviceId to limits)
            if (updated.isEmpty()) prefs.remove(key) else prefs[key] = encodeShutterLimits(updated)
        }
    }

    private fun keyFor(houseName: String) = stringPreferencesKey("$SHUTTER_LIMITS_KEY_PREFIX$houseName")

    private companion object {
        const val SHUTTER_LIMITS_KEY_PREFIX = "shutter_limits_"
    }
}

private const val ENTRY_SEPARATOR = ","
private const val FIELD_SEPARATOR = ":"
private const val FIELDS_PER_ENTRY = 3

/** [limits] as stored: `id:closedAt:openAt` entries, comma-joined, in id order. */
internal fun encodeShutterLimits(limits: Map<Int, ShutterLimits>): String =
    limits.entries
        .sortedBy { it.key }
        .joinToString(ENTRY_SEPARATOR) { (id, limit) -> listOf(id, limit.closedAt, limit.openAt).joinToString(FIELD_SEPARATOR) }

/** The limits in [stored] (see [encodeShutterLimits]); an entry that doesn't parse is skipped. */
internal fun decodeShutterLimits(stored: String?): Map<Int, ShutterLimits> {
    if (stored.isNullOrEmpty()) return emptyMap()
    return stored
        .split(ENTRY_SEPARATOR)
        .mapNotNull(::decodeShutterLimitsEntry)
        .toMap()
}

private fun decodeShutterLimitsEntry(entry: String): Pair<Int, ShutterLimits>? {
    val fields = entry.split(FIELD_SEPARATOR).map { it.toIntOrNull() ?: return null }
    if (fields.size != FIELDS_PER_ENTRY) return null
    val (id, closedAt, openAt) = fields
    return id to ShutterLimits(closedAt = closedAt, openAt = openAt)
}
