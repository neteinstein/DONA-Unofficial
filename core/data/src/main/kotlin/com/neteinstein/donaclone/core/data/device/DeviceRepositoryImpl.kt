package com.neteinstein.donaclone.core.data.device

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.data.mapper.donaResultCatching
import com.neteinstein.donaclone.core.domain.repository.DeviceRepository
import com.neteinstein.donaclone.core.domain.repository.ShutterInversionRepository
import com.neteinstein.donaclone.core.domain.repository.ShutterLimitsRepository
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.Division
import com.neteinstein.donaclone.core.model.ShutterLimits
import com.neteinstein.donaclone.core.model.UNREPORTED_TRAVEL_TIMEOUT_MILLIS
import com.neteinstein.donaclone.core.model.invertShutterPercentage
import com.neteinstein.donaclone.core.network.api.DomotalkApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps the last-read raw JSON for every device by id, because sending an action back to the
 * hub requires the *full* device object with the changed field updated (§4) — the same
 * arrangement the original app uses (in-memory `ArrayList`s per screen, never persisted).
 *
 * Shutter positions are corrected on the way in: mirrored for a shutter wired backwards, then
 * read against the shutter's [ShutterLimits], which this class also learns (see
 * [shownShutterPercentage]).
 */
class DeviceRepositoryImpl(
    private val api: DomotalkApi,
    private val shutterInversion: ShutterInversionRepository,
    private val shutterLimits: ShutterLimitsRepository,
    private val clock: Clock,
) : DeviceRepository {
    private val rawDeviceCache = ConcurrentHashMap<Int, JsonObject>()

    /** Shutters this app just sent fully closed or open, by id, watched for where they stop. */
    private val endTrips = ConcurrentHashMap<Int, EndTrip>()

    override suspend fun getRooms(): DonaResult<List<Division>> =
        donaResultCatching {
            api.readRooms().map { Division(id = it.id, name = it.name, floor = it.floor) }
        }

    override suspend fun getOutputDevices(): DonaResult<List<Device>> =
        donaResultCatching {
            val inverted = invertedShutterIds()
            api.readDeviceOut().map { snapshot ->
                rawDeviceCache[snapshot.device.id] = snapshot.raw
                snapshot.device.correctedForInversion(inverted).correctedForLimits()
            }
        }

    override suspend fun getInputDevices(): DonaResult<List<Device>> =
        donaResultCatching {
            api.readDeviceIn().map { snapshot ->
                rawDeviceCache[snapshot.device.id] = snapshot.raw
                snapshot.device
            }
        }

    override suspend fun sendCommand(command: DeviceCommand): DonaResult<Unit> {
        val deviceId = command.deviceId()
        val inverted = deviceId in invertedShutterIds()
        val raw =
            rawDeviceCache[deviceId]
                ?: return DonaResult.Error(
                    DonaFailure.Unknown("Device $deviceId hasn't been read yet, cannot build a command for it"),
                )

        // Noted before sending: the hub's push of where the shutter stopped can beat the reply.
        val sentTo = command.shutterEndSentTo()
        if (sentTo != null) endTrips[deviceId] = EndTrip(sentTo, clock.nowMillis()) else endTrips -= deviceId
        val result =
            donaResultCatching {
                when (command) {
                    is DeviceCommand.SetBinaryOutput -> api.sendBinaryOutputAction(raw, command.turnOn)
                    is DeviceCommand.FirePulse -> api.sendPulseAction(raw)
                    is DeviceCommand.SetShutterOpen -> api.sendShutterOpenClose(raw, open = !inverted)
                    is DeviceCommand.SetShutterClosed -> api.sendShutterOpenClose(raw, open = inverted)
                    is DeviceCommand.SetShutterPercentage ->
                        api.sendShutterPercentage(
                            raw,
                            if (inverted) invertShutterPercentage(command.percentage) else command.percentage,
                        )
                    is DeviceCommand.SetDimmerPercentage -> api.sendDimmerPercentage(raw, command.percentage)
                }
            }
        if (result is DonaResult.Error) endTrips -= deviceId
        return result
    }

    /** Re-subscribes whenever the inverted set changes so every emission is corrected against the
     * current configuration; `combine` would instead replay the last update on each config change. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeDeviceUpdates(): Flow<DeviceUpdate> =
        shutterInversion.observeInvertedShutterIds().flatMapLatest { inverted ->
            api
                .observeUpdates()
                .mapNotNull { parseUpdate(it) }
                .map { update -> update.correctedForInversion(inverted).correctedForLimits() }
        }

    private suspend fun invertedShutterIds(): Set<Int> = shutterInversion.observeInvertedShutterIds().first()

    /**
     * [reported], a position the hub reported for device [deviceId] (already mirrored if it's
     * wired backwards), as the app shows it: read against the shutter's [ShutterLimits], so a
     * limited blind at its limit shows fully closed or open. A report while a full close or open
     * this app sent is still under way (within [UNREPORTED_TRAVEL_TIMEOUT_MILLIS], longer than any
     * real travel) first corrects the limit at that end, the last report there winning, since that
     * is where the shutter stopped. Anything with neither (a dimmer, a shutter that goes all the
     * way) is left as reported.
     */
    private suspend fun shownShutterPercentage(
        deviceId: Int,
        reported: Int,
    ): Int {
        val known = shutterLimits.limits()[deviceId]
        val trip = endTrips[deviceId]?.takeIf { clock.nowMillis() - it.sentAtMillis < UNREPORTED_TRAVEL_TIMEOUT_MILLIS }
        if (known == null && trip == null) return reported
        val current = known ?: ShutterLimits()
        val limits = trip?.let { current.learnedFrom(it.sentTo, reported) } ?: current
        if (limits != current) shutterLimits.setLimits(deviceId, limits)
        return limits.shownPercentage(reported)
    }

    private suspend fun Device.correctedForLimits(): Device = if (this is Device.Shutter) copy(percentage = shownShutterPercentage(id, percentage)) else this

    private suspend fun DeviceUpdate.correctedForLimits(): DeviceUpdate =
        if (this is DeviceUpdate.Percentage) copy(percentage = shownShutterPercentage(deviceId, percentage)) else this

    /** Mirrors a physically inverted shutter's reported position. Only shutters can appear in
     * [inverted], so the id test alone is enough to leave dimmers (which share
     * [DeviceUpdate.Percentage]) untouched. */
    private fun Device.correctedForInversion(inverted: Set<Int>): Device =
        if (this is Device.Shutter && id in inverted) copy(percentage = invertShutterPercentage(percentage)) else this

    private fun DeviceUpdate.correctedForInversion(inverted: Set<Int>): DeviceUpdate =
        if (this is DeviceUpdate.Percentage && deviceId in inverted) {
            copy(percentage = invertShutterPercentage(percentage))
        } else {
            this
        }

    /** Best-effort parse of the unconfirmed push envelope described in protocol notes §8. */
    private fun parseUpdate(message: JsonObject): DeviceUpdate? {
        val objectJson =
            message["request"]
                ?.let { it as? JsonObject }
                ?.get("options")
                ?.let { it as? JsonObject }
                ?.get("object")
                ?.let { it as? JsonObject }
                ?: return null

        val id = objectJson["id"]?.jsonPrimitive?.content?.toIntOrNull() ?: return null
        rawDeviceCache[id] = objectJson

        return when {
            objectJson.containsKey("percentage") ->
                DeviceUpdate.Percentage(
                    id,
                    objectJson["percentage"]
                        ?.jsonPrimitive
                        ?.content
                        ?.toDoubleOrNull()
                        ?.toInt() ?: 0,
                )
            objectJson.containsKey("value") ->
                DeviceUpdate.NumericValue(id, objectJson["value"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0)
            objectJson.containsKey("status") ->
                DeviceUpdate.BinaryStatus(id, (objectJson["status"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0) > 0)
            else -> null
        }
    }

    /** The end, fully closed or fully open in the app's own terms, this command sends a shutter
     * to; null for any other command. */
    private fun DeviceCommand.shutterEndSentTo(): Int? =
        when (this) {
            is DeviceCommand.SetShutterClosed -> FULLY_CLOSED
            is DeviceCommand.SetShutterOpen -> FULLY_OPEN
            is DeviceCommand.SetShutterPercentage -> percentage.takeIf { it == FULLY_CLOSED || it == FULLY_OPEN }
            else -> null
        }

    private fun DeviceCommand.deviceId(): Int =
        when (this) {
            is DeviceCommand.SetBinaryOutput -> deviceId
            is DeviceCommand.FirePulse -> deviceId
            is DeviceCommand.SetShutterOpen -> deviceId
            is DeviceCommand.SetShutterClosed -> deviceId
            is DeviceCommand.SetShutterPercentage -> deviceId
            is DeviceCommand.SetDimmerPercentage -> deviceId
        }

    /** A full close or open sent to a shutter: [sentTo] is 0 or 100, sent at [sentAtMillis]. */
    private data class EndTrip(
        val sentTo: Int,
        val sentAtMillis: Long,
    )

    private companion object {
        const val FULLY_CLOSED = 0
        const val FULLY_OPEN = 100
    }
}
