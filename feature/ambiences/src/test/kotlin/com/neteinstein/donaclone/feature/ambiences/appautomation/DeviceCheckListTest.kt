package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.PulseKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.MonthDay

class DeviceCheckListTest {
    private val bedroomBlind = Device.Shutter(id = 1, name = "Bedroom blind", roomId = 10, percentage = 0)
    private val bedroomLight = Device.BinaryOutput(id = 2, name = "Bedroom light", roomId = 10, isOn = false)
    private val kitchenBlind = Device.Shutter(id = 3, name = "Kitchen blind", roomId = 20, percentage = 100)
    private val gate = Device.Pulse(id = 4, name = "Gate", kind = PulseKind.LOCK)
    private val attic = Device.BinaryOutput(id = 5, name = "Attic light", roomId = 99, isOn = false)

    @Test
    fun `devices are listed under their rooms, alphabetically, the roomless last`() {
        val rooms = mapOf(10 to "bedroom", 20 to "Atrium")

        val grouped = devicesByRoom(listOf(bedroomBlind, gate, kitchenBlind, bedroomLight, attic), rooms)

        assertEquals(
            listOf(
                "Atrium" to listOf(kitchenBlind),
                "bedroom" to listOf(bedroomBlind, bedroomLight),
                // No room, or one the hub didn't list.
                OTHER_ROOM to listOf(gate, attic),
            ),
            grouped,
        )
    }

    @Test
    fun `with no rooms to go by, the devices are one list with no headings`() {
        val devices = listOf(bedroomBlind, gate)

        assertEquals(listOf(null to devices), devicesByRoom(devices, emptyMap()))
        assertEquals(listOf(null to emptyList<Device>()), devicesByRoom(emptyList(), mapOf(10 to "Bedroom")))
    }

    @Test
    fun `every room known leaves no Other group`() {
        assertEquals(
            listOf("Bedroom" to listOf(bedroomBlind, bedroomLight)),
            devicesByRoom(listOf(bedroomBlind, bedroomLight), mapOf(10 to "Bedroom")),
        )
    }

    @Test
    fun `one command picked for several devices is re-aimed at each`() {
        assertEquals(DeviceCommand.SetShutterClosed(3), DeviceCommand.SetShutterClosed(1).forDevice(3))
        assertEquals(DeviceCommand.SetShutterOpen(3), DeviceCommand.SetShutterOpen(1).forDevice(3))
        assertEquals(DeviceCommand.SetShutterPercentage(3, 40), DeviceCommand.SetShutterPercentage(1, 40).forDevice(3))
        assertEquals(DeviceCommand.SetBinaryOutput(3, turnOn = false), DeviceCommand.SetBinaryOutput(1, turnOn = false).forDevice(3))
        assertEquals(DeviceCommand.SetDimmerPercentage(3, 70), DeviceCommand.SetDimmerPercentage(1, 70).forDevice(3))
        assertEquals(DeviceCommand.FirePulse(3), DeviceCommand.FirePulse(1).forDevice(3))
    }

    @Test
    fun `a day of the year is only one when the numbers make a date`() {
        assertEquals(MonthDay.of(6, 24), yearlyDayOf("24", "6"))
        assertEquals(MonthDay.of(2, 29), yearlyDayOf("29", "02"))
        assertNull(yearlyDayOf("31", "6"))
        assertNull(yearlyDayOf("24", "13"))
        assertNull(yearlyDayOf("", "6"))
        assertNull(yearlyDayOf("24", ""))
    }
}
