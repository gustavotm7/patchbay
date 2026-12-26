package dev.patchbay.core.home

import dev.patchbay.core.model.CapabilityState
import dev.patchbay.core.model.Command
import dev.patchbay.core.model.MediaAction
import dev.patchbay.core.model.PlaybackStatus

/**
 * What a device's readings should show right after a command was accepted, before its own next report confirms or corrects it: a tap that shows nothing for seconds gets
 * tapped again. Commands without a reading of their own (keys, stopping a print) change nothing here. A colour and a white replace each other, and so do an app and an input.
 */
internal fun optimisticStates(states: List<CapabilityState>, command: Command): List<CapabilityState> {
    fun put(new: CapabilityState, vararg instead: kotlin.reflect.KClass<out CapabilityState>) = states.filterNot { it::class == new::class || it::class in instead } + new
    return when (command) {
        is Command.SetPower -> put(CapabilityState.PowerState(command.on))
        is Command.SetBrightness -> put(CapabilityState.BrightnessState(command.level))
        is Command.SetColour -> put(CapabilityState.RgbState(command.colour), CapabilityState.ColourTemperatureState::class)
        is Command.SetColourTemperature -> put(CapabilityState.ColourTemperatureState(command.kelvin), CapabilityState.RgbState::class)
        is Command.SelectInput -> put(CapabilityState.InputState(command.source), CapabilityState.AppState::class)
        is Command.OpenApp -> put(CapabilityState.AppState(command.name), CapabilityState.InputState::class)
        // The rest changes one part of a reading, so there must be one.
        else -> states.map { s ->
            when {
                s is CapabilityState.VolumeState && command is Command.SetVolume -> s.copy(level = command.level)
                s is CapabilityState.VolumeState && command is Command.SetMute -> s.copy(muted = command.muted)
                s is CapabilityState.ThermostatState && command is Command.SetHvacMode -> s.copy(mode = command.mode)
                s is CapabilityState.ThermostatState && command is Command.SetSetpoints -> s.copy(heatSetpoint = command.heat ?: s.heatSetpoint, coolSetpoint = command.cool ?: s.coolSetpoint)
                s is CapabilityState.AuxLightState && command is Command.SetAuxLight && s.lightName == command.lightName -> s.copy(on = command.on)
                s is CapabilityState.MediaState && command is Command.Media && command.action == MediaAction.PLAY -> s.copy(status = PlaybackStatus.PLAYING)
                s is CapabilityState.MediaState && command is Command.Media && command.action == MediaAction.PAUSE -> s.copy(status = PlaybackStatus.PAUSED)
                else -> s
            }
        }
    }
}
