package com.neteinstein.donaclone.core.network.mapper

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Picks typed changes out of the hub's unsolicited pushes (protocol notes §8). */
object PushMapper {
    /**
     * The full ambience JSON carried by a live ambience change (a scenario starting or
     * finishing), or null for any other push. The web client's `notification-request-ambience`
     * listener confirms the envelope: `{"type":1,"request":{"subject":"ambience","options":
     * {"object":<full ambience>}}}`. An object carrying `isPlaying` is accepted even without that
     * subject, because no device has that field. That matters in case this hub's pushes turn out
     * to omit `subject`, as §8's original reconstruction allowed for.
     */
    fun ambienceObjectOf(message: JsonObject): JsonObject? {
        val request = message["request"] as? JsonObject ?: return null
        val obj = (request["options"] as? JsonObject)?.get("object") as? JsonObject ?: return null
        val subject = (request["subject"] as? JsonPrimitive)?.content
        return obj.takeIf { subject == AMBIENCE_SUBJECT || it.containsKey("isPlaying") }
    }

    private const val AMBIENCE_SUBJECT = "ambience"
}
