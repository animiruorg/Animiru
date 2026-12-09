package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Cancel
import mihon.icons.materialsymbols.roundedfilled.Error
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun EditTextPreferenceWidget(
    title: String,
    subtitle: String?,
    // AY -->
    dialogSubtitle: String? = null,
    // <-- AY
    icon: ImageVector?,
    value: String,
    onConfirm: suspend (String) -> Boolean,
    // AY -->
    singleLine: Boolean = true,
    canBeBlank: Boolean = false,
    formatSubtitle: Boolean = true,
    validate: (String) -> Boolean = { true },
    errorMessage: @Composable ((String) -> String)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    // <-- AY
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        // AY -->
        subtitle = if (formatSubtitle) subtitle?.format(value) else subtitle,
        // <-- AY
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        val scope = rememberCoroutineScope()
        val onDismissRequest = { isDialogShown = false }
        val textFieldState = rememberTextFieldState(value)
        val text = textFieldState.text.toString()
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                // AY -->
                Column {
                    Text(text = title)
                    if (dialogSubtitle != null) {
                        Text(text = dialogSubtitle, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                // <-- AY
            },
            text = {
                OutlinedTextField(
                    state = textFieldState,
                    trailingIcon = {
                        // AY -->
                        if ((text.isBlank() && !canBeBlank) || !validate(text)) {
                            // <-- AY
                            Icon(imageVector = MaterialSymbols.RoundedFilled.Error, contentDescription = null)
                        } else {
                            IconButton(onClick = { textFieldState.clearText() }) {
                                Icon(imageVector = MaterialSymbols.RoundedFilled.Cancel, contentDescription = null)
                            }
                        }
                    },
                    // AY -->
                    supportingText = {
                        if (!validate(text) && errorMessage != null) {
                            Text(errorMessage(text))
                        }
                    },
                    keyboardOptions = keyboardOptions,
                    isError = (text.isBlank() && !canBeBlank) || !validate(text),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    // <-- AY
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = true,
            ),
            confirmButton = {
                TextButton(
                    // AY -->
                    enabled = text != value &&
                        (text.isNotBlank() || canBeBlank) &&
                        validate(text),
                    // <-- AY
                    onClick = {
                        scope.launch {
                            if (onConfirm(text)) {
                                onDismissRequest()
                            }
                        }
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}
