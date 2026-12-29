package uz.qadam.app.ui.parts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uz.qadam.app.lang.Words
import uz.qadam.app.res.Res
import uz.qadam.app.res.stringResource
import uz.qadam.app.ui.theme.Look
import uz.qadam.app.ui.theme.Type

enum class Input(val keyboard: KeyboardType, val capitals: KeyboardCapitalization = KeyboardCapitalization.None) {
    NAME(KeyboardType.Text, KeyboardCapitalization.Words),
    EMAIL(KeyboardType.Email),
    PASSWORD(KeyboardType.Password),
    NEW_PASSWORD(KeyboardType.Password),
}

/** A text field with its label inside. On the lapis ground it is a darker box, elsewhere a quiet box. */
@Composable
fun Field(
    text: TextFieldState,
    label: String,
    input: Input,
    modifier: Modifier = Modifier,
    hint: String? = null,
    problem: String? = null,
    onLapis: Boolean = false,
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    val shades = Look.shades
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    var shown by rememberSaveable { mutableStateOf(false) }
    val secret = input == Input.PASSWORD || input == Input.NEW_PASSWORD
    val ink = if (onLapis) shades.chalk else shades.ink
    val quiet = if (onLapis) shades.chalk.copy(alpha = 0.85f) else shades.ink2
    val edge = when {
        problem != null -> if (onLapis) shades.gold else shades.danger
        focused -> if (onLapis) shades.chalk else shades.tile
        else -> null
    }
    val shape = RoundedCornerShape(16.dp)
    val field = Modifier.fillMaxWidth().semantics {
        contentDescription = label
        contentType = when (input) {
            Input.NAME -> ContentType.PersonFullName
            Input.EMAIL -> ContentType.EmailAddress
            Input.PASSWORD -> ContentType.Password
            Input.NEW_PASSWORD -> ContentType.NewPassword
        }
        if (problem != null) error(problem)
    }
    val style = Type.body.copy(color = ink, fontWeight = Type.label.fontWeight)
    val keyboard = KeyboardOptions(
        capitalization = input.capitals,
        autoCorrectEnabled = false,
        keyboardType = input.keyboard,
        imeAction = if (last) ImeAction.Done else ImeAction.Next,
    )
    val done = if (last) KeyboardActionHandler { onDone() } else null
    val box = TextFieldDecorator { inner ->
        Row(
            Modifier.clip(shape).background(if (onLapis) shades.lapisDeep else shades.ground)
                .then(if (edge != null) Modifier.border(BorderStroke(2.dp, edge), shape) else Modifier)
                .heightIn(min = 60.dp).padding(start = 18.dp, end = if (secret) 6.dp else 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = Type.label, color = quiet)
                inner()
            }
            if (secret) {
                CompositionLocalProvider(LocalContentColor provides ink) {
                    RoundIcon(
                        if (shown) Res.drawable.ic_eye_off else Res.drawable.ic_eye,
                        stringResource(if (shown) Res.string.hide_password else Res.string.show_password),
                        { shown = !shown },
                    )
                }
            }
        }
    }

    Column(modifier) {
        if (secret) {
            BasicSecureTextField(
                text, field, textStyle = style, keyboardOptions = keyboard, onKeyboardAction = done,
                interactionSource = touches, cursorBrush = SolidColor(ink), decorator = box,
                textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.System,
            )
        } else {
            BasicTextField(
                text, field, inputTransformation = InputTransformation.maxLengthTrim(if (input == Input.NAME) MAX_NAME else MAX_EMAIL),
                textStyle = style, keyboardOptions = keyboard, onKeyboardAction = done, lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = touches, cursorBrush = SolidColor(ink), decorator = box,
            )
        }
        val below = problem ?: hint
        if (below != null) {
            Text(
                below,
                Modifier.padding(start = 18.dp, end = 18.dp, top = 5.dp),
                style = if (problem != null) Type.label.copy(fontWeight = Type.strong.fontWeight) else Type.label,
                color = if (problem != null && !onLapis) shades.danger else quiet,
            )
        }
    }
}

/** The server refuses longer ones. */
private const val MAX_NAME = 80
private const val MAX_EMAIL = 254
