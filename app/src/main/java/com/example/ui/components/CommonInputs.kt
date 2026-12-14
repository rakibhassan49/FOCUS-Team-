package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusIndigo

val focusFieldShape: Shape = RoundedCornerShape(12.dp)

@Composable
fun focusOutlinedFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FocusIndigo,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
    focusedLabelColor = FocusIndigo,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = FocusIndigo,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface
)

val NOMINEE_RELATION_OPTIONS = listOf(
    "স্বামী",
    "স্ত্রী",
    "বাবা",
    "মা",
    "ছেলে",
    "মেয়ে",
    "ভাই",
    "বোন"
)

/**
 * Shared Outlined field that ALWAYS floats its label in the top border notch
 * (even when empty and unfocused), matching the exact "স্ট্যাটাস" field design,
 * while preserving cursor position during normal editing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = focusFieldShape,
    colors: TextFieldColors = focusOutlinedFieldColors(),
    contentPadding: PaddingValues = OutlinedTextFieldDefaults.contentPadding(),
    minFieldWidth: Dp = 80.dp
) {
    var tfv by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    if (tfv.text != value) {
        val wasAtEnd = tfv.selection.end >= tfv.text.length
        val nextSelection = if (wasAtEnd) {
            TextRange(value.length)
        } else {
            val delta = value.length - tfv.text.length
            TextRange((tfv.selection.end + delta).coerceIn(0, value.length))
        }
        tfv = TextFieldValue(
            text = value,
            selection = nextSelection,
            composition = null
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val mergedTextStyle = textStyle.merge(TextStyle(color = MaterialTheme.colorScheme.onSurface))
    val cursorColor = if (isError) MaterialTheme.colorScheme.error else FocusIndigo
    // Non-empty sentinel string passed solely to DecorationBox forces M3 to always render
    // the label on the top border boundary cutout notch rather than inside the empty field.
    val decorationValue = value.ifEmpty { " " }

    BasicTextField(
        value = tfv,
        onValueChange = { incoming ->
            tfv = incoming
            if (incoming.text != value) {
                onValueChange(incoming.text)
            }
        },
        modifier = Modifier
            .defaultMinSize(
                minWidth = minFieldWidth,
                minHeight = OutlinedTextFieldDefaults.MinHeight
            )
            .then(modifier)
            .then(
                if (label != null) {
                    Modifier
                        .semantics(mergeDescendants = true) {}
                        .padding(top = 8.dp)
                } else {
                    Modifier
                }
            ),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = mergedTextStyle,
        cursorBrush = SolidColor(cursorColor),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        decorationBox = @Composable { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = decorationValue,
                visualTransformation = visualTransformation,
                innerTextField = innerTextField,
                placeholder = placeholder,
                label = label,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                supportingText = supportingText,
                singleLine = singleLine,
                enabled = enabled,
                isError = isError,
                interactionSource = interactionSource,
                colors = colors,
                contentPadding = contentPadding,
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = isError,
                        interactionSource = interactionSource,
                        colors = colors,
                        shape = shape
                    )
                }
            )
        }
    )
}

/**
 * Uniform Outlined dropdown field with boundary-floating label and rounded 12.dp M3 border.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusOutlinedDropdownField(
    label: String,
    value: String,
    options: List<String>,
    onOptionSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    fieldTestTag: String = ""
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        FocusOutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            shape = focusFieldShape,
            colors = focusOutlinedFieldColors(),
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = placeholder?.takeIf { it.isNotBlank() }?.let {
                { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .then(if (fieldTestTag.isNotBlank()) Modifier.testTag(fieldTestTag) else Modifier)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onOptionSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Uniform Outlined date picker field with boundary-floating label and rounded 12.dp M3 border.
 */
@Composable
fun FocusOutlinedDatePickerField(
    label: String,
    isoDate: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    onClear: (() -> Unit)? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    fieldTestTag: String = ""
) {
    val displayValue = if (isoDate.isBlank()) "" else BangladeshTime.formatDisplayDate(isoDate)
    Box(modifier = modifier) {
        FocusOutlinedTextField(
            value = displayValue,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            isError = isError,
            shape = focusFieldShape,
            colors = focusOutlinedFieldColors(),
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = placeholder?.takeIf { it.isNotBlank() }?.let {
                { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            supportingText = supportingText?.let { msg -> { Text(msg) } },
            trailingIcon = {
                if (isoDate.isNotBlank() && onClear != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "তারিখ মুছুন",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = "ক্যালেন্ডার",
                        tint = FocusIndigo,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fieldTestTag.isNotBlank()) Modifier.testTag(fieldTestTag) else Modifier)
        )
        // Transparent click overlay leaving trailing clear area clickable when present
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(end = if (isoDate.isNotBlank() && onClear != null) 48.dp else 0.dp)
                .clickable(onClick = onClick)
        )
    }
}

/**
 * Uniform Outlined time picker field with boundary-floating label and rounded 12.dp M3 border.
 */
@Composable
fun FocusOutlinedTimePickerField(
    label: String,
    timeDisplay: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fieldTestTag: String = ""
) {
    Box(modifier = modifier) {
        FocusOutlinedTextField(
            value = timeDisplay,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            shape = focusFieldShape,
            colors = focusOutlinedFieldColors(),
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(
                    Icons.Filled.AccessTime,
                    contentDescription = "সময় নির্ধারণ",
                    tint = FocusIndigo,
                    modifier = Modifier.size(20.dp)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fieldTestTag.isNotBlank()) Modifier.testTag(fieldTestTag) else Modifier)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClick = onClick)
        )
    }
}

/**
 * Shared BasicTextField wrapper that preserves cursor position during normal editing
 * and keeps cursor consistent if external formatter transforms the text.
 */
@Composable
fun FocusBasicTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    textStyle: TextStyle = LocalTextStyle.current,
    cursorBrush: Brush = SolidColor(Color.Black)
) {
    var tfv by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    if (tfv.text != value) {
        val wasAtEnd = tfv.selection.end >= tfv.text.length
        val nextSelection = if (wasAtEnd) {
            TextRange(value.length)
        } else {
            val delta = value.length - tfv.text.length
            TextRange((tfv.selection.end + delta).coerceIn(0, value.length))
        }
        tfv = TextFieldValue(
            text = value,
            selection = nextSelection,
            composition = null
        )
    }

    BasicTextField(
        value = tfv,
        onValueChange = { incoming ->
            tfv = incoming
            if (incoming.text != value) {
                onValueChange(incoming.text)
            }
        },
        singleLine = singleLine,
        textStyle = textStyle,
        cursorBrush = cursorBrush,
        modifier = modifier
    )
}
