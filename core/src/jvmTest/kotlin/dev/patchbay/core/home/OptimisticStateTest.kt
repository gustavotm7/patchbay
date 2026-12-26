package dev.patchbay.core.home

import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Celsius
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.HvacAction
import dev.patchbay.core.model.HvacMode
import dev.patchbay.core.model.Kelvin
import dev.patchbay.core.model.RemoteKey
import dev.patchbay.core.model.Rgb
import kotlin.test.Test
import kotlin.test.assertEquals

class OptimisticStateTest {
    private val on = CapabilityState.PowerState(true)
    private val volume = CapabilityState.VolumeState(14, muted = false)

    @Test
    fun aTapShowsAtOnceAndLeavesTheRestAlone() {
        val tv = listOf(on, volume, CapabilityState.InputState("HDMI 2"))
        assertEquals(listOf(on, volume.copy(muted = true), CapabilityState.InputState("HDMI 2")), optimisticStates(tv, Command.SetMute(true)))
        assertEquals(volume.copy(level = 30), optimisticStates(tv, Command.SetVolume(30))[1])
        val netflix = optimisticStates(tv, Command.OpenApp("Netflix"))
        assertEquals(listOf(on, volume, CapabilityState.AppState("Netflix")), netflix)
        assertEquals(listOf(on, volume, CapabilityState.InputState("HDMI 1")), optimisticStates(netflix, Command.SelectInput("HDMI 1")))
        assertEquals(tv, optimisticStates(tv, Command.PressKey(RemoteKey.UP)))
        // Nothing is made up for a device that hasn't reported it.
        assertEquals(listOf<CapabilityState>(on), optimisticStates(listOf(on), Command.SetMute(true)))
    }

    @Test
    fun aColourReplacesAWhiteAndASetpointKeepsTheOther() {
        val white = CapabilityState.ColourTemperatureState(Kelvin(2700)); val red = Rgb(255, 0, 0)
        assertEquals(listOf(on, CapabilityState.RgbState(red)), optimisticStates(listOf(on, white), Command.SetColour(red)))
        assertEquals(listOf(on, white), optimisticStates(listOf(on, CapabilityState.RgbState(red)), Command.SetColourTemperature(Kelvin(2700))))
        val t = CapabilityState.ThermostatState(HvacMode.AUTO, HvacAction.IDLE, Celsius(20.0), Celsius(19.0), Celsius(25.0))
        assertEquals(listOf<CapabilityState>(t.copy(heatSetpoint = Celsius(20.5))), optimisticStates(listOf(t), Command.SetSetpoints(Celsius(20.5), null)))
        assertEquals(listOf<CapabilityState>(t.copy(mode = HvacMode.HEAT)), optimisticStates(listOf(t), Command.SetHvacMode(HvacMode.HEAT)))
    }
}
