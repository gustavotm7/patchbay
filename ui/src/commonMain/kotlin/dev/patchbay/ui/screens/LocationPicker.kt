package dev.patchbay.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import dev.patchbay.core.home.Cities
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PField
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Shapes
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

/** Picks the town used for sunrise and sunset from a list inside the app. Nothing is looked up online and the phone's location is never read. */
@Composable
internal fun LocationPicker(live: LiveHome) {
    val c = Patchbay.colors
    val loc by live.location.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val found = remember(query) { Cities.search(query) }
    loc?.let { l ->
        PText(l.label ?: "${l.latitude}, ${l.longitude}", Patchbay.type.bodyStrong)
        VSpace(Space.s)
    }
    PField(if (loc == null) "Your town, or the nearest one" else "Change to", query, { query = it.take(40) })
    found.forEach { city ->
        Row(
            Modifier.fillMaxWidth().clip(Shapes.control).clickable(role = Role.Button) {
                scope.launch { error = live.setLocation(city.latitude, city.longitude, city.label).errorOrNull()?.forPeople(); query = "" }
            }.padding(horizontal = Space.m).defaultMinSize(minHeight = Space.touchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) { PText(city.label, Patchbay.type.body) }
    }
    if (query.trim().length >= 2 && found.isEmpty()) {
        VSpace(Space.xs)
        PText("Not in the list. Try the nearest larger town, or enter coordinates.", Patchbay.type.caption, c.textSecondary)
    }
    error?.let { VSpace(Space.xs); PText(it, Patchbay.type.caption, c.alarm) }
    VSpace(Space.s)
    if (!typing) PButton("Enter coordinates", { typing = true })
    else {
        var lat by remember(loc) { mutableStateOf(loc?.latitude?.toString() ?: "") }
        var lon by remember(loc) { mutableStateOf(loc?.longitude?.toString() ?: "") }
        val number = { v: String -> v.filter { it.isDigit() || it == '-' || it == '.' }.take(10) }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            PField("Latitude", lat, { lat = number(it) }, Modifier.weight(1f))
            PField("Longitude", lon, { lon = number(it) }, Modifier.weight(1f))
        }
        VSpace(Space.s)
        PButton("Save location", {
            val la = lat.toDoubleOrNull(); val lo = lon.toDoubleOrNull()
            if (la == null || lo == null) error = "Enter numbers, for example 51.5 and -0.12"
            else scope.launch { error = live.setLocation(la, lo).errorOrNull()?.forPeople(); if (error == null) typing = false }
        })
    }
}
