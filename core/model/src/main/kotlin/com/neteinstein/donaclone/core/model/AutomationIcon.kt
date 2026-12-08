package com.neteinstein.donaclone.core.model

/**
 * An icon the user picked for an automation, so a list of them is easier to scan ("the blinds
 * one", "the lights one"). Purely a label: it changes nothing about what the automation does.
 * Stored on the phone by name, so entries may be added but never renamed.
 */
enum class AutomationIcon {
    LIGHT,
    BLINDS,
    PLUG,
    DOOR,
    GARAGE,
    GATE,
    WATER,
    HEATING,
    MORNING,
    NIGHT,
    HOME,
    AWAY,
    MOVIE,
    ALARM,
}

/** Which automation an [AutomationIcon] belongs to: a scene on the hub, or one the phone runs. */
sealed interface AutomationRef {
    data class HubScene(
        val ambienceId: Int,
    ) : AutomationRef

    data class OnPhone(
        val appAutomationId: Long,
    ) : AutomationRef
}
