package dev.patchbay.ui.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The one text field: a label above, a visible cursor in the text colour, the right keyboard, and a full-size touch target. The label is also
 * what a screen reader says. [secret] masks what is typed.
 */
@Composable
fun PField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    display: VisualTransformation = VisualTransformation.None,
) {
    if (secret) SecretOnScreen()
    val c = Patchbay.colors
    Column(modifier) {
        PText(label, Patchbay.type.bodyStrong)
        VSpace(Space.xs)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = Patchbay.type.valueM.copy(color = c.text),
            cursorBrush = SolidColor(c.text),
            keyboardOptions = KeyboardOptions(keyboardType = if (secret && keyboard == KeyboardType.Text) KeyboardType.Password else keyboard, autoCorrectEnabled = !secret),
            visualTransformation = if (secret) PasswordVisualTransformation() else display,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.touchTarget).border(Space.hair, c.outline, Shapes.control).padding(Space.m),
                    contentAlignment = Alignment.CenterStart,
                ) { field() }
            },
        )
    }
}

/**
 * A 24-hour time. Type four digits; the colon appears by itself, so the number keyboard is enough. [value] is "HH:MM" once complete and the
 * bare digits before that, which no parser accepts as a time.
 */
@Composable
fun TimeField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    PField(
        label, value.filter { it.isDigit() },
        { typed ->
            val d = typed.filter { it.isDigit() }.take(4)
            onValueChange(if (d.length == 4) d.take(2) + ":" + d.drop(2) else d)
        },
        modifier, KeyboardType.Number, display = ColonAfterHours,
    )
}

private val ColonAfterHours = VisualTransformation { text ->
    if (text.length <= 2) TransformedText(text, OffsetMapping.Identity)
    else TransformedText(
        AnnotatedString(text.take(2).toString() + ":" + text.drop(2)),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = if (offset <= 2) offset else offset + 1
            override fun transformedToOriginal(offset: Int): Int = if (offset <= 2) offset else offset - 1
        },
    )
}

/** One choice out of a few, as equal buttons in rows. The chosen one is filled. */
@Composable
fun <T> ChoiceGrid(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, columns: Int = 2) {
    @Suppress("NAME_SHADOWING") val columns = if (columns == 2 && LocalDensity.current.fontScale >= 1.5f) 1 else columns
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        options.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.forEach { o -> PButton(label(o), { onSelect(o) }, Modifier.weight(1f), if (o == selected) ButtonKind.PRIMARY else ButtonKind.SECONDARY) }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * A level from 0 to 100: drag it, or tap where it should be. [onChange] gets every step while dragging (`done` = false, for showing) and the
 * final one (`done` = true). A screen reader can read it and move it in steps of ten.
 */
@Composable
fun PSlider(label: String, value: Int, onChange: (value: Int, done: Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Patchbay.colors
    val latest by rememberUpdatedState(onChange)
    val fraction = value.coerceIn(0, 100) / 100f
    Canvas(
        modifier.fillMaxWidth().height(Space.touchTarget)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f, 9)
                if (enabled) setProgress { v -> latest(v.roundToInt().coerceIn(0, 100), true); true }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                fun at(x: Float) = (x / size.width * 100).roundToInt().coerceIn(0, 100)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // A vertical move is the page scrolling, not a new level.
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (slop == null) { if (currentEvent.changes.none { it.pressed || it.isConsumed }) latest(at(down.position.x), true); return@awaitEachGesture }
                    var x = slop.position.x
                    latest(at(x), false)
                    horizontalDrag(slop.id) { change -> change.consume(); x = change.position.x; latest(at(x), false) }
                    latest(at(x), true)
                }
            },
    ) {
        val h = 28.dp.toPx(); val top = (size.height - h) / 2; val r = CornerRadius(h / 2)
        val fill = if (enabled) c.text else c.textTertiary
        drawRoundRect(c.raised, Offset(0f, top), Size(size.width, h), r)
        val w = (size.width * fraction).coerceAtLeast(if (value > 0) h else 0f)
        if (w > 0f) drawRoundRect(fill, Offset(0f, top), Size(w, h), r)
    }
}
