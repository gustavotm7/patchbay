package dev.patchbay.ui.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        options.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.forEach { o -> PButton(label(o), { onSelect(o) }, Modifier.weight(1f), if (o == selected) ButtonKind.PRIMARY else ButtonKind.SECONDARY) }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
