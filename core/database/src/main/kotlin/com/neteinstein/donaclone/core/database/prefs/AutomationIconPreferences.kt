package com.neteinstein.donaclone.core.database.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow

/**
 * The icon picked for each automation, keyed **per house** like [ShutterInversionPreferences]:
 * scene ids are only unique within one hub. Stored as one string per house,
 * `"s12=LIGHT,a3=BLINDS"`, where `s` marks a hub scene id and `a` an app automation id. Kept as
 * raw strings here; the data layer maps them to domain types and drops any it doesn't recognize.
 */
class AutomationIconPreferences(
    private val dataStore: DataStore<Preferences>,
) {
    /** Icon name by automation key (`s12`, `a3`) for [houseName]. */
    fun icons(houseName: String): Flow<Map<String, String>> = dataStore.mapDistinct { prefs -> parse(prefs[keyFor(houseName)]) }

    /** Sets, or with a null [icon] clears, the icon for [automationKey] on [houseName]. */
    suspend fun setIcon(
        houseName: String,
        automationKey: String,
        icon: String?,
    ) {
        dataStore.edit { prefs ->
            val key = keyFor(houseName)
            val current = parse(prefs[key])
            val updated = if (icon == null) current - automationKey else current + (automationKey to icon)
            if (updated.isEmpty()) {
                prefs.remove(key)
            } else {
                prefs[key] = updated.entries.sortedBy { it.key }.joinToString(SEPARATOR) { "${it.key}$ASSIGN${it.value}" }
            }
        }
    }

    private fun parse(raw: String?): Map<String, String> =
        raw
            ?.split(SEPARATOR)
            ?.mapNotNull { entry ->
                val parts = entry.split(ASSIGN)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) parts[0] to parts[1] else null
            }?.toMap()
            .orEmpty()

    private fun keyFor(houseName: String) = stringPreferencesKey("$KEY_PREFIX$houseName")

    private companion object {
        const val KEY_PREFIX = "automation_icons_"
        const val SEPARATOR = ","
        const val ASSIGN = "="
    }
}
