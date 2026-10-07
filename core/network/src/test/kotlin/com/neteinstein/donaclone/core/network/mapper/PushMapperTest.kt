package com.neteinstein.donaclone.core.network.mapper

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushMapperTest {
    private fun obj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    /** The ambience object is the shape a live `read ambience` returned (protocol notes §11.7);
     * the envelope around it is the web client's REQUEST_NOTIFICATION (§8). */
    private val ambience =
        """{"firstAction":10021,"isPlaying":true,"stopTriggers":[],"startTriggers":[10020],""" +
            """"name":"Abrir Portão Ent. > Luzes On","id":10019,"conditions":[10038,10023],"enabled":true}"""

    @Test
    fun `an ambience change push yields the full ambience object`() {
        val push = obj("""{"type":1,"request":{"verb":2,"subject":"ambience","options":{"object":$ambience}}}""")

        val raw = PushMapper.ambienceObjectOf(push)

        assertEquals(10019, raw?.get("id")?.jsonPrimitive?.content?.toInt())
        assertEquals(true, raw?.get("isPlaying")?.jsonPrimitive?.boolean)
    }

    @Test
    fun `an ambience-shaped object is recognised even without a subject`() {
        val push = obj("""{"request":{"options":{"object":$ambience}}}""")

        assertEquals(10019, PushMapper.ambienceObjectOf(push)?.get("id")?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun `a device push is not an ambience change`() {
        val push = obj("""{"type":1,"request":{"verb":5,"subject":"shutter","options":{"object":{"id":42,"percentage":55}}}}""")

        assertNull(PushMapper.ambienceObjectOf(push))
    }

    @Test
    fun `a push with no object is ignored`() {
        assertNull(PushMapper.ambienceObjectOf(obj("""{"type":1,"request":{"subject":"house","options":{"dateTime":0}}}""")))
        assertNull(PushMapper.ambienceObjectOf(obj("""{"type":0,"id":3,"status":1}""")))
    }
}
