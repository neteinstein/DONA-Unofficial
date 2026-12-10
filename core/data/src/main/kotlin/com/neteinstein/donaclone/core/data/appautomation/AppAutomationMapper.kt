package com.neteinstein.donaclone.core.data.appautomation

import com.neteinstein.donaclone.core.database.appautomation.AppAutomationEntity
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceMatch
import com.neteinstein.donaclone.core.model.DeviceRef
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.HolidayCalendar
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.model.WifiTransition
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.time.DayOfWeek
import java.time.MonthDay

/**
 * Turns [AppAutomation]s into rows and back. The trigger, conditions and actions go into JSON columns (see
 * [AppAutomationEntity]) through the DTOs below rather than the domain types, so the stored
 * format stays put when a domain class is renamed or reshaped: enum values are written by name
 * and every kind carries an explicit `type` tag.
 */
class AppAutomationMapper {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun toEntity(automation: AppAutomation): AppAutomationEntity =
        AppAutomationEntity(
            id = automation.id,
            houseName = automation.houseName,
            name = automation.name,
            enabled = automation.enabled,
            triggerJson = json.encodeToString(TriggerDto.serializer(), automation.trigger.toDto()),
            conditionsJson =
                json.encodeToString(ListSerializer(ConditionDto.serializer()), automation.conditions.map { it.toDto() }),
            actionsJson = json.encodeToString(ListSerializer(ActionDto.serializer()), automation.actions.map { it.toDto() }),
            askFirst = automation.askFirst,
        )

    /** Null for a row this version can't read (written by a newer version, say), which is then
     * left alone rather than taking the whole list down with it. */
    fun toDomain(entity: AppAutomationEntity): AppAutomation? =
        runCatching {
            AppAutomation(
                id = entity.id,
                houseName = entity.houseName,
                name = entity.name,
                enabled = entity.enabled,
                trigger = json.decodeFromString(TriggerDto.serializer(), entity.triggerJson).toDomain(),
                conditions =
                    json.decodeFromString(ListSerializer(ConditionDto.serializer()), entity.conditionsJson).map { it.toDomain() },
                actions = json.decodeFromString(ListSerializer(ActionDto.serializer()), entity.actionsJson).map { it.toDomain() },
                askFirst = entity.askFirst,
            )
        }.onFailure { Timber.w(it, "Skipping unreadable app automation %d", entity.id) }
            .getOrNull()

    private fun AppTrigger.toDto(): TriggerDto =
        when (this) {
            is AppTrigger.Location ->
                TriggerDto.Location(center.latitude, center.longitude, radiusMeters, transition.name)
            is AppTrigger.Sun ->
                TriggerDto.Sun(event.name, offsetMinutes, location.latitude, location.longitude)
            is AppTrigger.Wifi -> TriggerDto.Wifi(ssid, transition.name)
            is AppTrigger.Time -> TriggerDto.Time(time.minuteOfDay, days.toDto())
        }

    private fun TriggerDto.toDomain(): AppTrigger =
        when (this) {
            is TriggerDto.Location ->
                AppTrigger.Location(GeoPoint(latitude, longitude), radiusMeters, LocationTransition.valueOf(transition))
            is TriggerDto.Sun -> AppTrigger.Sun(SunEvent.valueOf(event), offsetMinutes, GeoPoint(latitude, longitude))
            is TriggerDto.Wifi -> AppTrigger.Wifi(ssid, WifiTransition.valueOf(transition))
            is TriggerDto.Time -> AppTrigger.Time(TimeOfDay.ofMinuteOfDay(minuteOfDay), days.toDays())
        }

    private fun AppCondition.toDto(): ConditionDto =
        when (this) {
            is AppCondition.TimeWindow -> ConditionDto.Time(from.minuteOfDay, until.minuteOfDay, days.toDto())
            is AppCondition.Sun -> ConditionDto.Sun(period.name, offsetMinutes, location.latitude, location.longitude)
            is AppCondition.Location ->
                ConditionDto.Location(center.latitude, center.longitude, radiusMeters, presence.name)
            is AppCondition.Wifi -> ConditionDto.Wifi(ssid, connected)
            is AppCondition.DeviceState ->
                ConditionDto.Device(
                    deviceId = devices.first().id,
                    deviceName = devices.first().name,
                    kind = kind.name,
                    check = check.name,
                    value = value,
                    more = devices.drop(1).map { DeviceRefDto(it.id, it.name) },
                    match = match.name,
                )
            is AppCondition.Holiday ->
                ConditionDto.Holiday(calendar.name, isHoliday, includeOptional, extraDays.map { it.monthValue * 100 + it.dayOfMonth }.sorted())
            is AppCondition.Weather ->
                ConditionDto.Weather(measure.name, comparison.name, value, location.latitude, location.longitude)
        }

    private fun ConditionDto.toDomain(): AppCondition =
        when (this) {
            is ConditionDto.Time ->
                AppCondition.TimeWindow(TimeOfDay.ofMinuteOfDay(fromMinute), TimeOfDay.ofMinuteOfDay(untilMinute), days.toDays())
            is ConditionDto.Sun -> AppCondition.Sun(SunPeriod.valueOf(period), offsetMinutes, GeoPoint(latitude, longitude))
            is ConditionDto.Location ->
                AppCondition.Location(GeoPoint(latitude, longitude), radiusMeters, PlacePresence.valueOf(presence))
            is ConditionDto.Wifi -> AppCondition.Wifi(ssid, connected)
            is ConditionDto.Device ->
                AppCondition.DeviceState(
                    devices = listOf(DeviceRef(deviceId, deviceName)) + more.map { DeviceRef(it.id, it.name) },
                    kind = DeviceStateKind.valueOf(kind),
                    check = DeviceStateCheck.valueOf(check),
                    value = value,
                    match = DeviceMatch.valueOf(match),
                )
            is ConditionDto.Holiday ->
                AppCondition.Holiday(
                    calendar = HolidayCalendar.valueOf(calendar),
                    isHoliday = isHoliday,
                    includeOptional = includeOptional,
                    extraDays = extraDays.mapTo(mutableSetOf()) { MonthDay.of(it / 100, it % 100) },
                )
            is ConditionDto.Weather ->
                AppCondition.Weather(
                    WeatherMeasure.valueOf(measure),
                    Comparison.valueOf(comparison),
                    value,
                    GeoPoint(latitude, longitude),
                )
        }

    /** Days as ISO numbers, Monday 1 to Sunday 7, in order. */
    private fun Set<DayOfWeek>.toDto(): List<Int> = map { it.value }.sorted()

    private fun List<Int>.toDays(): Set<DayOfWeek> = mapTo(mutableSetOf()) { DayOfWeek.of(it) }

    private fun AppAction.toDto(): ActionDto =
        when (this) {
            is AppAction.RunScene -> ActionDto.Scene(ambienceId, ambienceName)
            is AppAction.ControlDevice ->
                when (val command = command) {
                    is DeviceCommand.SetBinaryOutput ->
                        ActionDto.Device(command.deviceId, deviceName, if (command.turnOn) ON else OFF)
                    is DeviceCommand.FirePulse -> ActionDto.Device(command.deviceId, deviceName, PULSE)
                    is DeviceCommand.SetShutterOpen -> ActionDto.Device(command.deviceId, deviceName, OPEN)
                    is DeviceCommand.SetShutterClosed -> ActionDto.Device(command.deviceId, deviceName, CLOSE)
                    is DeviceCommand.SetShutterPercentage ->
                        ActionDto.Device(command.deviceId, deviceName, POSITION, command.percentage)
                    is DeviceCommand.SetDimmerPercentage ->
                        ActionDto.Device(command.deviceId, deviceName, DIM, command.percentage)
                }
        }

    private fun ActionDto.toDomain(): AppAction =
        when (this) {
            is ActionDto.Scene -> AppAction.RunScene(ambienceId, ambienceName)
            is ActionDto.Device -> {
                val command =
                    when (command) {
                        ON -> DeviceCommand.SetBinaryOutput(deviceId, turnOn = true)
                        OFF -> DeviceCommand.SetBinaryOutput(deviceId, turnOn = false)
                        PULSE -> DeviceCommand.FirePulse(deviceId)
                        OPEN -> DeviceCommand.SetShutterOpen(deviceId)
                        CLOSE -> DeviceCommand.SetShutterClosed(deviceId)
                        POSITION -> DeviceCommand.SetShutterPercentage(deviceId, requireNotNull(value))
                        DIM -> DeviceCommand.SetDimmerPercentage(deviceId, requireNotNull(value))
                        else -> throw IllegalArgumentException("Unknown device command '$command'")
                    }
                AppAction.ControlDevice(deviceName, command)
            }
        }

    private companion object {
        const val ON = "on"
        const val OFF = "off"
        const val PULSE = "pulse"
        const val OPEN = "open"
        const val CLOSE = "close"
        const val POSITION = "position"
        const val DIM = "dim"
    }
}

@Serializable
internal sealed interface TriggerDto {
    @Serializable
    @SerialName("location")
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Int,
        val transition: String,
    ) : TriggerDto

    @Serializable
    @SerialName("sun")
    data class Sun(
        val event: String,
        val offsetMinutes: Int,
        val latitude: Double,
        val longitude: Double,
    ) : TriggerDto

    @Serializable
    @SerialName("wifi")
    data class Wifi(
        val ssid: String,
        val transition: String,
    ) : TriggerDto

    @Serializable
    @SerialName("time")
    data class Time(
        val minuteOfDay: Int,
        val days: List<Int> = emptyList(),
    ) : TriggerDto
}

@Serializable
internal sealed interface ConditionDto {
    @Serializable
    @SerialName("time")
    data class Time(
        val fromMinute: Int,
        val untilMinute: Int,
        val days: List<Int> = emptyList(),
    ) : ConditionDto

    @Serializable
    @SerialName("sun")
    data class Sun(
        val period: String,
        val offsetMinutes: Int,
        val latitude: Double,
        val longitude: Double,
    ) : ConditionDto

    @Serializable
    @SerialName("location")
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Int,
        val presence: String,
    ) : ConditionDto

    @Serializable
    @SerialName("wifi")
    data class Wifi(
        val ssid: String,
        val connected: Boolean,
    ) : ConditionDto

    /**
     * [deviceId] and [deviceName] are the first device, as they were when a condition had only
     * one; any further devices are in [more]. Rows from back then have no [match], which makes
     * no difference with a single device.
     */
    @Serializable
    @SerialName("device")
    data class Device(
        val deviceId: Int,
        val deviceName: String,
        val kind: String,
        val check: String,
        val value: Double? = null,
        val more: List<DeviceRefDto> = emptyList(),
        val match: String = "ANY",
    ) : ConditionDto

    /** [extraDays] are month * 100 + day: 624 is 24 June. */
    @Serializable
    @SerialName("holiday")
    data class Holiday(
        val calendar: String,
        val isHoliday: Boolean,
        val includeOptional: Boolean = false,
        val extraDays: List<Int> = emptyList(),
    ) : ConditionDto

    @Serializable
    @SerialName("weather")
    data class Weather(
        val measure: String,
        val comparison: String,
        val value: Double,
        val latitude: Double,
        val longitude: Double,
    ) : ConditionDto
}

@Serializable
internal data class DeviceRefDto(
    val id: Int,
    val name: String,
)

@Serializable
internal sealed interface ActionDto {
    @Serializable
    @SerialName("scene")
    data class Scene(
        val ambienceId: Int,
        val ambienceName: String,
    ) : ActionDto

    @Serializable
    @SerialName("device")
    data class Device(
        val deviceId: Int,
        val deviceName: String,
        val command: String,
        val value: Int? = null,
    ) : ActionDto
}
