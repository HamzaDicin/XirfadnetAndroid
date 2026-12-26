package com.xirfadnet.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

internal val FieldHeight = 48.dp
private val TextLine = 24.dp
private val TextAreaHeight = 96.dp
private const val TEXT_ROWS = 4
private const val HALO_ALPHA = 0.4f
private const val DISABLED_FIELD = 0.5f

/** The box of a text field or a select: grey line, navy with a soft halo while focused, red when invalid. */
@Composable
internal fun Modifier.fieldBox(focused: Boolean, invalid: Boolean): Modifier {
    val c = siteColors
    val shape = MaterialTheme.shapes.medium
    val halo = c.ring.copy(alpha = HALO_ALPHA)
    val line = when {
        focused -> c.ring
        invalid -> c.danger
        else -> c.input
    }
    return drawBehind {
        if (focused) {
            val w = 2.dp.toPx()
            drawRoundRect(halo, Offset(-w, -w), Size(size.width + 2 * w, size.height + 2 * w), CornerRadius(8.dp.toPx()))
        }
    }.background(c.card, shape).border(1.dp, line, shape)
}

/** Label above a control (14 medium), with a red star when it must be filled. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, required: Boolean = false) {
    val danger = siteColors.danger
    Text(
        buildAnnotatedString {
            append(text)
            if (required) withStyle(MaterialTheme.typography.bodyMedium.toSpanStyle().copy(color = danger)) { append(" *") }
        },
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = siteColors.foreground,
    )
}

/** The line under a control: the error (announced by screen readers) or, without one, the hint. */
@Composable
fun FieldNote(error: String?, hint: String?, modifier: Modifier = Modifier) {
    when {
        error != null -> Text(
            error, color = siteColors.danger, style = MaterialTheme.typography.labelMedium,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        hint != null -> Text(
            hint,
            color = siteColors.mutedText,
            style = MaterialTheme.typography.note,
            modifier = modifier,
        )
    }
}

/** Label, box and note around the text being typed. A tap on the label also starts typing, as on the website. */
@Suppress("LongParameterList")
@Composable
private fun FieldFrame(
    label: String?,
    required: Boolean,
    error: String?,
    hint: String?,
    focused: Boolean,
    minHeight: Dp,
    placeholder: String?,
    textStyle: TextStyle,
    enabled: Boolean,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    input: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_FIELD), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        label?.let { FieldLabel(it, required = required) }
        val severalLines = minHeight > FieldHeight
        Row(
            Modifier.fillMaxWidth().fieldBox(focused, error != null).heightIn(min = minHeight),
            verticalAlignment = if (severalLines) Alignment.Top else Alignment.CenterVertically,
        ) {
            icon?.let { Icon(it, contentDescription = null, tint = siteColors.mutedText, modifier = Modifier.padding(start = 12.dp).size(16.dp)) }
            // The full width for both: numbers stay on the left in Arabic, before and after typing
            Box(
                Modifier.weight(1f).padding(start = if (icon == null) 14.dp else 8.dp, top = 11.dp, end = 14.dp, bottom = 11.dp),
                propagateMinConstraints = true,
            ) {
                if (placeholder != null) {
                    val most = if (severalLines) Int.MAX_VALUE else 1
                    Text(placeholder, style = textStyle, color = siteColors.mutedText, maxLines = most, overflow = TextOverflow.Ellipsis)
                }
                input()
            }
            trailing?.invoke()
        }
        FieldNote(error, hint)
    }
}

/**
 * A labelled text field. [error] and [hint] are string resources; [ltr] keeps phone numbers,
 * e-mails and passwords left-to-right inside Arabic screens, as the website does. [autofill]
 * lets the phone's password manager fill the field. A longer text ([singleLine] = false) starts
 * [rows] lines high, never lower than the website's smallest box, and grows with what is typed.
 * [icon] is shown before the text. A label that is not shown above the field ([showLabel] = false)
 * stands in it as long as it is empty. The keyboard leads to the next field; after the [last] one it goes away, and then
 * the form is sent if the page says how ([onDone]).
 */
@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    modifier: Modifier = Modifier,
    @StringRes error: Int? = null,
    @StringRes hint: Int? = null,
    placeholder: String? = null,
    required: Boolean = false,
    ltr: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    onDone: (() -> Unit)? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
    enabled: Boolean = true,
    autofill: ContentType? = null,
    rows: Int = TEXT_ROWS,
    icon: ImageVector? = null,
    showLabel: Boolean = true,
    last: Boolean = false,
) {
    val style = MaterialTheme.typography.bodyLarge.copy(
        color = siteColors.foreground, textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content,
    )
    val options = keyboardOptions.forField(singleLine, last || onDone != null)
    val stopTyping = rememberStopTyping()
    val send: (() -> Unit)? = onDone?.let { done ->
        {
            stopTyping()
            done()
        }
    }
    val labelText = stringResource(label)
    val field = modifier.fillMaxWidth().errorTarget(error != null).semantics {
        if (autofill != null) contentType = autofill
        if (!showLabel) contentDescription = labelText
    }
    val errorText = error?.let { stringResource(it) }
    val hintText = hint?.let { stringResource(it) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    if (password) {
        PasswordField(value, onValueChange, field, style, options, send, enabled, source) { visible, toggle, input ->
            FieldFrame(
                labelText, required, errorText, hintText, focused, FieldHeight, null, style, enabled,
                trailing = { PasswordToggle(visible, toggle) },
                input = input,
            )
        }
        return
    }
    PlainField(value, onValueChange, field, style, options, send, enabled, source, singleLine) { input ->
        val height = if (singleLine) FieldHeight else maxOf(TextLine * rows + 22.dp, TextAreaHeight)
        FieldFrame(
            labelText.takeIf { showLabel }, required, errorText, hintText, focused, height,
            (placeholder ?: labelText.takeIf { !showLabel }).takeIf { value.isEmpty() }, style, enabled, icon, input = input,
        )
    }
}

/**
 * What the keyboard does if the page does not say: it leads to the next field, and it helps with ordinary text as in a browser,
 * with capital letters and corrections, but not with addresses and passwords.
 */
private fun KeyboardOptions.forField(singleLine: Boolean, last: Boolean): KeyboardOptions {
    val text = keyboardType == KeyboardType.Text || keyboardType == KeyboardType.Unspecified
    return copy(
        capitalization = if (text && capitalization == KeyboardCapitalization.Unspecified) KeyboardCapitalization.Sentences else capitalization,
        autoCorrectEnabled = autoCorrectEnabled ?: text,
        imeAction = if (singleLine && imeAction == ImeAction.Unspecified) (if (last) ImeAction.Done else ImeAction.Next) else imeAction,
    )
}

@Composable
private fun PasswordToggle(visible: Boolean, onToggle: () -> Unit) {
    XnIconButton(
        if (visible) Lucide.EyeOff else Lucide.Eye,
        stringResource(if (visible) R.string.auth_hidePassword else R.string.auth_showPassword),
        onToggle,
        Modifier.padding(end = 4.dp),
        tint = siteColors.mutedText,
        iconSize = 18.dp,
    )
}

/**
 * BasicTextField keeps the cursor before a text that was not typed there. The keyboard's key leads to the cursor, so here it
 * goes to the end, where the text can be corrected. The rest is as BasicTextField does it with a plain text.
 */
@Suppress("LongParameterList")
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    textStyle: TextStyle,
    options: KeyboardOptions,
    onDone: (() -> Unit)?,
    enabled: Boolean,
    source: MutableInteractionSource,
    singleLine: Boolean,
    frame: @Composable (input: @Composable () -> Unit) -> Unit,
) {
    val focused by source.collectIsFocusedAsState()
    val untouched = TextFieldValue(value, TextRange(value.length))
    var typed by remember { mutableStateOf(untouched) }
    val shown = if (focused || typed.text == value) typed.copy(text = value) else untouched
    SideEffect { if (shown.selection != typed.selection || shown.composition != typed.composition) typed = shown }
    var told by remember(value) { mutableStateOf(value) }
    BasicTextField(
        value = shown,
        onValueChange = {
            typed = it
            if (it.text != told) {
                told = it.text
                onValueChange(it.text)
            }
        },
        modifier = modifier,
        enabled = enabled,
        textStyle = textStyle,
        keyboardOptions = options,
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
        singleLine = singleLine,
        interactionSource = source,
        cursorBrush = SolidColor(siteColors.primary),
        decorationBox = frame,
    )
}

@Suppress("LongParameterList")
@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    textStyle: TextStyle,
    options: KeyboardOptions,
    onDone: (() -> Unit)?,
    enabled: Boolean,
    source: MutableInteractionSource,
    frame: @Composable (visible: Boolean, toggle: () -> Unit, input: @Composable () -> Unit) -> Unit,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    BasicSecureTextField(
        state = rememberTyped(value, onValueChange),
        modifier = modifier,
        enabled = enabled,
        textStyle = textStyle,
        keyboardOptions = options,
        onKeyboardAction = if (onDone != null) KeyboardActionHandler { onDone() } else null,
        interactionSource = source,
        cursorBrush = SolidColor(siteColors.primary),
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        decorator = { input -> frame(visible, { visible = !visible }, input) },
    )
}

/**
 * What is typed in a field whose text belongs to the page. The page gives it back as [value] a moment later, on a slow phone
 * when there are more letters already: only a text that does not come from here may replace what is in the field.
 */
@Composable
private fun rememberTyped(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val latest by rememberUpdatedState(onValueChange)
    val told = remember { ArrayDeque(listOf(value)) } // what the page gave back last, and what it was told since
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != told.last()) {
                told.addLast(text)
                latest(text)
            }
        }
    }
    LaunchedEffect(value) {
        if (value in told) {
            while (told.first() != value) told.removeFirst()
        } else {
            told.clear()
            told.addLast(value)
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    return state
}

/** A one-line search box with a magnifier, a clear button and "search" on the keyboard. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onSearch: () -> Unit = {}) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = siteColors.foreground, textDirection = TextDirection.Content)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = style,
        singleLine = true,
        interactionSource = source,
        cursorBrush = SolidColor(siteColors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                focus.clearFocus()
                onSearch()
            },
        ),
        decorationBox = { input ->
            Row(Modifier.fillMaxWidth().fieldBox(focused, invalid = false).heightIn(min = FieldHeight), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Search, contentDescription = null, tint = siteColors.mutedText, modifier = Modifier.padding(start = 14.dp, end = 12.dp).size(16.dp))
                Box(Modifier.weight(1f).padding(vertical = 11.dp)) {
                    if (value.isEmpty()) Text(placeholder, style = style, color = siteColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
                if (value.isNotEmpty()) {
                    XnIconButton(
                        Lucide.Close, stringResource(R.string.app_clearField), { onValueChange("") }, Modifier.padding(end = 4.dp),
                        tint = siteColors.mutedText, iconSize = 16.dp,
                    )
                } else {
                    Box(Modifier.padding(end = 14.dp).defaultMinSize(minHeight = 1.dp))
                }
            }
        },
    )
}

/** Why a form was refused, announced by screen readers. It comes into view: the button that was tapped may be far below it. */
@Composable
fun ErrorBanner(text: String, modifier: Modifier = Modifier) {
    val c = siteColors
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(text) {
        withFrameNanos { } // after this one it has its place on the page
        view.bringIntoView()
    }
    Text(
        text,
        color = c.danger,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier
            .bringIntoViewRequester(view)
            .fillMaxWidth()
            .background(c.danger.copy(alpha = TINT), MaterialTheme.shapes.large)
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

private const val TINT = 0.1f

/** What should be known before filling in a form. */
@Composable
fun NoteBox(text: String, modifier: Modifier = Modifier) = NoteBox(modifier) { Text(text, style = MaterialTheme.typography.bodyMedium) }

/** Something that must not be missed: grey, with an orange edge. */
@Composable
fun NoteBox(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val edge = siteColors.accent
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(siteColors.muted)
            .drawBehind {
                val w = 3.dp.toPx()
                drawRect(edge, Offset(if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - w, 0f), Size(w, size.height))
            }
            .padding(start = 3.dp)
            .padding(padding),
        content = content,
    )
}

/** One thing to know about the page, with a small [icon] in front of it. */
@Composable
fun InfoLine(icon: ImageVector, text: String, modifier: Modifier = Modifier, centered: Boolean = false) {
    Row(
        modifier.fillMaxWidth().background(siteColors.secondary, MaterialTheme.shapes.large).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = if (centered) Alignment.CenterVertically else Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = siteColors.primary, modifier = Modifier.padding(top = if (centered) 0.dp else 2.dp).size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A hint, or what somebody has written, on a quiet grey. */
@Composable
fun InfoBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val grey = siteColors.muted.copy(alpha = QUIET_ALPHA)
    Box(modifier.fillMaxWidth().background(grey, MaterialTheme.shapes.large).padding(12.dp)) { content() }
}

private const val QUIET_ALPHA = 0.6f
